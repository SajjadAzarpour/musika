package ir.musika.engine

/** Short-lived, bounded links for results that have actually passed an audio probe.
 * This is separate from the media-session playback allowlist. */
class ValidatedAudioCache(
    private val capacity: Int = 256,
    private val ttlMs: Long = 180_000,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private data class Entry(val audio: ResolvedAudio, val checkedAt: Long)
    private val entries = LinkedHashMap<String, Entry>(capacity, 0.75f, true)

    init { require(capacity > 0 && ttlMs > 0) }

    @Synchronized fun put(audio: ResolvedAudio) {
        val now = nowMs()
        if (!audio.validated || audio.expiresAtEpochMs?.let { it <= now } == true) return
        entries[audio.track.provisionalId] = Entry(audio, now)
        while (entries.size > capacity) entries.remove(entries.keys.first())
    }

    @Synchronized fun get(candidate: TrackCandidate): ResolvedAudio? {
        val id = candidate.provisionalId
        val entry = entries[id] ?: return null
        val now = nowMs()
        if (now < entry.checkedAt || now - entry.checkedAt >= ttlMs ||
            entry.audio.expiresAtEpochMs?.let { it <= now } == true) {
            entries.remove(id)
            return null
        }
        return entry.audio
    }
}
