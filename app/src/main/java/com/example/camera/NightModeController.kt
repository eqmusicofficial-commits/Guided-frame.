package com.example.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Build
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import kotlin.math.roundToInt

/**
 * Applies hardware low-light Night Mode tuning to an active CameraX Camera session
 * so Night Mode works consistently in both Photo and Video modes across Android devices:
 *  - Boosts Exposure Compensation (+1.3 EV, clamped to device hardware range)
 *  - Enables Camera2 Low-Light Boost AE priority on Android 15+ (API 35+) when supported
 *  - Selects a lower minimum AE target FPS range for longer low-light frame exposure
 *  - Requests high-quality noise reduction and edge enhancement when supported
 */
object NightModeController {

    private const val TARGET_NIGHT_EV_BOOST = 1.3f

    @OptIn(ExperimentalCamera2Interop::class)
    fun applyNightMode(camera: Camera, enabled: Boolean) {
        val exposureState = camera.cameraInfo.exposureState
        if (exposureState.isExposureCompensationSupported) {
            val targetIndex = if (enabled) {
                computeNightExposureIndex(
                    rangeLower = exposureState.exposureCompensationRange.lower,
                    rangeUpper = exposureState.exposureCompensationRange.upper,
                    stepEv = exposureState.exposureCompensationStep.toFloat(),
                )
            } else {
                0.coerceIn(
                    exposureState.exposureCompensationRange.lower,
                    exposureState.exposureCompensationRange.upper,
                )
            }
            runCatching { camera.cameraControl.setExposureCompensationIndex(targetIndex) }
        }

        runCatching {
            val camera2Control = Camera2CameraControl.from(camera.cameraControl)
            if (!enabled) {
                camera2Control.clearCaptureRequestOptions()
                return@runCatching
            }

            val camera2Info = Camera2CameraInfo.from(camera.cameraInfo)
            val optionsBuilder = CaptureRequestOptions.Builder()

            // Prefer lower minimum FPS range so sensor can gather more light per frame
            val availableFpsRanges = camera2Info.getCameraCharacteristic(
                CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES
            )
            val nightFpsRange = availableFpsRanges?.let { ranges ->
                selectNightFpsRange(ranges.map { it.lower to it.upper })
            }
            if (nightFpsRange != null) {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    Range(nightFpsRange.first, nightFpsRange.second),
                )
            }

            // Request high-quality noise reduction if supported by hardware
            val nrModes = camera2Info.getCameraCharacteristic(
                CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES
            )
            if (nrModes != null && nrModes.contains(CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY)) {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY,
                )
            }

            // Request high-quality edge enhancement if supported by hardware
            val edgeModes = camera2Info.getCameraCharacteristic(
                CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES
            )
            if (edgeModes != null && edgeModes.contains(CameraMetadata.EDGE_MODE_HIGH_QUALITY)) {
                optionsBuilder.setCaptureRequestOption(
                    CaptureRequest.EDGE_MODE,
                    CaptureRequest.EDGE_MODE_HIGH_QUALITY,
                )
            }

            // Enable Android 15+ hardware Low-Light Boost AE mode when supported
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                val aeModes = camera2Info.getCameraCharacteristic(
                    CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES
                )
                if (aeModes != null &&
                    aeModes.contains(CameraMetadata.CONTROL_AE_MODE_ON_LOW_LIGHT_BOOST_BRIGHTNESS_PRIORITY)
                ) {
                    optionsBuilder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_MODE,
                        CameraMetadata.CONTROL_AE_MODE_ON_LOW_LIGHT_BOOST_BRIGHTNESS_PRIORITY,
                    )
                }
            }

            camera2Control.setCaptureRequestOptions(optionsBuilder.build())
        }
    }

    /**
     * Computes the hardware exposure compensation index for a +1.3 EV night boost,
     * clamped safely inside the camera's supported exposure compensation range.
     */
    fun computeNightExposureIndex(
        rangeLower: Int,
        rangeUpper: Int,
        stepEv: Float,
    ): Int {
        if (rangeUpper <= rangeLower || stepEv <= 0f) return 0
        val desiredSteps = (TARGET_NIGHT_EV_BOOST / stepEv).roundToInt()
        return desiredSteps.coerceIn(rangeLower, rangeUpper)
    }

    /**
     * Chooses the best FPS range for low-light Night Mode: prefers a variable range with
     * a low minimum FPS (allowing longer exposures) while keeping max FPS >= 24 for smooth
     * preview and video recording.
     */
    fun selectNightFpsRange(ranges: List<Pair<Int, Int>>): Pair<Int, Int>? {
        if (ranges.isEmpty()) return null
        val smoothCandidates = ranges.filter { (_, max) -> max in 24..30 }
        val pool = smoothCandidates.ifEmpty { ranges }
        return pool.minWithOrNull(
            compareBy<Pair<Int, Int>> { it.first }
                .thenByDescending { it.second }
        )
    }
}
