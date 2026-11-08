package ir.musika.engine

/** Examines a bounded prefix; metadata alone is never evidence of playable audio. */
internal object AudioPayloadProbe {
    sealed interface Result {
        data class Valid(val mime: String) : Result
        data class ReadAt(val offset: Long, val format: String, val blockAlign: Int = 0) : Result
        data object Invalid : Result
    }

    fun inspect(bytes: ByteArray, totalBytes: Long?, continuation: Result.ReadAt? = null): Result {
        if (bytes.size < 12) return Result.Invalid
        if (continuation != null) return when (continuation.format) {
            "mp3" -> mp3(bytes, 0)
            "flac" -> flacFrames(bytes, continuation.offset, totalBytes)
            "wav" -> wavData(bytes, continuation.blockAlign)
            else -> Result.Invalid
        }
        return when {
            matches(bytes, 0, "ID3") -> {
                val version = u(bytes, 3)
                if (version !in 2..4 || (6..9).any { u(bytes, it) >= 128 }) return Result.Invalid
                val size = (6..9).fold(0L) { n, i -> (n shl 7) or u(bytes, i).toLong() }
                val offset = 10 + size + if (version == 4 && u(bytes, 5) and 0x10 != 0) 10 else 0
                if (offset > 268_435_456 || totalBytes?.let { offset + 24 >= it } == true) Result.Invalid
                else if (offset + 8 >= bytes.size) Result.ReadAt(offset, "mp3")
                else {
                    val proof = mp3(bytes, offset.toInt())
                    if (proof is Result.Invalid && offset + 8192 > bytes.size &&
                        (totalBytes == null || totalBytes > bytes.size)) Result.ReadAt(offset, "mp3") else proof
                }
            }
            matches(bytes, 0, "RIFF") && matches(bytes, 8, "WAVE") -> wav(bytes, totalBytes)
            matches(bytes, 0, "fLaC") -> flac(bytes, totalBytes)
            else -> mp3(bytes, 0)
        }
    }

    private data class MpegFrame(val size: Int, val version: Int, val layer: Int, val sampleRate: Int)
    private fun mpegHeader(b: ByteArray, p: Int): MpegFrame? {
        if (p < 0 || p + 4 > b.size) return null
        val h = (u(b, p) shl 24) or (u(b, p + 1) shl 16) or (u(b, p + 2) shl 8) or u(b, p + 3)
        if (h and 0xFFE00000.toInt() != 0xFFE00000.toInt()) return null
        val version = (h ushr 19) and 3
        val layer = (h ushr 17) and 3
        val bitrateIndex = (h ushr 12) and 15
        val rateIndex = (h ushr 10) and 3
        if (version == 1 || layer == 0 || bitrateIndex !in 1..14 || rateIndex == 3) return null
        var rate = SAMPLE_RATES[rateIndex]
        if (version == 2) rate /= 2 else if (version == 0) rate /= 4
        val table = when {
            layer == 3 && version == 3 -> V1_L1
            layer == 3 -> V2_L1
            version != 3 -> V2
            layer == 2 -> V1_L2
            else -> V1_L3
        }
        val bitrate = table[bitrateIndex - 1] * 1000
        val padding = (h ushr 9) and 1
        val size = if (layer == 3) (12 * bitrate / rate + padding) * 4
            else (if (version != 3 && layer == 1) 72 else 144) * bitrate / rate + padding
        return MpegFrame(size, version, layer, rate).takeIf { size in 24..4096 }
    }

    private fun mp3(b: ByteArray, start: Int): Result {
        // Allow small encoder padding, but never scan an entire metadata block.
        for (p in start until minOf(start + 2048, b.size - 7)) {
            val a = mpegHeader(b, p) ?: continue
            val q = p + a.size
            val next = mpegHeader(b, q) ?: continue
            if (a.version == next.version && a.layer == next.layer && a.sampleRate == next.sampleRate &&
                q + next.size <= b.size) return Result.Valid("audio/mpeg")
        }
        return Result.Invalid
    }

    private fun wav(b: ByteArray, total: Long?): Result {
        val declared = le32(b, 4) + 8
        if (total != null && declared > total) return Result.Invalid
        var offset = 12
        var blockAlign = 0
        while (offset + 8 <= b.size) {
            val size = le32(b, offset + 4)
            val data = offset + 8
            if (matches(b, offset, "fmt ")) {
                if (size < 16 || data + 16 > b.size) return Result.Invalid
                val format = le16(b, data)
                val channels = le16(b, data + 2)
                val rate = le32(b, data + 4)
                val bits = le16(b, data + 14)
                blockAlign = le16(b, data + 12)
                if (format !in setOf(1, 3, 0xFFFE) || channels !in 1..8 || rate !in 8000..384000 || blockAlign !in 1..64)
                    return Result.Invalid
                val codec = if (format == 0xFFFE) {
                    if (size < 40 || data + 40 > b.size || le16(b, data + 16) < 22 ||
                        !(data + 28 until data + 40).all { u(b, it) == WAV_GUID_SUFFIX[it - data - 28] }) return Result.Invalid
                    le32(b, data + 24).toInt()
                } else format
                if ((codec == 1 && bits !in setOf(8, 16, 24, 32)) ||
                    (codec == 3 && bits !in setOf(32, 64)) || codec !in setOf(1, 3) ||
                    blockAlign != channels * bits / 8 || le32(b, data + 8) != rate * blockAlign) return Result.Invalid
            } else if (matches(b, offset, "data")) {
                if (blockAlign == 0 || size < blockAlign.toLong() * 32 ||
                    data.toLong() + size > declared || total?.let { data.toLong() + size > it } == true) return Result.Invalid
                if (data + blockAlign * 32 > b.size) return Result.ReadAt(data.toLong(), "wav", blockAlign)
                return wavData(b.copyOfRange(data, b.size), blockAlign)
            }
            val next = data.toLong() + size + (size and 1)
            if (next > b.size || next > Int.MAX_VALUE) return Result.Invalid
            offset = next.toInt()
        }
        return Result.Invalid
    }

    private fun wavData(b: ByteArray, blockAlign: Int): Result =
        if (blockAlign > 0 && b.size >= blockAlign * 32) Result.Valid("audio/wav") else Result.Invalid

    private fun flac(b: ByteArray, total: Long?): Result {
        if (b.size < 42 || u(b, 4) and 127 != 0 || be24(b, 5) != 34) return Result.Invalid
        val rate = (u(b, 18) shl 12) or (u(b, 19) shl 4) or (u(b, 20) ushr 4)
        if (rate == 0) return Result.Invalid
        var offset = 4
        while (offset + 4 <= b.size) {
            val type = u(b, offset)
            if (type and 127 == 127) return Result.Invalid
            val end = offset.toLong() + 4 + be24(b, offset + 1)
            if (total?.let { end + 12 >= it } == true) return Result.Invalid
            if (type and 128 != 0) {
                if (end + 12 >= b.size) return Result.ReadAt(end, "flac")
                return flacFrames(b.copyOfRange(end.toInt(), b.size), end, total)
            }
            if (end > b.size) return Result.Invalid
            offset = end.toInt()
        }
        return Result.Invalid
    }

    private fun flacFrames(b: ByteArray, offset: Long, total: Long?): Result {
        if (!flacHeader(b, 0)) return Result.Invalid
        var crc = crc16(b, 10)
        for (end in 12 until b.size - 5) {
            if (flacHeader(b, end) && crc == (u(b, end - 2) shl 8 or u(b, end - 1)))
                return Result.Valid("audio/flac")
            crc = crc16Byte(crc, u(b, end - 2))
        }
        if (total == offset + b.size && b.size > 12 &&
            crc16(b, b.size - 2) == (u(b, b.size - 2) shl 8 or u(b, b.size - 1))) return Result.Valid("audio/flac")
        return Result.Invalid
    }

    /** FLAC header CRC plus a complete frame CRC reject empty/broken containers. */
    private fun flacHeader(b: ByteArray, start: Int): Boolean {
        if (start + 6 >= b.size || u(b, start) != 255 || u(b, start + 1) and 0xFE != 0xF8) return false
        val block = u(b, start + 2) ushr 4
        val rate = u(b, start + 2) and 15
        val flags = u(b, start + 3)
        if (block == 0 || rate == 15 || flags ushr 4 > 10 || flags and 1 != 0 || (flags ushr 1 and 7) in setOf(3, 7)) return false
        val first = u(b, start + 4)
        val length = when {
            first < 128 -> 1
            first in 0xC2..0xDF -> 2
            first in 0xE0..0xEF -> 3
            first in 0xF0..0xF7 -> 4
            first in 0xF8..0xFB -> 5
            first in 0xFC..0xFD -> 6
            first == 0xFE -> 7
            else -> return false
        }
        var end = start + 4 + length
        if (end >= b.size || (start + 5 until end).any { u(b, it) and 0xC0 != 0x80 }) return false
        end += when (block) { 6 -> 1; 7 -> 2; else -> 0 }
        end += when (rate) { 12 -> 1; 13, 14 -> 2; else -> 0 }
        if (end >= b.size) return false
        var crc = 0
        for (i in start until end) {
            crc = crc xor u(b, i)
            repeat(8) { crc = ((crc shl 1) xor if (crc and 128 != 0) 7 else 0) and 255 }
        }
        return crc == u(b, end)
    }

    private fun crc16(b: ByteArray, end: Int): Int {
        var crc = 0
        for (i in 0 until end) crc = crc16Byte(crc, u(b, i))
        return crc
    }

    private fun crc16Byte(previous: Int, byte: Int): Int {
        var crc = previous xor (byte shl 8)
        repeat(8) { crc = ((crc shl 1) xor if (crc and 0x8000 != 0) 0x8005 else 0) and 0xFFFF }
        return crc
    }

    private fun u(b: ByteArray, p: Int) = b[p].toInt() and 255
    private fun le16(b: ByteArray, p: Int) = u(b, p) or (u(b, p + 1) shl 8)
    private fun le32(b: ByteArray, p: Int) = (0..3).fold(0L) { n, i -> n or (u(b, p + i).toLong() shl (8 * i)) }
    private fun be24(b: ByteArray, p: Int) = (u(b, p) shl 16) or (u(b, p + 1) shl 8) or u(b, p + 2)
    private fun matches(b: ByteArray, p: Int, text: String) = p >= 0 && p + text.length <= b.size &&
        text.indices.all { u(b, p + it) == text[it].code }
    private val SAMPLE_RATES = intArrayOf(44100, 48000, 32000)
    private val WAV_GUID_SUFFIX = intArrayOf(0, 0, 0x10, 0, 0x80, 0, 0, 0xAA, 0, 0x38, 0x9B, 0x71)
    private val V1_L1 = intArrayOf(32,64,96,128,160,192,224,256,288,320,352,384,416,448)
    private val V2_L1 = intArrayOf(32,48,56,64,80,96,112,128,144,160,176,192,224,256)
    private val V1_L2 = intArrayOf(32,48,56,64,80,96,112,128,160,192,224,256,320,384)
    private val V1_L3 = intArrayOf(32,40,48,56,64,80,96,112,128,160,192,224,256,320)
    private val V2 = intArrayOf(8,16,24,32,40,48,56,64,80,96,112,128,144,160)
}
