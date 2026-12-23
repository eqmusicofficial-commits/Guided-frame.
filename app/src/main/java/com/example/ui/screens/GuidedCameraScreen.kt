package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.GuidedFrameAnalyzer
import com.example.camera.HorizonLevelMonitor
import com.example.camera.PhotoCaptureHelper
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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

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

    // Re-check permission if the user returns from App Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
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

    val currentMode by rememberUpdatedState(uiState.framingMode)
    val currentLensFacing by rememberUpdatedState(uiState.lensFacing)
    val currentSettings by rememberUpdatedState(uiState.settings)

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

    // Clean up ML Kit & executor resources when leaving screen
    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }

    // Keep ImageCapture flash mode synchronized
    LaunchedEffect(uiState.flashOption) {
        imageCapture.flashMode = uiState.flashOption.toCameraXMode()
    }

    // Bind CameraX whenever lensFacing changes
    LaunchedEffect(uiState.lensFacing, lifecycleOwner) {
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

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(analysisExecutor, analyzer)
                        }

                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        resolvedSelector,
                        preview,
                        imageCapture,
                        imageAnalysis,
                    )
                    viewModel.onCameraError(null)
                }.onFailure { error ->
                    viewModel.onCameraError(error.localizedMessage ?: context.getString(R.string.cue_camera_error))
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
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

        // Custom Guided Frame Reticle & Directional HUD Overlay
        GuidedHudOverlay(
            evaluation = uiState.evaluation,
            tiltDegrees = uiState.tiltDegrees,
            stabilityProgress = uiState.stabilityProgress,
            countdownRemaining = uiState.countdownRemaining,
            highContrast = uiState.settings.highContrastOverlay,
            showHorizonLevel = uiState.settings.horizonLevelCheck,
            showShutterFlash = uiState.showShutterFlash,
        )

        // Top Floating Controls + Live Spoken Cue Banner
        GuidedTopBarAndCueBanner(
            uiState = uiState,
            onCycleFlash = viewModel::cycleFlashOption,
            onToggleVoice = viewModel::toggleVoiceGuidance,
            onOpenGuide = { showGuideSheet = true },
            onOpenSettings = { showSettingsSheet = true },
            onRepeatCue = viewModel::repeatCurrentCue,
            onResumeAutoCapture = viewModel::resumeAutoCapture,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Bottom Mode Selector & Tactile Shutter Dock
        GuidedBottomControlDock(
            uiState = uiState,
            onSelectMode = viewModel::setFramingMode,
            onCaptureClick = viewModel::requestManualCapture,
            onFlipCamera = viewModel::toggleLensFacing,
            onToggleAutoCapture = viewModel::toggleAutoCapture,
            onOpenGallery = { showReviewSheet = true },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (showSettingsSheet) {
        GuidedSettingsSheet(
            settings = uiState.settings,
            onUpdateSettings = viewModel::updateSettings,
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (showReviewSheet) {
        PhotoReviewSheet(
            photos = uiState.recentPhotos,
            onSharePhoto = { photo -> PhotoCaptureHelper.sharePhoto(context, photo.uri) },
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
