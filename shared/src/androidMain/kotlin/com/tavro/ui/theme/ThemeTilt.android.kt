package com.tavro.ui.theme

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlin.math.atan2
import kotlin.math.sqrt

/** Accelerometer gravity vector -> pitch/roll radians, low-pass filtered
 *  so the glass specular highlight does not jitter. */
@Composable
actual fun rememberPlatformTilt(): TiltState {
    val context = LocalContext.current
    var tilt by remember { mutableStateOf(TiltState()) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var gx = 0f; var gy = 0f; var gz = 9.81f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val a = 0.15f
                gx += a * (event.values[0] - gx)
                gy += a * (event.values[1] - gy)
                gz += a * (event.values[2] - gz)
                tilt = TiltState(
                    pitchRad = atan2(-gy, sqrt(gx * gx + gz * gz)),
                    rollRad = atan2(gx, gz),
                )
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (manager != null && sensor != null) {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { manager?.unregisterListener(listener) }
    }
    return tilt
}
