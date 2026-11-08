package ir.musika.engine

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.toList
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SearchCoordinatorTest {
    private class Source(override val id: String, count: Int = 4) : LatestMusicSource, LyricsSearchSource {
        val tracks = (0 until count).map { TrackCandidate(id, "https://example.com/$id/$it", "موزیکا", isComingSoon = false) }
        var resolved = 0
        var failFirstPost = false
        override suspend fun search(query: String) = tracks
        override suspend fun searchLatest(query: String) = tracks
        override suspend fun searchByLyrics(phrase: String, candidatesToCheck: Int) = tracks
        override suspend fun resolve(candidate: TrackCandidate): List<ResolvedAudio> {
            resolved++
            if (failFirstPost && candidate == tracks.first()) error("broken post")
            return listOf(ResolvedAudio(candidate, candidate.pageUrl + "-320.mp3"), ResolvedAudio(candidate, candidate.pageUrl + "-128.mp3"))
        }
    }

    @Test fun searchPageEmitsOnlyVerifiedAudioAndBadResultsDoNotUseTheLimit() = runBlocking {
        val source = Source("test")
        val engine = SearchCoordinator(listOf(source), validate = {
            if (it.track == source.tracks.first()) null else it.copy(validated = true)
        }, staggerMs = 0)
        val events = engine.searchPage("موزیکا", 0, 1, maxCandidates = 2).toList()
        assertTrue(events.none { it is SearchEvent.Candidate })
        assertEquals(source.tracks.drop(1).take(2), events.filterIsInstance<SearchEvent.Playable>().map { it.audio.track })
        assertEquals(SearchEvent.Finished(true), events.last())
        assertEquals(3, source.resolved)
    }

    @Test fun brokenPostsAndBadQualitiesFallBackWithoutFailingTheSource() = runBlocking {
        val source = Source("test", 2).apply { failFirstPost = true }
        val engine = SearchCoordinator(listOf(source), validate = {
            if (it.url.endsWith("320.mp3")) throw java.io.IOException("blocked quality") else it.copy(validated = true)
        }, staggerMs = 0)
        val events = engine.searchPage("موزیکا", 0, 1).toList()
        assertEquals(1, events.filterIsInstance<SearchEvent.Playable>().size)
        assertTrue(events.none { it is SearchEvent.SourceFailed })
    }

    @Test fun validatorMustSetVerifiedFlagAndUnplayableSearchFinishesEmpty() = runBlocking {
        val source = Source("test")
        val engine = SearchCoordinator(listOf(source), validate = { it }, staggerMs = 0)
        val events = engine.searchPage("موزیکا", 0, 1).toList()
        assertTrue(events.none { it is SearchEvent.Candidate || it is SearchEvent.Playable })
        assertEquals(SearchEvent.Finished(false), events.last())
    }

    @Test fun lyricsAndLatestResultsUseTheSameAudioGate() = runBlocking {
        val source = Source("test")
        val engine = SearchCoordinator(listOf(source), validate = {
            if (it.track == source.tracks.last()) it.copy(validated = true) else null
        }, staggerMs = 0)
        val lyrics = engine.searchPage("موزیکا", 0, 1, lyricsOnly = true).toList()
        val latest = engine.latestFromSites("جدید", listOf("test"), candidatesPerSource = 1).toList()
        for (events in listOf(lyrics, latest)) {
            assertTrue(events.none { it is SearchEvent.Candidate })
            assertEquals(listOf(source.tracks.last()), events.filterIsInstance<SearchEvent.Playable>().map { it.audio.track })
        }
    }

    @Test fun recentDiscoveryResultsAreFilteredBeforeResolution() = runBlocking {
        val source = Source("test")
        val engine = SearchCoordinator(listOf(source), validate = { it.copy(validated = true) }, staggerMs = 0)
        val events = engine.latestFromSites("جدید", listOf("test"), candidatesPerSource = 1,
            acceptCandidate = { it == source.tracks.last() }).toList()
        assertEquals(1, events.filterIsInstance<SearchEvent.Playable>().size)
        assertEquals(1, source.resolved)
    }

    @Test fun cachedResultsAvoidResolutionAndValidation() = runBlocking {
        val source = Source("test", 1)
        val cached = ResolvedAudio(source.tracks.first(), "https://example.com/checked.mp3", validated = true)
        val engine = SearchCoordinator(listOf(source), validate = { error("must not probe twice") },
            cachedAudio = { cached }, staggerMs = 0)
        assertEquals(cached, engine.searchPage("موزیکا", 0, 1).toList().filterIsInstance<SearchEvent.Playable>().single().audio)
        assertEquals(0, source.resolved)
    }

    @Test fun concurrencyAndPageSizeStayBoundedWhileProbing() = runBlocking {
        val active = AtomicInteger(); val peak = AtomicInteger()
        val sources = (0..7).map { Source("site$it", 1) }
        val engine = SearchCoordinator(sources, validate = {
            val running = active.incrementAndGet()
            peak.updateAndGet { maxOf(it, running) }
            try { delay(30); it.copy(validated = true) } finally { active.decrementAndGet() }
        }, staggerMs = 0)
        val events = engine.searchPage("موزیکا", 0, 8, maxCandidates = 3, concurrencyOverride = 2).toList()
        assertEquals(3, events.filterIsInstance<SearchEvent.Playable>().size)
        assertTrue(peak.get() <= 2)
        assertEquals(0, active.get())
    }

    @Test fun timeoutCancelsProbesAndReportsNoPlayableResults() = runBlocking {
        var cancelled = false
        val engine = SearchCoordinator(listOf(Source("test", 1)), validate = {
            try { delay(10_000); it.copy(validated = true) } finally { cancelled = true }
        }, staggerMs = 0)
        val events = engine.searchPage("موزیکا", 0, 1, perSourceTimeoutMs = 75, pageTimeoutMs = 500).toList()
        assertTrue(cancelled)
        assertEquals(SearchEvent.Finished(false), events.last())
        assertTrue(events.any { it is SearchEvent.SourceFailed })
    }
}
