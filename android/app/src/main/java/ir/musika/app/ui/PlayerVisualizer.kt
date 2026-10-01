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
import ir.musika.app.playback.AudioVisualizerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin

/** Only this canvas redraws at 30 fps; no player/list recomposition per frame. */
@Composable
fun PlayerVisualizer(state: AudioVisualizerState, trackId: String, active: Boolean, modifier: Modifier = Modifier) {
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var inViewport by remember { mutableStateOf(false) }
    val rendered = remember(trackId) { FloatArray(AudioVisualizerState.BAR_COUNT) }
    val frame = remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val capturing = active && resumed && inViewport
    DisposableEffect(state, trackId, capturing) {
        state.setEnabled(capturing)
        onDispose { state.setEnabled(false) }
    }
    LaunchedEffect(capturing, resumed, trackId) {
        if (!resumed) {
            rendered.fill(0f)
            frame.intValue++
        } else if (capturing) {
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
        val levels = state.levels
        val step = size.width / rendered.size
        val stroke = (step * 0.45f).coerceAtMost(4.dp.toPx())
        val center = size.height / 2f
        val brush = Brush.verticalGradient(listOf(Accent.copy(alpha = 0.4f), Color(0xFF9FFFC1), Accent, Accent.copy(alpha = 0.3f)))
        for (bar in rendered.indices) {
            val target = if (capturing) levels[bar] else 0f
            rendered[bar] += (target - rendered[bar]) * if (target > rendered[bar]) 0.48f else 0.24f
            val arch = 0.6f + 0.4f * sin(PI * (bar + 0.5) / rendered.size).toFloat()
            val height = 2.dp.toPx() + rendered[bar] * arch * (size.height - 6.dp.toPx()).coerceAtLeast(0f)
            val x = step * (bar + 0.5f)
            val top = Offset(x, center - height / 2f)
            val bottom = Offset(x, center + height / 2f)
            if (rendered[bar] > 0.05f) drawLine(Accent.copy(alpha = 0.09f), top, bottom, stroke * 2.7f, StrokeCap.Round)
            drawLine(brush, top, bottom, stroke, StrokeCap.Round, alpha = 0.35f + rendered[bar] * 0.65f)
        }
    }
}
