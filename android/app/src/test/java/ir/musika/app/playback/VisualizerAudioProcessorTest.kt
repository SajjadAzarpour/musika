package ir.musika.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

@androidx.annotation.OptIn(UnstableApi::class)
class VisualizerAudioProcessorTest {
    private fun processor(state: AudioVisualizerState, clock: () -> Long = { 0L }): VisualizerAudioProcessor =
        VisualizerAudioProcessor(state, clock).apply {
            configure(AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
            flush()
        }

    private fun pcm(silent: Boolean = false, frames: Int = 64): ByteBuffer =
        ByteBuffer.allocate(frames * 4).order(ByteOrder.LITTLE_ENDIAN).apply {
            repeat(frames) {
                putShort(if (silent) 0 else 8000)
                putShort(if (silent) 0 else -8000)
            }
            flip()
        }

    @Test fun audioPassesThroughExactlyWhenVisualizationIsDisabled() {
        val state = AudioVisualizerState()
        val processor = processor(state)
        val buffer = pcm()
        val expected = ByteArray(buffer.remaining()).also { buffer.duplicate().get(it) }
        processor.queueInput(buffer)
        val output = processor.output
        val actual = ByteArray(output.remaining()).also { output.get(it) }
        assertArrayEquals(expected, actual)
        assertEquals(0, buffer.remaining())
        assertTrue(state.levels.all { it == 0f })
    }

    @Test fun oppositeStereoChannelsDoNotCancelAndFlushClearsLevels() {
        val state = AudioVisualizerState().apply { setEnabled(true) }
        val processor = processor(state)
        val buffer = pcm()
        buffer.position(4) // Analyze only the buffer's remaining region.
        val expected = ByteArray(buffer.remaining()).also { buffer.duplicate().get(it) }
        processor.queueInput(buffer)
        assertTrue(state.levels.all { it > 0f && it <= 1f })
        val output = processor.output
        assertArrayEquals(expected, ByteArray(output.remaining()).also { output.get(it) })
        processor.flush()
        assertTrue(state.levels.all { it == 0f })
    }

    @Test fun snapshotsAreThrottledAndSilenceReturnsZeroEvenForTinyBuffers() {
        var now = 0L
        val state = AudioVisualizerState().apply { setEnabled(true) }
        val processor = processor(state) { now }
        processor.queueInput(pcm())
        processor.output
        now = 20L
        processor.queueInput(pcm(silent = true, frames = 1))
        processor.output
        assertTrue(state.levels.all { it > 0f })
        now = 50L
        processor.queueInput(pcm(silent = true, frames = 1))
        processor.output
        assertTrue(state.levels.all { it == 0f })
    }

    @Test fun disablingAndEndOfStreamClearSnapshots() {
        val state = AudioVisualizerState().apply { setEnabled(true) }
        val processor = processor(state)
        processor.queueInput(pcm())
        processor.output
        state.setEnabled(false)
        assertTrue(state.levels.all { it == 0f })
        state.setEnabled(true)
        processor.flush()
        processor.queueInput(pcm())
        processor.output
        processor.queueEndOfStream()
        assertTrue(state.levels.all { it == 0f })
        assertTrue(processor.isEnded)
    }
}
