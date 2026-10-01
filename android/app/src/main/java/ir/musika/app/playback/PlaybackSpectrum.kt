package ir.musika.app.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReferenceArray
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal const val PLAYBACK_SPECTRUM_BANDS = 48

internal data class SpectrumFrame(
    val sequence: Long,
    val generation: Long,
    val presentationTimeUs: Long,
    val bands: FloatArray,
)

/**
 * Small bounded feed from the player's audio output to the visualizer.
 * Only derived band values are retained; PCM is never stored.
 */
internal class PlaybackSpectrum {
    private val frames = AtomicReferenceArray<SpectrumFrame?>(FRAME_HISTORY_SIZE)
    private val nextSequence = AtomicLong(0L)
    private val generationCounter = AtomicLong(0L)
    private val revisionCounter = AtomicLong(0L)
    private val capture = AtomicBoolean(false)
    private val publishIntervalUs = AtomicLong(DEFAULT_INTERVAL_US)
    private val lastPublishedTimeUs = AtomicLong(NO_TIME)
    private val _revision = MutableStateFlow(0L)

    val revision: StateFlow<Long> = _revision.asStateFlow()
    val isCapturing: Boolean get() = capture.get()
    val generation: Long get() = generationCounter.get()

    fun setCapturing(enabled: Boolean, intervalUs: Long) {
        publishIntervalUs.set(intervalUs.coerceAtLeast(0L))
        capture.set(enabled)
    }

    fun clear() {
        generationCounter.incrementAndGet()
        lastPublishedTimeUs.set(NO_TIME)
        _revision.value = revisionCounter.incrementAndGet()
    }

    fun publish(presentationTimeUs: Long, bands: FloatArray, expectedGeneration: Long) {
        if (!capture.get() || generationCounter.get() != expectedGeneration) return
        val previousTimeUs = lastPublishedTimeUs.get()
        val minimumIntervalUs = publishIntervalUs.get()
        if (presentationTimeUs >= previousTimeUs && previousTimeUs != NO_TIME &&
            presentationTimeUs - previousTimeUs < minimumIntervalUs) return
        lastPublishedTimeUs.set(presentationTimeUs)

        val sequence = nextSequence.getAndIncrement()
        frames.set((sequence % FRAME_HISTORY_SIZE).toInt(), SpectrumFrame(
            sequence = sequence,
            generation = expectedGeneration,
            presentationTimeUs = presentationTimeUs,
            bands = bands.copyOf(),
        ))
        _revision.value = revisionCounter.incrementAndGet()
    }

    fun closestFrame(playheadUs: Long): SpectrumFrame? {
        val currentGeneration = generationCounter.get()
        val end = nextSequence.get()
        val count = min(end, FRAME_HISTORY_SIZE.toLong()).toInt()
        var closest: SpectrumFrame? = null
        var closestDistance = Long.MAX_VALUE
        for (offset in 0 until count) {
            val sequence = end - offset - 1
            val frame = frames.get((sequence % FRAME_HISTORY_SIZE).toInt()) ?: continue
            if (frame.sequence != sequence || frame.generation != currentGeneration) continue
            val distance = if (playheadUs < 0L || frame.presentationTimeUs < 0L) 0L
                else kotlin.math.abs(frame.presentationTimeUs - playheadUs)
            if (distance < closestDistance) {
                closest = frame
                closestDistance = distance
            }
        }
        return closest?.takeIf { closestDistance <= MAX_FRAME_DISTANCE_US }
    }

    private companion object {
        const val FRAME_HISTORY_SIZE = 96
        const val DEFAULT_INTERVAL_US = 33_000L
        const val MAX_FRAME_DISTANCE_US = 700_000L
        const val NO_TIME = Long.MIN_VALUE
    }
}

/**
 * Read-only PCM observer at the sink boundary. It analyzes a duplicate buffer and forwards the
 * original buffer directly to Media3, without inserting a processor or changing audio samples.
 */
@UnstableApi
internal class SpectrumAudioSink(
    sink: AudioSink,
    private val spectrum: PlaybackSpectrum,
) : ForwardingAudioSink(sink) {
    private val analyzer = PcmSpectrumAnalyzer(spectrum)
    @Volatile private var inputFormat: Format? = null

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
        this.inputFormat = inputFormat
        analyzer.configure(inputFormat)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (spectrum.isCapturing) {
            try {
                inputFormat?.let { analyzer.capture(buffer, presentationTimeUs, it) }
            } catch (_: RuntimeException) {
                // A visualization failure must never interrupt audio output.
            }
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun handleDiscontinuity() {
        spectrum.clear()
        analyzer.reset()
        super.handleDiscontinuity()
    }

    override fun flush() {
        spectrum.clear()
        analyzer.reset()
        super.flush()
    }

    override fun release() {
        spectrum.setCapturing(false, DEFAULT_INTERVAL_US)
        analyzer.reset()
        super.release()
    }

    private companion object {
        const val DEFAULT_INTERVAL_US = 33_000L
    }
}

/** Fixed-size FFT; runs only while the full player visualizer is visible. */
private class PcmSpectrumAnalyzer(private val spectrum: PlaybackSpectrum) {
    private val samples = FloatArray(FFT_SIZE)
    private val real = FloatArray(FFT_SIZE)
    private val imaginary = FloatArray(FFT_SIZE)
    private val smooth = FloatArray(PLAYBACK_SPECTRUM_BANDS)
    private val bandStart = IntArray(PLAYBACK_SPECTRUM_BANDS)
    private val bandEnd = IntArray(PLAYBACK_SPECTRUM_BANDS)
    private val hanning = FloatArray(FFT_SIZE) { index ->
        (0.5 - 0.5 * cos(2.0 * PI * index / (FFT_SIZE - 1))).toFloat()
    }
    private val twiddleCos = FloatArray(FFT_SIZE / 2) { index ->
        cos(2.0 * PI * index / FFT_SIZE).toFloat()
    }
    private val twiddleSin = FloatArray(FFT_SIZE / 2) { index ->
        -sin(2.0 * PI * index / FFT_SIZE).toFloat()
    }
    private var sampleRate = 0
    private var channelCount = 0
    private var pcmEncoding = C.ENCODING_INVALID
    private var sampleCount = 0
    private var windowStartUs = C.TIME_UNSET
    private var observedGeneration = spectrum.generation

    fun configure(format: Format) {
        sampleRate = format.sampleRate
        channelCount = format.channelCount
        pcmEncoding = format.pcmEncoding
        val supported = sampleRate > 0 && channelCount > 0 &&
            (pcmEncoding == C.ENCODING_PCM_16BIT || pcmEncoding == C.ENCODING_PCM_FLOAT)
        if (supported) configureBands() else {
            sampleRate = 0
            channelCount = 0
        }
        reset()
    }

    fun reset() {
        sampleCount = 0
        windowStartUs = C.TIME_UNSET
        smooth.fill(0f)
        observedGeneration = spectrum.generation
    }

    fun capture(buffer: ByteBuffer, presentationTimeUs: Long, format: Format) {
        val generation = spectrum.generation
        if (observedGeneration != generation) {
            sampleCount = 0
            windowStartUs = C.TIME_UNSET
            smooth.fill(0f)
            observedGeneration = generation
        }
        if (sampleRate <= 0 || channelCount <= 0 || format.sampleRate != sampleRate ||
            format.channelCount != channelCount || format.pcmEncoding != pcmEncoding) return

        val view = buffer.duplicate().order(ByteOrder.nativeOrder())
        when (pcmEncoding) {
            C.ENCODING_PCM_16BIT -> consume(view.asShortBuffer(), presentationTimeUs, generation)
            C.ENCODING_PCM_FLOAT -> consume(view.asFloatBuffer(), presentationTimeUs, generation)
        }
    }

    private fun consume(input: java.nio.ShortBuffer, presentationTimeUs: Long, generation: Long) {
        var frameIndex = 0
        while (input.remaining() >= channelCount) {
            var mono = 0f
            repeat(channelCount) { mono += input.get() / 32768f }
            append(mono / channelCount, presentationTimeUs, frameIndex++, generation)
        }
    }

    private fun consume(input: java.nio.FloatBuffer, presentationTimeUs: Long, generation: Long) {
        var frameIndex = 0
        while (input.remaining() >= channelCount) {
            var mono = 0f
            repeat(channelCount) { mono += input.get().coerceIn(-1f, 1f) }
            append(mono / channelCount, presentationTimeUs, frameIndex++, generation)
        }
    }

    private fun append(value: Float, bufferTimeUs: Long, frameIndex: Int, generation: Long) {
        if (sampleCount == 0) {
            windowStartUs = if (bufferTimeUs >= 0L) bufferTimeUs + frameIndex * 1_000_000L / sampleRate else C.TIME_UNSET
        }
        samples[sampleCount++] = value
        if (sampleCount != FFT_SIZE) return

        val frameStartUs = windowStartUs
        val frameTimeUs = if (frameStartUs >= 0L) frameStartUs + FFT_SIZE * 500_000L / sampleRate else C.TIME_UNSET
        calculateBands()
        if (frameTimeUs != C.TIME_UNSET) spectrum.publish(frameTimeUs, smooth, generation)
        System.arraycopy(samples, FFT_HOP_SIZE, samples, 0, FFT_SIZE - FFT_HOP_SIZE)
        sampleCount = FFT_SIZE - FFT_HOP_SIZE
        windowStartUs = if (frameStartUs >= 0L) frameStartUs + FFT_HOP_SIZE * 1_000_000L / sampleRate else C.TIME_UNSET
    }

    private fun configureBands() {
        val nyquist = sampleRate / 2f
        val minFrequency = 28f.coerceAtMost(nyquist * 0.7f)
        val maxFrequency = min(16_000f, nyquist * 0.96f).coerceAtLeast(minFrequency * 1.1f)
        val ratio = (maxFrequency / minFrequency).pow(1f / PLAYBACK_SPECTRUM_BANDS)
        for (band in 0 until PLAYBACK_SPECTRUM_BANDS) {
            val low = minFrequency * ratio.pow(band)
            val high = minFrequency * ratio.pow(band + 1)
            val firstBin = (low * FFT_SIZE / sampleRate).toInt().coerceIn(1, FFT_SIZE / 2)
            val lastBin = ceil(high * FFT_SIZE / sampleRate).toInt().coerceIn(firstBin + 1, FFT_SIZE / 2 + 1)
            bandStart[band] = firstBin
            bandEnd[band] = lastBin
        }
    }

    private fun calculateBands() {
        for (index in 0 until FFT_SIZE) {
            real[index] = samples[index] * hanning[index]
            imaginary[index] = 0f
        }
        fft()
        for (band in 0 until PLAYBACK_SPECTRUM_BANDS) {
            var magnitude = 0f
            for (bin in bandStart[band] until bandEnd[band]) {
                magnitude = max(magnitude, sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin]) * (4f / FFT_SIZE))
            }
            val decibels = 20f * ln(magnitude.coerceAtLeast(0.00001f)) / LN_10
            val target = (((decibels + 62f) / 62f).coerceIn(0f, 1f)).pow(1.18f)
            val coefficient = if (target > smooth[band]) 0.62f else 0.3f
            smooth[band] += (target - smooth[band]) * coefficient
        }
    }

    private fun fft() {
        var reversed = 0
        for (index in 1 until FFT_SIZE) {
            var bit = FFT_SIZE shr 1
            while (reversed and bit != 0) {
                reversed = reversed xor bit
                bit = bit shr 1
            }
            reversed = reversed xor bit
            if (index < reversed) {
                val realValue = real[index]
                real[index] = real[reversed]
                real[reversed] = realValue
                val imaginaryValue = imaginary[index]
                imaginary[index] = imaginary[reversed]
                imaginary[reversed] = imaginaryValue
            }
        }

        var blockSize = 2
        while (blockSize <= FFT_SIZE) {
            val halfSize = blockSize / 2
            val twiddleStep = FFT_SIZE / blockSize
            var blockStart = 0
            while (blockStart < FFT_SIZE) {
                for (offset in 0 until halfSize) {
                    val twiddleIndex = offset * twiddleStep
                    val evenIndex = blockStart + offset
                    val oddIndex = evenIndex + halfSize
                    val oddReal = real[oddIndex] * twiddleCos[twiddleIndex] - imaginary[oddIndex] * twiddleSin[twiddleIndex]
                    val oddImaginary = real[oddIndex] * twiddleSin[twiddleIndex] + imaginary[oddIndex] * twiddleCos[twiddleIndex]
                    real[oddIndex] = real[evenIndex] - oddReal
                    imaginary[oddIndex] = imaginary[evenIndex] - oddImaginary
                    real[evenIndex] += oddReal
                    imaginary[evenIndex] += oddImaginary
                }
                blockStart += blockSize
            }
            blockSize = blockSize shl 1
        }
    }

    private companion object {
        const val FFT_SIZE = 2048
        const val FFT_HOP_SIZE = FFT_SIZE / 2
        const val LN_10 = 2.3025851f
    }
}
