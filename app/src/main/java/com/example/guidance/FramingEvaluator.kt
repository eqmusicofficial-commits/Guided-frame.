package com.example.guidance

import com.example.model.FrameAnalysisResult
import com.example.model.FramingMode
import com.example.model.GuidanceCue
import com.example.model.GuidanceEvaluation
import com.example.model.GuidanceStatus
import com.example.model.NormalizedBox
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Computes real-time directional framing guidance from normalized display-space
 * bounding boxes, phone tilt, and lighting conditions.
 */
object FramingEvaluator {

    // Target sweet-spot vertical center (slightly above geometric center for flattering portraits)
    private const val FACE_TARGET_Y = 0.45f
    private const val SUBJECT_TARGET_Y = 0.50f
    private const val TARGET_X = 0.50f

    // Tolerance thresholds before emitting a directional move instruction
    private const val HORIZONTAL_TOLERANCE = 0.11f
    private const val VERTICAL_TOLERANCE = 0.12f

    // Preferred subject scale relative to frame height
    private const val MIN_FACE_HEIGHT = 0.16f
    private const val MAX_FACE_HEIGHT = 0.66f
    private const val MIN_SUBJECT_HEIGHT = 0.15f
    private const val MAX_SUBJECT_HEIGHT = 0.84f

    // Excessive phone roll threshold in degrees
    private const val MAX_TILT_DEGREES = 12.5f

    // Low-light average luma (0..255) threshold
    private const val LOW_LIGHT_LUMA = 38f

    fun evaluate(
        analysis: FrameAnalysisResult,
        mode: FramingMode,
        tiltDegrees: Float,
        horizonCheckEnabled: Boolean,
        autoCaptureEnabled: Boolean,
    ): GuidanceEvaluation {
        val isLowLight = analysis.averageLuma in 1f..LOW_LIGHT_LUMA
        val targets = analysis.targets

        if (targets.isEmpty()) {
            val searchCue = when (mode) {
                FramingMode.SUBJECT -> GuidanceCue.SEARCHING_SUBJECT
                FramingMode.FACE, FramingMode.AUTO -> GuidanceCue.SEARCHING_FACE
            }
            return GuidanceEvaluation(
                status = GuidanceStatus.SEARCHING,
                cue = searchCue,
                targets = emptyList(),
                unionBox = null,
                targetCount = 0,
                isFaceTarget = mode != FramingMode.SUBJECT,
                alignmentScore = 0f,
                offsetX = 0f,
                offsetY = 0f,
                isLowLight = isLowLight,
            )
        }

        // Compute union box for multi-face group framing or single primary subject
        val unionBox = computeUnionBox(targets, analysis.isFaceDetection)
        val targetY = if (analysis.isFaceDetection) FACE_TARGET_Y else SUBJECT_TARGET_Y

        // Positive dx => subject sits to user's right => move phone right
        val dx = unionBox.centerX - TARGET_X
        // Positive dy => subject sits below target => move phone down
        val dy = unionBox.centerY - targetY

        val distanceFromCenter = hypot(dx, dy)
        val normalizedAlignment = (1f - (distanceFromCenter / 0.45f)).coerceIn(0f, 1f)

        val minScale = if (analysis.isFaceDetection) MIN_FACE_HEIGHT else MIN_SUBJECT_HEIGHT
        val maxScale = if (analysis.isFaceDetection) MAX_FACE_HEIGHT else MAX_SUBJECT_HEIGHT

        val needsLeft = dx < -HORIZONTAL_TOLERANCE
        val needsRight = dx > HORIZONTAL_TOLERANCE
        val needsUp = dy < -VERTICAL_TOLERANCE
        val needsDown = dy > VERTICAL_TOLERANCE

        val isCroppedAtEdge = unionBox.left < 0.03f || unionBox.right > 0.97f ||
            unionBox.top < 0.03f || unionBox.bottom > 0.97f

        val cue: GuidanceCue
        val isCentered: Boolean

        when {
            // 1. Directional alignment takes top priority so the subject enters the safe zone
            needsUp && needsLeft -> {
                cue = GuidanceCue.MOVE_UP_LEFT
                isCentered = false
            }
            needsUp && needsRight -> {
                cue = GuidanceCue.MOVE_UP_RIGHT
                isCentered = false
            }
            needsDown && needsLeft -> {
                cue = GuidanceCue.MOVE_DOWN_LEFT
                isCentered = false
            }
            needsDown && needsRight -> {
                cue = GuidanceCue.MOVE_DOWN_RIGHT
                isCentered = false
            }
            needsLeft -> {
                cue = GuidanceCue.MOVE_LEFT
                isCentered = false
            }
            needsRight -> {
                cue = GuidanceCue.MOVE_RIGHT
                isCentered = false
            }
            needsUp -> {
                cue = GuidanceCue.MOVE_UP
                isCentered = false
            }
            needsDown -> {
                cue = GuidanceCue.MOVE_DOWN
                isCentered = false
            }
            // 2. Distance / scale guidance once centered horizontally & vertically
            unionBox.height < minScale && unionBox.width < minScale -> {
                cue = GuidanceCue.MOVE_CLOSER
                isCentered = false
            }
            unionBox.height > maxScale || (targets.size > 1 && isCroppedAtEdge) -> {
                cue = GuidanceCue.MOVE_BACK
                isCentered = false
            }
            // 3. Horizon level check
            horizonCheckEnabled && abs(tiltDegrees) > MAX_TILT_DEGREES -> {
                cue = GuidanceCue.STRAIGHTEN_PHONE
                isCentered = false
            }
            else -> {
                cue = if (autoCaptureEnabled) {
                    GuidanceCue.CENTERED_HOLD
                } else {
                    GuidanceCue.CENTERED_READY
                }
                isCentered = true
            }
        }

        val finalScore = if (isCentered) {
            max(normalizedAlignment, 0.92f)
        } else {
            min(normalizedAlignment, 0.85f)
        }

        return GuidanceEvaluation(
            status = if (isCentered) GuidanceStatus.CENTERED else GuidanceStatus.ADJUSTING,
            cue = cue,
            targets = targets,
            unionBox = unionBox,
            targetCount = targets.size,
            isFaceTarget = analysis.isFaceDetection,
            alignmentScore = finalScore,
            offsetX = dx,
            offsetY = dy,
            isLowLight = isLowLight,
        )
    }

    private fun computeUnionBox(
        targets: List<NormalizedBox>,
        isFace: Boolean,
    ): NormalizedBox {
        var minLeft = 1f
        var minTop = 1f
        var maxRight = 0f
        var maxBottom = 0f
        for (box in targets) {
            minLeft = min(minLeft, box.left)
            minTop = min(minTop, box.top)
            maxRight = max(maxRight, box.right)
            maxBottom = max(maxBottom, box.bottom)
        }
        return NormalizedBox(
            left = minLeft.coerceIn(0f, 1f),
            top = minTop.coerceIn(0f, 1f),
            right = maxRight.coerceIn(0f, 1f),
            bottom = maxBottom.coerceIn(0f, 1f),
            label = targets.firstOrNull()?.label,
            isFace = isFace,
        )
    }
}
