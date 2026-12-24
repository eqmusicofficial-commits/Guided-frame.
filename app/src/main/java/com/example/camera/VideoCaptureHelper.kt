package com.example.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object VideoCaptureHelper {

    @SuppressLint("MissingPermission")
    fun startRecording(
        context: Context,
        videoCapture: VideoCapture<Recorder>,
        recordAudio: Boolean,
        onStarted: () -> Unit,
        onPaused: () -> Unit,
        onResumed: () -> Unit,
        onDurationUpdated: (Long) -> Unit,
        onSaved: (Uri, Long) -> Unit,
        onError: (Throwable) -> Unit,
    ): Recording {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "GuidedFrame_$timestamp.mp4"

        var fallbackFile: File? = null
        val pendingRecording = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/GuidedFrame",
                )
            }
            val mediaStoreOutput = MediaStoreOutputOptions.Builder(
                context.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            )
                .setContentValues(contentValues)
                .build()
            videoCapture.output.prepareRecording(context, mediaStoreOutput)
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
                "GuidedFrame",
            ).apply { mkdirs() }
            val file = File(dir, fileName)
            fallbackFile = file
            val fileOutput = FileOutputOptions.Builder(file).build()
            videoCapture.output.prepareRecording(context, fileOutput)
        }

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        val configuredPending = if (recordAudio && hasAudioPermission) {
            pendingRecording.withAudioEnabled()
        } else {
            pendingRecording
        }

        return configuredPending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStarted()
                is VideoRecordEvent.Pause -> onPaused()
                is VideoRecordEvent.Resume -> onResumed()
                is VideoRecordEvent.Status -> {
                    val durationMs = TimeUnit.NANOSECONDS.toMillis(
                        event.recordingStats.recordedDurationNanos
                    )
                    onDurationUpdated(durationMs)
                }
                is VideoRecordEvent.Finalize -> {
                    val durationMs = TimeUnit.NANOSECONDS.toMillis(
                        event.recordingStats.recordedDurationNanos
                    )
                    if (!event.hasError()) {
                        val savedUri = event.outputResults.outputUri
                            .takeUnless { it == Uri.EMPTY }
                            ?: fallbackFile?.let { file ->
                                FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                            }
                        if (savedUri != null) {
                            onSaved(savedUri, durationMs)
                        } else {
                            onError(IllegalStateException("Saved video URI unavailable"))
                        }
                    } else {
                        val cause = event.cause
                            ?: IllegalStateException("Video recording failed (${event.error})")
                        onError(cause)
                    }
                }
            }
        }
    }

    fun loadVideoThumbnail(context: Context, uri: Uri): Bitmap? {
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
    }

    fun shareVideo(context: Context, uri: Uri) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, null)
        context.startActivity(chooser)
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun formatSpokenDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(1L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return when {
            minutes == 0L -> if (seconds == 1L) "1 second" else "$seconds seconds"
            seconds == 0L -> if (minutes == 1L) "1 minute" else "$minutes minutes"
            else -> "$minutes minute ${if (seconds == 1L) "1 second" else "$seconds seconds"}"
        }
    }
}
