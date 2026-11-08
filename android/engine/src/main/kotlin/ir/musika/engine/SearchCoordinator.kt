package ir.musika.engine

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Structured cancellation, bounded source concurrency, and first CORRECT playable result. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchCoordinator(
    private val sources: List<MusicSource>,
    private val validate: suspend (ResolvedAudio) -> ResolvedAudio?,
    private val concurrency: Int = 3,
    private val staggerMs: Long = 350,
    private val sourceTimeoutMs: Long = 7_000,
    private val totalTimeoutMs: Long = 15_000,
    private val minimumScore: Double = 1.0,
    private val cachedAudio: (TrackCandidate) -> ResolvedAudio? = { null },
) {
    private val sourcesById = sources.associateBy { it.id }

    init {
        require(sourcesById.size == sources.size) { "Music source ids must be unique" }
        require(concurrency in 1..6)
        require(totalTimeoutMs > 0)
        require(minimumScore in 0.0..1.0)
    }
    val sourceCount: Int get() = sources.size

    private fun sourcesInOrder(orderedSourceIds: List<String>): List<MusicSource> {
        require(orderedSourceIds.size == sources.size && orderedSourceIds.toSet() == sourcesById.keys) {
            "Source order must contain each configured source exactly once"
        }
        return orderedSourceIds.map(sourcesById::getValue)
    }

    /** Only playable results leave the source window. Page reads and audio probes
     * share the same concurrency permit, including for lyrics and discovery. */
    fun searchPage(
        raw: String,
        sourceOffset: Int,
        sourceLimit: Int,
        maxCandidates: Int = 20,
        lyricsOnly: Boolean = false,
        perSourceTimeoutMs: Long = sourceTimeoutMs,
        pageTimeoutMs: Long = totalTimeoutMs,
        orderedSourceIds: List<String> = sources.map { it.id },
        concurrencyOverride: Int = concurrency,
    ): Flow<SearchEvent> = channelFlow {
        require(sourceOffset >= 0 && sourceLimit > 0 && maxCandidates > 0)
        require(perSourceTimeoutMs > 0 && pageTimeoutMs > 0)
        require(concurrencyOverride in 1..6)
        val query = PersianText.normalize(raw).take(240)
        val orderedSources = sourcesInOrder(orderedSourceIds)
        val pageSources = orderedSources.drop(sourceOffset).take(sourceLimit)
        send(SearchEvent.Started(pageSources.size))
        if (query.isBlank() || pageSources.isEmpty()) { send(SearchEvent.Finished(false)); return@channelFlow }

        val emittedIds = ConcurrentHashMap.newKeySet<String>()
        val emittedCount = AtomicInteger()
        val found = AtomicBoolean(false)
        val gate = Semaphore(concurrencyOverride)
        withTimeoutOrNull(pageTimeoutMs) {
            supervisorScope {
                val workers = pageSources.mapIndexed { index, source -> launch {
                    delay((index / concurrencyOverride) * staggerMs)
                    gate.withPermit {
                        try {
                            val inTime = withTimeoutOrNull(perSourceTimeoutMs) {
                                val matches = if (lyricsOnly) {
                                    (source as? LyricsSearchSource)?.searchByLyrics(query, candidatesToCheck = 1)
                                        .orEmpty().map { it to 1.0 }
                                } else {
                                    source.search(query).take(12)
                                        .map { it to TrackMatcher.score(query, it) }
                                        .filter { it.second > 0.0 }
                                        .sortedByDescending { it.second }
                                }
                                for ((candidate, score) in matches) {
                                    ensureActive()
                                    if (emittedCount.get() >= maxCandidates) break
                                    if (!emittedIds.add(candidate.provisionalId)) continue
                                    val audio = resolvePlayable(source, candidate) ?: continue
                                    if (emittedCount.incrementAndGet() > maxCandidates) continue
                                    found.set(true)
                                    send(SearchEvent.Playable(audio, score))
                                }
                                true
                            }
                            if (inTime == null) send(SearchEvent.SourceFailed(source.id, "timeout"))
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) {
                            // Failure payloads intentionally omit URLs, cookies, and search terms.
                            send(SearchEvent.SourceFailed(source.id, e.javaClass.simpleName))
                        }
                    }
                } }
                workers.joinAll()
            }
        }
        send(SearchEvent.Finished(found.get()))
    }

    /** A bounded, caller-randomized window of verified current releases. */
    fun latestFromSites(
        query: String,
        orderedSourceIds: List<String>,
        sourceOffset: Int = 0,
        sourceLimit: Int = 24,
        candidatesPerSource: Int = 4,
        perSourceTimeoutMs: Long = 4_500,
        pageTimeoutMs: Long = 12_000,
        concurrencyOverride: Int = 3,
        acceptCandidate: (TrackCandidate) -> Boolean = { true },
    ): Flow<SearchEvent> = channelFlow {
        require(sourceOffset >= 0 && sourceLimit > 0 && candidatesPerSource > 0)
        require(perSourceTimeoutMs > 0 && pageTimeoutMs > 0)
        require(concurrencyOverride in 1..6)
        val normalizedQuery = PersianText.normalize(query).take(240)
        val orderedSources = sourcesInOrder(orderedSourceIds)
        val latestSources = orderedSources.filterIsInstance<LatestMusicSource>()
        val pageSources = latestSources.drop(sourceOffset).take(sourceLimit)
        send(SearchEvent.Started(pageSources.size))
        if (normalizedQuery.isBlank() || pageSources.isEmpty()) {
            send(SearchEvent.Finished(false))
            return@channelFlow
        }

        val emittedIds = ConcurrentHashMap.newKeySet<String>()
        val found = AtomicBoolean(false)
        val gate = Semaphore(concurrencyOverride)
        withTimeoutOrNull(pageTimeoutMs) {
            supervisorScope {
                val workers = pageSources.mapIndexed { index, source -> launch {
                    delay((index / concurrencyOverride) * staggerMs)
                    gate.withPermit {
                        try {
                            val inTime = withTimeoutOrNull(perSourceTimeoutMs) {
                                var emitted = 0
                                for (candidate in source.searchLatest(normalizedQuery).take(12).shuffled()) {
                                    ensureActive()
                                    if (emitted >= candidatesPerSource) break
                                    if (!acceptCandidate(candidate) || !emittedIds.add(candidate.provisionalId)) continue
                                    val audio = resolvePlayable(source, candidate) ?: continue
                                    found.set(true)
                                    emitted++
                                    send(SearchEvent.Playable(audio, 1.0))
                                }
                                true
                            }
                            if (inTime == null) send(SearchEvent.SourceFailed(source.id, "timeout"))
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) {
                            send(SearchEvent.SourceFailed(source.id, e.javaClass.simpleName))
                        }
                    }
                } }
                workers.joinAll()
            }
        }
        send(SearchEvent.Finished(found.get()))
    }

    fun search(raw: String, firstPlayableOnly: Boolean = true): Flow<SearchEvent> = channelFlow {
        val query = PersianText.normalize(raw).take(240)
        val randomizedSources = sources.shuffled()
        send(SearchEvent.Started(randomizedSources.size))
        if (query.isBlank() || randomizedSources.isEmpty()) { send(SearchEvent.Finished(false)); return@channelFlow }
        val won = AtomicBoolean(false)
        val found = AtomicBoolean(false)
        val gate = Semaphore(concurrency)
        val stop = CompletableDeferred<Unit>()
        withTimeoutOrNull(totalTimeoutMs) {
            supervisorScope {
                val workers = randomizedSources.mapIndexed { index, source -> launch {
                    delay((index / concurrency) * staggerMs)
                    gate.withPermit {
                        if (firstPlayableOnly && won.get()) return@withPermit
                        try {
                            val inTime = withTimeoutOrNull(sourceTimeoutMs) {
                                val candidates = source.search(query).take(12)
                                    .map { it to TrackMatcher.score(query, it) }.sortedByDescending { it.second }
                                for ((candidate, score) in candidates.take(4)) {
                                    ensureActive()
                                    if (score <= 0.0) continue
                                    if (score < minimumScore) continue
                                    val audio = resolvePlayable(source, candidate) ?: continue
                                    found.set(true)
                                    if (!firstPlayableOnly || won.compareAndSet(false, true)) {
                                        send(SearchEvent.Playable(audio, score))
                                        if (firstPlayableOnly) stop.complete(Unit)
                                    }
                                    if (firstPlayableOnly && won.get()) break
                                }
                                true
                            }
                            if (inTime == null) send(SearchEvent.SourceFailed(source.id, "timeout"))
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) {
                            // No URLs, cookies, or search terms in failure logs.
                            send(SearchEvent.SourceFailed(source.id, e.javaClass.simpleName))
                        }
                    }
                } }
                val watcher = launch { workers.joinAll(); stop.complete(Unit) }
                stop.await()
                if (firstPlayableOnly && won.get()) workers.forEach { it.cancel() }
                workers.joinAll(); watcher.cancelAndJoin()
            }
        }
        send(SearchEvent.Finished(found.get()))
    }

    private suspend fun resolvePlayable(source: MusicSource, candidate: TrackCandidate): ResolvedAudio? {
        if (candidate.isComingSoon) return null
        cachedAudio(candidate)?.takeIf { it.validated }?.let { return it }
        // One bad post or quality must not hide the rest of a site's results.
        // The enclosing source/page deadlines still cancel every network call.
        return withTimeoutOrNull(4_000) {
            val options = try { source.resolve(candidate).take(3) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { return@withTimeoutOrNull null }
            for (option in options) {
                val checked = try {
                    withTimeoutOrNull(2_000) { validate(option) }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { null }
                if (checked?.validated == true) return@withTimeoutOrNull checked
            }
            null
        }
    }
}
