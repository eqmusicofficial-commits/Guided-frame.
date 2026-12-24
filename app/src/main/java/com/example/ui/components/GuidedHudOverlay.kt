package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.GuidanceCue
import com.example.model.GuidanceEvaluation
import com.example.model.GuidanceStatus
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldLock
import com.example.ui.theme.HighContrastBlack
import com.example.ui.theme.HighContrastCyan
import com.example.ui.theme.HighContrastGreen
import com.example.ui.theme.HighContrastYellow
import com.example.ui.theme.IceCyan
import kotlin.math.abs
import kotlin.math.min

@Composable
fun GuidedHudOverlay(
    evaluation: GuidanceEvaluation,
    tiltDegrees: Float,
    stabilityProgress: Float,
    countdownRemaining: Int?,
    highContrast: Boolean,
    showHorizonLevel: Boolean,
    showShutterFlash: Boolean,
    isRecording: Boolean = false,
    isRecordingPaused: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val accentSearch = if (highContrast) HighContrastYellow else AmberGold
    val accentLock = if (highContrast) HighContrastGreen else EmeraldLock
    val accentTrack = if (highContrast) HighContrastCyan else IceCyan

    val isLocked = evaluation.status == GuidanceStatus.CENTERED ||
        evaluation.status == GuidanceStatus.COUNTDOWN

    val frameColor by animateColorAsState(
        targetValue = when {
            isLocked -> accentLock
            evaluation.cue == GuidanceCue.STRAIGHTEN_PHONE -> AlertCoral
            evaluation.targets.isNotEmpty() -> accentSearch
            else -> if (highContrast) HighContrastYellow else Color.White.copy(alpha = 0.82f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "reticle_color",
    )

    val animatedProgress by animateFloatAsState(
        targetValue = stabilityProgress,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "stability_arc",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "hud_pulse")
    val arrowPulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "arrow_pulse",
    )
    val bracketBreath by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bracket_breath",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics {}
            .testTag("guided_hud_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle top & bottom contrast scrims for crisp floating controls
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = if (highContrast) 0.72f else 0.56f),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = size.height * 0.24f,
                ),
                size = Size(size.width, size.height * 0.24f),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = if (highContrast) 0.84f else 0.72f),
                    ),
                    startY = size.height * 0.68f,
                    endY = size.height,
                ),
                topLeft = Offset(0f, size.height * 0.68f),
                size = Size(size.width, size.height * 0.32f),
            )

            // Peripheral recording indicator border so live recording is unmistakable
            if (isRecording) {
                val recStroke = if (highContrast) 6.dp.toPx() else 3.5.dp.toPx()
                val recColor = if (isRecordingPaused) {
                    (if (highContrast) HighContrastYellow else AmberGold).copy(alpha = 0.75f)
                } else {
                    AlertCoral.copy(alpha = 0.45f + 0.45f * arrowPulse)
                }
                drawRect(
                    color = recColor,
                    topLeft = Offset(recStroke / 2f, recStroke / 2f),
                    size = Size(size.width - recStroke, size.height - recStroke),
                    style = Stroke(width = recStroke),
                )
            }

            // Draw detected face / subject tracking frames
            val boxStrokeWidth = if (highContrast) 4.dp.toPx() else 2.5.dp.toPx()
            evaluation.targets.forEach { target ->
                val left = target.left * size.width
                val top = target.top * size.height
                val width = target.width * size.width
                val height = target.height * size.height
                if (width > 12f && height > 12f) {
                    val trackingColor = if (isLocked) accentLock else accentTrack
                    drawRoundRect(
                        color = trackingColor.copy(alpha = if (highContrast) 0.95f else 0.75f),
                        topLeft = Offset(left, top),
                        size = Size(width, height),
                        cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                        style = Stroke(width = boxStrokeWidth),
                    )
                    // Center dot on subject
                    drawCircle(
                        color = trackingColor,
                        radius = if (highContrast) 5.dp.toPx() else 4.dp.toPx(),
                        center = Offset(left + width / 2f, top + height / 2f),
                    )
                }
            }

            // Central target framing zone
            val reticleSide = min(size.width * 0.62f, size.height * 0.40f)
            val breathOffset = if (isLocked) 0f else bracketBreath * 5.dp.toPx()
            val reticleW = reticleSide + breathOffset
            val reticleH = reticleSide * (if (evaluation.isFaceTarget) 1.18f else 1.0f) + breathOffset
            val targetCenterY = size.height * (if (evaluation.isFaceTarget) 0.45f else 0.48f)
            val center = Offset(size.width / 2f, targetCenterY)
            val rectLeft = center.x - reticleW / 2f
            val rectTop = center.y - reticleH / 2f
            val rectRight = center.x + reticleW / 2f
            val rectBottom = center.y + reticleH / 2f

            val strokePx = if (highContrast) 6.dp.toPx() else 4.2.dp.toPx()
            val cornerLen = reticleSide * 0.19f

            // High-contrast backing shadow for visibility on bright sunlit scenes
            drawCornerBrackets(
                left = rectLeft,
                top = rectTop,
                right = rectRight,
                bottom = rectBottom,
                cornerLength = cornerLen,
                color = Color.Black.copy(alpha = 0.65f),
                strokeWidth = strokePx + 3.dp.toPx(),
            )
            drawCornerBrackets(
                left = rectLeft,
                top = rectTop,
                right = rectRight,
                bottom = rectBottom,
                cornerLength = cornerLen,
                color = frameColor,
                strokeWidth = strokePx,
            )

            // Center crosshair & stability progress ring
            val ringRadius = 26.dp.toPx()
            drawCircle(
                color = Color.Black.copy(alpha = 0.45f),
                radius = ringRadius,
                center = center,
                style = Stroke(width = 4.dp.toPx()),
            )
            drawCircle(
                color = frameColor.copy(alpha = 0.35f),
                radius = ringRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            if (!isRecording && animatedProgress > 0.01f) {
                drawArc(
                    color = accentLock,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(
                        width = if (highContrast) 5.dp.toPx() else 4.dp.toPx(),
                        cap = StrokeCap.Round,
                    ),
                )
            }

            // Center precision dot
            val crossArm = 7.dp.toPx()
            drawLine(
                color = frameColor,
                start = Offset(center.x - crossArm, center.y),
                end = Offset(center.x + crossArm, center.y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = frameColor,
                start = Offset(center.x, center.y - crossArm),
                end = Offset(center.x, center.y + crossArm),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Live Directional Guidance Arrows
            if (!isLocked && evaluation.status == GuidanceStatus.ADJUSTING) {
                val arrowColor = frameColor.copy(alpha = arrowPulse)
                val arrowSize = 18.dp.toPx()
                val gap = 22.dp.toPx()

                when (evaluation.cue) {
                    GuidanceCue.MOVE_LEFT -> drawChevronArrow(
                        center = Offset(rectLeft - gap, center.y),
                        angleDegrees = 180f,
                        arrowSize = arrowSize,
                        color = arrowColor,
                    )
                    GuidanceCue.MOVE_RIGHT -> drawChevronArrow(
                        center = Offset(rectRight + gap, center.y),
                        angleDegrees = 0f,
                        arrowSize = arrowSize,
                        color = arrowColor,
                    )
                    GuidanceCue.MOVE_UP -> drawChevronArrow(
                        center = Offset(center.x, rectTop - gap),
                        angleDegrees = -90f,
                        arrowSize = arrowSize,
                        color = arrowColor,
                    )
                    GuidanceCue.MOVE_DOWN -> drawChevronArrow(
                        center = Offset(center.x, rectBottom + gap),
                        angleDegrees = 90f,
                        arrowSize = arrowSize,
                        color = arrowColor,
                    )
                    GuidanceCue.MOVE_UP_LEFT -> drawChevronArrow(
                        center = Offset(rectLeft - gap * 0.6f, rectTop - gap * 0.6f),
                        angleDegrees = -135f,
                        arrowSize = arrowSize,
                        color = arrowColor,
                    )
                    GuidanceCue.MOVE_UP_RIGHT -> drawChevronArrow(
                        center = Offset(rectRight + gap * 0.6f, rectTop - gap * 0.6f),
                        angleDegrees = -45f,
                        arrowSize = arrowSize,
                        color = arrowColor,
                    )
                    GuidanceCue.MOVE_DOWN_LEFT -> drawChevronArrow(
                        center = Offset(rectLeft - gap * 0.6f, rectBottom + gap * 0.6f),
                        angleDegrees = 135f,
                        arrowSize = arrowSize,
                        color = arrowColor,
                    )
                    GuidanceCue.MOVE_DOWN_RIGHT -> drawChevronArrow(
                        center = Offset(rectRight + gap * 0.6f, rectBottom + gap * 0.6f),
                        angleDegrees = 45f,
                        arrowSize = arrowSize,
                        color = arrowColor,
                    )
                    GuidanceCue.MOVE_CLOSER -> {
                        // Inward pulsing chevrons
                        drawChevronArrow(
                            center = Offset(rectLeft + gap, center.y),
                            angleDegrees = 0f,
                            arrowSize = arrowSize * 0.85f,
                            color = arrowColor,
                        )
                        drawChevronArrow(
                            center = Offset(rectRight - gap, center.y),
                            angleDegrees = 180f,
                            arrowSize = arrowSize * 0.85f,
                            color = arrowColor,
                        )
                    }
                    GuidanceCue.MOVE_BACK -> {
                        // Outward pulsing chevrons
                        drawChevronArrow(
                            center = Offset(rectLeft - gap, center.y),
                            angleDegrees = 180f,
                            arrowSize = arrowSize * 0.85f,
                            color = arrowColor,
                        )
                        drawChevronArrow(
                            center = Offset(rectRight + gap, center.y),
                            angleDegrees = 0f,
                            arrowSize = arrowSize * 0.85f,
                            color = arrowColor,
                        )
                    }
                    else -> Unit
                }
            }

            // Live Horizon Level Indicator below center reticle
            if (showHorizonLevel) {
                val horizonY = rectBottom + 34.dp.toPx()
                val levelHalfWidth = 34.dp.toPx()
                val isLevel = abs(tiltDegrees) <= 3.5f
                val isExcessiveTilt = abs(tiltDegrees) > 12.5f
                val levelColor = when {
                    isLevel -> accentLock
                    isExcessiveTilt -> AlertCoral
                    else -> Color.White.copy(alpha = 0.78f)
                }

                // Reference tick marks
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(center.x - levelHalfWidth - 10.dp.toPx(), horizonY),
                    end = Offset(center.x - levelHalfWidth - 2.dp.toPx(), horizonY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(center.x + levelHalfWidth + 2.dp.toPx(), horizonY),
                    end = Offset(center.x + levelHalfWidth + 10.dp.toPx(), horizonY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                rotate(degrees = -tiltDegrees, pivot = Offset(center.x, horizonY)) {
                    drawLine(
                        color = levelColor,
                        start = Offset(center.x - levelHalfWidth, horizonY),
                        end = Offset(center.x + levelHalfWidth, horizonY),
                        strokeWidth = if (isLevel) 3.dp.toPx() else 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        // Giant Countdown Badge in center
        AnimatedVisibility(
            visible = countdownRemaining != null,
            enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            val number = countdownRemaining ?: 0
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(124.dp)
                    .background(
                        color = if (highContrast) HighContrastBlack else Color.Black.copy(alpha = 0.72f),
                        shape = CircleShape,
                    )
                    .border(
                        width = if (highContrast) 5.dp else 4.dp,
                        color = accentLock,
                        shape = CircleShape,
                    )
                    .testTag("countdown_badge"),
            ) {
                Text(
                    text = number.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (highContrast) HighContrastGreen else Color.White,
                )
            }
        }

        // Crisp Shutter Capture Flash
        AnimatedVisibility(
            visible = showShutterFlash,
            enter = fadeIn(tween(40)),
            exit = fadeOut(tween(170)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.78f))
            )
        }
    }
}

private fun DrawScope.drawCornerBrackets(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    cornerLength: Float,
    color: Color,
    strokeWidth: Float,
) {
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val path = Path().apply {
        // Top-Left
        moveTo(left, top + cornerLength)
        lineTo(left, top)
        lineTo(left + cornerLength, top)
        // Top-Right
        moveTo(right - cornerLength, top)
        lineTo(right, top)
        lineTo(right, top + cornerLength)
        // Bottom-Right
        moveTo(right, bottom - cornerLength)
        lineTo(right, bottom)
        lineTo(right - cornerLength, bottom)
        // Bottom-Left
        moveTo(left + cornerLength, bottom)
        lineTo(left, bottom)
        lineTo(left, bottom - cornerLength)
    }
    drawPath(path = path, color = color, style = stroke)
}

private fun DrawScope.drawChevronArrow(
    center: Offset,
    angleDegrees: Float,
    arrowSize: Float,
    color: Color,
) {
    rotate(degrees = angleDegrees, pivot = center) {
        val path = Path().apply {
            moveTo(center.x - arrowSize * 0.45f, center.y - arrowSize * 0.55f)
            lineTo(center.x + arrowSize * 0.35f, center.y)
            lineTo(center.x - arrowSize * 0.45f, center.y + arrowSize * 0.55f)
        }
        drawPath(
            path = path,
            color = Color.Black.copy(alpha = 0.55f),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
