package com.example.flashsync.core.nearby

data class PeerDevice(
    val endpointId: String,
    val deviceName: String,
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val isTorchOn: Boolean = false,
    val torchMode: String = "CONSTANT",
    val strobeFrequencyHz: Float = 6.0f,
    val lastSeenTimestamp: Long = System.currentTimeMillis()
)
