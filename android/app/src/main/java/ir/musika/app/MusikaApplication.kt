package ir.musika.app

import android.app.Application
import androidx.room.Room
import ir.musika.app.playback.PlaybackSpectrum
import ir.musika.app.storage.*
import ir.musika.app.billing.*
import ir.musika.engine.*
import java.util.concurrent.ConcurrentHashMap

class MusikaApplication : Application() { val graph by lazy { AppGraph(this) } }

/** Live search candidates. Product-owner decision (2026-10-01): enabled for
 *  on-device testing; each adapter is still a first candidate, not an audited
 *  integration. All requests stay bounded (HTTPS allowlist, size caps, timeouts). */
data class LiveSite(
    val id: String,
    val base: String,
    val searchPath: String = "/?s={query}",
    val resultSelector: String = DEFAULT_MUSIC_RESULT_SELECTOR,
    val useWordPressRestSearch: Boolean = false,
)

val liveSites = listOf(
    LiveSite("musicfa", "https://musics-fa.com"),
    LiveSite("upmusics", "https://upmusics.com"),
    LiveSite("rozmusic", "https://rozmusic.com"),
    LiveSite("nex1music", "https://nex1music.com"),
    LiveSite("musiceman", "https://musiceman.net", useWordPressRestSearch = true),
    LiveSite("nicmusic", "https://nicmusic.net", resultSelector = "article header h1 a, article header h2 a"),
    LiveSite("birmusic", "https://bir-music.com", resultSelector = "article h2 a, article h3 a, h2 a, h3 a", useWordPressRestSearch = true),
    LiveSite("musicdel", "https://musicdel.ir", resultSelector = "section.resultsec figure.result > a"),
    LiveSite("tehranmusic", "https://mytehranmusic.com", resultSelector = ".grid-special .grid-item .title a"),
    LiveSite("download1music", "https://download1music.ir"),
    LiveSite("tabamusic", "https://tabamusic.com", resultSelector = "article header h1 a, article header h2 a"),
    LiveSite("mojmusic", "https://mojmusic.ir", resultSelector = "article.post-card .post-title a.title-link"),
    LiveSite("musico", "https://musico.ir"),
    LiveSite("popmusic", "https://pop-music.ir"),
    LiveSite("behmusics", "https://behmusics.com"),
    LiveSite("sound98", "https://sound98.com"),
    LiveSite("avayeirani", "https://avayeirani.com"),
    LiveSite("musicetu", "https://musicetu.com", resultSelector = "article header > a"),
    LiveSite("mypmcmusic", "https://mypmcmusic.com", resultSelector = "section.posts a.post"),
    LiveSite("ahaang", "https://ahaang.com", useWordPressRestSearch = true),
    LiveSite("sakhamusic", "https://sakhamusic.ir"),
    LiveSite("musicsweb", "https://musicsweb.ir"),
    LiveSite("musicx", "https://musicx.ir", resultSelector = ".m-post .m-title a"),
    LiveSite("hitseda", "https://hitseda.com"),
    LiveSite("radioahang", "https://radioahang.com", resultSelector = "article header > a"),
    LiveSite("fazmelody", "https://fazmelody.com", resultSelector = "section.searchpage .results.musics a.mt-3.block"),
    LiveSite("takmusics", "https://takmusics.com"),
    LiveSite("donyamusics", "https://donyamusics.com"),
    LiveSite("sedayenaab", "https://sedayenaab.ir", useWordPressRestSearch = true),
    LiveSite("myspotify", "https://myspotify.ir"),
    LiveSite("mymusicbaran", "https://mymusicbaran.ir", "/search/{query}", useWordPressRestSearch = true),
    LiveSite("musicbaran1", "https://musicbaran1.ir"),
    LiveSite("remixjavan", "https://remixjavan.com", resultSelector = "article.big_post .title > a"),
    LiveSite("iranplaymusic", "https://iranplaymusic.ir"),
    LiveSite("iranhits", "https://iranhits.com"),
    LiveSite("songsun", "https://songsun.ir"),
    LiveSite("vavmusic", "https://vavmusic.com"),
    LiveSite("shirazsongs", "https://shirazsongs.ir"),
    LiveSite("behmelody", "https://behmelody.in", useWordPressRestSearch = true),
    LiveSite("sultanmusics", "https://sultanmusics.com"),
    LiveSite("musicito", "https://musicito.com"),
    LiveSite("takmelody", "https://takmelody.ir"),
    LiveSite("sarvnema", "https://sarvnema.ir", "/music?q={query}", "main .music-grid > a.music-card"),
    LiveSite("leymermusic", "https://leymermusic.ir"),
    LiveSite("musickordi", "https://musickordi.com"),
    LiveSite("musicshomal", "https://musicshomal.com", resultSelector = ".main_contents h3 a"),
    LiveSite("dornamusic", "https://dorna-music.ir"),
    // The supplied fazamusic.com address now redirects to this canonical host.
    LiveSite("fazamusics", "https://fazamusics.com"),
    LiveSite("musicshah", "https://musicshah.ir", useWordPressRestSearch = true),
    LiveSite("justmusic", "https://just-music.ir", resultSelector = "h3 a"),
    LiveSite("golha", "https://golha.co.uk"),
    LiveSite("musicsmehr", "https://musics-mehr.com", resultSelector = "article header.musicmehr-card-header > a"),
)

/** With domain-suffix matching in NetworkScope, the reviewed base host and its
 *  own subdomains (dl5.site.ir …) form the bounded allowlist. */
fun hostVariants(host: String): Set<String> {
    val base = host.removePrefix("www.")
    return setOf(base, "www.$base")
}

class AppGraph(app: Application) {
    internal val playbackSpectrum = PlaybackSpectrum()
    val db = Room.databaseBuilder(app, MusikaDatabase::class.java, "musika.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
        .build()
    val history = ListeningHistory(app)
    val library = LibraryRepository(db)
    val downloads = DownloadRepository(db)
    val billing: BillingProvider = BazaarBillingProvider(app)
    val reconcileOnce = java.util.concurrent.atomic.AtomicBoolean(false)
    val requests = ConcurrentHashMap<String, ResolvedAudio>()
    val downloadRequests = ConcurrentHashMap<String, ResolvedAudio>()
    private val validatedAudio = ValidatedAudioCache()
    val demo = DemoSource()
    val sources: List<MusicSource> = listOf(demo) + liveSites.map { site ->
        val host = java.net.URI(site.base).host
        val media = hostVariants(host)
        val http = SafeHttp(NetworkScope(setOf(host, "www.$host"), media))
        val spec = HtmlSourceSpec(
            id = site.id,
            baseUrl = site.base,
            searchTemplate = site.base + site.searchPath,
            resultSelector = site.resultSelector,
            mediaHosts = media,
            enabled = true,
        )
        if (site.useWordPressRestSearch) {
            WordPressSearchSource(site.id, site.base, http, site.resultSelector, media)
        } else {
            HtmlMusicSource(spec, http)
        }
    }
    private val mediaHttp = ConcurrentHashMap<String, SafeHttp>()
    private val audioValidator = AudioValidator { audio ->
        mediaHttp.computeIfAbsent(audio.track.sourceId) {
            // Match playback/download, which do not inherit a page's cookie session.
            SafeHttp(NetworkScope(audio.allowedHosts, audio.allowedHosts), retainCookies = false)
        }
    }
    val search = SearchCoordinator(sources, validate = ::validateAudio, cachedAudio = validatedAudio::get)

    fun cachedAudio(candidate: TrackCandidate): ResolvedAudio? = validatedAudio.get(candidate)

    private suspend fun validateAudio(audio: ResolvedAudio): ResolvedAudio? {
        val checked = if (audio.track.sourceId == demo.id && audio.url == "asset:///demo.wav")
            audio.copy(validated = true, mimeType = "audio/wav")
        else audioValidator.validate(audio)
        checked?.let(validatedAudio::put)
        return checked
    }

    /** Reuse a recent probe, or recheck an older saved/search result on demand. */
    suspend fun resolveValidated(candidate: TrackCandidate): ResolvedAudio? {
        cachedAudio(candidate)?.let { return it }
        val source = sources.firstOrNull { it.id == candidate.sourceId } ?: return null
        for (option in source.resolve(candidate).take(3)) {
            try { validateAudio(option)?.let { return it } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { /* A failed quality may have a working alternative. */ }
        }
        return null
    }
}
class DemoSource : MusicSource {
    override val id = "demo"
    private val samples = listOf(
        TrackCandidate(id, "demo:autumn", "پاییز آرام", "موزیکا", Variant.ORIGINAL),
        TrackCandidate(id, "demo:night", "شب روشن", "موزیکا", Variant.ORIGINAL),
        TrackCandidate(id, "demo:road", "هم‌مسیر", "موزیکا", Variant.ORIGINAL))
    override suspend fun search(query: String) = samples.filter { TrackMatcher.score(query, it) > 0 || query == "موزیکا" }
    override suspend fun resolve(candidate: TrackCandidate): List<ResolvedAudio> {
        require(candidate.sourceId == id) { "Wrong demo source" }
        return listOf(ResolvedAudio(candidate, "asset:///demo.wav", validated = true, mimeType = "audio/wav"))
    }
}
