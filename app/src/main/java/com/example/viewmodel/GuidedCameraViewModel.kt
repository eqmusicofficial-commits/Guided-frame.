package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.SettingsRepository
import com.example.guidance.FramingEvaluator
import com.example.guidance.GuidedFeedbackEngine
import com.example.model.CapturedPhoto
import com.example.model.CountdownDuration
import com.example.model.FlashOption
import com.example.model.FrameAnalysisResult
import com.example.model.FramingMode
import com.example.model.GuidanceCue
import com.example.model.GuidanceEvaluation
import com.example.model.GuidanceStatus
import com.example.model.GuidedCameraUiState
import com.example.model.GuidedSettings
import com.example.model.SpeechRateOption
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class GuidedCameraViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepository = SettingsRepository(appContext)
    private val feedbackEngine = GuidedFeedbackEngine(appContext)

    private val _uiState = MutableStateFlow(
        GuidedCameraUiState(
            liveCueText = appContext.getString(R.string.cue_searching_face),
        )
    )
    val uiState: StateFlow<GuidedCameraUiState> = _uiState.asStateFlow()

    private val _captureTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val captureTrigger: SharedFlow<Unit> = _captureTrigger.asSharedFlow()

    private var centeredSinceMs: Long? = null
    private var offCenterSinceMs: Long? = null
    private var lockCuePlayedForCurrentAlignment = false
    private var countdownJob: Job? = null

    companion object {
        private const val STABILITY_LOCK_DURATION_MS = 850L
        private const val AUTO_RESUME_OFF_CENTER_MS = 1400L
    }

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { loadedSettings ->
                feedbackEngine.updateSpeechRate(loadedSettings.speechRate)
                _uiState.update { it.copy(settings = loadedSettings) }
                if (!loadedSettings.autoCaptureEnabled) {
                    cancelCountdown()
                }
            }
        }
    }

    fun onTiltUpdated(degrees: Float) {
        _uiState.update { it.copy(tiltDegrees = degrees) }
    }

    fun onFrameAnalyzed(result: FrameAnalysisResult) {
        val state = _uiState.value
        val settings = state.settings

        val evaluation = FramingEvaluator.evaluate(
            analysis = result,
            mode = state.framingMode,
            tiltDegrees = state.tiltDegrees,
            horizonCheckEnabled = settings.horizonLevelCheck,
            autoCaptureEnabled = settings.autoCaptureEnabled,
        )

        val now = SystemClock.elapsedRealtime()

        // If auto-capture is paused after a photo, automatically re-arm once the user repositions
        if (state.isAutoCapturePaused) {
            if (evaluation.status != GuidanceStatus.CENTERED) {
                if (offCenterSinceMs == null) offCenterSinceMs = now
                if (now - (offCenterSinceMs ?: now) >= AUTO_RESUME_OFF_CENTER_MS) {
                    _uiState.update { it.copy(isAutoCapturePaused = false) }
                    offCenterSinceMs = null
                }
            } else {
                offCenterSinceMs = null
            }

            _uiState.update {
                it.copy(
                    evaluation = evaluation.copy(status = GuidanceStatus.CAPTURED_COOLDOWN),
                    stabilityProgress = 0f,
                    liveCueText = appContext.getString(R.string.cue_paused_after_capture),
                )
            }
            return
        }

        if (state.isCapturing) {
            _uiState.update { it.copy(evaluation = evaluation) }
            return
        }

        // Handle stability lock-on & countdown lifecycle
        val isCentered = evaluation.status == GuidanceStatus.CENTERED
        if (isCentered) {
            if (centeredSinceMs == null) {
                centeredSinceMs = now
            }
            val elapsedCentered = now - (centeredSinceMs ?: now)
            val progress = (elapsedCentered.toFloat() / STABILITY_LOCK_DURATION_MS).coerceIn(0f, 1f)

            if (!lockCuePlayedForCurrentAlignment && progress >= 0.45f) {
                lockCuePlayedForCurrentAlignment = true
                feedbackEngine.playLockOnCue(
                    hapticsEnabled = settings.hapticsEnabled,
                    tonesEnabled = settings.audioTonesEnabled,
                )
            }

            if (settings.autoCaptureEnabled && progress >= 1f && countdownJob == null) {
                startAutoCaptureCountdown()
            }

            val effectiveStatus = if (state.countdownRemaining != null) {
                GuidanceStatus.COUNTDOWN
            } else {
                GuidanceStatus.CENTERED
            }
            val cueText = formatCueText(evaluation, state.countdownRemaining)

            _uiState.update {
                it.copy(
                    evaluation = evaluation.copy(status = effectiveStatus),
                    stabilityProgress = progress,
                    liveCueText = cueText,
                )
            }

            if (state.countdownRemaining == null) {
                feedbackEngine.speakGuidanceCue(
                    cue = evaluation.cue,
                    spokenText = cueText,
                    voiceEnabled = settings.voiceGuidanceEnabled,
                )
            }
        } else {
            // Lost centered alignment: reset lock and cancel active countdown
            centeredSinceMs = null
            lockCuePlayedForCurrentAlignment = false
            if (countdownJob != null) {
                cancelCountdown()
            }

            val cueText = formatCueText(evaluation, null)
            _uiState.update {
                it.copy(
                    evaluation = evaluation,
                    stabilityProgress = 0f,
                    liveCueText = cueText,
                )
            }

            if (evaluation.status == GuidanceStatus.ADJUSTING && evaluation.alignmentScore > 0.55f) {
                feedbackEngine.playDirectionalNudge(settings.hapticsEnabled)
            }

            feedbackEngine.speakGuidanceCue(
                cue = evaluation.cue,
                spokenText = cueText,
                voiceEnabled = settings.voiceGuidanceEnabled,
            )
        }
    }

    private fun startAutoCaptureCountdown() {
        val settings = _uiState.value.settings
        val seconds = settings.countdownDuration.seconds

        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            if (seconds == 0) {
                triggerCaptureInternal(fromAutoCapture = true)
                countdownJob = null
                return@launch
            }

            for (remaining in seconds downTo 1) {
                _uiState.update {
                    it.copy(
                        countdownRemaining = remaining,
                        liveCueText = appContext.getString(R.string.cue_countdown_taking, remaining),
                    )
                }
                feedbackEngine.playCountdownTick(
                    secondsLeft = remaining,
                    voiceEnabled = _uiState.value.settings.voiceGuidanceEnabled,
                    hapticsEnabled = _uiState.value.settings.hapticsEnabled,
                    tonesEnabled = _uiState.value.settings.audioTonesEnabled,
                )
                delay(950L)
            }

            _uiState.update { it.copy(countdownRemaining = null) }
            triggerCaptureInternal(fromAutoCapture = true)
            countdownJob = null
        }
    }

    private fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _uiState.update { it.copy(countdownRemaining = null) }
    }

    fun requestManualCapture() {
        if (_uiState.value.isCapturing) return
        cancelCountdown()
        triggerCaptureInternal(fromAutoCapture = false)
    }

    private fun triggerCaptureInternal(fromAutoCapture: Boolean) {
        if (_uiState.value.isCapturing) return
        _uiState.update {
            it.copy(
                isCapturing = true,
                showShutterFlash = true,
                isAutoCapturePaused = fromAutoCapture,
            )
        }
        _captureTrigger.tryEmit(Unit)

        viewModelScope.launch {
            delay(180L)
            _uiState.update { it.copy(showShutterFlash = false) }
        }
    }

    fun onPhotoSaved(uri: Uri) {
        val state = _uiState.value
        val summary = buildPhotoSummary(state.evaluation, state.lensFacing)
        val photo = CapturedPhoto(
            id = UUID.randomUUID().toString(),
            uri = uri,
            timestampMs = System.currentTimeMillis(),
            framingSummary = summary,
            isFrontCamera = state.lensFacing == CameraSelector.LENS_FACING_FRONT,
        )

        _uiState.update {
            it.copy(
                isCapturing = false,
                recentPhotos = listOf(photo) + it.recentPhotos,
                liveCueText = appContext.getString(R.string.cue_captured),
            )
        }

        feedbackEngine.playCaptureConfirmation(
            spokenMessage = appContext.getString(R.string.cue_captured),
            voiceEnabled = state.settings.voiceGuidanceEnabled,
            hapticsEnabled = state.settings.hapticsEnabled,
            tonesEnabled = state.settings.audioTonesEnabled,
        )
    }

    fun onPhotoCaptureFailed() {
        _uiState.update {
            it.copy(
                isCapturing = false,
                isAutoCapturePaused = false,
                showShutterFlash = false,
            )
        }
    }

    fun resumeAutoCapture() {
        centeredSinceMs = null
        offCenterSinceMs = null
        lockCuePlayedForCurrentAlignment = false
        _uiState.update { it.copy(isAutoCapturePaused = false) }
        feedbackEngine.announcePriority(
            text = appContext.getString(R.string.label_resume_auto),
            voiceEnabled = _uiState.value.settings.voiceGuidanceEnabled,
        )
    }

    fun toggleLensFacing() {
        cancelCountdown()
        centeredSinceMs = null
        lockCuePlayedForCurrentAlignment = false
        val newLens = if (_uiState.value.lensFacing == CameraSelector.LENS_FACING_FRONT) {
            CameraSelector.LENS_FACING_BACK
        } else {
            CameraSelector.LENS_FACING_FRONT
        }
        _uiState.update {
            it.copy(
                lensFacing = newLens,
                isAutoCapturePaused = false,
                stabilityProgress = 0f,
                cameraErrorMessage = null,
            )
        }
        val announcement = if (newLens == CameraSelector.LENS_FACING_FRONT) {
            appContext.getString(R.string.label_front_camera)
        } else {
            appContext.getString(R.string.label_rear_camera)
        }
        feedbackEngine.announcePriority(announcement, _uiState.value.settings.voiceGuidanceEnabled)
    }

    fun setFramingMode(mode: FramingMode) {
        if (_uiState.value.framingMode == mode) return
        cancelCountdown()
        centeredSinceMs = null
        lockCuePlayedForCurrentAlignment = false
        _uiState.update {
            it.copy(
                framingMode = mode,
                isAutoCapturePaused = false,
                stabilityProgress = 0f,
            )
        }
        val modeLabel = when (mode) {
            FramingMode.AUTO -> appContext.getString(R.string.mode_auto)
            FramingMode.FACE -> appContext.getString(R.string.mode_face)
            FramingMode.SUBJECT -> appContext.getString(R.string.mode_subject)
        }
        feedbackEngine.announcePriority("$modeLabel mode", _uiState.value.settings.voiceGuidanceEnabled)
    }

    fun cycleFlashOption() {
        val next = _uiState.value.flashOption.next()
        _uiState.update { it.copy(flashOption = next) }
        val label = when (next) {
            FlashOption.OFF -> appContext.getString(R.string.label_flash_off)
            FlashOption.AUTO -> appContext.getString(R.string.label_flash_auto)
            FlashOption.ON -> appContext.getString(R.string.label_flash_on)
        }
        feedbackEngine.announcePriority(label, _uiState.value.settings.voiceGuidanceEnabled)
    }

    fun repeatCurrentCue() {
        val state = _uiState.value
        val text = state.liveCueText
        if (text.isNotBlank()) {
            feedbackEngine.speakGuidanceCue(
                cue = state.evaluation.cue,
                spokenText = text,
                voiceEnabled = true,
                forceImmediate = true,
            )
        }
    }

    fun toggleVoiceGuidance() {
        val target = !_uiState.value.settings.voiceGuidanceEnabled
        updateSettings { it.copy(voiceGuidanceEnabled = target) }
        if (target) {
            feedbackEngine.announcePriority("Voice guidance on", true)
        } else {
            feedbackEngine.stopSpeaking()
        }
    }

    fun toggleAutoCapture() {
        val target = !_uiState.value.settings.autoCaptureEnabled
        updateSettings { it.copy(autoCaptureEnabled = target) }
        val announcement = if (target) {
            appContext.getString(R.string.label_auto_capture_on)
        } else {
            appContext.getString(R.string.label_auto_capture_off)
        }
        feedbackEngine.announcePriority(announcement, _uiState.value.settings.voiceGuidanceEnabled)
    }

    fun setCountdownDuration(duration: CountdownDuration) {
        updateSettings { it.copy(countdownDuration = duration) }
    }

    fun setSpeechRate(rate: SpeechRateOption) {
        updateSettings { it.copy(speechRate = rate) }
    }

    fun updateSettings(transform: (GuidedSettings) -> GuidedSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
        }
    }

    fun deletePhoto(photo: CapturedPhoto) {
        runCatching { appContext.contentResolver.delete(photo.uri, null, null) }
        _uiState.update { state ->
            state.copy(recentPhotos = state.recentPhotos.filterNot { it.id == photo.id })
        }
    }

    fun onCameraError(message: String?) {
        _uiState.update { it.copy(cameraErrorMessage = message) }
    }

    fun onCameraPaused() {
        cancelCountdown()
        feedbackEngine.stopSpeaking()
    }

    private fun formatCueText(evaluation: GuidanceEvaluation, countdown: Int?): String {
        if (countdown != null) {
            return appContext.getString(R.string.cue_countdown_taking, countdown)
        }
        return when (evaluation.cue) {
            GuidanceCue.SEARCHING_FACE -> appContext.getString(R.string.cue_searching_face)
            GuidanceCue.SEARCHING_SUBJECT -> appContext.getString(R.string.cue_searching_subject)
            GuidanceCue.MOVE_LEFT -> appContext.getString(R.string.cue_move_left)
            GuidanceCue.MOVE_RIGHT -> appContext.getString(R.string.cue_move_right)
            GuidanceCue.MOVE_UP -> appContext.getString(R.string.cue_move_up)
            GuidanceCue.MOVE_DOWN -> appContext.getString(R.string.cue_move_down)
            GuidanceCue.MOVE_UP_LEFT -> appContext.getString(R.string.cue_move_up_left)
            GuidanceCue.MOVE_UP_RIGHT -> appContext.getString(R.string.cue_move_up_right)
            GuidanceCue.MOVE_DOWN_LEFT -> appContext.getString(R.string.cue_move_down_left)
            GuidanceCue.MOVE_DOWN_RIGHT -> appContext.getString(R.string.cue_move_down_right)
            GuidanceCue.MOVE_CLOSER -> appContext.getString(R.string.cue_move_closer)
            GuidanceCue.MOVE_BACK -> appContext.getString(R.string.cue_move_back)
            GuidanceCue.STRAIGHTEN_PHONE -> appContext.getString(R.string.cue_straighten)
            GuidanceCue.CENTERED_HOLD -> {
                if (evaluation.isFaceTarget && evaluation.targetCount > 1) {
                    appContext.getString(R.string.cue_group_centered, evaluation.targetCount)
                } else {
                    appContext.getString(R.string.cue_centered_hold)
                }
            }
            GuidanceCue.CENTERED_READY -> {
                if (evaluation.isFaceTarget && evaluation.targetCount > 1) {
                    appContext.getString(R.string.cue_group_ready, evaluation.targetCount)
                } else {
                    appContext.getString(R.string.cue_centered_ready)
                }
            }
        }
    }

    private fun buildPhotoSummary(evaluation: GuidanceEvaluation, lensFacing: Int): String {
        val lens = if (lensFacing == CameraSelector.LENS_FACING_FRONT) "Front camera" else "Rear camera"
        val subject = when {
            evaluation.targetCount > 1 && evaluation.isFaceTarget -> "${evaluation.targetCount} faces framed"
            evaluation.targetCount == 1 && evaluation.isFaceTarget -> "Face framed"
            evaluation.targetCount >= 1 -> evaluation.unionBox?.label ?: "Subject framed"
            else -> "Manual capture"
        }
        return "$lens • $subject"
    }

    override fun onCleared() {
        countdownJob?.cancel()
        feedbackEngine.release()
        super.onCleared()
    }
}
