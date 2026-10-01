package ir.musika.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin

/** Decorative bars are UI-only; this canvas redraws at 30 fps without reading playback PCM. */
@Composable
fun PlayerVisualizer(trackId: String, active: Boolean, modifier: Modifier = Modifier) {
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var inViewport by remember { mutableStateOf(false) }
    val rendered = remember(trackId) { FloatArray(32) }
    val frame = remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val animating = active && resumed && inViewport
    LaunchedEffect(animating, resumed, trackId) {
        if (!resumed) {
            rendered.fill(0f)
            frame.intValue++
        } else if (animating) {
            while (isActive) { delay(33L); frame.intValue++ }
        } else {
            // Briefly settle into the idle line, then stop all animation work.
            repeat(12) { delay(33L); frame.intValue++ }
            rendered.fill(0f)
            frame.intValue++
        }
    }
    Canvas(modifier.onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        inViewport = bounds.width > 0f && bounds.height > 0f
    }.clearAndSetSemantics {}) {
        frame.intValue // Read in the draw phase, never in the parent composition.
        val step = size.width / rendered.size
        val stroke = (step * 0.48f).coerceAtMost(4.5.dp.toPx())
        val center = size.height / 2f
        val spectrum = Brush.horizontalGradient(
            colors = listOf(
                Color(0xFF66D6A2), Color(0xFF69D2C2), Color(0xFF6DC6E2),
                Color(0xFF91B7E5), Color(0xFFB3A8DF), Color(0xFFD2A1CE),
                Color(0xFFD9A9B8), Color(0xFF66D6A2),
            ),
            startX = 0f,
            endX = size.width,
        )
        val phase = frame.intValue * 0.11f
        for (bar in rendered.indices) {
            val wave = (sin(phase + bar * 0.63f) + 0.55f * sin(phase * 0.73f - bar * 0.39f) +
                0.3f * sin(phase * 0.47f + bar * 1.21f)) / 1.85f
            val target = if (animating) (0.12f + (wave + 1f) * 0.38f).coerceIn(0.08f, 0.9f) else 0f
            rendered[bar] += (target - rendered[bar]) * if (target > rendered[bar]) 0.48f else 0.24f
            val arch = 0.6f + 0.4f * sin(PI * (bar + 0.5) / rendered.size).toFloat()
            val height = 2.dp.toPx() + rendered[bar] * arch * (size.height - 6.dp.toPx()).coerceAtLeast(0f)
            val x = step * (bar + 0.5f)
            val top = Offset(x, center - height / 2f)
            val bottom = Offset(x, center + height / 2f)
            if (rendered[bar] > 0.05f) {
                drawLine(spectrum, top, bottom, stroke * 2.5f, StrokeCap.Round, alpha = 0.07f + rendered[bar] * 0.07f)
            }
            drawLine(spectrum, top, bottom, stroke, StrokeCap.Round, alpha = 0.46f + rendered[bar] * 0.34f)
        }
    }
}
