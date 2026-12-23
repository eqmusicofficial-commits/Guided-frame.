package com.example.camera

import android.graphics.Rect
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.model.FrameAnalysisResult
import com.example.model.FramingMode
import com.example.model.NormalizedBox
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Real-time on-device CameraX analyzer powered by bundled ML Kit Face Detection
 * and Object Detection. Works offline on any Android device with no Pixel hardware dependency.
 */
class GuidedFrameAnalyzer(
    private val modeProvider: () -> FramingMode,
    private val isFrontCameraProvider: () -> Boolean,
    private val onResult: (FrameAnalysisResult) -> Unit,
) : ImageAnalysis.Analyzer {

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

        val averageLuma = estimateAverageLuma(imageProxy)
        val isFront = isFrontCameraProvider()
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
                    averageLuma = averageLuma,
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
                    averageLuma = averageLuma,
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
                    averageLuma = averageLuma,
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
        averageLuma: Float,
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
                    onResult(
                        FrameAnalysisResult(
                            targets = boxes,
                            isFaceDetection = true,
                            averageLuma = averageLuma,
                            timestampMs = timestamp,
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
                        averageLuma = averageLuma,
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
                        averageLuma = averageLuma,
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
        averageLuma: Float,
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
                onResult(
                    FrameAnalysisResult(
                        targets = boxes,
                        isFaceDetection = false,
                        averageLuma = averageLuma,
                        timestampMs = timestamp,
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

    private fun estimateAverageLuma(imageProxy: ImageProxy): Float {
        return runCatching {
            val yPlane = imageProxy.planes.firstOrNull() ?: return 128f
            val buffer = yPlane.buffer
            val limit = buffer.limit()
            if (limit <= 0) return 128f
            val step = (limit / 256).coerceAtLeast(16)
            var sum = 0L
            var count = 0
            var index = 0
            while (index < limit) {
                sum += (buffer.get(index).toInt() and 0xFF)
                count++
                index += step
            }
            if (count > 0) sum.toFloat() / count.toFloat() else 128f
        }.getOrDefault(128f)
    }

    fun close() {
        runCatching { faceDetector.close() }
        runCatching { objectDetector.close() }
    }
}
