package com.example.model

import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture

enum class FramingMode {
    AUTO,
    FACE,
    SUBJECT,
}

enum class FlashOption {
    OFF,
    AUTO,
    ON;

    fun next(): FlashOption = when (this) {
        OFF -> AUTO
        AUTO -> ON
        ON -> OFF
    }

    fun toCameraXMode(): Int = when (this) {
        OFF -> ImageCapture.FLASH_MODE_OFF
        AUTO -> ImageCapture.FLASH_MODE_AUTO
        ON -> ImageCapture.FLASH_MODE_ON
    }
}

enum class CountdownDuration(val seconds: Int) {
    INSTANT(0),
    THREE_SECONDS(3),
    FIVE_SECONDS(5),
}

enum class SpeechRateOption(val multiplier: Float) {
    SLOW(0.82f),
    NORMAL(1.05f),
    FAST(1.32f),
}

enum class GuidanceStatus {
    SEARCHING,
    ADJUSTING,
    CENTERED,
    COUNTDOWN,
    CAPTURED_COOLDOWN,
}

enum class GuidanceCue {
    SEARCHING_FACE,
    SEARCHING_SUBJECT,
    MOVE_LEFT,
    MOVE_RIGHT,
    MOVE_UP,
    MOVE_DOWN,
    MOVE_UP_LEFT,
    MOVE_UP_RIGHT,
    MOVE_DOWN_LEFT,
    MOVE_DOWN_RIGHT,
    MOVE_CLOSER,
    MOVE_BACK,
    STRAIGHTEN_PHONE,
    CENTERED_HOLD,
    CENTERED_READY,
}

/**
 * Normalized bounding box in upright display coordinates [0f..1f].
 * Horizontal axis is already mirrored when using the front camera so that
 * 0f is always the user's visual left and 1f is the user's visual right.
 */
data class NormalizedBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val label: String? = null,
    val isFace: Boolean = true,
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

data class FrameAnalysisResult(
    val targets: List<NormalizedBox>,
    val isFaceDetection: Boolean,
    val averageLuma: Float,
    val timestampMs: Long,
)

data class GuidanceEvaluation(
    val status: GuidanceStatus = GuidanceStatus.SEARCHING,
    val cue: GuidanceCue = GuidanceCue.SEARCHING_FACE,
    val targets: List<NormalizedBox> = emptyList(),
    val unionBox: NormalizedBox? = null,
    val targetCount: Int = 0,
    val isFaceTarget: Boolean = true,
    val alignmentScore: Float = 0f, // 0f (far/missing) to 1f (perfectly centered)
    val offsetX: Float = 0f, // positive means move phone right
    val offsetY: Float = 0f, // positive means move phone down
    val isLowLight: Boolean = false,
)

data class GuidedSettings(
    val autoCaptureEnabled: Boolean = true,
    val countdownDuration: CountdownDuration = CountdownDuration.THREE_SECONDS,
    val voiceGuidanceEnabled: Boolean = true,
    val speechRate: SpeechRateOption = SpeechRateOption.NORMAL,
    val hapticsEnabled: Boolean = true,
    val audioTonesEnabled: Boolean = true,
    val highContrastOverlay: Boolean = false,
    val horizonLevelCheck: Boolean = true,
    val mirrorFrontCaptures: Boolean = true,
)

data class CapturedPhoto(
    val id: String,
    val uri: Uri,
    val timestampMs: Long,
    val framingSummary: String,
    val isFrontCamera: Boolean,
)

data class GuidedCameraUiState(
    val lensFacing: Int = CameraSelector.LENS_FACING_FRONT,
    val framingMode: FramingMode = FramingMode.AUTO,
    val flashOption: FlashOption = FlashOption.OFF,
    val settings: GuidedSettings = GuidedSettings(),
    val evaluation: GuidanceEvaluation = GuidanceEvaluation(),
    val tiltDegrees: Float = 0f,
    val stabilityProgress: Float = 0f, // 0f..1f lock-on before countdown
    val countdownRemaining: Int? = null, // 3, 2, 1
    val isAutoCapturePaused: Boolean = false,
    val isCapturing: Boolean = false,
    val showShutterFlash: Boolean = false,
    val liveCueText: String = "",
    val recentPhotos: List<CapturedPhoto> = emptyList(),
    val cameraErrorMessage: String? = null,
)
