package ir.musika.app

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.*
import androidx.media3.common.*
import androidx.media3.session.*
import ir.musika.engine.*
import ir.musika.app.billing.PurchaseResult
import ir.musika.app.billing.BillingException
import ir.musika.app.billing.planForProduct
import ir.musika.app.billing.SubscriptionPlan
import androidx.activity.result.ActivityResultRegistry
import ir.musika.app.storage.*
import ir.musika.app.download.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

data class PlayerUiState(
    val candidate: TrackCandidate? = null,
    val coverUrl: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val preparingId: String? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatAll: Boolean = false,
    val queue: List<TrackCandidate> = emptyList(),
    val queueIndex: Int = -1,
)

enum class SearchOutcome { IDLE, SEARCHING, COMPLETE, EMPTY, FAILED, STOPPED }

data class DownloadQuotaPrompt(val productId: String?, val limit: Int, val used: Int, val reserved: Int)

data class HomeNewMusicState(
    val tracks: List<TrackCandidate> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val graph = (app as MusikaApplication).graph
    private val _downloadQuotaPrompt = MutableStateFlow<DownloadQuotaPrompt?>(null)
    val downloadQuotaPrompt = _downloadQuotaPrompt.asStateFlow()
    fun dismissDownloadQuotaPrompt() { _downloadQuotaPrompt.value = null }
    val recentTracks = graph.history.recent
    val recentSearches = graph.history.searches
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()
    private val _submittedQuery = MutableStateFlow("")
    val submittedQuery = _submittedQuery.asStateFlow()
    private val _submittedLyricsMode = MutableStateFlow(false)
    val submittedLyricsMode = _submittedLyricsMode.asStateFlow()
    private val _searchOutcome = MutableStateFlow(SearchOutcome.IDLE)
    val searchOutcome = _searchOutcome.asStateFlow()
    private val _lyricsMode = MutableStateFlow(false)
    val lyricsMode = _lyricsMode.asStateFlow()
    private val _hasSearched = MutableStateFlow(false)
    val hasSearched = _hasSearched.asStateFlow()
    fun setSearchQuery(value: String) {
        _searchQuery.value = value.take(150)
        if (value.isBlank()) {
            ++searchGeneration
            searchJob?.cancel()
            _searching.value = false
            _loadingMoreResults.value = false
            _canLoadMoreResults.value = false
            activeSearchPageOffset = null
            nextSearchSourceOffset = 0
            orderedSearchSourceIds = emptyList()
            _searchOutcome.value = SearchOutcome.IDLE
            _hasSearched.value = false
            _results.value = emptyList()
            _scores.value = emptyMap()
            alternateSearchResults = emptyList()
            _submittedQuery.value = ""
        }
    }
    fun setLyricsMode(value: Boolean) { _lyricsMode.value = value }
    fun clearSearchHistory() = graph.history.clearSearches()
    fun removeSearchHistory(entry: RecentSearch) = graph.history.removeSearch(entry)
    fun cancelSearch() {
        if (!_searching.value && !_loadingMoreResults.value) return
        activeSearchPageOffset?.let { nextSearchSourceOffset = it }
        _canLoadMoreResults.value = nextSearchSourceOffset < orderedSearchSourceIds.size && alternateSearchResults.size < maxSearchResults
        ++searchGeneration
        searchJob?.cancel()
        _searching.value = false
        _loadingMoreResults.value = false
        _searchOutcome.value = SearchOutcome.STOPPED
    }
    fun clearListeningHistory() = graph.history.clearRecent()
    fun clearMessage(message: String) { if (_message.value == message) _message.value = "" }
    val tracks = graph.db.music().observeTracks()
    val availableDownloads = tracks.map { saved -> saved.filter { it.hasDownloadedAudio() } }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favoriteTracks = graph.db.music().observeFavoriteTracks()
    val homeTracks = graph.db.music().observeHomeTracks()
    val collections = graph.db.music().observeCollections()
    val collectionSummaries = graph.db.music().observeCollectionSummaries()
    val freeUsed = graph.db.music().observeFreeUsed()
    val subscriptionDownloadUsed = graph.db.music().observeSubscriptionUsed()
    val downloads = graph.db.music().observeDownloads()
    private val _preparingDownloads = MutableStateFlow<Map<String, TrackCandidate>>(emptyMap())
    val preparingDownloads = _preparingDownloads.asStateFlow()

    private val _homeNewMusic = MutableStateFlow(HomeNewMusicState())
    val homeNewMusic = _homeNewMusic.asStateFlow()

    private fun preparingDownload(track: TrackCandidate, work: suspend () -> Unit) {
        if (_preparingDownloads.value.values.any { SearchResultGrouping.sameResult(it, track) }) return
        _preparingDownloads.update { it + (track.provisionalId to track) }
        action {
            try { work() }
            finally { _preparingDownloads.update { it - track.provisionalId } }
        }
    }

    private val _results = MutableStateFlow<List<TrackCandidate>>(emptyList())
    val results = _results.asStateFlow()
    private val _scores = MutableStateFlow<Map<String, Double>>(emptyMap())
    val scores = _scores.asStateFlow()
    private val _message = MutableStateFlow("")
    val message = _message.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching = _searching.asStateFlow()
    private val _loadingMoreResults = MutableStateFlow(false)
    val loadingMoreResults = _loadingMoreResults.asStateFlow()
    private val _canLoadMoreResults = MutableStateFlow(false)
    val canLoadMoreResults = _canLoadMoreResults.asStateFlow()
    private val _player = MutableStateFlow(PlayerUiState())
    val player = _player.asStateFlow()
    private val _showPlayer = MutableStateFlow(false)
    val showPlayer = _showPlayer.asStateFlow()
    private val _premiumActive = MutableStateFlow(false)
    val premiumActive = _premiumActive.asStateFlow()
    private val _subscriptionEntitlement = MutableStateFlow(Entitlement())
    val subscriptionEntitlement = _subscriptionEntitlement.asStateFlow()
    val billingConfigured = graph.billing.configured
    private val _billingBusy = MutableStateFlow(false)
    val billingBusy = _billingBusy.asStateFlow()
    private val _purchaseInProgress = MutableStateFlow(false)
    val purchaseInProgress = _purchaseInProgress.asStateFlow()
    private val _subscriptionWelcome = MutableStateFlow<String?>(null)
    val subscriptionWelcome = _subscriptionWelcome.asStateFlow()
    fun dismissSubscriptionWelcome() { _subscriptionWelcome.value = null }
    private val _billingMessage = MutableStateFlow("")
    val billingMessage = _billingMessage.asStateFlow()
    private val _subscriptionPrices = MutableStateFlow<Map<String, String>>(emptyMap())
    val subscriptionPrices = _subscriptionPrices.asStateFlow()
    private val _lyrics = MutableStateFlow<String?>(null)
    val lyrics = _lyrics.asStateFlow()
    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading = _lyricsLoading.asStateFlow()

    private var searchJob: Job? = null
    private var homeNewMusicJob: Job? = null
    private var homeNewMusicGeneration = 0
    private var homeNewMusicRequested = false
    private var previousHomeNewMusicSourceId: String? = null
    private val recentlyShownHomeNewMusic = mutableListOf<TrackCandidate>()
    private var playbackJob: Job? = null
    private var lyricsJob: Job? = null
    private var positionJob: Job? = null
    private var searchGeneration = 0
    private var playbackGeneration = 0
    private var lyricsGeneration = 0
    private val shuffleVisited = mutableSetOf<Int>()
    private var alternateSearchResults = emptyList<TrackCandidate>()
    private var activeSearchTerm = ""
    private var lyricsSearch = false
    private var nextSearchSourceOffset = 0
    private var activeSearchPageOffset: Int? = null
    private var orderedSearchSourceIds = emptyList<String>()
    private var previousSearchFirstSourceId: String? = null
    private val seenSearchResultIds = mutableSetOf<String>()
    private val failedSearchSources = mutableSetOf<String>()
    private val searchSourceBatchSize = 8
    private val pageCandidateLimit = 20
    private val perSourceSearchTimeoutMs = 9_000L
    private val searchPageTimeoutMs = 30_000L
    private val maxSearchResults = 120
    private var controller: MediaController? = null
    private var endedTrackId: String? = null
    private val controllerFuture = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, ir.musika.app.playback.PlaybackService::class.java))
    ).buildAsync()

    init {
        controllerFuture.addListener({
            runCatching {
                controller = controllerFuture.get().also { c ->
                    c.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _player.update { it.copy(isPlaying = isPlaying) }
                            if (isPlaying) _player.value.candidate?.let { graph.history.played(it) }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            _player.update { it.copy(isPlaying = false, isBuffering = false, preparingId = null) }
                            playbackError()
                        }

                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            endedTrackId = null
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            _player.update { it.copy(isBuffering = playbackState == Player.STATE_BUFFERING) }
                            if (playbackState == Player.STATE_ENDED) {
                                val endedId = c.currentMediaItem?.mediaId ?: return
                                if (endedTrackId != endedId) {
                                    endedTrackId = endedId
                                    next()
                                }
                            }
                        }
                    })
                    restoreConnectedPlayer(c)
                }
            }
        }, ContextCompat.getMainExecutor(app))
        // Reconcile interrupted jobs once per process; never clear live reservations on rotation.
        viewModelScope.launch { if (graph.reconcileOnce.compareAndSet(false, true)) graph.db.music().markInterrupted() }
    }

    fun setUiVisible(visible: Boolean) {
        positionJob?.cancel()
        positionJob = if (visible) viewModelScope.launch {
            while (isActive) {
                controller?.let { c ->
                    _player.update {
                        it.copy(
                            positionMs = c.currentPosition.coerceAtLeast(0),
                            durationMs = if (c.duration == C.TIME_UNSET) 0 else c.duration.coerceAtLeast(0),
                        )
                    }
                }
                delay(if (controller?.isPlaying == true) 500 else 1500)
            }
        } else null
    }

    private fun restoreConnectedPlayer(control: MediaController) {
        val id = control.currentMediaItem?.mediaId ?: return
        viewModelScope.launch {
            val candidate = graph.db.music().track(id)?.candidate()
                ?: graph.history.recent.value.firstOrNull { it.provisionalId == id }
                ?: return@launch
            if (_player.value.candidate != null || control.currentMediaItem?.mediaId != id) return@launch
            _player.value = PlayerUiState(candidate = candidate, coverUrl = candidate.coverUrl,
                isPlaying = control.isPlaying, isBuffering = control.playbackState == Player.STATE_BUFFERING,
                positionMs = control.currentPosition.coerceAtLeast(0),
                durationMs = if (control.duration == C.TIME_UNSET) 0 else control.duration.coerceAtLeast(0),
                queue = listOf(candidate), queueIndex = 0)
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun search(query: String, explore: Boolean = false) {
        if (query.isBlank()) { _message.value = "نام آهنگ یا خواننده را بنویس"; return }
        _searchQuery.value = query.trim().take(150)
        val term = _searchQuery.value
        _submittedQuery.value = term
        _submittedLyricsMode.value = false
        _lyricsMode.value = false
        _hasSearched.value = true
        graph.history.searched(_searchQuery.value)
        startPagedSearch(term, lyricsOnly = false)
    }

    fun refreshHomeNewMusic(force: Boolean = false) {
        if (_homeNewMusic.value.loading) return
        if (!force && homeNewMusicRequested) return
        homeNewMusicRequested = true
        val generation = ++homeNewMusicGeneration
        homeNewMusicJob?.cancel()
        _homeNewMusic.update { it.copy(loading = true, failed = false) }

        val liveSourceIds = graph.sources.filterIsInstance<LatestMusicSource>().map { it.id }.shuffled().toMutableList()
        if (liveSourceIds.size > 1 && liveSourceIds.first() == previousHomeNewMusicSourceId) {
            val replacementIndex = kotlin.random.Random.nextInt(1, liveSourceIds.size)
            val first = liveSourceIds[0]
            liveSourceIds[0] = liveSourceIds[replacementIndex]
            liveSourceIds[replacementIndex] = first
        }
        previousHomeNewMusicSourceId = liveSourceIds.firstOrNull()
        val allSourceIds = (liveSourceIds + graph.sources.map { it.id }.filterNot { it in liveSourceIds })
        val sourceCount = liveSourceIds.size
        val batchSize = 20
        val query = listOf("آهنگ جدید", "موزیک جدید", "تک آهنگ جدید").random()
        val chosen = mutableListOf<TrackCandidate>()
        val chosenSources = mutableSetOf<String>()

        homeNewMusicJob = viewModelScope.launch {
            try {
                var offset = 0
                while (offset < sourceCount && chosen.size < 10 && generation == homeNewMusicGeneration) {
                    val limit = minOf(batchSize, sourceCount - offset)
                    graph.search.latestFromSites(
                        query = query,
                        orderedSourceIds = allSourceIds,
                        sourceOffset = offset,
                        sourceLimit = limit,
                        candidatesPerSource = 1,
                        perSourceTimeoutMs = 9_000,
                        pageTimeoutMs = 25_000,
                        concurrencyOverride = activeSearchConcurrency().coerceAtMost(4),
                        acceptCandidate = { track ->
                            track.sourceId !in chosenSources &&
                                recentlyShownHomeNewMusic.none { SearchResultGrouping.sameResult(it, track) } &&
                                chosen.none { SearchResultGrouping.sameResult(it, track) }
                        },
                    ).takeWhile { event ->
                        if (generation != homeNewMusicGeneration) return@takeWhile false
                        if (event is SearchEvent.Playable) {
                            val track = event.audio.track
                            val alreadyShown = recentlyShownHomeNewMusic.any { SearchResultGrouping.sameResult(it, track) }
                            val alreadyInBatch = chosen.any { SearchResultGrouping.sameResult(it, track) }
                            if (track.sourceId !in chosenSources && !alreadyShown && !alreadyInBatch) {
                                chosenSources += track.sourceId
                                chosen += track
                                _homeNewMusic.value = HomeNewMusicState(tracks = chosen.toList(), loading = true)
                            }
                        }
                        chosen.size < 10
                    }.collect()
                    offset += limit
                }
                if (generation == homeNewMusicGeneration) {
                    recentlyShownHomeNewMusic += chosen
                    while (recentlyShownHomeNewMusic.size > 60) recentlyShownHomeNewMusic.removeAt(0)
                    _homeNewMusic.value = HomeNewMusicState(tracks = chosen.toList(), failed = chosen.isEmpty())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == homeNewMusicGeneration) {
                    _homeNewMusic.value = HomeNewMusicState(tracks = chosen.toList(), failed = chosen.isEmpty())
                }
            }
        }
    }

    private fun startPagedSearch(term: String, lyricsOnly: Boolean) {
        val generation = ++searchGeneration
        searchJob?.cancel()
        activeSearchPageOffset = null
        activeSearchTerm = term
        lyricsSearch = lyricsOnly
        orderedSearchSourceIds = randomizeSearchSources()
        nextSearchSourceOffset = 0
        seenSearchResultIds.clear()
        failedSearchSources.clear()
        _results.value = emptyList()
        _scores.value = emptyMap()
        alternateSearchResults = emptyList()
        _loadingMoreResults.value = false
        _searching.value = true
        _canLoadMoreResults.value = orderedSearchSourceIds.isNotEmpty()
        _searchOutcome.value = SearchOutcome.SEARCHING
        searchJob = viewModelScope.launch {
            try { collectSearchPage(generation) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (generation == searchGeneration) {
                    activeSearchPageOffset?.let { nextSearchSourceOffset = it }
                    _canLoadMoreResults.value = nextSearchSourceOffset < orderedSearchSourceIds.size && alternateSearchResults.size < maxSearchResults
                    searchError()
                }
            } finally {
                if (generation == searchGeneration) {
                    activeSearchPageOffset = null
                    _searching.value = false
                    _loadingMoreResults.value = false
                }
            }
        }
    }

    fun loadMoreSearchResults() {
        if (!_canLoadMoreResults.value || _searching.value || _loadingMoreResults.value) return
        val generation = searchGeneration
        _loadingMoreResults.value = true
        searchJob = viewModelScope.launch {
            try { collectSearchPage(generation) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (generation == searchGeneration) {
                    activeSearchPageOffset?.let { nextSearchSourceOffset = it }
                    _canLoadMoreResults.value = nextSearchSourceOffset < orderedSearchSourceIds.size && alternateSearchResults.size < maxSearchResults
                    searchError()
                }
            } finally {
                if (generation == searchGeneration) {
                    activeSearchPageOffset = null
                    _loadingMoreResults.value = false
                }
            }
        }
    }

    /** Keeps the demo source first while choosing a fresh, stable order for each search session. */
    private fun randomizeSearchSources(): List<String> {
        val pinned = graph.sources.filter { it.id == "demo" }
        val live = graph.sources.filterNot { it.id == "demo" }.shuffled().toMutableList()
        if (live.size > 1 && live.first().id == previousSearchFirstSourceId) {
            val replacementIndex = kotlin.random.Random.nextInt(1, live.size)
            val first = live[0]
            live[0] = live[replacementIndex]
            live[replacementIndex] = first
        }
        previousSearchFirstSourceId = live.firstOrNull()?.id
        return (pinned + live).map { it.id }
    }

    private fun activeSearchConcurrency(): Int {
        val entitlement = _subscriptionEntitlement.value
        return trustedActivePlan(entitlement)?.searchConcurrency ?: 2
    }

    private suspend fun collectSearchPage(generation: Int) {
        if (generation != searchGeneration) return
        val offset = nextSearchSourceOffset
        val limit = minOf(searchSourceBatchSize, orderedSearchSourceIds.size - offset)
        if (limit <= 0) {
            _canLoadMoreResults.value = false
            if (_results.value.isNotEmpty()) _searchOutcome.value = SearchOutcome.COMPLETE
            return
        }
        activeSearchPageOffset = offset
        nextSearchSourceOffset = offset + limit
        val livePageSourceIds = orderedSearchSourceIds.drop(offset).take(limit).filter { it != "demo" }
        try {
            // Refresh a paid lease when needed, rather than silently reducing subscribers to free speed after a minute.
            val lastEntitlement = _subscriptionEntitlement.value
            if (lastEntitlement.verified && !lastEntitlement.active(System.currentTimeMillis())) refreshEntitlementForQuota()
            graph.search.searchPage(
                raw = activeSearchTerm,
                sourceOffset = offset,
                sourceLimit = limit,
                maxCandidates = pageCandidateLimit,
                lyricsOnly = lyricsSearch,
                perSourceTimeoutMs = perSourceSearchTimeoutMs,
                pageTimeoutMs = searchPageTimeoutMs,
                orderedSourceIds = orderedSearchSourceIds,
                concurrencyOverride = activeSearchConcurrency(),
            ).collect { event ->
                if (generation != searchGeneration) return@collect
                when (event) {
                    is SearchEvent.Playable -> {
                        val track = event.audio.track
                        if (seenSearchResultIds.add(track.provisionalId) && alternateSearchResults.size < maxSearchResults) {
                            alternateSearchResults = alternateSearchResults + track
                            _scores.update { it + (track.provisionalId to event.score) }
                            _results.value = SearchResultGrouping.collapse(alternateSearchResults)
                        }
                    }
                    is SearchEvent.SourceFailed -> failedSearchSources.add(event.id)
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generation == searchGeneration) nextSearchSourceOffset = offset
            throw e
        } finally {
            if (generation == searchGeneration) activeSearchPageOffset = null
        }
        if (generation != searchGeneration) return
        _canLoadMoreResults.value = nextSearchSourceOffset < orderedSearchSourceIds.size && alternateSearchResults.size < maxSearchResults
        _searchOutcome.value = when {
            _results.value.isNotEmpty() -> SearchOutcome.COMPLETE
            livePageSourceIds.isNotEmpty() && livePageSourceIds.all { it in failedSearchSources } -> SearchOutcome.FAILED
            else -> SearchOutcome.EMPTY
        }
    }

    /**
     * جستجو با متن آهنگ: عبارتِ شنیده‌شده به جستجوی سایت‌ها می‌رود و فقط
     * صفحه‌هایی نگه داشته می‌شوند که واقعاً همان مصرع را در متنشان دارند.
     */
    fun searchLyrics(phrase: String) {
        if (phrase.isBlank()) { _message.value = "چند کلمه از متن آهنگ را بنویس"; return }
        _searchQuery.value = phrase.trim().take(150)
        val term = _searchQuery.value
        _submittedQuery.value = term
        _submittedLyricsMode.value = true
        _lyricsMode.value = true
        _hasSearched.value = true
        graph.history.searched(_searchQuery.value, lyrics = true)
        startPagedSearch(term, lyricsOnly = true)
    }

    private suspend fun audio(candidate: TrackCandidate): ResolvedAudio {
        val saved = graph.library.downloadedTrack(candidate)
        if (saved != null)
            return ResolvedAudio(candidate.copy(coverUrl = candidate.coverUrl ?: saved.coverUrl), Uri.fromFile(File(saved.localPath!!)).toString(), validated = true)
        graph.cachedAudio(candidate)?.let { return it }
        val options = listOf(candidate) + alternateSearchResults.filter {
            it.provisionalId != candidate.provisionalId && SearchResultGrouping.sameResult(it, candidate)
        }.take(3)
        options.forEach { graph.cachedAudio(it)?.let { cached -> return cached } }
        for (option in options) {
            try { graph.resolveValidated(option)?.let { return it } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { /* Try the next retained alternative. */ }
        }
        error("NO_PLAYABLE_AUDIO")
    }

    fun play(candidate: TrackCandidate) = playAll(listOf(candidate), 0)

    private fun playbackError() { _message.value = "پخش آهنگ کامل نشد؛ دوباره تلاش کن" }
    private fun searchError() {
        _searchOutcome.value = SearchOutcome.FAILED
        _message.value = "جستجو کامل نشد؛ اتصال اینترنت را بررسی کن و دوباره تلاش کن"
    }

    private fun playbackAction(block: suspend () -> Unit) {
        val generation = ++playbackGeneration
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _message.value = if (e.message == "PLAYER_CONNECTING") "پخش‌کننده در حال اتصال است؛ دوباره تلاش کن" else "این آهنگ آمادهٔ پخش نشد؛ دوباره تلاش کن"
            } finally { if (generation == playbackGeneration) _player.update { it.copy(preparingId = null) } }
        }
    }

    fun enqueue(candidate: TrackCandidate, playNext: Boolean = false) {
        val state = _player.value
        if (state.preparingId != null) { _message.value = "پس از آماده‌شدن آهنگ، صف را ویرایش کن"; return }
        if (state.candidate == null || state.queue.isEmpty()) { play(candidate); return }
        if (state.queue.size >= 200) { _message.value = "صف پخش پر است؛ چند آهنگ را از صف بردار"; return }
        val queue = state.queue.toMutableList()
        if (playNext) queue.add((state.queueIndex + 1).coerceIn(0, queue.size), candidate) else queue.add(candidate)
        _player.update { it.copy(queue = queue, shuffle = if (playNext) false else it.shuffle) }
        _message.value = if (playNext) "بعد از آهنگ فعلی پخش می‌شود" else "به صف پخش اضافه شد"
    }

    fun playQueueIndex(index: Int) {
        val queue = _player.value.queue
        if (index in queue.indices) playAll(queue, index, _player.value.shuffle)
    }

    fun removeQueueIndex(index: Int) {
        val state = _player.value
        if (index !in state.queue.indices || index == state.queueIndex || state.preparingId != null) return
        val visited = shuffleVisited.filter { it != index }.map { if (it > index) it - 1 else it }
        shuffleVisited.clear(); shuffleVisited.addAll(visited)
        _player.update { it.copy(queue = it.queue.filterIndexed { i, _ -> i != index },
            queueIndex = if (index < it.queueIndex) it.queueIndex - 1 else it.queueIndex) }
    }

    /** Plays every track in an album in order, or in one pre-shuffled order. */
    fun playAlbum(albumId: String, shuffle: Boolean) = playbackAction {
        val albumQueue = graph.library.collectionTracksOnce(albumId).map { it.candidate() }
        if (albumQueue.isEmpty()) {
            _message.value = "این پلی‌لیست هنوز آهنگی ندارد"
            return@playbackAction
        }
        val index = if (shuffle) albumQueue.indices.random() else 0
        shuffleVisited.clear(); shuffleVisited.add(index)
        _player.update { it.copy(shuffle = shuffle) }
        playAllInternal(albumQueue, index)
    }

    /** Starts playback; the mini-player appears and the full player opens on demand. */
    fun playAll(queue: List<TrackCandidate>, index: Int, shuffle: Boolean = false) = playbackAction {
        require(queue.isNotEmpty()); require(index in queue.indices)
        shuffleVisited.clear(); shuffleVisited.add(index)
        _player.update { it.copy(shuffle = shuffle) }
        playAllInternal(queue, index)
    }

    private fun item(candidate: TrackCandidate, resolved: ResolvedAudio) =
        MediaItem.Builder().setMediaId(candidate.provisionalId).setUri(resolved.url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(PersianText.cleanDisplayTitle(candidate.title))
                .setArtist(artistNameForDisplay(candidate.artist)).setArtworkUri(candidate.coverUrl?.let(Uri::parse)).build())
            .build()

    fun togglePlayPause() { controller?.let { if (it.isPlaying) it.pause() else { if (it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.play() } } }
    fun seekTo(ms: Long) { controller?.seekTo(ms); _player.update { it.copy(positionMs = ms.coerceAtLeast(0)) } }
    fun closePlayer() { _showPlayer.value = false }
    fun openPlayer() { _showPlayer.value = true }

    fun next() = playbackAction {
        val state = _player.value; if (state.queue.isEmpty()) return@playbackAction
        val nextIndex = when {
            state.shuffle -> {
                shuffleVisited.add(state.queueIndex)
                var remaining = state.queue.indices.filterNot { it in shuffleVisited }
                if (remaining.isEmpty()) {
                    if (!state.repeatAll) { controller?.pause(); return@playbackAction }
                    shuffleVisited.clear()
                    remaining = state.queue.indices.filter { it != state.queueIndex }.ifEmpty { listOf(state.queueIndex) }
                }
                remaining.random()
            }
            state.queueIndex + 1 < state.queue.size -> state.queueIndex + 1
            state.repeatAll -> 0
            else -> { controller?.pause(); return@playbackAction }
        }
        playAllInternal(state.queue, nextIndex)
        shuffleVisited.add(nextIndex)
    }

    fun previous() = playbackAction {
        val state = _player.value; if (state.queue.isEmpty()) return@playbackAction
        if ((controller?.currentPosition ?: 0) > 3000) {
            val saved = graph.library.downloadedTrack(state.queue[state.queueIndex])
            val localUri = saved?.localPath?.let { Uri.fromFile(File(it)) }
            if (localUri != null && localUri != controller?.currentMediaItem?.localConfiguration?.uri)
                playAllInternal(state.queue, state.queueIndex)
            else controller?.seekTo(0)
            return@playbackAction
        }
        val prevIndex = if (state.queueIndex - 1 >= 0) state.queueIndex - 1
            else if (state.repeatAll) state.queue.size - 1 else state.queueIndex
        playAllInternal(state.queue, prevIndex)
    }

    private suspend fun playAllInternal(queue: List<TrackCandidate>, index: Int) {
        _player.update { it.copy(preparingId = queue[index].provisionalId) }
        val resolved = audio(queue[index]); graph.requests[resolved.url] = resolved
        val control = controller ?: error("PLAYER_CONNECTING")
        endedTrackId = null
        val playbackTrack = queue[index].copy(coverUrl = resolved.track.coverUrl ?: queue[index].coverUrl)
        val playbackQueue = queue.toMutableList().also { it[index] = playbackTrack }
        ++lyricsGeneration
        lyricsJob?.cancel()
        _lyricsLoading.value = false
        _lyrics.value = null
        _player.update {
            it.copy(candidate = playbackTrack, coverUrl = playbackTrack.coverUrl, isPlaying = false, isBuffering = true, preparingId = null,
                queue = playbackQueue, queueIndex = index, positionMs = 0, durationMs = 0)
        }
        control.setMediaItem(item(playbackTrack, resolved)); control.prepare(); control.play()
        graph.db.music().updateCover(queue[index].provisionalId, playbackTrack.coverUrl)
    }

    /** On-demand lyrics from the result's own source page, if it carries one. */
    fun fetchLyrics() {
        val candidate = _player.value.candidate ?: return
        if (_lyricsLoading.value || _lyrics.value != null) return
        if (!candidate.pageUrl.startsWith("https://")) { _message.value = "برای این آهنگ متن در دسترس نیست"; return }
        val generation = ++lyricsGeneration
        _lyricsLoading.value = true
        lyricsJob = viewModelScope.launch {
            try {
                val source = graph.sources.firstOrNull { it.id == candidate.sourceId } as? HtmlMusicSource
                val text = source?.lyrics(candidate)
                if (_player.value.candidate?.provisionalId != candidate.provisionalId) return@launch
                _lyrics.value = text
                if (_lyrics.value == null) _message.value = "متن این آهنگ در دسترس نیست"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _message.value = "دریافت متن آهنگ کامل نشد" }
            finally { if (generation == lyricsGeneration) _lyricsLoading.value = false }
        }
    }

    fun toggleShuffle() {
        shuffleVisited.clear(); shuffleVisited.add(_player.value.queueIndex)
        _player.update { it.copy(shuffle = !it.shuffle) }
    }
    fun toggleRepeat() = action { _player.update { it.copy(repeatAll = !it.repeatAll) } }

    fun favorite(candidate: TrackCandidate) = action {
        val existing = tracks.first().firstOrNull { it.id == candidate.provisionalId || SearchResultGrouping.sameResult(it.candidate(), candidate) }
        val target = existing?.candidate() ?: candidate
        val cover = candidate.coverUrl ?: graph.requests.values.firstOrNull {
            SearchResultGrouping.sameResult(it.track, candidate)
        }?.track?.coverUrl
        graph.library.favorite(target.copy(coverUrl = cover ?: target.coverUrl)); _message.value = "علاقه‌مندی به‌روز شد"
    }

    fun removeFavorite(trackId: String) = action {
        graph.library.removeFavorite(trackId)
        _message.value = "آهنگ از علاقه‌مندی برداشته شد"
    }

    fun newAlbum(title: String) = action {
        val entitlement = refreshEntitlementForQuota()
        val plan = trustedActivePlan(entitlement)
        val maxAlbums = plan?.albumLimit ?: if (plan != null) null else 2
        graph.library.newAlbum(title, maxAlbums); _message.value = "پلی‌لیست «$title» ساخته شد"
    }

    fun newAlbumWithTrack(title: String, candidate: TrackCandidate) = action {
        val entitlement = refreshEntitlementForQuota()
        val plan = trustedActivePlan(entitlement)
        val maxAlbums = plan?.albumLimit ?: if (plan != null) null else 2
        graph.library.newAlbumWithTrack(title, candidate, maxAlbums)
        _message.value = "پلی‌لیست ساخته شد و آهنگ به آن اضافه شد"
    }

    fun addToAlbum(albumId: String, candidate: TrackCandidate) = action {
        graph.library.addToAlbum(albumId, candidate); _message.value = "به پلی‌لیست اضافه شد"
    }

    fun removeFromAlbum(albumId: String, trackId: String) = action {
        graph.library.removeFromAlbum(albumId, trackId); _message.value = "از پلی‌لیست برداشته شد"
    }

    fun deleteAlbum(albumId: String) = action {
        graph.library.deleteAlbum(albumId); _message.value = "پلی‌لیست حذف شد"
    }

    private suspend fun <T : Any> quotaOrPrompt(plan: SubscriptionPlan?, block: suspend () -> T): T? =
        try { block() } catch (e: DownloadQuotaExceededException) {
            _downloadQuotaPrompt.value = DownloadQuotaPrompt(plan?.productId, e.limit, e.committed, e.reserved)
            null
        }

    fun download(candidate: TrackCandidate) = preparingDownload(candidate) {
        if (graph.db.music().active(candidate.provisionalId) != null) return@preparingDownload
        val entitlement = refreshEntitlementForQuota()
        val plan = trustedActivePlan(entitlement)
        val subscribed = plan != null
        val limit = plan?.downloadLimit
        if (quotaOrPrompt(plan) { graph.downloads.requireQuota(candidate.provisionalId, subscribed, limit) } == null) return@preparingDownload
        // Preflight does not reserve a slot. Resolve before the final atomic reservation.
        val resolved = graph.requests.values.firstOrNull {
            it.track.provisionalId == candidate.provisionalId && it.validated && it.url.startsWith("https://")
        } ?: graph.requests.values.firstOrNull {
            it.validated && it.url.startsWith("https://") && SearchResultGrouping.sameResult(it.track, candidate)
        } ?: graph.resolveValidated(candidate) ?: error("NO_PLAYABLE_AUDIO")
        val finalPlan = trustedActivePlan(if (entitlement.active(System.currentTimeMillis())) entitlement else refreshEntitlementForQuota())
        val job = quotaOrPrompt(finalPlan) { graph.downloads.reserve(candidate, finalPlan != null, finalPlan?.downloadLimit) } ?: return@preparingDownload
        graph.downloadRequests[job.id] = resolved
        try {
            ContextCompat.startForegroundService(
                getApplication(),
                Intent(getApplication(), FileDownloadService::class.java).putExtra("downloadId", job.id)
            )
        } catch (e: Exception) {
            graph.downloadRequests.remove(job.id)
            graph.downloads.failed(job.id, "START_FAILED")
            throw e
        }
        _message.value = "دانلود در صف قرار گرفت"
    }

    fun retryDownload(job: DownloadEntity) = action {
        val track = graph.db.music().track(job.trackId) ?: error("TRACK_MISSING")
        preparingDownload(track.candidate()) {
            if (graph.db.music().active(job.trackId) != null) return@preparingDownload
            val entitlement = refreshEntitlementForQuota()
            val plan = trustedActivePlan(entitlement)
            val subscribed = plan != null
            val limit = plan?.downloadLimit
            if (quotaOrPrompt(plan) { graph.downloads.requireQuota(job.trackId, subscribed, limit) } == null) return@preparingDownload
            val resolved = graph.resolveValidated(track.candidate()) ?: error("NO_PLAYABLE_AUDIO")
            val finalPlan = trustedActivePlan(if (entitlement.active(System.currentTimeMillis())) entitlement else refreshEntitlementForQuota())
            if (quotaOrPrompt(finalPlan) { graph.downloads.requeue(job.id, finalPlan != null, finalPlan?.downloadLimit) } == null) return@preparingDownload
            graph.downloadRequests[job.id] = resolved
            try {
                ContextCompat.startForegroundService(
                    getApplication(),
                    Intent(getApplication(), FileDownloadService::class.java).putExtra("downloadId", job.id)
                )
            } catch (e: Exception) {
                graph.downloadRequests.remove(job.id)
                graph.downloads.failed(job.id, "START_FAILED")
                throw e
            }
        }
    }

    fun share(track: TrackEntity) = action {
        val path = track.localPath ?: error("FIRST_DOWNLOAD_TRACK")
        AudioFiles(getApplication()).share(File(path))
    }

    /** Called in the Activity lifecycle scope so a destroyed Activity never stays
     * retained by a pending purchase. A recreated Activity restores from Bazaar. */
    suspend fun activatePremium(productId: String, registry: ActivityResultRegistry, upgradeFromProductId: String? = null) {
        if (_billingBusy.value) return
        _billingBusy.value = true
        _purchaseInProgress.value = true
        _billingMessage.value = ""
        try {
            _billingMessage.value = when (val result = graph.billing.purchaseSubscription(productId, registry, upgradeFromProductId)) {
                is PurchaseResult.Purchased -> {
                    applyEntitlement(result.entitlement)
                    val plan = trustedActivePlan(result.entitlement)
                    if (plan != null) {
                        _subscriptionWelcome.value = plan.productId
                        "اشتراک ${plan.title} توسط کافه‌بازار تأیید شد"
                    } else billingError("SUBSCRIPTION_NOT_CONFIRMED")
                }
                PurchaseResult.Cancelled -> "پرداخت لغو شد"
                PurchaseResult.NotConfigured -> "اشتراک به‌زودی در دسترس قرار می‌گیرد"
                is PurchaseResult.Failed -> {
                    if (result.code in setOf("SUBSCRIPTION_CHANGED", "UPGRADE_REQUIRED")) {
                        refreshEntitlementForQuota()
                    }
                    billingError(result.code)
                }
            }
            _message.value = _billingMessage.value
        } finally { _purchaseInProgress.value = false; _billingBusy.value = false }
    }

    fun refreshSubscription(showMessage: Boolean = false) {
        if (_billingBusy.value) return
        if (!billingConfigured) {
            _subscriptionPrices.value = emptyMap()
            applyEntitlement(Entitlement())
            return
        }
        _billingBusy.value = true
        _subscriptionPrices.value = emptyMap()
        val previousProductId = if (_premiumActive.value) _subscriptionEntitlement.value.productId else null
        viewModelScope.launch {
            var inventoryConfirmed = false
            try {
                val entitlement = graph.billing.restore()
                applyEntitlement(entitlement)
                val restoredPlan = trustedActivePlan(entitlement)
                if (showMessage && restoredPlan != null && previousProductId != restoredPlan.productId) {
                    _subscriptionWelcome.value = restoredPlan.productId
                }
                inventoryConfirmed = true
                _billingMessage.value = if (showMessage) {
                    if (entitlement.active(System.currentTimeMillis())) "اشتراک بازار بازیابی شد" else "اشتراک فعالی برای این حساب پیدا نشد"
                } else ""
                _subscriptionPrices.value = graph.billing.subscriptionPrices()
            } catch (e: TimeoutCancellationException) {
                _billingMessage.value = billingError("BILLING_TIMEOUT")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _billingMessage.value = billingError((e as? BillingException)?.code ?: "BAZAAR_UNAVAILABLE")
            } finally {
                if (!inventoryConfirmed) applyEntitlement(Entitlement())
                _billingBusy.value = false
            }
        }
    }

    private fun applyEntitlement(entitlement: Entitlement) {
        _subscriptionEntitlement.value = entitlement
        val plan = trustedActivePlan(entitlement)
        _premiumActive.value = plan != null
        if (_subscriptionWelcome.value != plan?.productId) _subscriptionWelcome.value = null
    }

    private fun trustedActivePlan(entitlement: Entitlement, nowMs: Long = System.currentTimeMillis()) =
        planForProduct(entitlement.productId)?.takeIf { entitlement.active(nowMs) && entitlement.level == it.level }

    /** Refresh signed inventory before a quota decision. Any failure falls back to free limits. */
    private suspend fun refreshEntitlementForQuota(): Entitlement {
        return try {
            graph.billing.restore().also(::applyEntitlement)
        } catch (e: TimeoutCancellationException) {
            _billingMessage.value = billingError("BILLING_TIMEOUT")
            Entitlement().also(::applyEntitlement)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            _billingMessage.value = billingError((e as? BillingException)?.code ?: "BAZAAR_UNAVAILABLE")
            Entitlement().also(::applyEntitlement)
        }
    }

    private fun billingError(code: String): String = when (code) {
        "BAZAAR_NOT_INSTALLED" -> "برای خرید یا بازیابی اشتراک، کافه‌بازار را نصب کن"
        "INVALID_RSA_KEY" -> "تنظیمات پرداخت معتبر نیست؛ با پشتیبانی تماس بگیر"
        "BILLING_TIMEOUT" -> "بازار پاسخ نداد؛ اتصال اینترنت را بررسی کن و دوباره تلاش کن"
        "INVALID_PURCHASE" -> "اعتبار پرداخت تأیید نشد؛ با پشتیبانی تماس بگیر"
        "SUBSCRIPTION_NOT_CONFIRMED" -> "اشتراک هنوز تأیید نشده؛ از بازیابی اشتراک استفاده کن"
        "PURCHASE_START_FAILED" -> "صفحهٔ پرداخت باز نشد؛ بازار را به‌روز کن یا اشتراک را بازیابی کن"
        "PURCHASE_FAILED" -> "پرداخت کامل نشد؛ دوباره تلاش کن یا اشتراک را بازیابی کن"
        "PRODUCT_UNAVAILABLE" -> "این طرح یا قیمت آن فعلاً در کافه‌بازار در دسترس نیست"
        "UNKNOWN_PRODUCT" -> "شناسهٔ این اشتراک معتبر نیست"
        "UPGRADE_REQUIRED", "SUBSCRIPTION_ALREADY_ACTIVE" -> "این طرح یا طرح بالاتر فعال است؛ فقط می‌توانی به طرح قوی‌تر ارتقا بدهی"
        "SUBSCRIPTION_CHANGED" -> "وضعیت اشتراک تغییر کرده؛ طرح فعال را بررسی کن و خرید را دوباره تأیید کن"
        else -> "ارتباط با بازار برقرار نشد؛ اینترنت و ورود به حساب بازار را بررسی کن"
    }

    private fun action(block: suspend () -> Unit) { viewModelScope.launch {
        try { block() } catch (e: CancellationException) { throw e }
        catch (e: Exception) { _message.value = when (e.message) {
            "FREE_LIMIT_REACHED" -> "سهمیهٔ ۵ دانلود رایگان پر شده؛ برای ادامه اشتراک بگیر"
            "SUBSCRIPTION_DOWNLOAD_LIMIT_REACHED" -> "سهمیهٔ دانلود ۳۰روزهٔ اشتراکت پر شده است"
            "ALBUM_LIMIT_REACHED" -> "سهمیهٔ ساخت پلی‌لیست این طرح پر شده است"
            "JOB_ALREADY_ACTIVE" -> "این آهنگ در صف دانلود است"
            "FIRST_DOWNLOAD_TRACK" -> "ابتدا آهنگ را دانلود کن"
            "PLAYER_CONNECTING" -> "پخش‌کننده در حال اتصال است؛ دوباره تلاش کن"
            "NO_PLAYABLE_AUDIO" -> "پخش این نتیجه ممکن نشد؛ فایل صوتی معتبری پیدا نشد"
            "TRACK_MISSING" -> "آهنگ پیدا نشد"
            else -> "عملیات کامل نشد؛ دوباره تلاش کن"
        } }
    } }

    override fun onCleared() { MediaController.releaseFuture(controllerFuture); super.onCleared() }
}
