package ir.musika.app.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.playback.PLAYBACK_SPECTRUM_BANDS
import ir.musika.app.playback.PlaybackSpectrum
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** Draws actual PCM frequency bands observed at the player's sink, without audio or mic permission. */
@Composable
internal fun PlayerVisualizer(
    trackId: String,
    positionMs: Long,
    active: Boolean,
    spectrum: PlaybackSpectrum,
    modifier: Modifier = Modifier,
) {
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    val decorationBudget = LocalDecorationBudget.current
    var resumed by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var inViewport by remember { mutableStateOf(false) }
    var playheadPositionMs by remember(trackId) { mutableLongStateOf(positionMs) }
    var positionAnchorMs by remember(trackId) { mutableLongStateOf(positionMs) }
    var clockAnchorMs by remember(trackId) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val revision by spectrum.revision.collectAsStateWithLifecycle()
    val frame = remember(trackId, playheadPositionMs, revision, spectrum) {
        spectrum.closestFrame(playheadPositionMs.coerceAtLeast(0L) * 1_000L)
    }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val capturing = active && resumed && inViewport
    val intervalUs = if (decorationBudget.enabled) 33_000L else 67_000L
    LaunchedEffect(trackId, positionMs) {
        positionAnchorMs = positionMs.coerceAtLeast(0L)
        clockAnchorMs = SystemClock.elapsedRealtime()
        if (!capturing) playheadPositionMs = positionAnchorMs
    }
    LaunchedEffect(spectrum, trackId, capturing, intervalUs) {
        spectrum.setCapturing(capturing, intervalUs)
        if (!capturing) {
            playheadPositionMs = positionMs.coerceAtLeast(0L)
            return@LaunchedEffect
        }
        while (isActive) {
            playheadPositionMs = positionAnchorMs +
                (SystemClock.elapsedRealtime() - clockAnchorMs).coerceAtLeast(0L)
            delay((intervalUs / 1_000L).coerceAtLeast(16L))
        }
    }
    DisposableEffect(spectrum) {
        onDispose { spectrum.setCapturing(false, intervalUs) }
    }

    Spacer(Modifier
        .then(modifier)
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            inViewport = bounds.width > 0f && bounds.height > 0f && bounds.bottom > 0f && bounds.top < view.height &&
                bounds.right > 0f && bounds.left < view.width
        }
        .clearAndSetSemantics {}
        .drawWithCache {
            val step = size.width / PLAYBACK_SPECTRUM_BANDS
            val stroke = (step * 0.55f).coerceAtMost(4.1.dp.toPx())
            val baseline = size.height * 0.68f
            val maxHeight = (baseline - 4.dp.toPx()).coerceAtLeast(0f)
            val levels = frame?.bands
            val spectrumBrush = Brush.horizontalGradient(
                listOf(Color(0xFF52E99D), Color(0xFF2ED8D1), Color(0xFF41BBF5),
                    Color(0xFF798CFF), Color(0xFFC177FF), Color(0xFFFF81B3)),
                endX = size.width,
            )
            val mist = Brush.verticalGradient(
                listOf(Color(0xFF41DDB6).copy(alpha = 0.14f), Color(0xFF8B70FF).copy(alpha = 0.07f), Color.Transparent),
                startY = 0f, endY = baseline,
            )
            val silhouette = Path()
            val crest = Path()
            val crestStroke = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round)
            onDrawBehind {
                val idleAlpha = if (capturing && levels != null) 1f else 0.48f
                silhouette.reset()
                crest.reset()
                silhouette.moveTo(0f, baseline)
                for (band in 0 until PLAYBACK_SPECTRUM_BANDS) {
                    val level = levels?.getOrNull(band)?.coerceIn(0f, 1f) ?: 0f
                    val height = 1.5.dp.toPx() + level * maxHeight
                    val x = step * (band + 0.5f)
                    silhouette.lineTo(x, baseline - height)
                    if (band == 0) crest.moveTo(x, baseline - height) else crest.lineTo(x, baseline - height)
                }
                silhouette.lineTo(size.width, baseline)
                silhouette.close()
                drawPath(silhouette, mist, alpha = idleAlpha)
                drawPath(crest, spectrumBrush, alpha = 0.24f * idleAlpha, style = crestStroke)
                for (band in 0 until PLAYBACK_SPECTRUM_BANDS) {
                    val level = levels?.getOrNull(band)?.coerceIn(0f, 1f) ?: 0f
                    val height = 1.5.dp.toPx() + level * maxHeight
                    val x = step * (band + 0.5f)
                    val top = Offset(x, baseline - height)
                    val bottom = Offset(x, baseline)
                    if (level > 0.08f) {
                        drawLine(spectrumBrush, top, bottom, stroke * 2.6f, StrokeCap.Round,
                            alpha = level * 0.13f * idleAlpha)
                    }
                    drawLine(spectrumBrush, top, bottom, stroke, StrokeCap.Round,
                        alpha = (0.34f + level * 0.58f) * idleAlpha)
                }
            }
        })
}
