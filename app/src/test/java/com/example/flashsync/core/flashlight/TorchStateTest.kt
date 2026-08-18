package com.example.flashsync.core.flashlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TorchStateTest {

    @Test
    fun testDefaultTorchState() {
        val state = TorchState()
        assertFalse(state.isEnabled)
        assertEquals(TorchModeType.CONSTANT, state.mode)
        assertEquals(6.0f, state.strobeFrequencyHz, 0.001f)
        assertTrue(state.hasFlash)
    }

    @Test
    fun testStrobeModeState() {
        val state = TorchState(
            isEnabled = true,
            mode = TorchModeType.STROBE,
            strobeFrequencyHz = 15.0f
        )
        assertTrue(state.isEnabled)
        assertEquals(TorchModeType.STROBE, state.mode)
        assertEquals(15.0f, state.strobeFrequencyHz, 0.001f)
    }

    @Test
    fun testSosModeState() {
        val state = TorchState(
            isEnabled = true,
            mode = TorchModeType.SOS
        )
        assertTrue(state.isEnabled)
        assertEquals(TorchModeType.SOS, state.mode)
    }
}
