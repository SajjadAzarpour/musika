package ir.musika.app.ui

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class DecorationBudget(val enabled: Boolean = true, val durationScale: Float = 1f)
internal val LocalDecorationBudget = staticCompositionLocalOf { DecorationBudget() }
internal val LocalDecorationVisible = compositionLocalOf { true }

/** One policy observer for the app, not one observer per particle/button. */
@Composable
internal fun LightMotionHost(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    val lowRam = remember(context) { context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }
    var budget by remember { mutableStateOf(DecorationBudget(enabled = false)) }
    DisposableEffect(context, owner) {
        fun update() {
            val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            budget = DecorationBudget(
                enabled = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    !lowRam && power?.isPowerSaveMode != true && scale > 0f,
                durationScale = scale.coerceIn(0f, 2f),
            )
        }
        val lifecycleObserver = LifecycleEventObserver { _, _ -> update() }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = update()
        }
        val settingObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = update()
        }
        owner.lifecycle.addObserver(lifecycleObserver)
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        context.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, settingObserver)
        update()
        onDispose {
            owner.lifecycle.removeObserver(lifecycleObserver)
            context.unregisterReceiver(receiver)
            context.contentResolver.unregisterContentObserver(settingObserver)
        }
    }
    CompositionLocalProvider(LocalDecorationBudget provides budget, content = content)
}

internal enum class ParticleStyle { DRIFT, ORBIT, BURST }

@Composable
internal fun pressMotion(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val allowed = LocalDecorationBudget.current.enabled && LocalDecorationVisible.current
    val scale = animateFloatAsState(if (pressed && allowed) 0.97f else 1f, tween(if (allowed) 110 else 0), label = "tile-press")
    return Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Changes only on a successful false -> true state transition, never on initial display. */
@Composable
internal fun rememberSuccessPulse(success: Boolean): Int? {
    var previous by remember { mutableStateOf(success) }
    var pulse by remember { mutableIntStateOf(0) }
    val allowed = LocalDecorationBudget.current.enabled && LocalDecorationVisible.current
    LaunchedEffect(success) {
        if (success && !previous && allowed) pulse++
        previous = success
    }
    return pulse.takeIf { success && it > 0 }
}

/**
 * Eight cached vector particles, at most 20 draw updates/s for a finite event.
 * State is read in the draw phase only; no screen recomposition, textures, blur,
 * audio access, timers after completion, or particle emitter per list row.
 */
@Composable
internal fun ParticleAccent(
    trigger: Any?, modifier: Modifier = Modifier, color: Color = Accent,
    style: ParticleStyle = ParticleStyle.DRIFT, durationMs: Int = 1800,
): State<Float> {
    val budget = LocalDecorationBudget.current
    val visible = LocalDecorationVisible.current
    val view = LocalView.current
    var inViewport by remember { mutableStateOf(false) }
    var consumed by remember(trigger) { mutableStateOf(false) }
    val progress = remember(trigger) { mutableFloatStateOf(1f) }
    val run = trigger != null && budget.enabled && visible && inViewport
    LaunchedEffect(trigger, run, budget.durationScale) {
        if (!run) { progress.floatValue = 1f; return@LaunchedEffect }
        if (consumed) { progress.floatValue = 1f; return@LaunchedEffect }
        consumed = true
        val duration = (durationMs.coerceIn(500, 2400) * budget.durationScale).toLong().coerceAtLeast(1)
        val start = SystemClock.uptimeMillis()
        progress.floatValue = 0f
        while (progress.floatValue < 1f) {
            delay(50L)
            progress.floatValue = ((SystemClock.uptimeMillis() - start).toFloat() / duration).coerceIn(0f, 1f)
        }
    }
    Spacer(modifier.onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        inViewport = bounds.width > 0f && bounds.height > 0f && bounds.bottom > 0f && bounds.top < view.height &&
            bounds.right > 0f && bounds.left < view.width
    }.clearAndSetSemantics {}.drawWithCache {
        val directions = Array(8) { index ->
            val angle = index * PI * 2 / 8 + 0.18
            Offset(cos(angle).toFloat(), sin(angle).toFloat())
        }
        val radii = FloatArray(8) { (1.2f + (it % 3) * 0.55f).dp.toPx() }
        val ringStroke = Stroke(1.dp.toPx())
        onDrawBehind {
            val p = progress.floatValue
            if (p < 1f && run) {
                val fade = sin(PI * p).toFloat().coerceIn(0f, 1f)
                when (style) {
                    ParticleStyle.DRIFT -> repeat(8) { index ->
                        val x = size.width * (0.09f + ((index * 37) % 83) / 100f + directions[index].x * p * 0.04f)
                        val y = size.height * (0.85f - p * 0.65f + (index % 3) * 0.045f)
                        val point = Offset(x, y)
                        drawCircle(color, radii[index], point, alpha = fade * 0.48f)
                        if (index % 4 == 0) {
                            val arm = radii[index] * 2.2f
                            drawLine(color, point - Offset(arm, 0f), point + Offset(arm, 0f), ringStroke.width, alpha = fade * 0.3f)
                            drawLine(color, point - Offset(0f, arm), point + Offset(0f, arm), ringStroke.width, alpha = fade * 0.3f)
                        }
                    }
                    ParticleStyle.ORBIT -> rotate(p * 140f) {
                        repeat(8) { index ->
                            val point = center + directions[index] * (size.minDimension * (0.37f + index % 2 * 0.055f))
                            drawCircle(color, radii[index], point, alpha = fade * 0.75f)
                        }
                        drawArc(color, -30f, 75f, false, alpha = fade * 0.25f, style = ringStroke)
                    }
                    ParticleStyle.BURST -> {
                        repeat(8) { index ->
                            val point = center + directions[index] * (size.minDimension * (0.12f + p * 0.3f))
                            drawCircle(if (index % 3 == 0) Color.White else color, radii[index], point,
                                alpha = (1f - p) * 0.75f)
                        }
                        drawCircle(color, size.minDimension * (0.2f + p * 0.25f), alpha = (1f - p) * 0.2f, style = ringStroke)
                    }
                }
            }
        }
    })
    return progress
}
