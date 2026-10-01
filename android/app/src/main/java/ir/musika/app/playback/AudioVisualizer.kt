package ir.musika.app.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Small immutable snapshots shared by the audio thread and the player canvas. */
class AudioVisualizerState {
    @Volatile var enabled = false
        private set
    @Volatile var levels = FloatArray(BAR_COUNT)
        private set

    fun setEnabled(value: Boolean) {
        enabled = value
        if (!value) clear()
    }

    fun clear() { levels = FloatArray(BAR_COUNT) }
    internal fun publish(value: FloatArray) { if (enabled) levels = value }

    companion object { const val BAR_COUNT = 32 }
}

/** Observes decoded PCM without changing its samples, volume or timing. */
@UnstableApi
class VisualizerAudioProcessor(
    private val visualizer: AudioVisualizerState,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
) : AudioProcessor {
    private var pendingInputAudioFormat = AudioFormat.NOT_SET
    private var pendingOutputAudioFormat = AudioFormat.NOT_SET
    private var inputAudioFormat = AudioFormat.NOT_SET
    private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false
    private var nextCaptureMs = 0L

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        pendingInputAudioFormat = inputAudioFormat
        pendingOutputAudioFormat = if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioFormat.NOT_SET
        return pendingOutputAudioFormat
    }

    override fun isActive(): Boolean = pendingOutputAudioFormat != AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining() || inputEnded) return
        val now = clockMs()
        val channels = inputAudioFormat.channelCount
        val frameBytes = channels * 2
        val bytes = inputBuffer.remaining()
        val frames = if (frameBytes > 0) bytes / frameBytes else 0
        if (visualizer.enabled && now >= nextCaptureMs && frames > 0) {
            nextCaptureMs = now + 50L
            val levels = FloatArray(AudioVisualizerState.BAR_COUNT)
            val start = inputBuffer.position()
            for (bar in levels.indices) {
                val from = bar * frames / levels.size
                val to = ((bar + 1) * frames / levels.size).coerceAtLeast(from + 1).coerceAtMost(frames)
                val samples = (to - from).coerceAtMost(16)
                var energy = 0f
                for (sample in 0 until samples) {
                    val frame = from + sample * (to - from) / samples
                    for (channel in 0 until channels) {
                        val offset = start + frame * frameBytes + channel * 2
                        val low = inputBuffer.get(offset).toInt() and 0xff
                        val high = inputBuffer.get(offset + 1).toInt()
                        val amplitude = ((high shl 8) or low) / 32768f
                        energy += amplitude * amplitude
                    }
                }
                val rms = sqrt(energy / (samples * channels).coerceAtLeast(1))
                // Gentle gain for quieter tracks; digital silence still stays at zero.
                levels[bar] = (sqrt(rms) * 1.8f).coerceIn(0f, 1f)
            }
            visualizer.publish(levels)
        }
        // Pass a zero-copy view: Media3 may reuse one direct buffer for input and output,
        // so copying through a reusable output buffer can become a self-copy and abort audio.
        outputBuffer = inputBuffer.slice().order(ByteOrder.nativeOrder())
        inputBuffer.position(inputBuffer.limit())
    }

    override fun queueEndOfStream() { inputEnded = true; visualizer.clear() }

    override fun getOutput(): ByteBuffer {
        val output = outputBuffer
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        return output
    }

    override fun isEnded(): Boolean = inputEnded && !outputBuffer.hasRemaining()

    override fun flush() {
        inputAudioFormat = pendingInputAudioFormat
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        inputEnded = false
        nextCaptureMs = 0L
        visualizer.clear()
    }

    override fun reset() {
        pendingInputAudioFormat = AudioFormat.NOT_SET
        pendingOutputAudioFormat = AudioFormat.NOT_SET
        inputAudioFormat = AudioFormat.NOT_SET
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        inputEnded = false
        nextCaptureMs = 0L
        visualizer.clear()
    }
}
