package com.example.tether.util

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

/**
 * Utility class using device rotation sensors (Rotation Vector or Accelerometer + Magnetometer)
 * to calculate the device's live compass azimuth (heading relative to magnetic/true north in degrees 0°..360°).
 */
class CompassHelper(
    context: Context,
    private val onAzimuthChanged: (Float) -> Unit
) : SensorEventListener {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val rotationVectorSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometerSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometerSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val rotationMatrix = FloatArray(9)
    private val orientationValues = FloatArray(3)

    private var gravityValues: FloatArray? = null
    private var geomagneticValues: FloatArray? = null

    private var currentAzimuth = 0f

    fun start() {
        if (rotationVectorSensor != null) {
            sensorManager.registerListener(
                this,
                rotationVectorSensor,
                SensorManager.SENSOR_DELAY_UI
            )
        } else {
            accelerometerSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
            magnetometerSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        var newAzimuth: Float? = null

        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationValues)
                newAzimuth = (Math.toDegrees(orientationValues[0].toDouble()).toFloat() + 360) % 360
            }
            Sensor.TYPE_ACCELEROMETER -> gravityValues = event.values.clone()
            Sensor.TYPE_MAGNETIC_FIELD -> geomagneticValues = event.values.clone()
        }

        if (newAzimuth == null && gravityValues != null && geomagneticValues != null) {
            if (SensorManager.getRotationMatrix(rotationMatrix, null, gravityValues, geomagneticValues)) {
                SensorManager.getOrientation(rotationMatrix, orientationValues)
                newAzimuth = (Math.toDegrees(orientationValues[0].toDouble()).toFloat() + 360) % 360
            }
        }

        newAzimuth?.let { raw ->
            val smoothed = smoothAzimuth(currentAzimuth, raw)
            if (abs(smoothed - currentAzimuth) >= 1.0f) {
                currentAzimuth = smoothed
                onAzimuthChanged(currentAzimuth)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun smoothAzimuth(current: Float, target: Float): Float {
        var diff = target - current
        while (diff < -180) diff += 360
        while (diff > 180) diff -= 360
        return (current + diff * SMOOTHING_FACTOR + 360) % 360
    }

    companion object {
        private const val SMOOTHING_FACTOR = 0.25f

        /**
         * Converts bearing in degrees (0°..360°) to cardinal direction string (N, NE, E, SE, S, SW, W, NW).
         */
        fun getCardinalDirection(bearingDegrees: Float): String {
            val directions = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
            val index = (((bearingDegrees % 360 + 360) % 360 + 22.5) / 45.0).toInt() % 8
            return directions[index]
        }
    }
}
