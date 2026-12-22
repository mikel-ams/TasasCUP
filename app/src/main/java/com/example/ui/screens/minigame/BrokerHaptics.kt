package com.example.ui.screens.minigame

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback

internal enum class BrokerHapticEvent {
    TICK,
    CHART_SCRUB,
    BUY,
    SELL_WIN,
    SELL_LOSS,
    MISSION_COMPLETE,
    LEVEL_UP,
    SKILL_UNLOCK,
    SHIELD_SAVE,
    NEWS_ALERT,
    SAVE_OK,
    LOAD_OK,
    ERROR
}

internal class BrokerHapticsController(
    private val vibrator: Vibrator?,
    private val fallback: HapticFeedback,
    @Volatile var enabled: Boolean = true
) {
    private val hasHardware: Boolean
        get() = runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)

    private val hasAmplitude: Boolean
        get() = runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)

    fun trigger(event: BrokerHapticEvent) {
        if (!enabled) return
        val played = playHardware(event)
        if (!played) {
            playFallback(event)
        }
    }

    fun cancel() {
        runCatching { vibrator?.cancel() }
    }

    private fun playHardware(event: BrokerHapticEvent): Boolean {
        val vib = vibrator ?: return false
        if (!hasHardware) return false
        return runCatching {
            val effect = createEffect(vib, event) ?: return false
            vib.vibrate(effect)
            true
        }.getOrDefault(false)
    }

    private fun createEffect(vib: Vibrator, event: BrokerHapticEvent): VibrationEffect? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val composed = createCompositionIfSupported(vib, event)
            if (composed != null) return composed
        }
        return if (hasAmplitude) {
            when (event) {
                BrokerHapticEvent.TICK ->
                    VibrationEffect.createOneShot(14L, 95)
                BrokerHapticEvent.CHART_SCRUB ->
                    VibrationEffect.createOneShot(10L, 58)
                BrokerHapticEvent.BUY ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 20L, 34L, 34L),
                        intArrayOf(0, 145, 0, 225),
                        -1
                    )
                BrokerHapticEvent.SELL_WIN ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 26L, 36L, 32L, 32L, 62L),
                        intArrayOf(0, 140, 0, 205, 0, 255),
                        -1
                    )
                BrokerHapticEvent.SELL_LOSS ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 48L, 38L, 66L),
                        intArrayOf(0, 190, 0, 105),
                        -1
                    )
                BrokerHapticEvent.MISSION_COMPLETE ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 28L, 42L, 38L, 42L, 84L),
                        intArrayOf(0, 150, 0, 215, 0, 255),
                        -1
                    )
                BrokerHapticEvent.LEVEL_UP ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 32L, 36L, 36L, 36L, 46L, 40L, 110L),
                        intArrayOf(0, 130, 0, 185, 0, 230, 0, 255),
                        -1
                    )
                BrokerHapticEvent.SKILL_UNLOCK ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 24L, 36L, 64L),
                        intArrayOf(0, 155, 0, 255),
                        -1
                    )
                BrokerHapticEvent.SHIELD_SAVE ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 40L, 50L, 40L),
                        intArrayOf(0, 220, 0, 180),
                        -1
                    )
                BrokerHapticEvent.NEWS_ALERT ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 18L, 48L, 22L),
                        intArrayOf(0, 110, 0, 135),
                        -1
                    )
                BrokerHapticEvent.SAVE_OK ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 20L, 30L, 28L),
                        intArrayOf(0, 115, 0, 185),
                        -1
                    )
                BrokerHapticEvent.LOAD_OK ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 26L, 30L, 22L),
                        intArrayOf(0, 185, 0, 120),
                        -1
                    )
                BrokerHapticEvent.ERROR ->
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 42L, 44L, 42L),
                        intArrayOf(0, 210, 0, 210),
                        -1
                    )
            }
        } else {
            val ms = when (event) {
                BrokerHapticEvent.TICK -> 16L
                BrokerHapticEvent.CHART_SCRUB -> 12L
                BrokerHapticEvent.BUY -> 38L
                BrokerHapticEvent.SELL_WIN -> 65L
                BrokerHapticEvent.SELL_LOSS -> 55L
                BrokerHapticEvent.MISSION_COMPLETE -> 85L
                BrokerHapticEvent.LEVEL_UP -> 120L
                BrokerHapticEvent.SKILL_UNLOCK -> 70L
                BrokerHapticEvent.SHIELD_SAVE -> 60L
                BrokerHapticEvent.NEWS_ALERT -> 28L
                BrokerHapticEvent.SAVE_OK -> 34L
                BrokerHapticEvent.LOAD_OK -> 34L
                BrokerHapticEvent.ERROR -> 90L
            }
            VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
        }
    }

    private fun createCompositionIfSupported(vib: Vibrator, event: BrokerHapticEvent): VibrationEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val comp = VibrationEffect.startComposition()
        val primitives: List<Pair<Int, Float>> = when (event) {
            BrokerHapticEvent.TICK -> listOf(
                VibrationEffect.Composition.PRIMITIVE_TICK to 0.45f
            )
            BrokerHapticEvent.CHART_SCRUB -> listOf(
                VibrationEffect.Composition.PRIMITIVE_TICK to 0.25f
            )
            BrokerHapticEvent.BUY -> listOf(
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.58f,
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.92f
            )
            BrokerHapticEvent.SELL_WIN -> listOf(
                VibrationEffect.Composition.PRIMITIVE_TICK to 0.55f,
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.80f,
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE to 1.0f
            )
            BrokerHapticEvent.SELL_LOSS -> {
                val endPrim = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    VibrationEffect.Composition.PRIMITIVE_THUD
                } else {
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                }
                listOf(
                    VibrationEffect.Composition.PRIMITIVE_SLOW_RISE to 0.50f,
                    endPrim to 0.85f
                )
            }
            BrokerHapticEvent.MISSION_COMPLETE -> listOf(
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.65f,
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE to 0.85f,
                VibrationEffect.Composition.PRIMITIVE_CLICK to 1.0f
            )
            BrokerHapticEvent.LEVEL_UP -> return null // Use rich fanfare waveform
            BrokerHapticEvent.SKILL_UNLOCK -> listOf(
                VibrationEffect.Composition.PRIMITIVE_TICK to 0.60f,
                VibrationEffect.Composition.PRIMITIVE_QUICK_RISE to 0.95f
            )
            BrokerHapticEvent.SHIELD_SAVE -> listOf(
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.95f,
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.72f
            )
            BrokerHapticEvent.NEWS_ALERT -> listOf(
                VibrationEffect.Composition.PRIMITIVE_TICK to 0.40f,
                VibrationEffect.Composition.PRIMITIVE_TICK to 0.55f
            )
            BrokerHapticEvent.SAVE_OK -> listOf(
                VibrationEffect.Composition.PRIMITIVE_TICK to 0.42f,
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.72f
            )
            BrokerHapticEvent.LOAD_OK -> listOf(
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.68f,
                VibrationEffect.Composition.PRIMITIVE_TICK to 0.45f
            )
            BrokerHapticEvent.ERROR -> listOf(
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.95f,
                VibrationEffect.Composition.PRIMITIVE_CLICK to 0.95f
            )
        }
        val supported = runCatching {
            when (event) {
                BrokerHapticEvent.TICK,
                BrokerHapticEvent.CHART_SCRUB,
                BrokerHapticEvent.NEWS_ALERT ->
                    vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)
                BrokerHapticEvent.BUY,
                BrokerHapticEvent.SHIELD_SAVE,
                BrokerHapticEvent.ERROR ->
                    vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
                BrokerHapticEvent.SELL_WIN,
                BrokerHapticEvent.MISSION_COMPLETE,
                BrokerHapticEvent.SKILL_UNLOCK ->
                    vib.areAllPrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
                    )
                BrokerHapticEvent.SELL_LOSS ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        vib.areAllPrimitivesSupported(
                            VibrationEffect.Composition.PRIMITIVE_SLOW_RISE,
                            VibrationEffect.Composition.PRIMITIVE_THUD
                        )
                    } else {
                        vib.areAllPrimitivesSupported(
                            VibrationEffect.Composition.PRIMITIVE_SLOW_RISE,
                            VibrationEffect.Composition.PRIMITIVE_CLICK
                        )
                    }
                BrokerHapticEvent.SAVE_OK,
                BrokerHapticEvent.LOAD_OK ->
                    vib.areAllPrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_CLICK
                    )
                BrokerHapticEvent.LEVEL_UP -> false
            }
        }.getOrDefault(false)
        if (!supported) return null
        primitives.forEachIndexed { idx, (prim, scale) ->
            val delayMs = if (idx == 0) 0 else when (event) {
                BrokerHapticEvent.SELL_WIN -> 42
                BrokerHapticEvent.MISSION_COMPLETE -> 54
                BrokerHapticEvent.NEWS_ALERT -> 64
                BrokerHapticEvent.ERROR -> 58
                else -> 36
            }
            comp.addPrimitive(prim, scale.coerceIn(0f, 1f), delayMs)
        }
        return comp.compose()
    }

    private fun playFallback(event: BrokerHapticEvent) {
        val type = when (event) {
            BrokerHapticEvent.TICK,
            BrokerHapticEvent.CHART_SCRUB,
            BrokerHapticEvent.NEWS_ALERT -> HapticFeedbackType.TextHandleMove
            BrokerHapticEvent.BUY,
            BrokerHapticEvent.SELL_WIN,
            BrokerHapticEvent.SELL_LOSS,
            BrokerHapticEvent.MISSION_COMPLETE,
            BrokerHapticEvent.LEVEL_UP,
            BrokerHapticEvent.SKILL_UNLOCK,
            BrokerHapticEvent.SHIELD_SAVE,
            BrokerHapticEvent.SAVE_OK,
            BrokerHapticEvent.LOAD_OK,
            BrokerHapticEvent.ERROR -> HapticFeedbackType.LongPress
        }
        runCatching { fallback.performHapticFeedback(type) }
    }
}

@Composable
internal fun rememberBrokerHaptics(enabled: Boolean): BrokerHapticsController {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val controller = remember(context, haptic) {
        val vibrator = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
        BrokerHapticsController(vibrator = vibrator, fallback = haptic, enabled = enabled)
    }
    controller.enabled = enabled
    DisposableEffect(controller) {
        onDispose { controller.cancel() }
    }
    return controller
}
