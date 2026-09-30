package ir.musika.engine

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicBoolean

/** Structured cancellation, bounded source concurrency, and first CORRECT playable result. */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchCoordinator(
    private val sources: List<MusicSource>,
    private val validate: suspend (ResolvedAudio) -> ResolvedAudio?,
    private val concurrency: Int = 3,
    private val staggerMs: Long = 350,
    private val sourceTimeoutMs: Long = 7_000,
    private val totalTimeoutMs: Long = 15_000,
    private val minimumScore: Double = 1.0
) {
    init { require(concurrency in 1..6); require(totalTimeoutMs > 0); require(minimumScore in 0.0..1.0) }
    fun search(raw: String, firstPlayableOnly: Boolean = true): Flow<SearchEvent> = channelFlow {
        val query = PersianText.normalize(raw).take(240)
        send(SearchEvent.Started(sources.size))
        if (query.isBlank() || sources.isEmpty()) { send(SearchEvent.Finished(false)); return@channelFlow }
        val won = AtomicBoolean(false)
        val found = AtomicBoolean(false)
        val gate = Semaphore(concurrency)
        val stop = CompletableDeferred<Unit>()
        withTimeoutOrNull(totalTimeoutMs) {
            supervisorScope {
                val workers = sources.mapIndexed { index, source -> launch {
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
                                    send(SearchEvent.Candidate(candidate, score))
                                    if (score < minimumScore) continue
                                    for (option in source.resolve(candidate).take(3)) {
                                        val audio = validate(option) ?: continue
                                        if (!audio.validated) continue
                                        found.set(true)
                                        if (!firstPlayableOnly || won.compareAndSet(false, true)) {
                                            send(SearchEvent.Playable(audio, score))
                                            if (firstPlayableOnly) stop.complete(Unit)
                                        }
                                        break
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
}
