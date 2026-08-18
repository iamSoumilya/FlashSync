package com.example.flashsync.core.flashlight

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class TorchModeType {
    CONSTANT,
    STROBE,
    SOS,
    PULSE
}

data class TorchState(
    val isEnabled: Boolean = false,
    val mode: TorchModeType = TorchModeType.CONSTANT,
    val strobeFrequencyHz: Float = 6.0f,
    val hasFlash: Boolean = true,
    val errorMessage: String? = null
)

class FlashlightManager(private val context: Context) {

    companion object {
        private const val TAG = "FlashlightManager"
    }

    private val cameraManager: CameraManager =
        context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeEffectJob: Job? = null

    private var cameraId: String? = null
    private var hasCameraFlash: Boolean = false

    private val _torchState = MutableStateFlow(TorchState())
    val torchState: StateFlow<TorchState> = _torchState.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(camId: String, enabled: Boolean) {
            super.onTorchModeChanged(camId, enabled)
            if (camId == cameraId) {
                val current = _torchState.value
                if (current.mode == TorchModeType.CONSTANT) {
                    _torchState.value = current.copy(isEnabled = enabled)
                }
            }
        }

        override fun onTorchModeUnavailable(camId: String) {
            super.onTorchModeUnavailable(camId)
            if (camId == cameraId) {
                Log.w(TAG, "Torch mode became unavailable for camera: $camId")
            }
        }
    }

    init {
        initializeCamera()
        try {
            cameraManager.registerTorchCallback(torchCallback, null)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register TorchCallback", e)
        }
    }

    private fun initializeCamera() {
        try {
            for (id in cameraManager.cameraIdList) {
                val characteristics = cameraManager.getCameraCharacteristics(id)
                val flashAvailable = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
                val facing = characteristics.get(CameraCharacteristics.LENS_FACING)

                // Prefer back facing camera with flash
                if (flashAvailable && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    cameraId = id
                    hasCameraFlash = true
                    break
                }
            }

            // Fallback: any camera with flash
            if (cameraId == null) {
                for (id in cameraManager.cameraIdList) {
                    val characteristics = cameraManager.getCameraCharacteristics(id)
                    val flashAvailable = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false
                    if (flashAvailable) {
                        cameraId = id
                        hasCameraFlash = true
                        break
                    }
                }
            }

            _torchState.value = _torchState.value.copy(hasFlash = hasCameraFlash)
            Log.d(TAG, "Selected camera: $cameraId (hasFlash: $hasCameraFlash)")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing camera for flash", e)
            _torchState.value = _torchState.value.copy(hasFlash = false, errorMessage = e.localizedMessage)
        }
    }

    fun setTorchEnabled(enabled: Boolean) {
        val current = _torchState.value
        setModeAndState(current.mode, enabled, current.strobeFrequencyHz)
    }

    fun setMode(mode: TorchModeType) {
        val current = _torchState.value
        setModeAndState(mode, current.isEnabled, current.strobeFrequencyHz)
    }

    fun setStrobeFrequency(frequencyHz: Float) {
        val clamped = frequencyHz.coerceIn(1.0f, 20.0f)
        val current = _torchState.value
        _torchState.value = current.copy(strobeFrequencyHz = clamped)
        if (current.isEnabled && current.mode == TorchModeType.STROBE) {
            startStrobeLoop(clamped)
        }
    }

    fun setModeAndState(mode: TorchModeType, enabled: Boolean, frequencyHz: Float = 6.0f) {
        activeEffectJob?.cancel()
        activeEffectJob = null

        val clampedFreq = frequencyHz.coerceIn(1.0f, 20.0f)
        _torchState.value = _torchState.value.copy(
            isEnabled = enabled,
            mode = mode,
            strobeFrequencyHz = clampedFreq,
            errorMessage = null
        )

        if (!enabled) {
            turnHardwareTorch(false)
            return
        }

        when (mode) {
            TorchModeType.CONSTANT -> {
                turnHardwareTorch(true)
            }
            TorchModeType.STROBE -> {
                startStrobeLoop(clampedFreq)
            }
            TorchModeType.SOS -> {
                startSosLoop()
            }
            TorchModeType.PULSE -> {
                startPulseLoop()
            }
        }
    }

    private fun startStrobeLoop(frequencyHz: Float) {
        activeEffectJob?.cancel()
        activeEffectJob = scope.launch {
            try {
                // half-period for ON, half-period for OFF
                val halfPeriodMs = ((1000.0f / frequencyHz) / 2.0f).toLong().coerceAtLeast(20L)
                while (isActive) {
                    turnHardwareTorch(true)
                    delay(halfPeriodMs)
                    turnHardwareTorch(false)
                    delay(halfPeriodMs)
                }
            } catch (_: CancellationException) {
                turnHardwareTorch(false)
            } catch (e: Exception) {
                Log.e(TAG, "Error in strobe loop", e)
                turnHardwareTorch(false)
            }
        }
    }

    private fun startSosLoop() {
        activeEffectJob?.cancel()
        activeEffectJob = scope.launch {
            try {
                val dotMs = 150L
                val dashMs = 450L
                val elementGap = 150L
                val letterGap = 450L
                val wordGap = 1200L

                while (isActive) {
                    // S: . . .
                    repeat(3) {
                        turnHardwareTorch(true)
                        delay(dotMs)
                        turnHardwareTorch(false)
                        delay(elementGap)
                    }
                    delay(letterGap)

                    // O: - - -
                    repeat(3) {
                        turnHardwareTorch(true)
                        delay(dashMs)
                        turnHardwareTorch(false)
                        delay(elementGap)
                    }
                    delay(letterGap)

                    // S: . . .
                    repeat(3) {
                        turnHardwareTorch(true)
                        delay(dotMs)
                        turnHardwareTorch(false)
                        delay(elementGap)
                    }
                    delay(wordGap)
                }
            } catch (_: CancellationException) {
                turnHardwareTorch(false)
            } catch (e: Exception) {
                Log.e(TAG, "Error in SOS loop", e)
                turnHardwareTorch(false)
            }
        }
    }

    private fun startPulseLoop() {
        activeEffectJob?.cancel()
        activeEffectJob = scope.launch {
            try {
                while (isActive) {
                    turnHardwareTorch(true)
                    delay(400L)
                    turnHardwareTorch(false)
                    delay(800L)
                }
            } catch (_: CancellationException) {
                turnHardwareTorch(false)
            } catch (e: Exception) {
                Log.e(TAG, "Error in pulse loop", e)
                turnHardwareTorch(false)
            }
        }
    }

    private fun turnHardwareTorch(on: Boolean) {
        val id = cameraId
        if (id == null || !hasCameraFlash) {
            return
        }
        try {
            cameraManager.setTorchMode(id, on)
        } catch (e: CameraAccessException) {
            Log.e(TAG, "CameraAccessException when setting torch mode to $on", e)
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "IllegalArgumentException when setting torch mode to $on", e)
        } catch (e: Exception) {
            Log.e(TAG, "General exception setting torch mode", e)
        }
    }

    fun release() {
        activeEffectJob?.cancel()
        turnHardwareTorch(false)
        try {
            cameraManager.unregisterTorchCallback(torchCallback)
        } catch (e: Exception) {
            Log.e(TAG, "Error unregistering torch callback", e)
        }
    }
}
