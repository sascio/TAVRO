package com.tavro.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSOperationQueue
import kotlin.math.atan2
import kotlin.math.sqrt

/** CoreMotion device-motion gravity -> pitch/roll radians (same sign
 *  convention as the Android accelerometer actual). */
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberPlatformTilt(): TiltState {
    var tilt by remember { mutableStateOf(TiltState()) }
    DisposableEffect(Unit) {
        val manager = CMMotionManager()
        if (manager.isDeviceMotionAvailable()) {
            manager.deviceMotionUpdateInterval = 1.0 / 30.0
            manager.startDeviceMotionUpdatesToQueue(NSOperationQueue.mainQueue) { motion, _ ->
                val g = motion?.gravity ?: return@startDeviceMotionUpdatesToQueue
                g.useContents {
                    tilt = TiltState(
                        pitchRad = atan2(y, sqrt(x * x + z * z)).toFloat(),
                        rollRad = atan2(-x, -z).toFloat(),
                    )
                }
            }
        }
        onDispose { manager.stopDeviceMotionUpdates() }
    }
    return tilt
}
