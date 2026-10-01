package ir.musika.engine

import kotlinx.coroutines.CancellationException
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

/** Common music card selectors used by sites with a conventional article/card layout. */
val DEFAULT_MUSIC_RESULT_SELECTOR = """
    article h1 a, article h2 a, article h3 a, article h4 a,
    h1 a, h2 a, h3 a, h4 a,
    .post-title a, .entry-title a, .song-title a, .music-title a, .title a,
    article header > a, a.post
""".trimIndent().replace("\n", " ")

/** Bounded declarative source. Candidate selectors are tailored to known result-card layouts. */
data class HtmlSourceSpec(
    val id: String,
    val baseUrl: String,
    val searchTemplate: String,
    val resultSelector: String = DEFAULT_MUSIC_RESULT_SELECTOR,
    val audioSelector: String = "audio[src], audio source[src], a[href]",
    val mediaHosts: Set<String> = emptySet(),
    val enabled: Boolean = false
)
class HtmlMusicSource(private val spec: HtmlSourceSpec, private val http: SafeHttp) : MusicSource, LyricsSearchSource {
    override val id = spec.id
    override suspend fun search(query: String): List<TrackCandidate> {
        require(spec.enabled) { "Source has not been explicitly enabled" }
        require(spec.searchTemplate.count { it == '{' } == 1 && "{query}" in spec.searchTemplate)
        val address = spec.searchTemplate.replace("{query}", encodeQuery(query.take(240)))
        val result = http.get(address)
        require(result.status == 200) { "HTTP ${result.status}" }
        val doc = Jsoup.parse(result.text(), result.finalUrl)
        return parseSearch(doc, id, spec.resultSelector, http.scope.allHosts)
            .map { it to TrackMatcher.score(query, it) }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .take(12)
            .map { it.first }
    }
    override suspend fun resolve(candidate: TrackCandidate): List<ResolvedAudio> {
        require(candidate.sourceId == id)
        val payload = http.get(candidate.pageUrl)
        require(payload.status == 200)
        val doc = Jsoup.parse(payload.text(), payload.finalUrl)
        return extractAudio(doc, candidate, spec.audioSelector, http.scope.allHosts)
    }
    /** Fetch the source page again and pull the lyrics block, when present. */
    suspend fun lyrics(candidate: TrackCandidate): String? {
        require(candidate.sourceId == id)
        val payload = http.get(candidate.pageUrl)
        if (payload.status != 200) return null
        return extractLyrics(Jsoup.parse(payload.text(), payload.finalUrl))
    }

    /**
     * Lyrics mode: the user pastes a line they heard. Site search is full-text,
     * so only pages that truly CONTAIN the normalized phrase survive; tag and
     * category listings are never songs and are skipped without fetching.
     * Bounded: [candidatesToCheck] detail fetches per source.
     */
    override suspend fun searchByLyrics(phrase: String, candidatesToCheck: Int): List<TrackCandidate> {
        require(spec.enabled) { "Source has not been explicitly enabled" }
        val wanted = PersianText.normalize(phrase).take(240)
        if (wanted.isBlank()) return emptyList()
        val address = spec.searchTemplate.replace("{query}", encodeQuery(phrase.take(240)))
        val result = http.get(address)
        if (result.status != 200) return emptyList()
        val doc = Jsoup.parse(result.text(), result.finalUrl)
        val posts = doc.select(spec.resultSelector)
            .mapNotNull { it.absUrl("href").takeIf(String::isNotBlank) }
            .filterNot { it.contains("/tag/") || it.contains("/category/") }
            .distinct()
            .take(candidatesToCheck)
        val found = mutableListOf<TrackCandidate>()
        for (post in posts) {
            try {
                val page = http.get(post)
                if (page.status != 200) continue
                if (!PersianText.normalize(page.text()).contains(wanted)) continue
                val pageDoc = Jsoup.parse(page.text(), page.finalUrl)
                val rawTitle = pageDoc.selectFirst("h1")?.text().takeUnless { it.isNullOrBlank() } ?: pageDoc.title()
                // Split only an explicit «X به نام Y» after removing publishing text.
                val cleanedTitle = PersianText.cleanDisplayTitle(rawTitle)
                val namedSong = Regex("^(.+?)\\s+به\\s+نام\\s+(.+)$").matchEntire(cleanedTitle)
                val artist = namedSong?.groupValues?.get(1)?.trim().orEmpty()
                // «… به نام Y + متن آهنگ» → the song name is Y itself.
                val songName = namedSong?.groupValues?.get(2)?.trim().orEmpty()
                val title = songName.ifBlank { cleanedTitle }
                if (title.isBlank()) continue
                val probe = TrackCandidate(id, post, title, artist)
                val audio = extractAudio(pageDoc, probe, spec.audioSelector, http.scope.allHosts)
                found += probe.copy(coverUrl = audio.firstOrNull()?.track?.coverUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One bad page must not kill the source's lyrics search.
            }
        }
        return found
    }
    companion object {
        private fun encodeQuery(query: String): String = URLEncoder.encode(query, "UTF-8").replace("+", "%20")

        /** Cover images are bounded to the source's own domains like any other fetch. */
        fun coverFor(anchor: org.jsoup.nodes.Element, allowed: Set<String>): String? {
            val scope = anchor.closest("article") ?: anchor.parent() ?: return null
            val img = scope.selectFirst("img[src]") ?: return null
            val url = img.absUrl("src")
            if (url.isBlank()) return null
            val host = runCatching { java.net.URI(url).host }.getOrNull() ?: return null
            if (allowed.none { h -> host == h || host.endsWith(".$h") }) return null
            return url
        }

        fun parseSearch(doc: Document, id: String, selector: String, coverHosts: Set<String> = emptySet()): List<TrackCandidate> = doc.select(selector)
            .mapNotNull { anchor ->
                val url = anchor.absUrl("href")
                val title = PersianText.cleanDisplayTitle(anchor.text())
                if (url.isBlank() || title.isBlank()) null
                else TrackCandidate(id, url, title, coverUrl = coverFor(anchor, coverHosts))
            }.distinctBy { it.pageUrl }
        fun extractAudio(doc: Document, track: TrackCandidate, selector: String, allowed: Set<String>): List<ResolvedAudio> =
            doc.select(selector).mapNotNull { el ->
                val url = if (el.hasAttr("src")) el.absUrl("src") else el.absUrl("href")
                val path = runCatching { java.net.URI(url).path.lowercase() }.getOrNull() ?: return@mapNotNull null
                if (!listOf(".mp3", ".m4a", ".flac", ".ogg", ".wav").any(path::endsWith)) return@mapNotNull null
                val host = runCatching { java.net.URI(url).host }.getOrNull() ?: return@mapNotNull null
                if (allowed.none { h -> host == h || host.endsWith(".$h") }) return@mapNotNull null
                val label = el.text() + " " + url
                val bitrate = when { "320" in label -> 320; "128" in label -> 128; else -> null }
                val cover = runCatching {
                    doc.selectFirst("meta[property=og:image]")?.attr("content")?.takeIf { it.startsWith("http") }
                        ?.let { raw ->
                            val coverHost = runCatching { java.net.URI(raw).host }.getOrNull()
                            raw.takeIf { coverHost != null && allowed.any { h -> coverHost == h || coverHost.endsWith(".$h") } }
                        }
                }.getOrNull()
                ResolvedAudio(track.copy(coverUrl = cover ?: track.coverUrl), url, mapOf("Referer" to doc.location()), allowed, bitrateKbps = bitrate)
            }.distinctBy { it.url }.sortedByDescending { it.bitrateKbps ?: 0 }.take(4)

        /** Bounded lyrics extraction: long paragraphs from the post body, when
         *  the page carries them. Returns null when there is no lyrics block. */
        fun extractLyrics(doc: Document): String? {
            val blocks = doc.select("article p, .entry-content p, .content p, .lyrics p, .matn p")
            val lines = blocks.map { it.text().trim() }
                .filter { it.length >= 25 && !it.startsWith("دانلود") && !it.contains("لینک دانلود") && !it.contains("پخش آنلاین") }
                // Drop Latin-only site boilerplate lines (Download New Song … etc).
                .filterNot { Regex("[A-Za-z]{4,}").containsMatchIn(it) && !Regex("[؀-ۿ]{3,}").containsMatchIn(it) }
                .distinct()
            if (lines.size < 2) return null
            return lines.joinToString("\n").take(8000)
        }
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
