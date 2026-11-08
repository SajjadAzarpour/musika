package ir.musika.app

import ir.musika.engine.HtmlMusicSource
import ir.musika.engine.HtmlSourceSpec
import ir.musika.engine.LyricsSearchSource
import ir.musika.engine.LatestMusicSource
import ir.musika.engine.PersianText
import ir.musika.engine.ResolvedAudio
import ir.musika.engine.SafeHttp
import ir.musika.engine.TrackCandidate
import ir.musika.engine.TrackMatcher
import org.jsoup.Jsoup
import org.json.JSONArray
import java.net.URLEncoder

/** Uses the site's bounded public WordPress search API, then delegates post pages to the HTML resolver. */
class WordPressSearchSource(
    override val id: String,
    private val baseUrl: String,
    private val http: SafeHttp,
    private val resultSelector: String,
    mediaHosts: Set<String>,
) : LatestMusicSource, LyricsSearchSource {
    private val detailSource = HtmlMusicSource(
        HtmlSourceSpec(
            id = id,
            baseUrl = baseUrl,
            searchTemplate = "$baseUrl/?s={query}",
            resultSelector = resultSelector,
            mediaHosts = mediaHosts,
            enabled = true,
        ),
        http,
    )

    override suspend fun search(query: String): List<TrackCandidate> {
        val encoded = URLEncoder.encode(query.take(240), "UTF-8").replace("+", "%20")
        val address = "$baseUrl/wp-json/wp/v2/search?search=$encoded&per_page=12"
        val result = http.get(address, maxBytes = 262_144, headers = mapOf("Accept" to "application/json"))
        require(result.status == 200) { "HTTP ${result.status}" }
        val matches = JSONArray(result.text())
        return (0 until minOf(matches.length(), 12)).mapNotNull { index ->
            val item = matches.optJSONObject(index) ?: return@mapNotNull null
            val rawTitle = item.optString("title").takeUnless { it == "null" }.orEmpty()
            val title = PersianText.cleanDisplayTitle(Jsoup.parse(rawTitle).text())
            val rawUrl = item.optString("url").takeUnless { it == "null" }.orEmpty()
            if (title.isBlank() || rawUrl.isBlank()) return@mapNotNull null
            val safeUrl = runCatching { http.scope.requireAllowed(rawUrl).toString() }.getOrNull() ?: return@mapNotNull null
            TrackCandidate(id, safeUrl, title)
        }.map { it to TrackMatcher.score(query, it) }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .take(12)
            .map { it.first }
    }

    override suspend fun searchLatest(query: String): List<TrackCandidate> {
        val normalized = PersianText.normalize(query).take(240)
        if (normalized.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(normalized, "UTF-8").replace("+", "%20")
        val address = "$baseUrl/wp-json/wp/v2/search?search=$encoded&per_page=12"
        val result = http.get(address, maxBytes = 262_144, headers = mapOf("Accept" to "application/json"))
        require(result.status == 200) { "HTTP ${result.status}" }
        val matches = JSONArray(result.text())
        return (0 until minOf(matches.length(), 12)).mapNotNull { index ->
            val item = matches.optJSONObject(index) ?: return@mapNotNull null
            val rawTitle = item.optString("title").takeUnless { it == "null" }.orEmpty()
            val title = PersianText.cleanDisplayTitle(Jsoup.parse(rawTitle).text())
            val rawUrl = item.optString("url").takeUnless { it == "null" }.orEmpty()
            if (title.isBlank() || rawUrl.isBlank()) return@mapNotNull null
            val safeUrl = runCatching { http.scope.requireAllowed(rawUrl).toString() }.getOrNull() ?: return@mapNotNull null
            TrackCandidate(id, safeUrl, title)
        }
    }

    override suspend fun resolve(candidate: TrackCandidate): List<ResolvedAudio> = detailSource.resolve(candidate)

    override suspend fun searchByLyrics(phrase: String, candidatesToCheck: Int): List<TrackCandidate> {
        val wanted = PersianText.normalize(phrase).take(240)
        if (wanted.isBlank()) return emptyList()
        return search(phrase).take(candidatesToCheck.coerceIn(1, 3)).filter { candidate ->
            detailSource.lyrics(candidate)?.let { PersianText.normalize(it).contains(wanted) } == true
        }
    }
}
