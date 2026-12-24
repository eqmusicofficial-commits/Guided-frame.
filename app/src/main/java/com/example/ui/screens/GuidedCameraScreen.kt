package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.GuidedFrameAnalyzer
import com.example.camera.HorizonLevelMonitor
import com.example.camera.NightModeController
import com.example.camera.PhotoCaptureHelper
import com.example.camera.VideoCaptureHelper
import com.example.data.GitHubUpdateChecker
import com.example.model.CaptureMode
import com.example.model.MediaType
import com.example.model.UpdateCheckState
import com.example.model.VideoCommand
import com.example.ui.components.GuidedBottomControlDock
import com.example.ui.components.GuidedHudOverlay
import com.example.ui.components.GuidedSettingsSheet
import com.example.ui.components.GuidedTopBarAndCueBanner
import com.example.ui.components.PhotoReviewSheet
import com.example.ui.components.QuickGuideSheet
import com.example.viewmodel.GuidedCameraViewModel
import java.util.concurrent.Executors

@Composable
fun GuidedCameraRoute(
    viewModel: GuidedCameraViewModel,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
    }

    // Re-check camera & audio permissions if the user returns from App Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                val audioGranted =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                viewModel.onAudioPermissionChanged(audioGranted)
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.onCameraPaused()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!hasCameraPermission) {
        PermissionOnboardingScreen(
            isPermanentlyDenied = permissionRequestedOnce,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenAppSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            },
        )
    } else {
        GuidedCameraScreen(
            viewModel = viewModel,
        )
    }
}

@Composable
private fun GuidedCameraScreen(
    viewModel: GuidedCameraViewModel,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showReviewSheet by remember { mutableStateOf(false) }
    var showGuideSheet by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var audioPermissionPrompted by remember { mutableStateOf(false) }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var boundVideoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }

    val currentMode by rememberUpdatedState(uiState.framingMode)
    val currentLensFacing by rememberUpdatedState(uiState.lensFacing)
    val currentSettings by rememberUpdatedState(uiState.settings)
    val currentVideoCapture by rememberUpdatedState(boundVideoCapture)
    val currentZoomRatio by rememberUpdatedState(uiState.zoomRatio)

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onAudioPermissionChanged(granted)
        if (granted) {
            viewModel.updateSettings { it.copy(recordAudioEnabled = true) }
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onAudioPermissionChanged(granted)
    }

    // Prompt for microphone permission the first time the user enters Video mode
    LaunchedEffect(uiState.captureMode) {
        if (uiState.captureMode == CaptureMode.VIDEO &&
            uiState.settings.recordAudioEnabled &&
            !uiState.hasAudioPermission &&
            !audioPermissionPrompted
        ) {
            audioPermissionPrompted = true
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val analyzer = remember {
        GuidedFrameAnalyzer(
            modeProvider = { currentMode },
            isFrontCameraProvider = { currentLensFacing == CameraSelector.LENS_FACING_FRONT },
            onResult = { result -> viewModel.onFrameAnalyzed(result) },
        )
    }

    // Horizon tilt sensor monitor
    DisposableEffect(context) {
        val monitor = HorizonLevelMonitor(context) { degrees ->
            viewModel.onTiltUpdated(degrees)
        }
        monitor.start()
        onDispose {
            monitor.stop()
        }
    }

    // Clean up ML Kit, executor, and any active video recording when leaving screen
    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            activeRecording = null
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }

    // Keep ImageCapture flash mode synchronized
    LaunchedEffect(uiState.flashOption) {
        imageCapture.flashMode = uiState.flashOption.toCameraXMode()
    }

    // Keep Video Torch synchronized
    LaunchedEffect(boundCamera, uiState.torchEnabled, uiState.captureMode) {
        val camera = boundCamera ?: return@LaunchedEffect
        if (camera.cameraInfo.hasFlashUnit()) {
            val enableTorch = uiState.captureMode == CaptureMode.VIDEO && uiState.torchEnabled
            camera.cameraControl.enableTorch(enableTorch)
        }
    }

    // Observe hardware zoom bounds for active camera (Photo & Video modes)
    DisposableEffect(boundCamera, lifecycleOwner) {
        val camera = boundCamera
        if (camera == null) {
            onDispose { }
        } else {
            val zoomLiveData = camera.cameraInfo.zoomState
            val observer = Observer<androidx.camera.core.ZoomState> { zoomState ->
                if (zoomState != null) {
                    viewModel.onZoomBoundsUpdated(
                        minZoom = zoomState.minZoomRatio,
                        maxZoom = zoomState.maxZoomRatio,
                    )
                }
            }
            zoomLiveData.observe(lifecycleOwner, observer)
            onDispose {
                zoomLiveData.removeObserver(observer)
            }
        }
    }

    // Apply requested zoom ratio smoothly to CameraX in both Photo and Video modes
    LaunchedEffect(boundCamera, uiState.zoomRatio, uiState.minZoomRatio, uiState.maxZoomRatio) {
        val camera = boundCamera ?: return@LaunchedEffect
        if (uiState.isZoomSupported) {
            val clamped = uiState.zoomRatio.coerceIn(uiState.minZoomRatio, uiState.maxZoomRatio)
            camera.cameraControl.setZoomRatio(clamped)
        }
    }

    // Apply Night Mode hardware low-light boost in both Photo and Video modes (live even while recording)
    LaunchedEffect(boundCamera, uiState.settings.nightModeEnabled) {
        val camera = boundCamera ?: return@LaunchedEffect
        NightModeController.applyNightMode(camera, uiState.settings.nightModeEnabled)
    }

    // Bind CameraX whenever lensFacing or captureMode (Photo / Video) changes
    LaunchedEffect(uiState.lensFacing, uiState.captureMode, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                runCatching {
                    val cameraProvider = providerFuture.get()
                    val preferredSelector = CameraSelector.Builder()
                        .requireLensFacing(uiState.lensFacing)
                        .build()
                    val resolvedSelector = when {
                        cameraProvider.hasCamera(preferredSelector) -> preferredSelector
                        cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> null
                    }

                    if (resolvedSelector == null) {
                        viewModel.onCameraError(context.getString(R.string.cue_camera_error))
                        return@runCatching
                    }

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                    // 640x480 target resolution gives fast ML Kit inference and maximizes
                    // CameraX surface-combination compatibility alongside VideoCapture
                    val analysisResolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(640, 480),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                            )
                        )
                        .build()

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setResolutionSelector(analysisResolutionSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(analysisExecutor, analyzer)
                        }

                    cameraProvider.unbindAll()

                    val camera: Camera = if (uiState.captureMode == CaptureMode.VIDEO) {
                        val hdRecorder = Recorder.Builder()
                            .setQualitySelector(
                                QualitySelector.fromOrderedList(
                                    listOf(Quality.HD, Quality.SD, Quality.FHD),
                                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD),
                                )
                            )
                            .build()
                        val hdVideoCapture = VideoCapture.withOutput(hdRecorder)

                        runCatching {
                            boundVideoCapture = hdVideoCapture
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                resolvedSelector,
                                preview,
                                hdVideoCapture,
                                imageAnalysis,
                            )
                        }.getOrElse {
                            // Fallback for constrained/LIMITED cameras: lower video quality so
                            // Preview + VideoCapture + Guided Frame ImageAnalysis all run together
                            cameraProvider.unbindAll()
                            val sdRecorder = Recorder.Builder()
                                .setQualitySelector(
                                    QualitySelector.from(
                                        Quality.SD,
                                        FallbackStrategy.lowerQualityOrHigherThan(Quality.LOWEST),
                                    )
                                )
                                .build()
                            val sdVideoCapture = VideoCapture.withOutput(sdRecorder)
                            boundVideoCapture = sdVideoCapture
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                resolvedSelector,
                                preview,
                                sdVideoCapture,
                                imageAnalysis,
                            )
                        }
                    } else {
                        boundVideoCapture = null
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            resolvedSelector,
                            preview,
                            imageCapture,
                            imageAnalysis,
                        )
                    }

                    boundCamera = camera
                    viewModel.onHasFlashUnitChanged(camera.cameraInfo.hasFlashUnit())
                    viewModel.onCameraError(null)
                }.onFailure { error ->
                    viewModel.onCameraError(
                        error.localizedMessage ?: context.getString(R.string.cue_camera_error)
                    )
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    // Execute real photo capture when triggered by auto-capture, shutter button, or Volume keys
    LaunchedEffect(viewModel) {
        viewModel.captureTrigger.collect {
            PhotoCaptureHelper.capturePhoto(
                context = context,
                imageCapture = imageCapture,
                isFrontCamera = currentLensFacing == CameraSelector.LENS_FACING_FRONT,
                mirrorFrontCaptures = currentSettings.mirrorFrontCaptures,
                onSaved = { uri -> viewModel.onPhotoSaved(uri) },
                onError = { viewModel.onPhotoCaptureFailed() },
            )
        }
    }

    // Execute real video recording commands when triggered by auto-record, record button, or Volume keys
    LaunchedEffect(viewModel) {
        viewModel.videoCommand.collect { command ->
            when (command) {
                VideoCommand.StartRecording -> {
                    val videoCapture = currentVideoCapture
                    if (videoCapture == null) {
                        viewModel.onVideoRecordingFailed(context.getString(R.string.cue_video_error))
                        return@collect
                    }
                    runCatching {
                        activeRecording = VideoCaptureHelper.startRecording(
                            context = context,
                            videoCapture = videoCapture,
                            recordAudio = currentSettings.recordAudioEnabled,
                            onStarted = { viewModel.onVideoRecordingStarted() },
                            onPaused = { viewModel.onVideoRecordingPaused() },
                            onResumed = { viewModel.onVideoRecordingResumed() },
                            onDurationUpdated = { ms -> viewModel.onVideoDurationUpdated(ms) },
                            onSaved = { uri, durationMs ->
                                activeRecording = null
                                viewModel.onVideoSaved(uri, durationMs)
                            },
                            onError = { error ->
                                activeRecording = null
                                viewModel.onVideoRecordingFailed(error.localizedMessage)
                            },
                        )
                    }.onFailure { error ->
                        activeRecording = null
                        viewModel.onVideoRecordingFailed(error.localizedMessage)
                    }
                }
                VideoCommand.StopRecording -> {
                    runCatching { activeRecording?.stop() }
                }
                VideoCommand.PauseRecording -> {
                    runCatching { activeRecording?.pause() }
                }
                VideoCommand.ResumeRecording -> {
                    runCatching { activeRecording?.resume() }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoomChange, _ ->
                    if (zoomChange != 1f) {
                        viewModel.setZoomRatio(currentZoomRatio * zoomChange)
                    }
                }
            }
            .testTag("guided_camera_screen"),
    ) {
        // Live CameraX Viewfinder
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize(),
        )

        // Fallback if camera hardware is unavailable
        if (uiState.cameraErrorMessage != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.92f))
                    .padding(32.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VideocamOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = uiState.cameraErrorMessage ?: stringResource(R.string.cue_camera_error),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = { viewModel.toggleLensFacing() }) {
                        Icon(
                            imageVector = Icons.Rounded.Cameraswitch,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.cd_flip_camera),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }

        // Custom Guided Frame Reticle & Directional HUD Overlay (active in Photo AND Video!)
        GuidedHudOverlay(
            evaluation = uiState.evaluation,
            tiltDegrees = uiState.tiltDegrees,
            stabilityProgress = uiState.stabilityProgress,
            countdownRemaining = uiState.countdownRemaining,
            highContrast = uiState.settings.highContrastOverlay,
            showHorizonLevel = uiState.settings.horizonLevelCheck,
            showShutterFlash = uiState.showShutterFlash,
            isRecording = uiState.isRecording,
            isRecordingPaused = uiState.isRecordingPaused,
        )

        // Top Floating Controls + Live Spoken Cue Banner + Night Mode Toggle Switch
        GuidedTopBarAndCueBanner(
            uiState = uiState,
            onCycleFlashOrTorch = viewModel::cycleFlashOrTorch,
            onToggleVoice = viewModel::toggleVoiceGuidance,
            onToggleNightMode = viewModel::toggleNightMode,
            onOpenGuide = { showGuideSheet = true },
            onOpenSettings = { showSettingsSheet = true },
            onRepeatCue = viewModel::repeatCurrentCue,
            onRepeatLightingTip = viewModel::repeatLightingTip,
            onResumeAutoCapture = viewModel::resumeAutoCapture,
            onOpenUpdateDialog = { showUpdateDialog = true },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Bottom Mode Selector, Zoom Slider, Photo/Video Switcher & Tactile Shutter/Record Dock
        GuidedBottomControlDock(
            uiState = uiState,
            onSelectCaptureMode = viewModel::setCaptureMode,
            onSelectMode = viewModel::setFramingMode,
            onCaptureClick = viewModel::requestManualCapture,
            onPauseResumeRecording = viewModel::toggleRecordingPause,
            onFlipCamera = viewModel::toggleLensFacing,
            onToggleAutoCapture = viewModel::toggleAutoCapture,
            onToggleMic = {
                if (!uiState.hasAudioPermission) {
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    viewModel.toggleRecordAudio()
                }
            },
            onZoomSliderChange = viewModel::setZoomFromSliderPosition,
            onStepZoom = viewModel::stepZoomBy,
            onResetZoom = viewModel::resetZoom,
            onOpenGallery = { showReviewSheet = true },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (showSettingsSheet) {
        GuidedSettingsSheet(
            settings = uiState.settings,
            updateState = uiState.updateState,
            onUpdateSettings = viewModel::updateSettings,
            onSaveRepoAndCheck = viewModel::saveGitHubRepositoryAndCheck,
            onOpenRelease = { release ->
                GitHubUpdateChecker.openReleaseInBrowser(context, release)
            },
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (showUpdateDialog) {
        val available = uiState.updateState as? UpdateCheckState.UpdateAvailable
        if (available != null) {
            AlertDialog(
                onDismissRequest = { showUpdateDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                title = {
                    Text(text = stringResource(R.string.updates_dialog_title))
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.updates_dialog_version_compare,
                                "v${available.currentVersion}",
                                available.release.tagName,
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = available.release.releaseNotes.ifBlank {
                                stringResource(R.string.updates_dialog_no_notes)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            GitHubUpdateChecker.openReleaseInBrowser(context, available.release)
                            showUpdateDialog = false
                        },
                        modifier = Modifier.testTag("dialog_open_github_release_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.updates_open_github))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            viewModel.dismissUpdateBanner(available.release.tagName)
                            showUpdateDialog = false
                        },
                        modifier = Modifier.testTag("dialog_dismiss_update_button"),
                    ) {
                        Text(stringResource(R.string.updates_later))
                    }
                },
                modifier = Modifier.testTag("update_available_dialog"),
            )
        } else {
            showUpdateDialog = false
        }
    }

    if (showReviewSheet) {
        PhotoReviewSheet(
            photos = uiState.recentPhotos,
            onSharePhoto = { item ->
                if (item.mediaType == MediaType.VIDEO) {
                    VideoCaptureHelper.shareVideo(context, item.uri)
                } else {
                    PhotoCaptureHelper.sharePhoto(context, item.uri)
                }
            },
            onDeletePhoto = viewModel::deletePhoto,
            onDismiss = { showReviewSheet = false },
        )
    }

    if (showGuideSheet) {
        QuickGuideSheet(
            onDismiss = { showGuideSheet = false },
        )
    }
}
