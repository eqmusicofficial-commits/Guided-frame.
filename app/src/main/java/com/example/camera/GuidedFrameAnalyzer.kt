package com.example.camera

import android.graphics.Rect
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.model.FrameAnalysisResult
import com.example.model.FramingMode
import com.example.model.LightingMetrics
import com.example.model.NormalizedBox
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min

/**
 * Real-time on-device CameraX analyzer powered by bundled ML Kit Face Detection,
 * Object Detection, and upright Y-plane spatial luminance sampling for live Lighting Guidance.
 */
class GuidedFrameAnalyzer(
    private val modeProvider: () -> FramingMode,
    private val isFrontCameraProvider: () -> Boolean,
    private val onResult: (FrameAnalysisResult) -> Unit,
) : ImageAnalysis.Analyzer {

    companion object {
        private const val LUMA_GRID_SIZE = 16
        private const val CLIPPED_LUMA_THRESHOLD = 242
    }

    private val isProcessing = AtomicBoolean(false)

    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.12f)
            .enableTracking()
            .build()
    )

    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableClassification()
            .build()
    )

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val rotation = imageProxy.imageInfo.rotationDegrees
        val uprightWidth = if (rotation == 90 || rotation == 270) {
            imageProxy.height.toFloat()
        } else {
            imageProxy.width.toFloat()
        }.coerceAtLeast(1f)
        val uprightHeight = if (rotation == 90 || rotation == 270) {
            imageProxy.width.toFloat()
        } else {
            imageProxy.height.toFloat()
        }.coerceAtLeast(1f)

        val isFront = isFrontCameraProvider()
        val lumaGrid = sampleUprightLumaGrid(imageProxy, rotation, mirrorX = isFront)
        val mode = modeProvider()
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        val timestamp = System.currentTimeMillis()

        when (mode) {
            FramingMode.FACE -> {
                runFaceDetection(
                    inputImage = inputImage,
                    uprightWidth = uprightWidth,
                    uprightHeight = uprightHeight,
                    isFrontCamera = isFront,
                    lumaGrid = lumaGrid,
                    timestamp = timestamp,
                    fallbackToObjects = false,
                    imageProxy = imageProxy,
                )
            }
            FramingMode.SUBJECT -> {
                runObjectDetection(
                    inputImage = inputImage,
                    uprightWidth = uprightWidth,
                    uprightHeight = uprightHeight,
                    isFrontCamera = isFront,
                    lumaGrid = lumaGrid,
                    timestamp = timestamp,
                    imageProxy = imageProxy,
                )
            }
            FramingMode.AUTO -> {
                runFaceDetection(
                    inputImage = inputImage,
                    uprightWidth = uprightWidth,
                    uprightHeight = uprightHeight,
                    isFrontCamera = isFront,
                    lumaGrid = lumaGrid,
                    timestamp = timestamp,
                    fallbackToObjects = true,
                    imageProxy = imageProxy,
                )
            }
        }
    }

    private fun runFaceDetection(
        inputImage: InputImage,
        uprightWidth: Float,
        uprightHeight: Float,
        isFrontCamera: Boolean,
        lumaGrid: IntArray?,
        timestamp: Long,
        fallbackToObjects: Boolean,
        imageProxy: ImageProxy,
    ) {
        faceDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                if (faces.isNotEmpty() || !fallbackToObjects) {
                    val boxes = faces.map { face ->
                        normalizeRect(
                            rect = face.boundingBox,
                            width = uprightWidth,
                            height = uprightHeight,
                            mirrorX = isFrontCamera,
                            label = "Face",
                            isFace = true,
                        )
                    }
                    val lighting = computeLightingMetrics(lumaGrid, boxes)
                    onResult(
                        FrameAnalysisResult(
                            targets = boxes,
                            isFaceDetection = true,
                            averageLuma = lighting.overallLuma,
                            timestampMs = timestamp,
                            lightingMetrics = lighting,
                        )
                    )
                    finishFrame(imageProxy)
                } else {
                    // Auto mode seamlessly falls back to salient subject/object tracking
                    runObjectDetection(
                        inputImage = inputImage,
                        uprightWidth = uprightWidth,
                        uprightHeight = uprightHeight,
                        isFrontCamera = isFrontCamera,
                        lumaGrid = lumaGrid,
                        timestamp = timestamp,
                        imageProxy = imageProxy,
                    )
                }
            }
            .addOnFailureListener {
                if (fallbackToObjects) {
                    runObjectDetection(
                        inputImage = inputImage,
                        uprightWidth = uprightWidth,
                        uprightHeight = uprightHeight,
                        isFrontCamera = isFrontCamera,
                        lumaGrid = lumaGrid,
                        timestamp = timestamp,
                        imageProxy = imageProxy,
                    )
                } else {
                    finishFrame(imageProxy)
                }
            }
    }

    private fun runObjectDetection(
        inputImage: InputImage,
        uprightWidth: Float,
        uprightHeight: Float,
        isFrontCamera: Boolean,
        lumaGrid: IntArray?,
        timestamp: Long,
        imageProxy: ImageProxy,
    ) {
        objectDetector.process(inputImage)
            .addOnSuccessListener { objects ->
                val boxes = objects.map { detected ->
                    val topLabel = detected.labels.maxByOrNull { it.confidence }?.text ?: "Subject"
                    normalizeRect(
                        rect = detected.boundingBox,
                        width = uprightWidth,
                        height = uprightHeight,
                        mirrorX = isFrontCamera,
                        label = topLabel,
                        isFace = false,
                    )
                }
                val lighting = computeLightingMetrics(lumaGrid, boxes)
                onResult(
                    FrameAnalysisResult(
                        targets = boxes,
                        isFaceDetection = false,
                        averageLuma = lighting.overallLuma,
                        timestampMs = timestamp,
                        lightingMetrics = lighting,
                    )
                )
            }
            .addOnCompleteListener {
                finishFrame(imageProxy)
            }
    }

    private fun finishFrame(imageProxy: ImageProxy) {
        imageProxy.close()
        isProcessing.set(false)
    }

    private fun normalizeRect(
        rect: Rect,
        width: Float,
        height: Float,
        mirrorX: Boolean,
        label: String?,
        isFace: Boolean,
    ): NormalizedBox {
        val rawLeft = (rect.left / width).coerceIn(0f, 1f)
        val rawRight = (rect.right / width).coerceIn(0f, 1f)
        val top = (rect.top / height).coerceIn(0f, 1f)
        val bottom = (rect.bottom / height).coerceIn(0f, 1f)

        val displayLeft = if (mirrorX) (1f - rawRight) else rawLeft
        val displayRight = if (mirrorX) (1f - rawLeft) else rawRight

        return NormalizedBox(
            left = minOf(displayLeft, displayRight),
            top = minOf(top, bottom),
            right = maxOf(displayLeft, displayRight),
            bottom = maxOf(top, bottom),
            label = label,
            isFace = isFace,
        )
    }

    /**
     * Samples a lightweight 16x16 upright display-oriented Y-plane grid from the camera frame.
     */
    private fun sampleUprightLumaGrid(
        imageProxy: ImageProxy,
        rotationDegrees: Int,
        mirrorX: Boolean,
    ): IntArray? {
        return runCatching {
            val yPlane = imageProxy.planes.firstOrNull() ?: return null
            val buffer = yPlane.buffer
            val limit = buffer.limit()
            val width = imageProxy.width
            val height = imageProxy.height
            if (limit <= 0 || width <= 1 || height <= 1) return null

            val rowStride = yPlane.rowStride
            val pixelStride = yPlane.pixelStride
            val grid = IntArray(LUMA_GRID_SIZE * LUMA_GRID_SIZE)

            for (gy in 0 until LUMA_GRID_SIZE) {
                val uy = (gy + 0.5f) / LUMA_GRID_SIZE
                for (gx in 0 until LUMA_GRID_SIZE) {
                    val ux = (gx + 0.5f) / LUMA_GRID_SIZE
                    val rx = if (mirrorX) 1f - ux else ux
                    val ry = uy

                    val (sx, sy) = when (rotationDegrees) {
                        90 -> ry to (1f - rx)
                        180 -> (1f - rx) to (1f - ry)
                        270 -> (1f - ry) to rx
                        else -> rx to ry
                    }

                    val px = (sx * (width - 1)).toInt().coerceIn(0, width - 1)
                    val py = (sy * (height - 1)).toInt().coerceIn(0, height - 1)
                    val index = py * rowStride + px * pixelStride
                    val luma = if (index in 0 until limit) {
                        buffer.get(index).toInt() and 0xFF
                    } else {
                        128
                    }
                    grid[gy * LUMA_GRID_SIZE + gx] = luma
                }
            }
            grid
        }.getOrNull()
    }

    /**
     * Computes subject, background, left/right asymmetry, and highlight-clipping metrics
     * from the upright 16x16 luminance grid.
     */
    private fun computeLightingMetrics(
        lumaGrid: IntArray?,
        targets: List<NormalizedBox>,
    ): LightingMetrics {
        if (lumaGrid == null || lumaGrid.size != LUMA_GRID_SIZE * LUMA_GRID_SIZE) {
            return LightingMetrics()
        }

        val hasSubject = targets.isNotEmpty()
        val subjectRegion = if (hasSubject) {
            var minL = 1f
            var minT = 1f
            var maxR = 0f
            var maxB = 0f
            for (box in targets) {
                minL = min(minL, box.left)
                minT = min(minT, box.top)
                maxR = max(maxR, box.right)
                maxB = max(maxB, box.bottom)
            }
            NormalizedBox(minL, minT, maxR, maxB)
        } else {
            // Default center-weighted portrait region when searching
            NormalizedBox(0.25f, 0.22f, 0.75f, 0.72f)
        }
        val subjectMidX = subjectRegion.centerX

        var overallSum = 0L
        var subjectSum = 0L
        var subjectCount = 0
        var bgSum = 0L
        var bgCount = 0
        var leftSum = 0L
        var leftCount = 0
        var rightSum = 0L
        var rightCount = 0
        var clippedCount = 0

        for (gy in 0 until LUMA_GRID_SIZE) {
            val uy = (gy + 0.5f) / LUMA_GRID_SIZE
            for (gx in 0 until LUMA_GRID_SIZE) {
                val ux = (gx + 0.5f) / LUMA_GRID_SIZE
                val luma = lumaGrid[gy * LUMA_GRID_SIZE + gx]
                overallSum += luma
                if (luma >= CLIPPED_LUMA_THRESHOLD) {
                    clippedCount++
                }

                val insideSubject = ux >= subjectRegion.left && ux <= subjectRegion.right &&
                    uy >= subjectRegion.top && uy <= subjectRegion.bottom
                if (insideSubject) {
                    subjectSum += luma
                    subjectCount++
                    if (ux < subjectMidX) {
                        leftSum += luma
                        leftCount++
                    } else {
                        rightSum += luma
                        rightCount++
                    }
                } else {
                    bgSum += luma
                    bgCount++
                }
            }
        }

        val totalCells = (LUMA_GRID_SIZE * LUMA_GRID_SIZE).toFloat()
        val overallAvg = overallSum / totalCells
        val subjectAvg = if (subjectCount > 0) subjectSum.toFloat() / subjectCount else overallAvg
        val bgAvg = if (bgCount > 0) bgSum.toFloat() / bgCount else overallAvg
        val leftAvg = if (leftCount > 0) leftSum.toFloat() / leftCount else subjectAvg
        val rightAvg = if (rightCount > 0) rightSum.toFloat() / rightCount else subjectAvg

        return LightingMetrics(
            overallLuma = overallAvg,
            subjectLuma = subjectAvg,
            backgroundLuma = bgAvg,
            leftSubjectLuma = leftAvg,
            rightSubjectLuma = rightAvg,
            clippedHighlightRatio = clippedCount / totalCells,
            hasSubjectBox = hasSubject,
        )
    }

    fun close() {
        runCatching { faceDetector.close() }
        runCatching { objectDetector.close() }
    }
}
