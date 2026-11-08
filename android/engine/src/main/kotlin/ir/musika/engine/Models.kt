package ir.musika.engine

enum class Variant { ORIGINAL, LIVE, REMIX, COVER, DEMO, UNKNOWN }
data class TrackCandidate(
    val sourceId: String,
    val pageUrl: String,
    val title: String,
    val artist: String = "",
    val variant: Variant = Variant.UNKNOWN,
    val durationMs: Long? = null,
    val coverUrl: String? = null,
    val isComingSoon: Boolean = false
) {
    // Provider-scoped identity until metadata establishes a trustworthy canonical match.
    val provisionalId: String get() = sha256("$sourceId|$pageUrl")
}
data class ResolvedAudio(
    val track: TrackCandidate,
    val url: String,
    val requestHeaders: Map<String, String> = emptyMap(),
    val allowedHosts: Set<String> = emptySet(),
    val mimeType: String? = null,
    val bitrateKbps: Int? = null,
    val expiresAtEpochMs: Long? = null,
    val acceptsRanges: Boolean = false,
    val validated: Boolean = false
)
interface MusicSource {
    val id: String
    suspend fun search(query: String): List<TrackCandidate>
    suspend fun resolve(candidate: TrackCandidate): List<ResolvedAudio>
}

/** A lightweight search endpoint for finding current releases without scoring
 *  every result against a generic discovery phrase. */
interface LatestMusicSource : MusicSource {
    suspend fun searchLatest(query: String): List<TrackCandidate>
}

interface LyricsSearchSource {
    suspend fun searchByLyrics(phrase: String, candidatesToCheck: Int = 3): List<TrackCandidate>
}
fun sha256(text: String): String = java.security.MessageDigest.getInstance("SHA-256")
    .digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
sealed interface SearchEvent {
    data class Started(val sourceCount: Int) : SearchEvent
    data class Candidate(val track: TrackCandidate, val score: Double) : SearchEvent
    data class Playable(val audio: ResolvedAudio, val score: Double) : SearchEvent
    data class SourceFailed(val id: String, val reason: String) : SearchEvent
    data class Finished(val foundPlayable: Boolean) : SearchEvent
}
