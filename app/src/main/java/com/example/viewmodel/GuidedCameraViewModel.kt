package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.camera.VideoCaptureHelper
import com.example.data.GitHubUpdateChecker
import com.example.data.SettingsRepository
import com.example.guidance.FramingEvaluator
import com.example.guidance.GuidedFeedbackEngine
import com.example.guidance.LightingEvaluator
import com.example.model.CaptureMode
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
import com.example.model.LightingGuidance
import com.example.model.LightingStatus
import com.example.model.MediaType
import com.example.model.SpeechRateOption
import com.example.model.UpdateCheckState
import com.example.model.VideoCommand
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
import java.util.Locale
import java.util.UUID
import kotlin.math.ln
import kotlin.math.pow

class GuidedCameraViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepository = SettingsRepository(appContext)
    private val feedbackEngine = GuidedFeedbackEngine(appContext)

    private val _uiState = MutableStateFlow(
        GuidedCameraUiState(
            liveCueText = appContext.getString(R.string.cue_searching_face),
            lightingGuidance = LightingGuidance(
                status = LightingStatus.GOOD,
                badgeLabel = appContext.getString(R.string.lighting_badge_good),
                tipMessage = appContext.getString(R.string.lighting_tip_good),
            ),
        )
    )
    val uiState: StateFlow<GuidedCameraUiState> = _uiState.asStateFlow()

    private val _captureTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val captureTrigger: SharedFlow<Unit> = _captureTrigger.asSharedFlow()

    private val _videoCommand = MutableSharedFlow<VideoCommand>(extraBufferCapacity = 4)
    val videoCommand: SharedFlow<VideoCommand> = _videoCommand.asSharedFlow()

    private var centeredSinceMs: Long? = null
    private var offCenterSinceMs: Long? = null
    private var lockCuePlayedForCurrentAlignment = false
    private var recordingStartedFromAuto = false
    private var hasAutoCheckedUpdatesThisSession = false
    private var pendingLightingStatus: LightingStatus? = null
    private var pendingLightingSinceMs: Long = 0L
    private var lastLightingMetrics = com.example.model.LightingMetrics()
    private var countdownJob: Job? = null
    private var updateCheckJob: Job? = null

    companion object {
        private const val STABILITY_LOCK_DURATION_MS = 850L
        private const val AUTO_RESUME_OFF_CENTER_MS = 1400L
        private const val PRE_RECORD_AUDIO_SETTLE_MS = 220L
        private const val LIGHTING_PERSISTENCE_MS = 1200L

        /** Maps a hardware zoom ratio into a perceptual [0f..1f] slider position. */
        fun zoomRatioToSliderPosition(zoomRatio: Float, minZoom: Float, maxZoom: Float): Float {
            if (maxZoom <= minZoom + 0.001f || minZoom <= 0f) return 0f
            val clamped = zoomRatio.coerceIn(minZoom, maxZoom)
            val ratioSpan = ln((maxZoom / minZoom).toDouble())
            if (ratioSpan <= 0.0) return 0f
            return (ln((clamped / minZoom).toDouble()) / ratioSpan).toFloat().coerceIn(0f, 1f)
        }

        /** Maps a perceptual [0f..1f] slider position back to a hardware zoom ratio. */
        fun sliderPositionToZoomRatio(position: Float, minZoom: Float, maxZoom: Float): Float {
            if (maxZoom <= minZoom + 0.001f || minZoom <= 0f) return minZoom.coerceAtLeast(1f)
            val t = position.coerceIn(0f, 1f).toDouble()
            return (minZoom.toDouble() * (maxZoom.toDouble() / minZoom.toDouble()).pow(t))
                .toFloat()
                .coerceIn(minZoom, maxZoom)
        }

        fun formatZoomLabel(zoomRatio: Float): String {
            return String.format(Locale.US, "%.1fx", zoomRatio)
        }
    }

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { loadedSettings ->
                feedbackEngine.updateSpeechRate(loadedSettings.speechRate)
                _uiState.update { state ->
                    val refreshedLighting = evaluateLightingGuidance(
                        metrics = lastLightingMetrics,
                        captureMode = state.captureMode,
                        nightModeEnabled = loadedSettings.nightModeEnabled,
                        hasFlashUnit = state.hasFlashUnit,
                    )
                    state.copy(
                        settings = loadedSettings,
                        lightingGuidance = refreshedLighting,
                    )
                }
                if (!loadedSettings.autoCaptureEnabled) {
                    cancelCountdown()
                }
                if (!hasAutoCheckedUpdatesThisSession) {
                    hasAutoCheckedUpdatesThisSession = true
                    if (loadedSettings.autoCheckUpdates && loadedSettings.githubRepository.isNotBlank()) {
                        checkForUpdates(isManual = false, repoOverride = loadedSettings.githubRepository)
                    } else if (loadedSettings.githubRepository.isBlank()) {
                        _uiState.update { it.copy(updateState = UpdateCheckState.NotConfigured) }
                    }
                }
            }
        }
    }

    fun onTiltUpdated(degrees: Float) {
        _uiState.update { it.copy(tiltDegrees = degrees) }
    }

    fun onHasFlashUnitChanged(hasFlashUnit: Boolean) {
        _uiState.update { state ->
            state.copy(
                hasFlashUnit = hasFlashUnit,
                torchEnabled = if (hasFlashUnit) state.torchEnabled else false,
            )
        }
    }

    fun onAudioPermissionChanged(granted: Boolean) {
        _uiState.update { it.copy(hasAudioPermission = granted) }
    }

    fun onZoomBoundsUpdated(minZoom: Float, maxZoom: Float) {
        val safeMin = minZoom.coerceAtLeast(0.1f)
        val safeMax = maxZoom.coerceAtLeast(safeMin)
        _uiState.update { state ->
            state.copy(
                minZoomRatio = safeMin,
                maxZoomRatio = safeMax,
                zoomRatio = state.zoomRatio.coerceIn(safeMin, safeMax),
            )
        }
    }

    fun setZoomRatio(ratio: Float) {
        val state = _uiState.value
        if (!state.isZoomSupported) return
        val clamped = ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        _uiState.update { it.copy(zoomRatio = clamped) }
    }

    fun setZoomFromSliderPosition(position: Float) {
        val state = _uiState.value
        if (!state.isZoomSupported) return
        val targetRatio = sliderPositionToZoomRatio(
            position = position,
            minZoom = state.minZoomRatio,
            maxZoom = state.maxZoomRatio,
        )
        _uiState.update { it.copy(zoomRatio = targetRatio) }
    }

    fun stepZoomBy(fractionStep: Float) {
        val state = _uiState.value
        if (!state.isZoomSupported) return
        val currentPos = zoomRatioToSliderPosition(
            zoomRatio = state.zoomRatio,
            minZoom = state.minZoomRatio,
            maxZoom = state.maxZoomRatio,
        )
        val nextPos = (currentPos + fractionStep).coerceIn(0f, 1f)
        val nextRatio = sliderPositionToZoomRatio(
            position = nextPos,
            minZoom = state.minZoomRatio,
            maxZoom = state.maxZoomRatio,
        )
        _uiState.update { it.copy(zoomRatio = nextRatio) }
        announceZoomIfAllowed(nextRatio)
    }

    fun resetZoom() {
        val state = _uiState.value
        if (!state.isZoomSupported) return
        val defaultZoom = 1f.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        _uiState.update { it.copy(zoomRatio = defaultZoom) }
        announceZoomIfAllowed(defaultZoom)
    }

    private fun announceZoomIfAllowed(ratio: Float) {
        val state = _uiState.value
        val canSpeak = state.settings.voiceGuidanceEnabled &&
            (!state.isRecording || state.settings.videoVoiceDuringRecording)
        if (canSpeak) {
            val formatted = formatZoomLabel(ratio)
            feedbackEngine.announcePriority(
                appContext.getString(R.string.label_zoom_level, formatted),
                true,
            )
        }
    }

    fun onFrameAnalyzed(result: FrameAnalysisResult) {
        val state = _uiState.value
        val settings = state.settings
        val now = SystemClock.elapsedRealtime()
        lastLightingMetrics = result.lightingMetrics

        val lightingGuidance = evaluateLightingGuidance(
            metrics = result.lightingMetrics,
            captureMode = state.captureMode,
            nightModeEnabled = settings.nightModeEnabled,
            hasFlashUnit = state.hasFlashUnit,
        )
        _uiState.update { it.copy(lightingGuidance = lightingGuidance) }

        if (settings.lightingGuidanceEnabled) {
            maybeSpeakLightingAlert(
                guidance = lightingGuidance,
                state = state,
                nowMs = now,
            )
        }

        val evaluation = FramingEvaluator.evaluate(
            analysis = result,
            mode = state.framingMode,
            tiltDegrees = state.tiltDegrees,
            horizonCheckEnabled = settings.horizonLevelCheck,
            autoCaptureEnabled = settings.autoCaptureEnabled,
        )

        // Continuous Guided Frame assistance while recording video
        if (state.isRecording) {
            handleActiveRecordingAnalysis(state, settings, evaluation)
            return
        }

        // If auto-capture is paused after a photo/video, automatically re-arm once repositioned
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

            val pausedRes = if (state.captureMode == CaptureMode.VIDEO) {
                R.string.cue_paused_after_video
            } else {
                R.string.cue_paused_after_capture
            }
            _uiState.update {
                it.copy(
                    evaluation = evaluation.copy(status = GuidanceStatus.CAPTURED_COOLDOWN),
                    stabilityProgress = 0f,
                    liveCueText = appContext.getString(pausedRes),
                )
            }
            return
        }

        if (state.isCapturing) {
            _uiState.update { it.copy(evaluation = evaluation) }
            return
        }

        // Handle stability lock-on & countdown lifecycle (both Photo and Video modes)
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
            val cueText = formatCueText(
                evaluation = evaluation,
                captureMode = state.captureMode,
                countdown = state.countdownRemaining,
            )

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

            val cueText = formatCueText(
                evaluation = evaluation,
                captureMode = state.captureMode,
                countdown = null,
            )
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

    private fun handleActiveRecordingAnalysis(
        state: GuidedCameraUiState,
        settings: GuidedSettings,
        evaluation: GuidanceEvaluation,
    ) {
        if (state.isRecordingPaused) {
            _uiState.update {
                it.copy(
                    evaluation = evaluation,
                    stabilityProgress = 0f,
                    liveCueText = appContext.getString(R.string.cue_recording_paused_banner),
                )
            }
            return
        }

        val isCentered = evaluation.status == GuidanceStatus.CENTERED
        val allowSpokenDuringRecording = settings.voiceGuidanceEnabled &&
            (settings.videoVoiceDuringRecording || !settings.recordAudioEnabled || !state.hasAudioPermission)
        val allowTonesDuringRecording = settings.audioTonesEnabled &&
            (settings.videoVoiceDuringRecording || !settings.recordAudioEnabled || !state.hasAudioPermission)

        val bannerText = formatRecordingBannerText(evaluation)
        val spokenText = formatBaseCueText(evaluation, CaptureMode.VIDEO)

        if (isCentered) {
            if (!lockCuePlayedForCurrentAlignment) {
                lockCuePlayedForCurrentAlignment = true
                feedbackEngine.playLockOnCue(
                    hapticsEnabled = settings.hapticsEnabled,
                    tonesEnabled = allowTonesDuringRecording,
                )
            }
        } else {
            lockCuePlayedForCurrentAlignment = false
            if (evaluation.status == GuidanceStatus.ADJUSTING && evaluation.alignmentScore > 0.45f) {
                feedbackEngine.playDirectionalNudge(settings.hapticsEnabled)
            }
        }

        _uiState.update {
            it.copy(
                evaluation = evaluation,
                stabilityProgress = if (isCentered) 1f else 0f,
                liveCueText = bannerText,
            )
        }

        if (allowSpokenDuringRecording) {
            feedbackEngine.speakGuidanceCue(
                cue = evaluation.cue,
                spokenText = if (isCentered) appContext.getString(R.string.cue_recording_centered) else spokenText,
                voiceEnabled = true,
            )
        }
    }

    private fun startAutoCaptureCountdown() {
        val state = _uiState.value
        val settings = state.settings
        val captureMode = state.captureMode
        val seconds = settings.countdownDuration.seconds

        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            if (seconds == 0) {
                if (captureMode == CaptureMode.VIDEO) {
                    triggerVideoStartInternal(fromAutoStart = true)
                } else {
                    triggerPhotoCaptureInternal(fromAutoCapture = true)
                }
                countdownJob = null
                return@launch
            }

            val countdownRes = if (captureMode == CaptureMode.VIDEO) {
                R.string.cue_countdown_recording
            } else {
                R.string.cue_countdown_taking
            }

            for (remaining in seconds downTo 1) {
                _uiState.update {
                    it.copy(
                        countdownRemaining = remaining,
                        liveCueText = appContext.getString(countdownRes, remaining),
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

            if (captureMode == CaptureMode.VIDEO) {
                val latest = _uiState.value
                if (!latest.settings.videoVoiceDuringRecording &&
                    latest.settings.recordAudioEnabled &&
                    latest.hasAudioPermission
                ) {
                    feedbackEngine.stopSpeaking()
                    delay(PRE_RECORD_AUDIO_SETTLE_MS)
                }
                triggerVideoStartInternal(fromAutoStart = true)
            } else {
                triggerPhotoCaptureInternal(fromAutoCapture = true)
            }
            countdownJob = null
        }
    }

    private fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        _uiState.update { it.copy(countdownRemaining = null) }
    }

    fun requestManualCapture() {
        val state = _uiState.value
        if (state.captureMode == CaptureMode.VIDEO) {
            if (state.isRecording) {
                requestStopVideo()
            } else {
                if (state.isCapturing) return
                cancelCountdown()
                triggerVideoStartInternal(fromAutoStart = false)
            }
        } else {
            if (state.isCapturing) return
            cancelCountdown()
            triggerPhotoCaptureInternal(fromAutoCapture = false)
        }
    }

    fun requestStopVideo() {
        if (!_uiState.value.isRecording) return
        _videoCommand.tryEmit(VideoCommand.StopRecording)
    }

    fun toggleRecordingPause() {
        val state = _uiState.value
        if (!state.isRecording) return
        if (state.isRecordingPaused) {
            _videoCommand.tryEmit(VideoCommand.ResumeRecording)
        } else {
            _videoCommand.tryEmit(VideoCommand.PauseRecording)
        }
    }

    private fun triggerPhotoCaptureInternal(fromAutoCapture: Boolean) {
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

    private fun triggerVideoStartInternal(fromAutoStart: Boolean) {
        val state = _uiState.value
        if (state.isCapturing || state.isRecording) return
        recordingStartedFromAuto = fromAutoStart
        _uiState.update {
            it.copy(
                isCapturing = true,
                isAutoCapturePaused = false,
            )
        }
        _videoCommand.tryEmit(VideoCommand.StartRecording)
    }

    fun onVideoRecordingStarted() {
        val state = _uiState.value
        val settings = state.settings
        val willRecordMic = settings.recordAudioEnabled && state.hasAudioPermission
        val speakStart = settings.voiceGuidanceEnabled &&
            (settings.videoVoiceDuringRecording || !willRecordMic)
        val toneStart = settings.audioTonesEnabled &&
            (settings.videoVoiceDuringRecording || !willRecordMic)

        lockCuePlayedForCurrentAlignment = state.evaluation.status == GuidanceStatus.CENTERED

        _uiState.update {
            it.copy(
                isCapturing = false,
                isRecording = true,
                isRecordingPaused = false,
                recordingDurationMs = 0L,
                liveCueText = formatRecordingBannerText(it.evaluation),
            )
        }

        feedbackEngine.playRecordingStartCue(
            spokenMessage = appContext.getString(R.string.cue_video_started),
            voiceEnabled = speakStart,
            hapticsEnabled = settings.hapticsEnabled,
            tonesEnabled = toneStart,
        )
    }

    fun onVideoDurationUpdated(durationMs: Long) {
        _uiState.update { state ->
            if (state.isRecording) state.copy(recordingDurationMs = durationMs) else state
        }
    }

    fun onVideoRecordingPaused() {
        val settings = _uiState.value.settings
        _uiState.update {
            it.copy(
                isRecordingPaused = true,
                liveCueText = appContext.getString(R.string.cue_recording_paused_banner),
            )
        }
        feedbackEngine.playRecordingPauseToggleCue(settings.hapticsEnabled)
    }

    fun onVideoRecordingResumed() {
        val settings = _uiState.value.settings
        _uiState.update {
            it.copy(
                isRecordingPaused = false,
                liveCueText = formatRecordingBannerText(it.evaluation),
            )
        }
        feedbackEngine.playRecordingPauseToggleCue(settings.hapticsEnabled)
    }

    fun onVideoSaved(uri: Uri, durationMs: Long) {
        val state = _uiState.value
        val summary = buildMediaSummary(
            evaluation = state.evaluation,
            lensFacing = state.lensFacing,
            mediaType = MediaType.VIDEO,
            durationMs = durationMs,
        )
        val clip = CapturedPhoto(
            id = UUID.randomUUID().toString(),
            uri = uri,
            timestampMs = System.currentTimeMillis(),
            framingSummary = summary,
            isFrontCamera = state.lensFacing == CameraSelector.LENS_FACING_FRONT,
            mediaType = MediaType.VIDEO,
            durationMs = durationMs,
        )

        val spokenDuration = VideoCaptureHelper.formatSpokenDuration(durationMs)
        val savedMessage = appContext.getString(R.string.cue_video_saved_duration, spokenDuration)
        val pauseAuto = recordingStartedFromAuto
        recordingStartedFromAuto = false
        centeredSinceMs = null
        offCenterSinceMs = null
        lockCuePlayedForCurrentAlignment = false

        _uiState.update {
            it.copy(
                isCapturing = false,
                isRecording = false,
                isRecordingPaused = false,
                recordingDurationMs = 0L,
                isAutoCapturePaused = pauseAuto,
                recentPhotos = listOf(clip) + it.recentPhotos,
                liveCueText = savedMessage,
            )
        }

        feedbackEngine.playCaptureConfirmation(
            spokenMessage = savedMessage,
            voiceEnabled = state.settings.voiceGuidanceEnabled,
            hapticsEnabled = state.settings.hapticsEnabled,
            tonesEnabled = state.settings.audioTonesEnabled,
        )
    }

    fun onVideoRecordingFailed(errorMessage: String? = null) {
        recordingStartedFromAuto = false
        centeredSinceMs = null
        lockCuePlayedForCurrentAlignment = false
        val message = errorMessage ?: appContext.getString(R.string.cue_video_error)
        _uiState.update {
            it.copy(
                isCapturing = false,
                isRecording = false,
                isRecordingPaused = false,
                recordingDurationMs = 0L,
                isAutoCapturePaused = false,
                liveCueText = message,
            )
        }
        feedbackEngine.announcePriority(message, _uiState.value.settings.voiceGuidanceEnabled)
    }

    fun onPhotoSaved(uri: Uri) {
        val state = _uiState.value
        val summary = buildMediaSummary(
            evaluation = state.evaluation,
            lensFacing = state.lensFacing,
            mediaType = MediaType.PHOTO,
            durationMs = 0L,
        )
        val photo = CapturedPhoto(
            id = UUID.randomUUID().toString(),
            uri = uri,
            timestampMs = System.currentTimeMillis(),
            framingSummary = summary,
            isFrontCamera = state.lensFacing == CameraSelector.LENS_FACING_FRONT,
            mediaType = MediaType.PHOTO,
            durationMs = 0L,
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

    fun setCaptureMode(mode: CaptureMode) {
        val state = _uiState.value
        if (state.captureMode == mode || state.isRecording || state.isCapturing) return
        cancelCountdown()
        centeredSinceMs = null
        offCenterSinceMs = null
        lockCuePlayedForCurrentAlignment = false
        _uiState.update {
            val refreshedLighting = evaluateLightingGuidance(
                metrics = lastLightingMetrics,
                captureMode = mode,
                nightModeEnabled = it.settings.nightModeEnabled,
                hasFlashUnit = it.hasFlashUnit,
            )
            it.copy(
                captureMode = mode,
                torchEnabled = false,
                isAutoCapturePaused = false,
                stabilityProgress = 0f,
                cameraErrorMessage = null,
                lightingGuidance = refreshedLighting,
            )
        }
        val modeLabel = if (mode == CaptureMode.VIDEO) {
            appContext.getString(R.string.capture_mode_video)
        } else {
            appContext.getString(R.string.capture_mode_photo)
        }
        feedbackEngine.announcePriority("$modeLabel mode", _uiState.value.settings.voiceGuidanceEnabled)
    }

    fun toggleLensFacing() {
        val state = _uiState.value
        if (state.isRecording || state.isCapturing) return
        cancelCountdown()
        centeredSinceMs = null
        lockCuePlayedForCurrentAlignment = false
        val newLens = if (state.lensFacing == CameraSelector.LENS_FACING_FRONT) {
            CameraSelector.LENS_FACING_BACK
        } else {
            CameraSelector.LENS_FACING_FRONT
        }
        _uiState.update {
            it.copy(
                lensFacing = newLens,
                torchEnabled = false,
                zoomRatio = 1f,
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
        val state = _uiState.value
        val canSpeak = state.settings.voiceGuidanceEnabled &&
            (!state.isRecording || state.settings.videoVoiceDuringRecording)
        feedbackEngine.announcePriority("$modeLabel mode", canSpeak)
    }

    fun cycleFlashOrTorch() {
        val state = _uiState.value
        if (state.captureMode == CaptureMode.VIDEO) {
            if (!state.hasFlashUnit) return
            val nextTorch = !state.torchEnabled
            _uiState.update { it.copy(torchEnabled = nextTorch) }
            val label = if (nextTorch) {
                appContext.getString(R.string.label_torch_on)
            } else {
                appContext.getString(R.string.label_torch_off)
            }
            val canSpeak = state.settings.voiceGuidanceEnabled &&
                (!state.isRecording || state.settings.videoVoiceDuringRecording)
            feedbackEngine.announcePriority(label, canSpeak)
        } else {
            val next = state.flashOption.next()
            _uiState.update { it.copy(flashOption = next) }
            val label = when (next) {
                FlashOption.OFF -> appContext.getString(R.string.label_flash_off)
                FlashOption.AUTO -> appContext.getString(R.string.label_flash_auto)
                FlashOption.ON -> appContext.getString(R.string.label_flash_on)
            }
            feedbackEngine.announcePriority(label, state.settings.voiceGuidanceEnabled)
        }
    }

    fun toggleRecordAudio() {
        val state = _uiState.value
        if (state.isRecording) return
        val target = !state.settings.recordAudioEnabled
        updateSettings { it.copy(recordAudioEnabled = target) }
        val announcement = if (target) {
            appContext.getString(R.string.label_mic_on)
        } else {
            appContext.getString(R.string.label_mic_off)
        }
        feedbackEngine.announcePriority(announcement, state.settings.voiceGuidanceEnabled)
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
            val canSpeakNow = !_uiState.value.isRecording || _uiState.value.settings.videoVoiceDuringRecording
            if (canSpeakNow) {
                feedbackEngine.announcePriority("Voice guidance on", true)
            }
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

    fun toggleNightMode() {
        val state = _uiState.value
        val target = !state.settings.nightModeEnabled
        updateSettings { it.copy(nightModeEnabled = target) }
        val refreshedLighting = evaluateLightingGuidance(
            metrics = lastLightingMetrics,
            captureMode = state.captureMode,
            nightModeEnabled = target,
            hasFlashUnit = state.hasFlashUnit,
        )
        _uiState.update { it.copy(lightingGuidance = refreshedLighting) }
        val announcement = if (target) {
            appContext.getString(R.string.label_night_mode_on)
        } else {
            appContext.getString(R.string.label_night_mode_off)
        }
        val canSpeak = state.settings.voiceGuidanceEnabled &&
            (!state.isRecording || state.settings.videoVoiceDuringRecording)
        feedbackEngine.announcePriority(announcement, canSpeak)
    }

    fun repeatLightingTip() {
        val state = _uiState.value
        val tip = state.lightingGuidance.tipMessage
        if (tip.isNotBlank()) {
            feedbackEngine.speakLightingCue(
                status = state.lightingGuidance.status,
                spokenText = tip,
                voiceEnabled = true,
                forceImmediate = true,
            )
        }
    }

    private fun maybeSpeakLightingAlert(
        guidance: LightingGuidance,
        state: GuidedCameraUiState,
        nowMs: Long,
    ) {
        val status = guidance.status
        if (status == LightingStatus.GOOD) {
            pendingLightingStatus = null
            return
        }
        if (pendingLightingStatus != status) {
            pendingLightingStatus = status
            pendingLightingSinceMs = nowMs
            return
        }
        if (nowMs - pendingLightingSinceMs < LIGHTING_PERSISTENCE_MS) return

        // Avoid speaking during countdown or during video recording unless explicitly allowed
        if (state.countdownRemaining != null || state.isCapturing) return
        val allowVoice = state.settings.voiceGuidanceEnabled &&
            (!state.isRecording || state.settings.videoVoiceDuringRecording)
        if (!allowVoice) return

        // Speak proactively for clear lighting issues (too dark, backlit, overexposed, harsh side shadow)
        if (status != LightingStatus.DIM || state.settings.nightModeEnabled) {
            feedbackEngine.speakLightingCue(
                status = status,
                spokenText = guidance.tipMessage,
                voiceEnabled = true,
                forceImmediate = false,
            )
        }
    }

    private fun evaluateLightingGuidance(
        metrics: com.example.model.LightingMetrics,
        captureMode: CaptureMode,
        nightModeEnabled: Boolean,
        hasFlashUnit: Boolean,
    ): LightingGuidance {
        val status = LightingEvaluator.evaluate(
            metrics = metrics,
            nightModeEnabled = nightModeEnabled,
        )
        val badgeLabel = when (status) {
            LightingStatus.GOOD -> appContext.getString(
                if (nightModeEnabled) R.string.lighting_badge_night_good else R.string.lighting_badge_good
            )
            LightingStatus.DIM -> appContext.getString(R.string.lighting_badge_dim)
            LightingStatus.TOO_DARK -> appContext.getString(R.string.lighting_badge_too_dark)
            LightingStatus.BACKLIT -> appContext.getString(R.string.lighting_badge_backlit)
            LightingStatus.HARSH_SIDE_LIGHT_LEFT,
            LightingStatus.HARSH_SIDE_LIGHT_RIGHT -> appContext.getString(R.string.lighting_badge_side_shadow)
            LightingStatus.OVEREXPOSED -> appContext.getString(R.string.lighting_badge_overexposed)
        }
        val tipMessage = when (status) {
            LightingStatus.GOOD -> appContext.getString(
                if (nightModeEnabled) R.string.lighting_tip_night_good else R.string.lighting_tip_good
            )
            LightingStatus.TOO_DARK -> when {
                nightModeEnabled && captureMode == CaptureMode.VIDEO && hasFlashUnit ->
                    appContext.getString(R.string.lighting_tip_too_dark_night_torch)
                nightModeEnabled ->
                    appContext.getString(R.string.lighting_tip_too_dark_night)
                captureMode == CaptureMode.VIDEO ->
                    appContext.getString(R.string.lighting_tip_too_dark_video)
                else ->
                    appContext.getString(R.string.lighting_tip_too_dark_photo)
            }
            LightingStatus.DIM -> appContext.getString(
                if (nightModeEnabled) R.string.lighting_tip_dim_night else R.string.lighting_tip_dim_standard
            )
            LightingStatus.BACKLIT -> appContext.getString(R.string.lighting_tip_backlit)
            LightingStatus.HARSH_SIDE_LIGHT_LEFT -> appContext.getString(R.string.lighting_tip_side_left)
            LightingStatus.HARSH_SIDE_LIGHT_RIGHT -> appContext.getString(R.string.lighting_tip_side_right)
            LightingStatus.OVEREXPOSED -> appContext.getString(
                if (nightModeEnabled) R.string.lighting_tip_overexposed_night else R.string.lighting_tip_overexposed_standard
            )
        }
        return LightingGuidance(
            status = status,
            badgeLabel = badgeLabel,
            tipMessage = tipMessage,
            shouldSuggestNightModeOn = !nightModeEnabled &&
                (status == LightingStatus.TOO_DARK || status == LightingStatus.DIM),
            shouldSuggestNightModeOff = nightModeEnabled && status == LightingStatus.OVEREXPOSED,
            subjectLuma = metrics.subjectLuma,
        )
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

    fun saveGitHubRepositoryAndCheck(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            updateSettings { it.copy(githubRepository = "", dismissedUpdateTag = "") }
            _uiState.update { it.copy(updateState = UpdateCheckState.NotConfigured) }
            return
        }
        val normalized = GitHubUpdateChecker.normalizeRepositorySlug(trimmed)
        if (normalized == null) {
            _uiState.update {
                it.copy(updateState = UpdateCheckState.Error(appContext.getString(R.string.settings_github_repo_invalid)))
            }
            return
        }
        updateSettings { it.copy(githubRepository = normalized, dismissedUpdateTag = "") }
        checkForUpdates(isManual = true, repoOverride = normalized)
    }

    fun checkForUpdates(
        isManual: Boolean = true,
        repoOverride: String? = null,
    ) {
        val repo = (repoOverride ?: _uiState.value.settings.githubRepository).trim()
        if (repo.isBlank()) {
            _uiState.update { it.copy(updateState = UpdateCheckState.NotConfigured) }
            return
        }

        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch {
            _uiState.update { it.copy(updateState = UpdateCheckState.Checking) }
            val result = GitHubUpdateChecker.fetchLatestRelease(
                repositoryInput = repo,
                currentVersion = BuildConfig.VERSION_NAME,
            )
            _uiState.update { it.copy(updateState = result) }

            if (result is UpdateCheckState.UpdateAvailable &&
                (isManual || result.release.tagName != _uiState.value.settings.dismissedUpdateTag)
            ) {
                val state = _uiState.value
                val canSpeak = state.settings.voiceGuidanceEnabled && !state.isRecording
                if (canSpeak) {
                    feedbackEngine.announcePriority(
                        appContext.getString(R.string.updates_status_available, result.release.tagName),
                        true,
                    )
                }
            }
        }
    }

    fun dismissUpdateBanner(tagName: String) {
        updateSettings { it.copy(dismissedUpdateTag = tagName) }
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
        if (_uiState.value.isRecording) {
            _videoCommand.tryEmit(VideoCommand.StopRecording)
        }
        feedbackEngine.stopSpeaking()
    }

    private fun formatRecordingBannerText(evaluation: GuidanceEvaluation): String {
        return if (evaluation.status == GuidanceStatus.CENTERED) {
            if (evaluation.isFaceTarget && evaluation.targetCount > 1) {
                appContext.getString(R.string.cue_recording_group_centered, evaluation.targetCount)
            } else {
                appContext.getString(R.string.cue_recording_centered)
            }
        } else {
            val direction = formatBaseCueText(evaluation, CaptureMode.VIDEO)
            appContext.getString(R.string.cue_recording_adjusting, direction)
        }
    }

    private fun formatCueText(
        evaluation: GuidanceEvaluation,
        captureMode: CaptureMode,
        countdown: Int?,
    ): String {
        if (countdown != null) {
            val res = if (captureMode == CaptureMode.VIDEO) {
                R.string.cue_countdown_recording
            } else {
                R.string.cue_countdown_taking
            }
            return appContext.getString(res, countdown)
        }
        return formatBaseCueText(evaluation, captureMode)
    }

    private fun formatBaseCueText(
        evaluation: GuidanceEvaluation,
        captureMode: CaptureMode,
    ): String {
        val isVideo = captureMode == CaptureMode.VIDEO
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
                    appContext.getString(
                        if (isVideo) R.string.cue_video_group_centered else R.string.cue_group_centered,
                        evaluation.targetCount,
                    )
                } else {
                    appContext.getString(
                        if (isVideo) R.string.cue_video_centered_hold else R.string.cue_centered_hold
                    )
                }
            }
            GuidanceCue.CENTERED_READY -> {
                if (evaluation.isFaceTarget && evaluation.targetCount > 1) {
                    appContext.getString(
                        if (isVideo) R.string.cue_video_group_ready else R.string.cue_group_ready,
                        evaluation.targetCount,
                    )
                } else {
                    appContext.getString(
                        if (isVideo) R.string.cue_video_centered_ready else R.string.cue_centered_ready
                    )
                }
            }
        }
    }

    private fun buildMediaSummary(
        evaluation: GuidanceEvaluation,
        lensFacing: Int,
        mediaType: MediaType,
        durationMs: Long,
    ): String {
        val lens = if (lensFacing == CameraSelector.LENS_FACING_FRONT) "Front camera" else "Rear camera"
        val subject = when {
            evaluation.targetCount > 1 && evaluation.isFaceTarget -> "${evaluation.targetCount} faces framed"
            evaluation.targetCount == 1 && evaluation.isFaceTarget -> "Face framed"
            evaluation.targetCount >= 1 -> evaluation.unionBox?.label ?: "Subject framed"
            else -> if (mediaType == MediaType.VIDEO) "Guided video" else "Manual capture"
        }
        return if (mediaType == MediaType.VIDEO) {
            val dur = VideoCaptureHelper.formatDuration(durationMs)
            "$lens • $subject • $dur"
        } else {
            "$lens • $subject"
        }
    }

    override fun onCleared() {
        countdownJob?.cancel()
        updateCheckJob?.cancel()
        feedbackEngine.release()
        super.onCleared()
    }
}
