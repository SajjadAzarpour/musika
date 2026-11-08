package ir.musika.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** At most two 32 KiB reads, even if a server ignores the first Range request. */
class AudioValidator(private val httpFor: (ResolvedAudio) -> SafeHttp) {
    suspend fun validate(audio: ResolvedAudio): ResolvedAudio? {
        if (audio.expiresAtEpochMs?.let { it <= System.currentTimeMillis() } == true) return null
        val http = httpFor(audio)
        val headers = audio.requestHeaders.filterKeys { it.lowercase() !in setOf("range", "if-range") }
        val first = http.get(audio.url, maxBytes = PROBE_BYTES,
            headers = headers + ("Range" to "bytes=0-${PROBE_BYTES - 1}"), media = true)
        val firstWindow = window(first, 0) ?: return null
        var proof = withContext(Dispatchers.Default) { AudioPayloadProbe.inspect(first.bytes, firstWindow.total) }
        if (proof is AudioPayloadProbe.Result.ReadAt) {
            val tag = first.headers["ETag"]?.takeUnless { it.startsWith("W/") } ?: first.headers["Last-Modified"]
            val next = http.get(audio.url, maxBytes = PROBE_BYTES,
                headers = headers + ("Range" to "bytes=${proof.offset}-${proof.offset + PROBE_BYTES - 1}") +
                    (tag?.let { mapOf("If-Range" to it) } ?: emptyMap()), media = true)
            val nextWindow = window(next, proof.offset) ?: return null
            if (firstWindow.total != null && nextWindow.total != null && firstWindow.total != nextWindow.total) return null
            if (first.headers["ETag"] != null && next.headers["ETag"] != null && first.headers["ETag"] != next.headers["ETag"]) return null
            val continuation = proof
            proof = withContext(Dispatchers.Default) { AudioPayloadProbe.inspect(next.bytes, nextWindow.total, continuation) }
        }
        val valid = proof as? AudioPayloadProbe.Result.Valid ?: return null
        val playbackHeaders = first.requestHeaders.filterKeys { it.lowercase() !in setOf("range", "if-range") }
        return audio.copy(url = first.finalUrl, requestHeaders = playbackHeaders, mimeType = valid.mime, validated = true,
            acceptsRanges = first.status == 206 || first.headers["Accept-Ranges"].equals("bytes", ignoreCase = true))
    }

    private data class Window(val total: Long?)
    private fun window(result: HttpPayload, offset: Long): Window? {
        if (result.status !in setOf(200, 206) || result.bytes.size < 12) return null
        val mime = result.headers["Content-Type"].orEmpty().substringBefore(';').lowercase()
        if ("html" in mime || "json" in mime || mime.startsWith("text/")) return null
        val bodyLength = result.headers["Content-Length"]?.toLongOrNull()
        if (bodyLength != null && (bodyLength <= 0 || result.bytes.size < minOf(PROBE_BYTES.toLong(), bodyLength))) return null
        if (result.status == 200) return if (offset == 0L) Window(bodyLength) else null
        val range = CONTENT_RANGE.matchEntire(result.headers["Content-Range"].orEmpty()) ?: return null
        val start = range.groupValues[1].toLongOrNull() ?: return null
        val end = range.groupValues[2].toLongOrNull() ?: return null
        val total = range.groupValues[3].takeUnless { it == "*" }?.toLongOrNull()
        if (range.groupValues[3] != "*" && total == null) return null
        if (start != offset || end < start || total?.let { it <= end } == true ||
            result.bytes.size.toLong() != minOf(PROBE_BYTES.toLong(), end - start + 1)) return null
        return Window(total)
    }

    companion object {
        private const val PROBE_BYTES = 32_768
        private val CONTENT_RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)", RegexOption.IGNORE_CASE)
    }
}
