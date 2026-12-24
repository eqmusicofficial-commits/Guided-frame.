package com.example.model

import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture

enum class CaptureMode {
    PHOTO,
    VIDEO,
}

enum class MediaType {
    PHOTO,
    VIDEO,
}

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

data class LightingMetrics(
    val overallLuma: Float = 128f,
    val subjectLuma: Float = 128f,
    val backgroundLuma: Float = 128f,
    val leftSubjectLuma: Float = 128f,
    val rightSubjectLuma: Float = 128f,
    val clippedHighlightRatio: Float = 0f,
    val hasSubjectBox: Boolean = false,
)

enum class LightingStatus {
    GOOD,
    DIM,
    TOO_DARK,
    BACKLIT,
    HARSH_SIDE_LIGHT_LEFT,
    HARSH_SIDE_LIGHT_RIGHT,
    OVEREXPOSED,
}

data class LightingGuidance(
    val status: LightingStatus = LightingStatus.GOOD,
    val badgeLabel: String = "",
    val tipMessage: String = "",
    val shouldSuggestNightModeOn: Boolean = false,
    val shouldSuggestNightModeOff: Boolean = false,
    val subjectLuma: Float = 128f,
)

data class FrameAnalysisResult(
    val targets: List<NormalizedBox>,
    val isFaceDetection: Boolean,
    val averageLuma: Float,
    val timestampMs: Long,
    val lightingMetrics: LightingMetrics = LightingMetrics(
        overallLuma = averageLuma,
        subjectLuma = averageLuma,
        backgroundLuma = averageLuma,
        leftSubjectLuma = averageLuma,
        rightSubjectLuma = averageLuma,
    ),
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
    val videoVoiceDuringRecording: Boolean = false,
    val recordAudioEnabled: Boolean = true,
    val speechRate: SpeechRateOption = SpeechRateOption.NORMAL,
    val hapticsEnabled: Boolean = true,
    val audioTonesEnabled: Boolean = true,
    val highContrastOverlay: Boolean = false,
    val horizonLevelCheck: Boolean = true,
    val mirrorFrontCaptures: Boolean = true,
    val nightModeEnabled: Boolean = false,
    val lightingGuidanceEnabled: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val githubRepository: String = "",
    val dismissedUpdateTag: String = "",
)

data class GitHubRelease(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkAssetName: String? = null,
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data object NotConfigured : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class UpdateAvailable(
        val release: GitHubRelease,
        val currentVersion: String,
    ) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

data class CapturedPhoto(
    val id: String,
    val uri: Uri,
    val timestampMs: Long,
    val framingSummary: String,
    val isFrontCamera: Boolean,
    val mediaType: MediaType = MediaType.PHOTO,
    val durationMs: Long = 0L,
)

sealed interface VideoCommand {
    data object StartRecording : VideoCommand
    data object StopRecording : VideoCommand
    data object PauseRecording : VideoCommand
    data object ResumeRecording : VideoCommand
}

data class GuidedCameraUiState(
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val lensFacing: Int = CameraSelector.LENS_FACING_FRONT,
    val framingMode: FramingMode = FramingMode.AUTO,
    val flashOption: FlashOption = FlashOption.OFF,
    val torchEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val hasAudioPermission: Boolean = false,
    val zoomRatio: Float = 1f,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 1f,
    val settings: GuidedSettings = GuidedSettings(),
    val evaluation: GuidanceEvaluation = GuidanceEvaluation(),
    val lightingGuidance: LightingGuidance = LightingGuidance(),
    val tiltDegrees: Float = 0f,
    val stabilityProgress: Float = 0f, // 0f..1f lock-on before countdown
    val countdownRemaining: Int? = null, // 3, 2, 1
    val isAutoCapturePaused: Boolean = false,
    val isCapturing: Boolean = false,
    val isRecording: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val recordingDurationMs: Long = 0L,
    val showShutterFlash: Boolean = false,
    val liveCueText: String = "",
    val recentPhotos: List<CapturedPhoto> = emptyList(),
    val cameraErrorMessage: String? = null,
    val updateState: UpdateCheckState = UpdateCheckState.Idle,
) {
    val isZoomSupported: Boolean
        get() = maxZoomRatio > minZoomRatio + 0.05f

    val availableReleaseForBanner: GitHubRelease?
        get() {
            val available = updateState as? UpdateCheckState.UpdateAvailable ?: return null
            return if (available.release.tagName == settings.dismissedUpdateTag) null else available.release
        }
}
