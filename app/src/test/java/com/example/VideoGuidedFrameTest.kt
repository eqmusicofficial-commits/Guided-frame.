package com.example

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.camera.NightModeController
import com.example.camera.VideoCaptureHelper
import com.example.model.CaptureMode
import com.example.model.FrameAnalysisResult
import com.example.model.GuidanceCue
import com.example.model.GuidanceStatus
import com.example.model.MediaType
import com.example.model.NormalizedBox
import com.example.viewmodel.GuidedCameraViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoGuidedFrameTest {

    @Test
    fun `switching to video mode and recording provides continuous framing guidance`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = GuidedCameraViewModel(app)

        viewModel.setCaptureMode(CaptureMode.VIDEO)
        assertEquals(CaptureMode.VIDEO, viewModel.uiState.value.captureMode)

        // Start recording
        viewModel.requestManualCapture()
        viewModel.onVideoRecordingStarted()
        assertTrue(viewModel.uiState.value.isRecording)
        assertFalse(viewModel.uiState.value.isRecordingPaused)

        // Centered face during active recording
        val centeredFace = NormalizedBox(left = 0.35f, top = 0.28f, right = 0.65f, bottom = 0.62f, isFace = true)
        viewModel.onFrameAnalyzed(
            FrameAnalysisResult(
                targets = listOf(centeredFace),
                isFaceDetection = true,
                averageLuma = 120f,
                timestampMs = 1000L,
            )
        )
        assertEquals(GuidanceStatus.CENTERED, viewModel.uiState.value.evaluation.status)
        assertTrue(viewModel.uiState.value.liveCueText.contains("Centered", ignoreCase = true))

        // Subject drifts to the right during recording -> continuous directional guidance
        val rightFace = NormalizedBox(left = 0.68f, top = 0.28f, right = 0.94f, bottom = 0.62f, isFace = true)
        viewModel.onFrameAnalyzed(
            FrameAnalysisResult(
                targets = listOf(rightFace),
                isFaceDetection = true,
                averageLuma = 120f,
                timestampMs = 2000L,
            )
        )
        assertEquals(GuidanceStatus.ADJUSTING, viewModel.uiState.value.evaluation.status)
        assertEquals(GuidanceCue.MOVE_RIGHT, viewModel.uiState.value.evaluation.cue)
        assertTrue(viewModel.uiState.value.liveCueText.contains("right", ignoreCase = true))

        // Pause, resume, and finalize saved video
        viewModel.onVideoRecordingPaused()
        assertTrue(viewModel.uiState.value.isRecordingPaused)

        viewModel.onVideoRecordingResumed()
        assertFalse(viewModel.uiState.value.isRecordingPaused)

        viewModel.onVideoDurationUpdated(12_000L)
        assertEquals(12_000L, viewModel.uiState.value.recordingDurationMs)

        viewModel.onVideoSaved(Uri.parse("content://media/external/video/media/42"), 12_000L)
        val finalState = viewModel.uiState.value
        assertFalse(finalState.isRecording)
        assertEquals(1, finalState.recentPhotos.size)
        assertEquals(MediaType.VIDEO, finalState.recentPhotos.first().mediaType)
        assertEquals(12_000L, finalState.recentPhotos.first().durationMs)
    }

    @Test
    fun `formatDuration formats mm ss and spoken text accurately`() {
        assertEquals("00:00", VideoCaptureHelper.formatDuration(0L))
        assertEquals("00:09", VideoCaptureHelper.formatDuration(9_500L))
        assertEquals("01:05", VideoCaptureHelper.formatDuration(65_000L))
        assertEquals("12 seconds", VideoCaptureHelper.formatSpokenDuration(12_000L))
        assertEquals("1 minute", VideoCaptureHelper.formatSpokenDuration(60_000L))
    }

    @Test
    fun `zoom slider works across photo and video modes and resets on lens flip`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = GuidedCameraViewModel(app)

        // Configure zoom range 1.0x..8.0x
        viewModel.onZoomBoundsUpdated(minZoom = 1f, maxZoom = 8f)
        assertTrue(viewModel.uiState.value.isZoomSupported)

        // Halfway on logarithmic slider between 1x and 8x should be ~2.83x (sqrt(8))
        viewModel.setZoomFromSliderPosition(0.5f)
        assertEquals(2.828f, viewModel.uiState.value.zoomRatio, 0.05f)

        // Switching from Photo to Video preserves zoom on the same lens
        viewModel.setCaptureMode(CaptureMode.VIDEO)
        assertEquals(2.828f, viewModel.uiState.value.zoomRatio, 0.05f)

        // Step zoom works while recording video too
        viewModel.requestManualCapture()
        viewModel.onVideoRecordingStarted()
        val beforeStep = viewModel.uiState.value.zoomRatio
        viewModel.stepZoomBy(0.2f)
        assertTrue(viewModel.uiState.value.zoomRatio > beforeStep)

        // Reset zoom returns to 1.0x
        viewModel.resetZoom()
        assertEquals(1f, viewModel.uiState.value.zoomRatio, 0.001f)

        // End recording, zoom in, then flip lens -> zoom resets to 1.0x
        viewModel.onVideoSaved(Uri.parse("content://media/external/video/media/99"), 4_000L)
        viewModel.setZoomRatio(4f)
        assertEquals(4f, viewModel.uiState.value.zoomRatio, 0.001f)
        viewModel.toggleLensFacing()
        assertEquals(1f, viewModel.uiState.value.zoomRatio, 0.001f)
    }

    @Test
    fun `night mode controller calculates safe exposure boost and low light fps range`() {
        // +1.3 EV at 1/3 EV step = 4 steps, within [-12..12]
        assertEquals(4, NightModeController.computeNightExposureIndex(-12, 12, 1f / 3f))
        // Clamps safely to upper bound on narrow ranges
        assertEquals(2, NightModeController.computeNightExposureIndex(-2, 2, 0.25f))
        assertEquals(0, NightModeController.computeNightExposureIndex(0, 0, 0.33f))

        // Prefers lowest min FPS while keeping max FPS smooth (24..30)
        val bestRange = NightModeController.selectNightFpsRange(
            listOf(30 to 30, 15 to 30, 10 to 30, 15 to 60)
        )
        assertEquals(10 to 30, bestRange)
    }
}
