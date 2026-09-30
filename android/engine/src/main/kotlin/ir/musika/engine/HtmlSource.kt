package ir.musika.engine

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

/** Bounded declarative source. Candidate selectors must be reviewed against real fixtures. */
data class HtmlSourceSpec(
    val id: String,
    val baseUrl: String,
    val searchTemplate: String,
    val resultSelector: String = "article h2 a, h2 a",
    val audioSelector: String = "audio[src], audio source[src], a[href]",
    val mediaHosts: Set<String> = emptySet(),
    val enabled: Boolean = false
)
class HtmlMusicSource(private val spec: HtmlSourceSpec, private val http: SafeHttp) : MusicSource {
    override val id = spec.id
    override suspend fun search(query: String): List<TrackCandidate> {
        require(spec.enabled) { "Source has not been explicitly enabled" }
        require(spec.searchTemplate.count { it == '{' } == 1 && "{query}" in spec.searchTemplate)
        val address = spec.searchTemplate.replace("{query}", URLEncoder.encode(query.take(240), "UTF-8"))
        val result = http.get(address)
        require(result.status == 200) { "HTTP ${result.status}" }
        val doc = Jsoup.parse(result.text(), result.finalUrl)
        return parseSearch(doc, id, spec.resultSelector).take(12)
    }
    override suspend fun resolve(candidate: TrackCandidate): List<ResolvedAudio> {
        require(candidate.sourceId == id)
        val payload = http.get(candidate.pageUrl)
        require(payload.status == 200)
        val doc = Jsoup.parse(payload.text(), payload.finalUrl)
        return extractAudio(doc, candidate, spec.audioSelector, http.scope.allHosts)
    }
    companion object {
        fun parseSearch(doc: Document, id: String, selector: String): List<TrackCandidate> = doc.select(selector)
            .mapNotNull { anchor ->
                val url = anchor.absUrl("href")
                val title = PersianText.cleanDisplayTitle(anchor.text())
                if (url.isBlank() || title.isBlank()) null else TrackCandidate(id, url, title)
            }.distinctBy { it.pageUrl }
        fun extractAudio(doc: Document, track: TrackCandidate, selector: String, allowed: Set<String>): List<ResolvedAudio> =
            doc.select(selector).mapNotNull { el ->
                val url = if (el.hasAttr("src")) el.absUrl("src") else el.absUrl("href")
                val path = runCatching { java.net.URI(url).path.lowercase() }.getOrNull() ?: return@mapNotNull null
                if (!listOf(".mp3", ".m4a", ".flac", ".ogg", ".wav").any(path::endsWith)) return@mapNotNull null
                val host = runCatching { java.net.URI(url).host }.getOrNull()
                if (host !in allowed) return@mapNotNull null
                val label = el.text() + " " + url
                val bitrate = when { "320" in label -> 320; "128" in label -> 128; else -> null }
                ResolvedAudio(track, url, mapOf("Referer" to doc.location()), allowed, bitrateKbps = bitrate)
            }.distinctBy { it.url }.sortedByDescending { it.bitrateKbps ?: 0 }.take(4)
    }
}

class AudioValidator(private val httpFor: (ResolvedAudio) -> SafeHttp) {
    suspend fun validate(audio: ResolvedAudio): ResolvedAudio? {
        if (audio.expiresAtEpochMs != null && audio.expiresAtEpochMs <= System.currentTimeMillis()) return null
        val result = httpFor(audio).get(audio.url, maxBytes = 4096,
            headers = audio.requestHeaders + ("Range" to "bytes=0-4095"), media = true)
        if (result.status !in setOf(200,206)) return null
        val mime = result.headers["Content-Type"]?.substringBefore(';')?.trim()?.lowercase()
        if (mime?.contains("html") == true || mime?.contains("json") == true) return null
        val extension = AudioSniffer.extension(result.bytes) ?: return null
        // MP4/Ogg containers require a deeper audio-track check; do not claim certainty here.
        if (extension in setOf("m4a", "ogg")) return null
        return audio.copy(url = result.finalUrl, mimeType = mime, validated = true,
            acceptsRanges = result.status == 206 || result.headers["Accept-Ranges"] == "bytes")
    }
}
