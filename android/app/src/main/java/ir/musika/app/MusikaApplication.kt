package ir.musika.app

import android.app.Application
import androidx.room.Room
import ir.musika.app.storage.*
import ir.musika.app.billing.*
import ir.musika.engine.*
import java.util.concurrent.ConcurrentHashMap

class MusikaApplication : Application() { val graph by lazy { AppGraph(this) } }

/** Live search candidates. Product-owner decision (2026-10-01): enabled for
 *  on-device testing; each adapter is still a first candidate, not an audited
 *  integration. All requests stay bounded (HTTPS allowlist, size caps, timeouts). */
data class LiveSite(val id: String, val base: String)

val liveSites = listOf(
    LiveSite("musicfa", "https://musics-fa.com"),
    LiveSite("upmusics", "https://upmusics.com"),
    LiveSite("rozmusic", "https://rozmusic.com"),
    LiveSite("nex1music", "https://nex1music.com"),
    LiveSite("musiceman", "https://musiceman.net"),
    LiveSite("nicmusic", "https://nicmusic.net"),
    LiveSite("birmusic", "https://bir-music.com"),
    LiveSite("musicdel", "https://musicdel.ir"),
    LiveSite("tehranmusic", "https://mytehranmusic.com"),
    LiveSite("download1music", "https://download1music.ir"),
)

/** With domain-suffix matching in NetworkScope, the reviewed base host and its
 *  own subdomains (dl5.site.ir …) form the bounded allowlist. */
fun hostVariants(host: String): Set<String> {
    val base = host.removePrefix("www.")
    return setOf(base, "www.$base")
}

class AppGraph(app: Application) {
    val db = Room.databaseBuilder(app, MusikaDatabase::class.java, "musika.db")
        .addMigrations(MIGRATION_1_2)
        .build()
    val library = LibraryRepository(db)
    val downloads = DownloadRepository(db)
    /** Real store billing is still unconfigured; debug builds get a clearly
     *  labeled test provider so the full download flow can be exercised. */
    val billing: BillingProvider =
        if (BuildConfig.DEBUG) TestBillingProvider(app) else UnconfiguredBillingProvider()
    val reconcileOnce = java.util.concurrent.atomic.AtomicBoolean(false)
    val requests = ConcurrentHashMap<String, ResolvedAudio>()
    val downloadRequests = ConcurrentHashMap<String, ResolvedAudio>()
    val demo = DemoSource()
    val sources: List<MusicSource> = listOf(demo) + liveSites.map { site ->
        val host = java.net.URI(site.base).host
        val media = hostVariants(host)
        val spec = HtmlSourceSpec(
            id = site.id,
            baseUrl = site.base,
            searchTemplate = "${site.base}/?s={query}",
            mediaHosts = media,
            enabled = true,
        )
        HtmlMusicSource(spec, SafeHttp(NetworkScope(setOf(host, "www.$host"), media)))
    }
    private val audioValidator = AudioValidator { audio ->
        SafeHttp(NetworkScope(audio.allowedHosts, audio.allowedHosts))
    }
    val search = SearchCoordinator(sources, validate = { audio ->
        if (audio.url == "asset:///demo.wav") audio.copy(validated = true, mimeType = "audio/wav")
        else audioValidator.validate(audio)
    })

    /** Resolve + probe-validate a candidate on demand (play/download of a result
     *  that the coordinator did not already resolve). */
    suspend fun resolveValidated(candidate: TrackCandidate): ResolvedAudio? {
        if (candidate.sourceId == demo.id) return demo.resolve(candidate).firstOrNull()
        val source = sources.firstOrNull { it.id == candidate.sourceId } ?: return null
        for (option in source.resolve(candidate)) {
            audioValidator.validate(option)?.let { return it }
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
