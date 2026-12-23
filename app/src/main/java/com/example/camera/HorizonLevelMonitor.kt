package com.example.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Monitors device roll angle relative to the current display rotation using
 * DisplayManager so Guided Frame can show a live horizon level bar and warn
 * when photos are noticeably tilted.
 */
class HorizonLevelMonitor(
    context: Context,
    private val onTiltDegreesChanged: (Float) -> Unit,
) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)

    private var smoothedTilt = 0f
    private var isStarted = false

    fun start() {
        if (isStarted || accelerometer == null) return
        sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
        isStarted = true
    }

    fun stop() {
        if (!isStarted) return
        sensorManager?.unregisterListener(this)
        isStarted = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]

        // When holding phone nearly flat for top-down shots, skip horizon roll warning
        if (abs(az) > 8.2f) {
            smoothedTilt *= 0.8f
            onTiltDegreesChanged(smoothedTilt)
            return
        }

        val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val (remappedX, remappedY) = when (rotation) {
            Surface.ROTATION_90 -> -ay to ax
            Surface.ROTATION_180 -> -ax to -ay
            Surface.ROTATION_270 -> ay to -ax
            else -> ax to ay
        }

        val rawRollRadians = atan2(remappedX.toDouble(), remappedY.toDouble())
        val rawDegrees = Math.toDegrees(rawRollRadians).toFloat().coerceIn(-45f, 45f)
        smoothedTilt = smoothedTilt * 0.78f + rawDegrees * 0.22f
        onTiltDegreesChanged(smoothedTilt)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
