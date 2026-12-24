package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.guidance.LightingEvaluator
import com.example.model.CaptureMode
import com.example.model.FrameAnalysisResult
import com.example.model.LightingMetrics
import com.example.model.LightingStatus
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
class LightingGuidanceTest {

    @Test
    fun `evaluator classifies standard lighting states accurately`() {
        val good = LightingMetrics(
            overallLuma = 128f,
            subjectLuma = 132f,
            backgroundLuma = 120f,
            leftSubjectLuma = 130f,
            rightSubjectLuma = 134f,
            clippedHighlightRatio = 0.02f,
            hasSubjectBox = true,
        )
        assertEquals(LightingStatus.GOOD, LightingEvaluator.evaluate(good, nightModeEnabled = false))

        val dim = good.copy(overallLuma = 62f, subjectLuma = 58f, backgroundLuma = 64f)
        assertEquals(LightingStatus.DIM, LightingEvaluator.evaluate(dim, nightModeEnabled = false))

        val tooDark = good.copy(overallLuma = 30f, subjectLuma = 34f, backgroundLuma = 28f)
        assertEquals(LightingStatus.TOO_DARK, LightingEvaluator.evaluate(tooDark, nightModeEnabled = false))

        val backlit = good.copy(overallLuma = 140f, subjectLuma = 82f, backgroundLuma = 178f)
        assertEquals(LightingStatus.BACKLIT, LightingEvaluator.evaluate(backlit, nightModeEnabled = false))

        val sideLeftBright = good.copy(leftSubjectLuma = 165f, rightSubjectLuma = 105f)
        assertEquals(LightingStatus.HARSH_SIDE_LIGHT_LEFT, LightingEvaluator.evaluate(sideLeftBright, nightModeEnabled = false))

        val sideRightBright = good.copy(leftSubjectLuma = 102f, rightSubjectLuma = 160f)
        assertEquals(LightingStatus.HARSH_SIDE_LIGHT_RIGHT, LightingEvaluator.evaluate(sideRightBright, nightModeEnabled = false))

        val overexposed = good.copy(subjectLuma = 232f, clippedHighlightRatio = 0.35f)
        assertEquals(LightingStatus.OVEREXPOSED, LightingEvaluator.evaluate(overexposed, nightModeEnabled = false))
    }

    @Test
    fun `evaluator adapts thresholds for night mode`() {
        // Low-light scene (subject luma 52) is DIM in standard mode, but GOOD in Night Mode
        val nightReady = LightingMetrics(
            overallLuma = 48f,
            subjectLuma = 52f,
            backgroundLuma = 44f,
            leftSubjectLuma = 50f,
            rightSubjectLuma = 54f,
            clippedHighlightRatio = 0f,
            hasSubjectBox = true,
        )
        assertEquals(LightingStatus.DIM, LightingEvaluator.evaluate(nightReady, nightModeEnabled = false))
        assertEquals(LightingStatus.GOOD, LightingEvaluator.evaluate(nightReady, nightModeEnabled = true))

        // Bright scene (subject luma 204) is still usable in standard mode, but OVEREXPOSED in Night Mode
        val brightInNight = LightingMetrics(
            overallLuma = 195f,
            subjectLuma = 204f,
            backgroundLuma = 190f,
            leftSubjectLuma = 202f,
            rightSubjectLuma = 206f,
            clippedHighlightRatio = 0.20f,
            hasSubjectBox = true,
        )
        assertEquals(LightingStatus.GOOD, LightingEvaluator.evaluate(brightInNight, nightModeEnabled = false))
        assertEquals(LightingStatus.OVEREXPOSED, LightingEvaluator.evaluate(brightInNight, nightModeEnabled = true))
    }

    @Test
    fun `viewModel provides tailored lighting tips for photo, video, and night mode`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = GuidedCameraViewModel(app)
        viewModel.onHasFlashUnitChanged(true)

        val face = NormalizedBox(left = 0.35f, top = 0.28f, right = 0.65f, bottom = 0.62f, isFace = true)
        val darkMetrics = LightingMetrics(
            overallLuma = 24f,
            subjectLuma = 22f,
            backgroundLuma = 26f,
            leftSubjectLuma = 22f,
            rightSubjectLuma = 22f,
            clippedHighlightRatio = 0f,
            hasSubjectBox = true,
        )

        // 1. Photo mode in dark scene -> suggests Night Mode ON
        viewModel.onFrameAnalyzed(
            FrameAnalysisResult(
                targets = listOf(face),
                isFaceDetection = true,
                averageLuma = 24f,
                lightingMetrics = darkMetrics,
                timestampMs = 1000L,
            )
        )
        val photoDark = viewModel.uiState.value.lightingGuidance
        assertEquals(LightingStatus.TOO_DARK, photoDark.status)
        assertTrue(photoDark.shouldSuggestNightModeOn)
        assertFalse(photoDark.shouldSuggestNightModeOff)
        assertTrue(photoDark.tipMessage.contains("Night Mode", ignoreCase = true))

        // 2. Switch to Video mode -> tip immediately adapts to mention Torch / Night Mode
        viewModel.setCaptureMode(CaptureMode.VIDEO)
        val videoDark = viewModel.uiState.value.lightingGuidance
        assertEquals(LightingStatus.TOO_DARK, videoDark.status)
        assertTrue(videoDark.tipMessage.contains("Torch", ignoreCase = true))

        // 3. While actively recording Video, backlighting is detected live
        viewModel.requestManualCapture()
        viewModel.onVideoRecordingStarted()
        assertTrue(viewModel.uiState.value.isRecording)

        val backlitMetrics = LightingMetrics(
            overallLuma = 148f,
            subjectLuma = 78f,
            backgroundLuma = 185f,
            leftSubjectLuma = 78f,
            rightSubjectLuma = 78f,
            clippedHighlightRatio = 0.05f,
            hasSubjectBox = true,
        )
        viewModel.onFrameAnalyzed(
            FrameAnalysisResult(
                targets = listOf(face),
                isFaceDetection = true,
                averageLuma = 148f,
                lightingMetrics = backlitMetrics,
                timestampMs = 2000L,
            )
        )
        assertEquals(LightingStatus.BACKLIT, viewModel.uiState.value.lightingGuidance.status)
        assertTrue(viewModel.uiState.value.lightingGuidance.tipMessage.contains("Backlit", ignoreCase = true))

        // 4. Night Mode ON in bright light -> warns to turn OFF Night Mode
        val brightMetrics = LightingMetrics(
            overallLuma = 205f,
            subjectLuma = 210f,
            backgroundLuma = 200f,
            leftSubjectLuma = 210f,
            rightSubjectLuma = 210f,
            clippedHighlightRatio = 0.22f,
            hasSubjectBox = true,
        )
        viewModel.onFrameAnalyzed(
            FrameAnalysisResult(
                targets = listOf(face),
                isFaceDetection = true,
                averageLuma = 205f,
                lightingMetrics = brightMetrics,
                timestampMs = 3000L,
            )
        )
        viewModel.toggleNightMode()
        val nightOverexposed = viewModel.uiState.value.lightingGuidance
        assertEquals(LightingStatus.OVEREXPOSED, nightOverexposed.status)
        assertTrue(nightOverexposed.shouldSuggestNightModeOff)
        assertTrue(nightOverexposed.tipMessage.contains("turn off Night Mode", ignoreCase = true))
    }
}
