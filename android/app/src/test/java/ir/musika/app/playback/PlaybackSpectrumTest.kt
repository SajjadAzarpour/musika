package ir.musika.app.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackSpectrumTest {
    private val format = Format.Builder().setSampleRate(48_000).setChannelCount(2)
        .setPcmEncoding(C.ENCODING_PCM_16BIT).build()

    private class RecordingSink {
        val buffers = mutableListOf<ByteArray>()
        val timestamps = mutableListOf<Long>()
        var offsetUs = 0L
        var consumeBytes: Int? = null
        val sink = Proxy.newProxyInstance(AudioSink::class.java.classLoader, arrayOf(AudioSink::class.java)) { _, method, args ->
            when (method.name) {
                "configure", "flush", "reset", "release", "handleDiscontinuity" -> null
                "setOutputStreamOffsetUs" -> { offsetUs = args!![0] as Long; null }
                "handleBuffer" -> {
                    val buffer = args!![0] as ByteBuffer
                    buffers += ByteArray(buffer.remaining()).also { buffer.duplicate().get(it) }
                    timestamps += args[1] as Long
                    buffer.position(buffer.position() + (consumeBytes ?: buffer.remaining()).coerceAtMost(buffer.remaining()))
                    !buffer.hasRemaining()
                }
                else -> error("Unexpected audio sink call: ${method.name}")
            }
        } as AudioSink
    }

    private fun pcm(frames: Int = 2048, opposite: Boolean = false, rightOnly: Boolean = false,
                    frequencyHz: Double = 750.0, silent: Boolean = false): ByteBuffer =
        ByteBuffer.allocate(frames * 4).order(ByteOrder.nativeOrder()).apply {
            repeat(frames) { frame ->
                val sample = if (silent) 0 else (sin(2.0 * PI * frequencyHz * frame / 48_000) * 22_000).toInt()
                putShort(if (rightOnly) 0 else sample.toShort())
                putShort((if (opposite) -sample else sample).toShort())
            }
            flip()
        }

    private fun observer(state: PlaybackSpectrum, recording: RecordingSink): SpectrumAudioSink =
        SpectrumAudioSink(recording.sink, state).apply { configure(format, 0, null) }

    @Test fun rendererOffsetIsRemovedOnlyFromSpectrumTimestamps() {
        val state = PlaybackSpectrum().apply { setCapturing(true, 0L) }
        val recording = RecordingSink()
        val sink = observer(state, recording)
        val rendererOffsetUs = 1_000_000_000_000L
        val mediaTimeUs = 5_000_000L
        sink.setOutputStreamOffsetUs(rendererOffsetUs)
        val buffer = pcm()
        val expected = ByteArray(buffer.remaining()).also { buffer.duplicate().get(it) }
        assertTrue(sink.handleBuffer(buffer, rendererOffsetUs + mediaTimeUs, 1))
        val frame = state.closestFrame(mediaTimeUs)!!
        assertEquals(mediaTimeUs + 21_333L, frame.presentationTimeUs)
        assertTrue(frame.bands.any { it > 0.1f })
        assertEquals(rendererOffsetUs, recording.offsetUs)
        assertEquals(rendererOffsetUs + mediaTimeUs, recording.timestamps.single())
        assertArrayEquals(expected, recording.buffers.single())
    }

    @Test fun sinkRetriesDoNotAnalyzeTheSameSamplesTwice() {
        val state = PlaybackSpectrum().apply { setCapturing(true, 0L) }
        val recording = RecordingSink().apply { consumeBytes = 1024 }
        val sink = observer(state, recording)
        val buffer = pcm(frames = 4096)
        assertFalse(sink.handleBuffer(buffer, 0L, 1))
        val revision = state.revision.value
        val sequence = state.closestFrame(50_000L)!!.sequence
        while (buffer.hasRemaining()) sink.handleBuffer(buffer, 0L, 1)
        assertEquals(revision, state.revision.value)
        assertEquals(sequence, state.closestFrame(50_000L)!!.sequence)
    }

    @Test fun enablingCaptureDuringAPartialWriteUsesTheRemainingSamplesTime() {
        val state = PlaybackSpectrum()
        val recording = RecordingSink().apply { consumeBytes = 48_000 * 4 / 10 }
        val sink = observer(state, recording)
        val buffer = pcm(frames = 8192)
        assertFalse(sink.handleBuffer(buffer, 2_000_000L, 1))
        assertNull(state.closestFrame(2_000_000L))
        state.setCapturing(true, 0L)
        sink.handleBuffer(buffer, 2_000_000L, 1)
        assertEquals(2_121_333L, state.closestFrame(2_100_000L)!!.presentationTimeUs)
    }

    @Test fun oppositeStereoAndAudioOnlyOnTheRightStillProduceRealBands() {
        for (buffer in listOf(pcm(opposite = true), pcm(rightOnly = true))) {
            val state = PlaybackSpectrum().apply { setCapturing(true, 0L) }
            val recording = RecordingSink()
            val sink = observer(state, recording)
            val expected = ByteArray(buffer.remaining()).also { buffer.duplicate().get(it) }
            sink.handleBuffer(buffer, 0L, 1)
            assertTrue(state.closestFrame(0L)!!.bands.any { it > 0.1f })
            assertArrayEquals(expected, recording.buffers.single())
        }
    }

    @Test fun frequencyBandsRespondToThePcmFrequencyAndSilenceStaysZero() {
        fun strongestBand(frequency: Double): Int {
            val state = PlaybackSpectrum().apply { setCapturing(true, 0L) }
            val sink = observer(state, RecordingSink())
            sink.handleBuffer(pcm(frequencyHz = frequency), 0L, 1)
            val bands = state.closestFrame(0L)!!.bands
            return bands.indices.maxBy { bands[it] }
        }
        assertTrue(strongestBand(4000.0) > strongestBand(100.0) + 10)
        val state = PlaybackSpectrum().apply { setCapturing(true, 0L) }
        val sink = observer(state, RecordingSink())
        sink.handleBuffer(pcm(silent = true), 0L, 1)
        assertTrue(state.closestFrame(0L)!!.bands.all { it == 0f })
    }

    @Test fun flushDropsOldFramesAndNewBuffersWorkWithTheSameOffset() {
        val state = PlaybackSpectrum().apply { setCapturing(true, 0L) }
        val sink = observer(state, RecordingSink())
        val offset = 1_000_000_000_000L
        sink.setOutputStreamOffsetUs(offset)
        sink.handleBuffer(pcm(), offset, 1)
        assertNotNull(state.closestFrame(0L))
        sink.flush()
        assertNull(state.closestFrame(0L))
        sink.handleBuffer(pcm(), offset + 20_000_000L, 1)
        assertNotNull(state.closestFrame(20_000_000L))
        assertNull(state.closestFrame(0L))
    }

    @Test fun disabledCaptureForwardsAudioWithoutPublishing() {
        val state = PlaybackSpectrum()
        val recording = RecordingSink()
        val sink = observer(state, recording)
        val buffer = pcm()
        val expected = ByteArray(buffer.remaining()).also { buffer.duplicate().get(it) }
        assertTrue(sink.handleBuffer(buffer, 0L, 1))
        assertNull(state.closestFrame(0L))
        assertArrayEquals(expected, recording.buffers.single())
    }
}
