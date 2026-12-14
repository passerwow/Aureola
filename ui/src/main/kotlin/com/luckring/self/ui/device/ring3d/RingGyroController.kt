package com.luckring.self.ui.device.ring3d

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.lang.Math.toDegrees

/**
 * Drift-free relative phone gyroscope / rotation-vector controller.
 * Captures the phone's initial holding orientation as neutral zero and outputs smooth bounded
 * `(pitchDeg, yawDeg, rollDeg)` deltas so tilting/turning the phone rotates the 3D ring naturally.
 */
class RingGyroController(
    context: Context,
    private val onRotationChanged: (pitchDeg: Float, yawDeg: Float, rollDeg: Float) -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotVecSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private var hasReference = false
    private val refMatrix = FloatArray(9)
    private val curMatrix = FloatArray(9)
    private val angleChange = FloatArray(3)

    private var lastGyroNs = 0L
    private var gyroPitch = 0f
    private var gyroYaw = 0f
    private var gyroRoll = 0f

    fun start() {
        val sm = sensorManager ?: return
        hasReference = false
        lastGyroNs = 0L
        if (rotVecSensor != null) {
            sm.registerListener(this, rotVecSensor, SensorManager.SENSOR_DELAY_GAME)
        } else if (gyroSensor != null) {
            sm.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    fun recenter() {
        hasReference = false
        gyroPitch = 0f
        gyroYaw = 0f
        gyroRoll = 0f
        onRotationChanged(0f, 0f, 0f)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_ROTATION_VECTOR,
            -> {
                SensorManager.getRotationMatrixFromVector(curMatrix, event.values)
                if (!hasReference) {
                    curMatrix.copyInto(refMatrix)
                    hasReference = true
                    return
                }
                SensorManager.getAngleChange(angleChange, curMatrix, refMatrix)
                // angleChange: [0]=azimuth(Z), [1]=pitch(X), [2]=roll(Y)
                val yaw = toDegrees(angleChange[2].toDouble()).toFloat().coerceIn(-55f, 55f)
                val pitch = toDegrees(angleChange[1].toDouble()).toFloat().coerceIn(-42f, 42f)
                val roll = toDegrees(angleChange[0].toDouble()).toFloat().coerceIn(-25f, 25f)
                onRotationChanged(pitch, yaw, roll)
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (lastGyroNs != 0L) {
                    val dt = ((event.timestamp - lastGyroNs) * 1e-9f).coerceIn(0f, 0.1f)
                    gyroPitch = (gyroPitch + toDegrees((event.values[0] * dt).toDouble()).toFloat()).coerceIn(-42f, 42f)
                    gyroYaw = (gyroYaw + toDegrees((event.values[1] * dt).toDouble()).toFloat()).coerceIn(-55f, 55f)
                    gyroRoll = (gyroRoll + toDegrees((event.values[2] * dt).toDouble()).toFloat()).coerceIn(-25f, 25f)
                    onRotationChanged(gyroPitch, gyroYaw, gyroRoll)
                }
                lastGyroNs = event.timestamp
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
