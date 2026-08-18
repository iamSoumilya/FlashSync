package com.example.flashsync.ui

import com.example.flashsync.core.flashlight.TorchModeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashSyncUiStateTest {

    @Test
    fun testInitialUiStateDefaults() {
        val state = FlashSyncUiState()
        assertFalse(state.isTorchOn)
        assertEquals(TorchModeType.CONSTANT, state.mode)
        assertEquals(6.0f, state.strobeFrequencyHz, 0.001f)
        assertTrue(state.hasCameraFlash)
        assertTrue(state.isMeshActive)
        assertEquals(0, state.connectedCount)
        assertFalse(state.isMirrorSyncEnabled)
        assertFalse(state.isPartyModeActive)
        assertTrue(state.peers.isEmpty())
    }

    private val FlashSyncUiState.mode: TorchModeType
        get() = this.torchMode
}
