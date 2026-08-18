package com.example.flashsync.core.nearby

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class MeshState(
    val isAdvertising: Boolean = false,
    val isDiscovering: Boolean = false,
    val localDeviceName: String = "",
    val connectedCount: Int = 0,
    val errorMessage: String? = null
)

class NearbyMeshManager(private val context: Context) {

    companion object {
        private const val TAG = "NearbyMeshManager"
        const val SERVICE_ID = "com.example.flashsync"
        val STRATEGY: Strategy = Strategy.P2P_CLUSTER
    }

    private val connectionsClient: ConnectionsClient = Nearby.getConnectionsClient(context)
    val localDeviceId: String = UUID.randomUUID().toString().take(8)
    var localDeviceName: String = getDefaultDeviceName()
        private set

    private val _meshState = MutableStateFlow(
        MeshState(localDeviceName = localDeviceName)
    )
    val meshState: StateFlow<MeshState> = _meshState.asStateFlow()

    private val _peers = MutableStateFlow<Map<String, PeerDevice>>(emptyMap())
    val peers: StateFlow<Map<String, PeerDevice>> = _peers.asStateFlow()

    private val _incomingCommands = MutableSharedFlow<FlashSyncPayload>(extraBufferCapacity = 64)
    val incomingCommands: SharedFlow<FlashSyncPayload> = _incomingCommands.asSharedFlow()

    private val _activityLogs = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val activityLogs: SharedFlow<String> = _activityLogs.asSharedFlow()

    private fun getDefaultDeviceName(): String {
        val model = Build.MODEL ?: "Android Device"
        val manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() } ?: ""
        return if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model"
        }
    }

    fun setCustomDeviceName(name: String) {
        if (name.isNotBlank()) {
            localDeviceName = name.trim()
            _meshState.value = _meshState.value.copy(localDeviceName = localDeviceName)
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type == Payload.Type.BYTES) {
                payload.asBytes()?.let { bytes ->
                    val command = FlashSyncPayload.fromByteArray(bytes)
                    if (command != null) {
                        Log.d(TAG, "Received payload from $endpointId: $command")
                        handleIncomingPayload(endpointId, command)
                    }
                }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            // Can be used for transfer progress tracking if needed
        }
    }

    private fun handleIncomingPayload(endpointId: String, payload: FlashSyncPayload) {
        // Update peer state if it's a state broadcast or status update
        val existing = _peers.value[endpointId]
        if (existing != null) {
            val updated = existing.copy(
                deviceName = payload.senderName.ifEmpty { existing.deviceName },
                isTorchOn = payload.isTorchOn,
                torchMode = payload.mode,
                strobeFrequencyHz = payload.frequencyHz,
                lastSeenTimestamp = System.currentTimeMillis()
            )
            _peers.value = _peers.value + (endpointId to updated)
        }

        _incomingCommands.tryEmit(payload)
        logEvent("Command [${payload.command}] from ${payload.senderName.ifEmpty { endpointId }}")
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            Log.d(TAG, "Connection initiated from $endpointId (${info.endpointName})")
            logEvent("Connecting with ${info.endpointName}...")

            val currentPeers = _peers.value.toMutableMap()
            val existing = currentPeers[endpointId]
            currentPeers[endpointId] = existing?.copy(
                deviceName = info.endpointName,
                isConnecting = true
            ) ?: PeerDevice(
                endpointId = endpointId,
                deviceName = info.endpointName,
                isConnecting = true
            )
            _peers.value = currentPeers

            // Automatically accept incoming connections for seamless zero-config mesh
            connectionsClient.acceptConnection(endpointId, payloadCallback)
                .addOnFailureListener { e ->
                    Log.e(TAG, "Failed to accept connection to $endpointId", e)
                    logEvent("Error accepting connection: ${e.localizedMessage}")
                }
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            Log.d(TAG, "Connection result for $endpointId: ${resolution.status.statusCode}")
            val currentPeers = _peers.value.toMutableMap()
            val existing = currentPeers[endpointId]

            if (resolution.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                logEvent("Connected to ${existing?.deviceName ?: endpointId}")
                currentPeers[endpointId] = (existing ?: PeerDevice(endpointId, "Device")).copy(
                    isConnected = true,
                    isConnecting = false
                )
                _peers.value = currentPeers
                updateConnectedCount()
            } else {
                logEvent("Failed to connect with ${existing?.deviceName ?: endpointId}")
                currentPeers.remove(endpointId)
                _peers.value = currentPeers
                updateConnectedCount()
            }
        }

        override fun onDisconnected(endpointId: String) {
            Log.d(TAG, "Disconnected from $endpointId")
            val currentPeers = _peers.value.toMutableMap()
            val removed = currentPeers.remove(endpointId)
            _peers.value = currentPeers
            logEvent("Disconnected from ${removed?.deviceName ?: endpointId}")
            updateConnectedCount()
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            Log.d(TAG, "Endpoint found: $endpointId (${info.endpointName})")
            logEvent("Discovered nearby device: ${info.endpointName}")

            val currentPeers = _peers.value.toMutableMap()
            if (!currentPeers.containsKey(endpointId)) {
                currentPeers[endpointId] = PeerDevice(
                    endpointId = endpointId,
                    deviceName = info.endpointName,
                    isConnected = false,
                    isConnecting = true
                )
                _peers.value = currentPeers

                // Automatically request connection to discovered endpoint
                connectionsClient.requestConnection(
                    localDeviceName,
                    endpointId,
                    connectionLifecycleCallback
                ).addOnFailureListener { e ->
                    Log.e(TAG, "Failed to request connection to $endpointId", e)
                }
            }
        }

        override fun onEndpointLost(endpointId: String) {
            Log.d(TAG, "Endpoint lost: $endpointId")
            val currentPeers = _peers.value.toMutableMap()
            val removed = currentPeers.remove(endpointId)
            _peers.value = currentPeers
            if (removed != null) {
                logEvent("Lost contact with ${removed.deviceName}")
            }
            updateConnectedCount()
        }
    }

    fun startMesh() {
        startAdvertising()
        startDiscovery()
    }

    fun stopMesh() {
        stopAdvertising()
        stopDiscovery()
        connectionsClient.stopAllEndpoints()
        _peers.value = emptyMap()
        updateConnectedCount()
        logEvent("Mesh network stopped")
    }

    fun startAdvertising() {
        val advertisingOptions = AdvertisingOptions.Builder()
            .setStrategy(STRATEGY)
            .build()

        connectionsClient.startAdvertising(
            localDeviceName,
            SERVICE_ID,
            connectionLifecycleCallback,
            advertisingOptions
        ).addOnSuccessListener {
            _meshState.value = _meshState.value.copy(isAdvertising = true, errorMessage = null)
            logEvent("Broadcasting presence as '$localDeviceName'")
        }.addOnFailureListener { e ->
            Log.e(TAG, "startAdvertising failed", e)
            _meshState.value = _meshState.value.copy(isAdvertising = false, errorMessage = e.localizedMessage)
            logEvent("Advertising failed: ${e.localizedMessage}")
        }
    }

    fun stopAdvertising() {
        connectionsClient.stopAdvertising()
        _meshState.value = _meshState.value.copy(isAdvertising = false)
    }

    fun startDiscovery() {
        val discoveryOptions = DiscoveryOptions.Builder()
            .setStrategy(STRATEGY)
            .build()

        connectionsClient.startDiscovery(
            SERVICE_ID,
            endpointDiscoveryCallback,
            discoveryOptions
        ).addOnSuccessListener {
            _meshState.value = _meshState.value.copy(isDiscovering = true, errorMessage = null)
            logEvent("Searching for nearby devices running FlashSync...")
        }.addOnFailureListener { e ->
            Log.e(TAG, "startDiscovery failed", e)
            _meshState.value = _meshState.value.copy(isDiscovering = false, errorMessage = e.localizedMessage)
            logEvent("Discovery failed: ${e.localizedMessage}")
        }
    }

    fun stopDiscovery() {
        connectionsClient.stopDiscovery()
        _meshState.value = _meshState.value.copy(isDiscovering = false)
    }

    fun sendPayloadToAll(payload: FlashSyncPayload) {
        val connectedEndpoints = _peers.value.filter { it.value.isConnected }.keys.toList()
        if (connectedEndpoints.isEmpty()) {
            return
        }
        val bytes = payload.toByteArray()
        connectionsClient.sendPayload(connectedEndpoints, Payload.fromBytes(bytes))
            .addOnFailureListener { e ->
                Log.e(TAG, "sendPayloadToAll failed", e)
            }
    }

    fun sendPayloadToEndpoint(endpointId: String, payload: FlashSyncPayload) {
        val bytes = payload.toByteArray()
        connectionsClient.sendPayload(endpointId, Payload.fromBytes(bytes))
            .addOnFailureListener { e ->
                Log.e(TAG, "sendPayloadToEndpoint failed to $endpointId", e)
            }
    }

    fun disconnectPeer(endpointId: String) {
        connectionsClient.disconnectFromEndpoint(endpointId)
        val currentPeers = _peers.value.toMutableMap()
        currentPeers.remove(endpointId)
        _peers.value = currentPeers
        updateConnectedCount()
    }

    private fun updateConnectedCount() {
        val count = _peers.value.count { it.value.isConnected }
        _meshState.value = _meshState.value.copy(connectedCount = count)
    }

    private fun logEvent(message: String) {
        val timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
            .format(java.util.Date())
        _activityLogs.tryEmit("[$timestamp] $message")
    }

    fun release() {
        stopMesh()
    }
}
