package com.example.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Display
import android.view.Surface
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.LocalReduceMotion
import com.example.util.SnowSeasonPolicy
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val SNOWFLAKE_DRAWABLES = intArrayOf(
    R.drawable.snowflake_01,
    R.drawable.snowflake_02,
    R.drawable.snowflake_03,
    R.drawable.snowflake_04,
    R.drawable.snowflake_05,
    R.drawable.snowflake_06,
    R.drawable.snowflake_07,
    R.drawable.snowflake_08
)

private const val FLAKE_COUNT = 26
private const val GRAVITY_MS2 = 9.81f
private const val MAX_FRAME_DT_SECONDS = 0.05f
private const val TILT_LOW_PASS_ALPHA = 0.14f
private const val TILT_DEAD_ZONE = 0.04f

private class SnowflakeParticle(
    val spriteIndex: Int,
    var xNorm: Float,
    var yNorm: Float,
    val sizeDp: Float,
    val speedDpPerSec: Float,
    val swayAmplitudeDp: Float,
    val swayFrequencyHz: Float,
    val swayPhaseRad: Float,
    var rotationDeg: Float,
    val rotationSpeedDegPerSec: Float,
    val depthFactor: Float,
    val baseAlphaDark: Float,
    val baseAlphaLight: Float
)

private fun createInitialFlakes(): List<SnowflakeParticle> {
    val rng = Random(20261220)
    val sizes = FloatArray(FLAKE_COUNT) { idx ->
        // Cada copo tiene un tamaño único y pequeño distribuido entre 10.dp y 23.dp
        val step = (23f - 10f) / (FLAKE_COUNT - 1).coerceAtLeast(1)
        10f + idx * step
    }.also { arr ->
        // Mezcla determinista para evitar que los tamaños queden ordenados por posición
        for (i in arr.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = arr[i]
            arr[i] = arr[j]
            arr[j] = tmp
        }
    }

    return List(FLAKE_COUNT) { idx ->
        val sizeDp = sizes[idx]
        val depth = ((sizeDp - 10f) / 13f).coerceIn(0f, 1f)
        val spriteIdx = idx % SNOWFLAKE_DRAWABLES.size
        val dir = if (idx % 2 == 0) 1f else -1f
        SnowflakeParticle(
            spriteIndex = spriteIdx,
            xNorm = rng.nextFloat(),
            yNorm = -0.1f + rng.nextFloat() * 1.15f,
            sizeDp = sizeDp,
            // Velocidad suave y ligeramente proporcional al tamaño (sensación de profundidad)
            speedDpPerSec = 22f + depth * 28f + rng.nextFloat() * 8f,
            swayAmplitudeDp = 6f + depth * 12f + rng.nextFloat() * 5f,
            swayFrequencyHz = 0.16f + rng.nextFloat() * 0.22f,
            swayPhaseRad = rng.nextFloat() * (2f * PI.toFloat()),
            rotationDeg = rng.nextFloat() * 360f,
            rotationSpeedDegPerSec = dir * (6f + rng.nextFloat() * 16f),
            depthFactor = 0.55f + depth * 0.65f,
            baseAlphaDark = 0.34f + depth * 0.30f,
            baseAlphaLight = 0.48f + depth * 0.30f
        )
    }
}

@Composable
fun SnowfallOverlay(
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentDate by remember { mutableStateOf(SnowSeasonPolicy.currentCubaDate()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentDate = SnowSeasonPolicy.currentCubaDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldRender = !reduceMotion && SnowSeasonPolicy.shouldShowSnowfall(currentDate, enabled)
    if (!shouldRender) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // En tema claro aplicamos un tinte celeste sutil conservando relieve y transparencia
    val lightTintFilter = remember {
        ColorFilter.tint(Color(0xFF7BBCE6), BlendMode.Modulate)
    }
    val activeFilter = if (isDarkSurface) null else lightTintFilter

    val sprites = remember(context) {
        val resources = context.resources
        SNOWFLAKE_DRAWABLES.map { resId ->
            ImageBitmap.imageResource(res = resources, id = resId)
        }
    }
    val flakes = remember { createInitialFlakes() }
    var elapsedSeconds by remember { mutableFloatStateOf(0f) }
    var frameTick by remember { mutableFloatStateOf(0f) }

    // Inclinación horizontal suavizada desde el acelerómetro (-1 = izquierda, +1 = derecha)
    var smoothedTiltX by remember { mutableFloatStateOf(0f) }
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner, context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var targetTilt = 0f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX = event.values.getOrNull(0) ?: return
                val rawY = event.values.getOrNull(1) ?: return
                val rotation = currentDisplayRotation(context)
                val horizontalAccel = when (rotation) {
                    Surface.ROTATION_90 -> -rawY
                    Surface.ROTATION_180 -> -rawX
                    Surface.ROTATION_270 -> rawY
                    else -> rawX
                }
                // Inclinar el teléfono a la derecha produce aceleración negativa en X
                val normalized = (-horizontalAccel / GRAVITY_MS2).coerceIn(-1f, 1f)
                targetTilt = if (kotlin.math.abs(normalized) < TILT_DEAD_ZONE) 0f else normalized
                smoothedTiltX += (targetTilt - smoothedTiltX) * TILT_LOW_PASS_ALPHA
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun registerIfActive() {
            if (isResumed && sensorManager != null && accelerometer != null) {
                sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isResumed = true
                    registerIfActive()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isResumed = false
                    sensorManager?.unregisterListener(listener)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        registerIfActive()

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sensorManager?.unregisterListener(listener)
        }
    }

    val maxTiltDriftPxPerSec = with(density) { 58.dp.toPx() }
    var viewportWidthPx by remember { mutableFloatStateOf(1f) }
    var viewportHeightPx by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, MAX_FRAME_DT_SECONDS)
                }
                lastNanos = nowNanos
                elapsedSeconds += dt

                val w = viewportWidthPx.coerceAtLeast(1f)
                val h = viewportHeightPx.coerceAtLeast(1f)
                val tilt = smoothedTiltX

                for (flake in flakes) {
                    val speedPx = with(density) { flake.speedDpPerSec.dp.toPx() }
                    flake.yNorm += (speedPx * dt) / h

                    val tiltShiftNorm = (tilt * maxTiltDriftPxPerSec * flake.depthFactor * dt) / w
                    flake.xNorm += tiltShiftNorm

                    // Envoltura suave lateral para que siempre haya copos al inclinar el teléfono
                    if (flake.xNorm < -0.08f) {
                        flake.xNorm += 1.16f
                    } else if (flake.xNorm > 1.08f) {
                        flake.xNorm -= 1.16f
                    }

                    if (flake.yNorm > 1.08f) {
                        flake.yNorm = -0.08f
                    }

                    flake.rotationDeg = (flake.rotationDeg + flake.rotationSpeedDegPerSec * dt) % 360f
                }
                frameTick = elapsedSeconds
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        viewportWidthPx = size.width
        viewportHeightPx = size.height
        // Lee frameTick para redibujar sin recomponer el árbol Compose
        val t = frameTick

        for (flake in flakes) {
            val sizePx = flake.sizeDp.dp.toPx()
            val halfPx = sizePx / 2f
            val swayPx = sin(t * flake.swayFrequencyHz * 2f * PI.toFloat() + flake.swayPhaseRad) *
                flake.swayAmplitudeDp.dp.toPx()
            val cx = flake.xNorm * size.width + swayPx
            val cy = flake.yNorm * size.height
            val drawSize = sizePx.roundToInt().coerceAtLeast(1)
            val topLeft = IntOffset((cx - halfPx).roundToInt(), (cy - halfPx).roundToInt())
            val alpha = if (isDarkSurface) flake.baseAlphaDark else flake.baseAlphaLight

            rotate(
                degrees = flake.rotationDeg,
                pivot = androidx.compose.ui.geometry.Offset(cx, cy)
            ) {
                drawImage(
                    image = sprites[flake.spriteIndex],
                    dstOffset = topLeft,
                    dstSize = IntSize(drawSize, drawSize),
                    alpha = alpha,
                    colorFilter = activeFilter
                )
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun currentDisplayRotation(context: Context): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val display: Display? = runCatching { context.display }.getOrNull()
        display?.rotation ?: Surface.ROTATION_0
    } else {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
    }
}
