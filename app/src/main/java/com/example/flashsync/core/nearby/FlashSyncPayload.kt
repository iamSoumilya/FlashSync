package com.example.flashsync.core.nearby

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class CommandType {
    TOGGLE_FLASH,
    SET_MODE,
    STATE_BROADCAST,
    PARTY_SYNC,
    PING,
    PONG
}

@Serializable
data class FlashSyncPayload(
    val command: CommandType,
    val senderId: String,
    val senderName: String,
    val targetId: String = "ALL", // "ALL" or specific endpoint ID
    val isTorchOn: Boolean = false,
    val mode: String = "CONSTANT", // CONSTANT, STROBE, SOS, PULSE
    val frequencyHz: Float = 6.0f,
    val timestamp: Long = System.currentTimeMillis(),
    val message: String? = null
) {
    fun toByteArray(): ByteArray {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        return json.encodeToString(this).encodeToByteArray()
    }

    companion object {
        fun fromByteArray(bytes: ByteArray): FlashSyncPayload? {
            return try {
                val jsonStr = bytes.decodeToString()
                val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
                json.decodeFromString<FlashSyncPayload>(jsonStr)
            } catch (e: Exception) {
                null
            }
        }
    }
}
