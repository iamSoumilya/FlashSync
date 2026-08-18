package com.example.flashsync.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.flashsync.core.flashlight.FlashlightManager
import com.example.flashsync.core.flashlight.TorchModeType
import com.example.flashsync.core.flashlight.TorchState
import com.example.flashsync.core.nearby.CommandType
import com.example.flashsync.core.nearby.FlashSyncPayload
import com.example.flashsync.core.nearby.MeshState
import com.example.flashsync.core.nearby.NearbyMeshManager
import com.example.flashsync.core.nearby.PeerDevice
import com.example.flashsync.service.FlashSyncService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class FlashSyncUiState(
    val isTorchOn: Boolean = false,
    val torchMode: TorchModeType = TorchModeType.CONSTANT,
    val strobeFrequencyHz: Float = 6.0f,
    val hasCameraFlash: Boolean = true,
    val isMeshActive: Boolean = true,
    val isAdvertising: Boolean = false,
    val isDiscovering: Boolean = false,
    val localDeviceName: String = "",
    val peers: List<PeerDevice> = emptyList(),
    val connectedCount: Int = 0,
    val isMirrorSyncEnabled: Boolean = false,
    val isPartyModeActive: Boolean = false,
    val activityLogs: List<String> = emptyList(),
    val hasRequiredPermissions: Boolean = false,
    val screenFlashFallbackActive: Boolean = false
)

class FlashSyncViewModel(application: Application) : AndroidViewModel(application) {

    private val flashlightManager = FlashlightManager(application)
    private val nearbyMeshManager = NearbyMeshManager(application)

    private val _isMirrorSyncEnabled = MutableStateFlow(false)
    private val _isPartyModeActive = MutableStateFlow(false)
    private val _isMeshActive = MutableStateFlow(true)
    private val _hasRequiredPermissions = MutableStateFlow(false)
    private val _screenFlashFallbackActive = MutableStateFlow(false)
    private val _activityLogs = MutableStateFlow<List<String>>(emptyList())

    private val _uiState = MutableStateFlow(FlashSyncUiState())
    val uiState: StateFlow<FlashSyncUiState> = _uiState.asStateFlow()

    init {
        // Combine streams into unified UI state
        combine(
            flashlightManager.torchState,
            nearbyMeshManager.meshState,
            nearbyMeshManager.peers,
            _isMirrorSyncEnabled,
            _isPartyModeActive,
            _isMeshActive,
            _hasRequiredPermissions,
            _screenFlashFallbackActive,
            _activityLogs
        ) { values ->
            val torchState = values[0] as TorchState
            val meshState = values[1] as MeshState
            @Suppress("UNCHECKED_CAST")
            val peersMap = values[2] as Map<String, PeerDevice>
            val isMirrorSync = values[3] as Boolean
            val isPartyMode = values[4] as Boolean
            val isMesh = values[5] as Boolean
            val hasPerms = values[6] as Boolean
            val screenFlash = values[7] as Boolean
            @Suppress("UNCHECKED_CAST")
            val logs = values[8] as List<String>

            FlashSyncUiState(
                isTorchOn = torchState.isEnabled,
                torchMode = torchState.mode,
                strobeFrequencyHz = torchState.strobeFrequencyHz,
                hasCameraFlash = torchState.hasFlash,
                isMeshActive = isMesh,
                isAdvertising = meshState.isAdvertising,
                isDiscovering = meshState.isDiscovering,
                localDeviceName = meshState.localDeviceName,
                peers = peersMap.values.toList().sortedByDescending { it.isConnected },
                connectedCount = meshState.connectedCount,
                isMirrorSyncEnabled = isMirrorSync,
                isPartyModeActive = isPartyMode,
                activityLogs = logs,
                hasRequiredPermissions = hasPerms,
                screenFlashFallbackActive = screenFlash
            )
        }.onEach { state ->
            _uiState.value = state
        }.launchIn(viewModelScope)

        // Observe incoming P2P commands
        nearbyMeshManager.incomingCommands.onEach { payload ->
            handleIncomingPayload(payload)
        }.launchIn(viewModelScope)

        // Observe logs
        nearbyMeshManager.activityLogs.onEach { log ->
            addLog(log)
        }.launchIn(viewModelScope)

        // Start background service
        FlashSyncService.startService(application)
    }

    private fun handleIncomingPayload(payload: FlashSyncPayload) {
        val localName = nearbyMeshManager.localDeviceName
        val localId = nearbyMeshManager.localDeviceId
        val isForMe = payload.targetId == "ALL" ||
                payload.targetId == localId ||
                payload.targetId.equals(localName, ignoreCase = true)

        if (!isForMe) return

        when (payload.command) {
            CommandType.TOGGLE_FLASH -> {
                flashlightManager.setTorchEnabled(payload.isTorchOn)
                _isPartyModeActive.value = false
                if (!flashlightManager.torchState.value.hasFlash) {
                    _screenFlashFallbackActive.value = payload.isTorchOn
                }
                broadcastState()
                addLog("Remote: Flash turned ${if (payload.isTorchOn) "ON" else "OFF"} by ${payload.senderName}")
            }
            CommandType.SET_MODE -> {
                val mode = when (payload.mode.uppercase()) {
                    "STROBE" -> TorchModeType.STROBE
                    "SOS" -> TorchModeType.SOS
                    "PULSE" -> TorchModeType.PULSE
                    else -> TorchModeType.CONSTANT
                }
                _isPartyModeActive.value = (mode == TorchModeType.STROBE && payload.isTorchOn)
                flashlightManager.setModeAndState(mode, payload.isTorchOn, payload.frequencyHz)
                broadcastState()
                addLog("Remote: Mode set to ${mode.name} (${if (payload.isTorchOn) "ON" else "OFF"}) by ${payload.senderName}")
            }
            CommandType.PARTY_SYNC -> {
                _isPartyModeActive.value = payload.isTorchOn
                flashlightManager.setModeAndState(TorchModeType.STROBE, payload.isTorchOn, payload.frequencyHz)
                broadcastState()
                addLog("Remote: Party Sync ${if (payload.isTorchOn) "STARTED" else "STOPPED"} (${payload.frequencyHz} Hz)")
            }
            CommandType.STATE_BROADCAST, CommandType.PONG, CommandType.PING -> {
                // Handled in NearbyMeshManager peer mapping
            }
        }
    }

    fun onPermissionsUpdated(hasAllPermissions: Boolean) {
        _hasRequiredPermissions.value = hasAllPermissions
        if (hasAllPermissions && _isMeshActive.value) {
            nearbyMeshManager.startMesh()
        }
    }

    fun toggleLocalTorch() {
        val currentState = flashlightManager.torchState.value
        val newState = !currentState.isEnabled
        flashlightManager.setTorchEnabled(newState)
        if (!currentState.hasFlash) {
            _screenFlashFallbackActive.value = newState
        }

        broadcastState()

        if (_isMirrorSyncEnabled.value) {
            sendPayloadToAll(
                FlashSyncPayload(
                    command = CommandType.TOGGLE_FLASH,
                    senderId = nearbyMeshManager.localDeviceId,
                    senderName = nearbyMeshManager.localDeviceName,
                    targetId = "ALL",
                    isTorchOn = newState,
                    mode = currentState.mode.name,
                    frequencyHz = currentState.strobeFrequencyHz
                )
            )
        }
    }

    fun setTorchMode(mode: TorchModeType) {
        val currentState = flashlightManager.torchState.value
        flashlightManager.setMode(mode)
        _isPartyModeActive.value = (mode == TorchModeType.STROBE && currentState.isEnabled)
        broadcastState()

        if (_isMirrorSyncEnabled.value && currentState.isEnabled) {
            sendPayloadToAll(
                FlashSyncPayload(
                    command = CommandType.SET_MODE,
                    senderId = nearbyMeshManager.localDeviceId,
                    senderName = nearbyMeshManager.localDeviceName,
                    targetId = "ALL",
                    isTorchOn = true,
                    mode = mode.name,
                    frequencyHz = currentState.strobeFrequencyHz
                )
            )
        }
    }

    fun setStrobeFrequency(frequencyHz: Float) {
        flashlightManager.setStrobeFrequency(frequencyHz)
        broadcastState()
        if (_isPartyModeActive.value) {
            sendPayloadToAll(
                FlashSyncPayload(
                    command = CommandType.PARTY_SYNC,
                    senderId = nearbyMeshManager.localDeviceId,
                    senderName = nearbyMeshManager.localDeviceName,
                    targetId = "ALL",
                    isTorchOn = true,
                    mode = TorchModeType.STROBE.name,
                    frequencyHz = frequencyHz
                )
            )
        }
    }

    fun toggleMirrorSync() {
        val updated = !_isMirrorSyncEnabled.value
        _isMirrorSyncEnabled.value = updated
        addLog("Mirror Sync ${if (updated) "ENABLED" else "DISABLED"}")
    }

    fun toggleAllRemote(turnOn: Boolean) {
        val currentState = flashlightManager.torchState.value
        sendPayloadToAll(
            FlashSyncPayload(
                command = CommandType.TOGGLE_FLASH,
                senderId = nearbyMeshManager.localDeviceId,
                senderName = nearbyMeshManager.localDeviceName,
                targetId = "ALL",
                isTorchOn = turnOn,
                mode = currentState.mode.name,
                frequencyHz = currentState.strobeFrequencyHz
            )
        )
        addLog("Sent [Turn ${if (turnOn) "ON" else "OFF"} ALL] to all connected devices")
    }

    fun togglePeerTorch(peer: PeerDevice) {
        val newState = !peer.isTorchOn
        sendPayloadToEndpoint(
            peer.endpointId,
            FlashSyncPayload(
                command = CommandType.TOGGLE_FLASH,
                senderId = nearbyMeshManager.localDeviceId,
                senderName = nearbyMeshManager.localDeviceName,
                targetId = peer.endpointId,
                isTorchOn = newState,
                mode = peer.torchMode,
                frequencyHz = peer.strobeFrequencyHz
            )
        )
        addLog("Sent toggle (${if (newState) "ON" else "OFF"}) to ${peer.deviceName}")
    }

    fun startPartySync(frequencyHz: Float = 8.0f) {
        _isPartyModeActive.value = true
        flashlightManager.setModeAndState(TorchModeType.STROBE, true, frequencyHz)
        sendPayloadToAll(
            FlashSyncPayload(
                command = CommandType.PARTY_SYNC,
                senderId = nearbyMeshManager.localDeviceId,
                senderName = nearbyMeshManager.localDeviceName,
                targetId = "ALL",
                isTorchOn = true,
                mode = TorchModeType.STROBE.name,
                frequencyHz = frequencyHz
            )
        )
        addLog("Party Light Show broadcasted ($frequencyHz Hz)")
    }

    fun stopPartySync() {
        _isPartyModeActive.value = false
        flashlightManager.setTorchEnabled(false)
        sendPayloadToAll(
            FlashSyncPayload(
                command = CommandType.TOGGLE_FLASH,
                senderId = nearbyMeshManager.localDeviceId,
                senderName = nearbyMeshManager.localDeviceName,
                targetId = "ALL",
                isTorchOn = false
            )
        )
        addLog("Party Light Show stopped")
    }

    fun triggerSosOnAll() {
        flashlightManager.setModeAndState(TorchModeType.SOS, true)
        sendPayloadToAll(
            FlashSyncPayload(
                command = CommandType.SET_MODE,
                senderId = nearbyMeshManager.localDeviceId,
                senderName = nearbyMeshManager.localDeviceName,
                targetId = "ALL",
                isTorchOn = true,
                mode = TorchModeType.SOS.name
            )
        )
        addLog("Emergency SOS triggered across all connected devices")
    }

    fun toggleMesh(active: Boolean) {
        _isMeshActive.value = active
        if (active) {
            if (_hasRequiredPermissions.value) {
                nearbyMeshManager.startMesh()
            }
        } else {
            nearbyMeshManager.stopMesh()
        }
    }

    fun setCustomDeviceName(name: String) {
        nearbyMeshManager.setCustomDeviceName(name)
        broadcastState()
    }

    fun disconnectPeer(endpointId: String) {
        nearbyMeshManager.disconnectPeer(endpointId)
    }

    fun dismissScreenFlash() {
        _screenFlashFallbackActive.value = false
    }

    private fun broadcastState() {
        val torch = flashlightManager.torchState.value
        sendPayloadToAll(
            FlashSyncPayload(
                command = CommandType.STATE_BROADCAST,
                senderId = nearbyMeshManager.localDeviceId,
                senderName = nearbyMeshManager.localDeviceName,
                targetId = "ALL",
                isTorchOn = torch.isEnabled,
                mode = torch.mode.name,
                frequencyHz = torch.strobeFrequencyHz
            )
        )
    }

    private fun sendPayloadToAll(payload: FlashSyncPayload) {
        viewModelScope.launch {
            nearbyMeshManager.sendPayloadToAll(payload)
        }
    }

    private fun sendPayloadToEndpoint(endpointId: String, payload: FlashSyncPayload) {
        viewModelScope.launch {
            nearbyMeshManager.sendPayloadToEndpoint(endpointId, payload)
        }
    }

    private fun addLog(message: String) {
        val current = _activityLogs.value.toMutableList()
        if (current.size >= 100) {
            current.removeAt(0)
        }
        current.add(message)
        _activityLogs.value = current
    }

    fun clearLogs() {
        _activityLogs.value = emptyList()
    }

    override fun onCleared() {
        super.onCleared()
        flashlightManager.release()
        nearbyMeshManager.release()
        FlashSyncService.stopService(getApplication())
    }
}
