package com.example.guidance

import com.example.model.LightingMetrics
import com.example.model.LightingStatus
import kotlin.math.abs

/**
 * Evaluates real-time Y-plane spatial luminance metrics to produce actionable
 * lighting status tailored to Photo mode, Video mode, and Night Mode.
 */
object LightingEvaluator {

    // Standard mode luminance thresholds (0..255 Y-plane scale)
    private const val STANDARD_TOO_DARK_SUBJECT = 44f
    private const val STANDARD_TOO_DARK_OVERALL = 36f
    private const val STANDARD_DIM_SUBJECT = 68f

    // Night Mode thresholds (sensor already boosted + longer exposure)
    private const val NIGHT_TOO_DARK_SUBJECT = 26f
    private const val NIGHT_TOO_DARK_OVERALL = 22f
    private const val NIGHT_DIM_SUBJECT = 44f

    // Overexposure / glare thresholds
    private const val OVEREXPOSED_SUBJECT_LUMA = 222f
    private const val OVEREXPOSED_NIGHT_SUBJECT_LUMA = 198f
    private const val OVEREXPOSED_CLIPPED_RATIO = 0.28f
    private const val OVEREXPOSED_NIGHT_CLIPPED_RATIO = 0.18f

    // Backlighting & directional side-shadow thresholds
    private const val BACKLIT_CONTRAST_DELTA = 56f
    private const val BACKLIT_MIN_BG_LUMA = 135f
    private const val BACKLIT_MAX_SUBJECT_LUMA = 118f
    private const val SIDE_LIGHT_ASYMMETRY_DELTA = 44f

    fun evaluate(
        metrics: LightingMetrics,
        nightModeEnabled: Boolean,
    ): LightingStatus {
        val clippedThreshold = if (nightModeEnabled) {
            OVEREXPOSED_NIGHT_CLIPPED_RATIO
        } else {
            OVEREXPOSED_CLIPPED_RATIO
        }
        val brightSubjectThreshold = if (nightModeEnabled) {
            OVEREXPOSED_NIGHT_SUBJECT_LUMA
        } else {
            OVEREXPOSED_SUBJECT_LUMA
        }

        // 1. Overexposed / harsh glare (especially catches Night Mode left ON in bright light)
        if (metrics.subjectLuma >= brightSubjectThreshold ||
            metrics.clippedHighlightRatio >= clippedThreshold
        ) {
            return LightingStatus.OVEREXPOSED
        }

        // 2. Too dark for clean capture
        val tooDarkSubject = if (nightModeEnabled) NIGHT_TOO_DARK_SUBJECT else STANDARD_TOO_DARK_SUBJECT
        val tooDarkOverall = if (nightModeEnabled) NIGHT_TOO_DARK_OVERALL else STANDARD_TOO_DARK_OVERALL
        if (metrics.subjectLuma < tooDarkSubject || metrics.overallLuma < tooDarkOverall) {
            return LightingStatus.TOO_DARK
        }

        // 3. Strong backlighting (bright background drowning a shadowed subject)
        val bgSubjectDiff = metrics.backgroundLuma - metrics.subjectLuma
        if (bgSubjectDiff >= BACKLIT_CONTRAST_DELTA &&
            metrics.backgroundLuma >= BACKLIT_MIN_BG_LUMA &&
            metrics.subjectLuma <= BACKLIT_MAX_SUBJECT_LUMA
        ) {
            return LightingStatus.BACKLIT
        }

        // 4. Dim lighting (usable, but Night Mode or facing light will significantly improve clarity)
        val dimSubject = if (nightModeEnabled) NIGHT_DIM_SUBJECT else STANDARD_DIM_SUBJECT
        if (metrics.subjectLuma < dimSubject) {
            return LightingStatus.DIM
        }

        // 5. Uneven side lighting across detected face/subject
        if (metrics.hasSubjectBox) {
            val sideDiff = metrics.leftSubjectLuma - metrics.rightSubjectLuma
            if (abs(sideDiff) >= SIDE_LIGHT_ASYMMETRY_DELTA) {
                return if (sideDiff > 0f) {
                    // Left side is brighter -> turn slightly left toward the light
                    LightingStatus.HARSH_SIDE_LIGHT_LEFT
                } else {
                    // Right side is brighter -> turn slightly right toward the light
                    LightingStatus.HARSH_SIDE_LIGHT_RIGHT
                }
            }
        }

        return LightingStatus.GOOD
    }
}
