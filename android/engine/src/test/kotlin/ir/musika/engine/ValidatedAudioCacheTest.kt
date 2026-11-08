package ir.musika.engine

import org.junit.Assert.*
import org.junit.Test

class ValidatedAudioCacheTest {
    private fun audio(id: String, expires: Long? = null) = ResolvedAudio(
        TrackCandidate("test", "https://example.com/$id", "موزیکا"), "https://example.com/$id.mp3",
        validated = true, expiresAtEpochMs = expires)

    @Test fun onlyVerifiedLinksAreCachedAndExpiryIsRespected() {
        var now = 100L
        val cache = ValidatedAudioCache(ttlMs = 50, nowMs = { now })
        val a = audio("a", expires = 140)
        cache.put(a.copy(validated = false))
        assertNull(cache.get(a.track))
        cache.put(a)
        assertEquals(a, cache.get(a.track))
        now = 140
        assertNull(cache.get(a.track))
        cache.put(a)
        assertNull(cache.get(a.track))
    }

    @Test fun ageAndBackwardsClockChangesRequireRevalidation() {
        var now = 100L
        val cache = ValidatedAudioCache(ttlMs = 50, nowMs = { now })
        val a = audio("a")
        cache.put(a)
        now = 150
        assertNull(cache.get(a.track))
        cache.put(a)
        now = 99
        assertNull(cache.get(a.track))
    }

    @Test fun leastRecentlyUsedLinksAreEvictedAtCapacity() {
        val cache = ValidatedAudioCache(capacity = 2)
        val a = audio("a"); val b = audio("b"); val c = audio("c")
        cache.put(a); cache.put(b)
        cache.get(a.track)
        cache.put(c)
        assertNotNull(cache.get(a.track))
        assertNull(cache.get(b.track))
        assertNotNull(cache.get(c.track))
    }
}
