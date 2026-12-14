package com.luckring.self.ui.device.ring3d

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Interactive high-precision 3D SmartRing hero display.
 * - Default resting pose: 3/4 low-angle hero shot (`BASE_PITCH_DEG = -18`, `BASE_YAW_DEG = 28`).
 * - Rotates fluidly with the phone's gyroscope / rotation vector sensor.
 * - Supports finger drag for 360-degree inspection and double-tap to recenter to hero pose.
 */
@Composable
fun Ring3DHeroView(
    connected: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val rendererRef = remember { mutableStateOf<Ring3DRenderer?>(null) }
    val gyroPitch = remember { mutableFloatStateOf(0f) }
    val gyroYaw = remember { mutableFloatStateOf(0f) }
    val gyroRoll = remember { mutableFloatStateOf(0f) }
    val dragPitch = remember { mutableFloatStateOf(0f) }
    val dragYaw = remember { mutableFloatStateOf(0f) }

    fun pushOrientation() {
        rendererRef.value?.setTargetOrientation(
            pitchDeg = (Ring3DRenderer.BASE_PITCH_DEG + gyroPitch.floatValue + dragPitch.floatValue).coerceIn(-85f, 85f),
            yawDeg = Ring3DRenderer.BASE_YAW_DEG + gyroYaw.floatValue + dragYaw.floatValue,
            rollDeg = Ring3DRenderer.BASE_ROLL_DEG + gyroRoll.floatValue,
        )
    }

    val gyroController = remember(context) {
        RingGyroController(context) { p, y, r ->
            gyroPitch.floatValue = p
            gyroYaw.floatValue = y
            gyroRoll.floatValue = r
            pushOrientation()
        }
    }

    LaunchedEffect(connected) {
        rendererRef.value?.setLedActive(connected)
    }

    DisposableEffect(lifecycleOwner, gyroController) {
        gyroController.start()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    gyroController.start()
                    rendererRef.value?.setPaused(false)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    gyroController.stop()
                    rendererRef.value?.setPaused(true)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            gyroController.stop()
            rendererRef.value?.shutdown()
            rendererRef.value = null
        }
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragYaw.floatValue += dragAmount.x * 0.45f
                    dragPitch.floatValue = (dragPitch.floatValue + dragAmount.y * 0.35f).coerceIn(-65f, 65f)
                    pushOrientation()
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        dragPitch.floatValue = 0f
                        dragYaw.floatValue = 0f
                        gyroController.recenter()
                        pushOrientation()
                    },
                )
            },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, w: Int, h: Int) {
                            rendererRef.value?.shutdown()
                            val r = Ring3DRenderer(surface, w, h).apply {
                                setLedActive(connected)
                            }
                            rendererRef.value = r
                            pushOrientation()
                            r.start()
                        }

                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, w: Int, h: Int) {
                            rendererRef.value?.setViewport(w, h)
                        }

                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            rendererRef.value?.shutdown()
                            rendererRef.value = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                    }
                }
            },
        )
    }
}
