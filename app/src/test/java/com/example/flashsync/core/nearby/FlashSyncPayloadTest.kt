package com.example.flashsync.core.nearby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashSyncPayloadTest {

    @Test
    fun testPayloadSerializationAndDeserialization() {
        val original = FlashSyncPayload(
            command = CommandType.TOGGLE_FLASH,
            senderId = "test-123",
            senderName = "Pixel 8 Pro",
            targetId = "ALL",
            isTorchOn = true,
            mode = "STROBE",
            frequencyHz = 12.5f,
            timestamp = 1700000000000L,
            message = "Sync test"
        )

        val bytes = original.toByteArray()
        assertTrue(bytes.isNotEmpty())

        val deserialized = FlashSyncPayload.fromByteArray(bytes)
        assertNotNull(deserialized)
        assertEquals(original.command, deserialized?.command)
        assertEquals(original.senderId, deserialized?.senderId)
        assertEquals(original.senderName, deserialized?.senderName)
        assertEquals(original.targetId, deserialized?.targetId)
        assertEquals(original.isTorchOn, deserialized?.isTorchOn)
        assertEquals(original.mode, deserialized?.mode)
        assertEquals(original.frequencyHz, deserialized?.frequencyHz ?: 0f, 0.001f)
        assertEquals(original.timestamp, deserialized?.timestamp)
        assertEquals(original.message, deserialized?.message)
    }

    @Test
    fun testPartySyncPayload() {
        val payload = FlashSyncPayload(
            command = CommandType.PARTY_SYNC,
            senderId = "host-456",
            senderName = "Host Phone",
            targetId = "ALL",
            isTorchOn = true,
            mode = "STROBE",
            frequencyHz = 10.0f
        )

        val bytes = payload.toByteArray()
        val parsed = FlashSyncPayload.fromByteArray(bytes)

        assertNotNull(parsed)
        assertEquals(CommandType.PARTY_SYNC, parsed?.command)
        assertEquals(true, parsed?.isTorchOn)
        assertEquals(10.0f, parsed?.frequencyHz ?: 0f, 0.001f)
    }

    @Test
    fun testCorruptedByteArrayReturnsNull() {
        val invalidBytes = "Not a valid json".toByteArray()
        val parsed = FlashSyncPayload.fromByteArray(invalidBytes)
        assertEquals(null, parsed)
    }
}
