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
import ir.musika.app.billing.TestBillingProvider
import ir.musika.app.storage.*
import ir.musika.app.download.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File

data class PlayerUiState(
    val candidate: TrackCandidate? = null,
    val coverUrl: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatAll: Boolean = false,
    val queue: List<TrackCandidate> = emptyList(),
    val queueIndex: Int = -1,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val graph = (app as MusikaApplication).graph
    val tracks = graph.db.music().observeTracks()
    val libraryTracks = graph.db.music().observeLibraryTracks()
    val collections = graph.db.music().observeCollections()
    val freeUsed = graph.db.music().observeFreeUsed()
    val downloads = graph.db.music().observeDownloads()

    private val _results = MutableStateFlow<List<TrackCandidate>>(emptyList())
    val results = _results.asStateFlow()
    private val _scores = MutableStateFlow<Map<String, Double>>(emptyMap())
    val scores = _scores.asStateFlow()
    private val _message = MutableStateFlow("نام آهنگ یا خواننده را جستجو کن")
    val message = _message.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching = _searching.asStateFlow()
    private val _player = MutableStateFlow(PlayerUiState())
    val player = _player.asStateFlow()
    private val _showPlayer = MutableStateFlow(false)
    val showPlayer = _showPlayer.asStateFlow()
    private val _premiumUntilMs = MutableStateFlow<Long?>(null)
    val premiumUntilMs = _premiumUntilMs.asStateFlow()
    private val _lyrics = MutableStateFlow<String?>(null)
    val lyrics = _lyrics.asStateFlow()
    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading = _lyricsLoading.asStateFlow()

    private var searchJob: Job? = null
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
                        }

                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            endedTrackId = null
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_ENDED) {
                                val endedId = c.currentMediaItem?.mediaId ?: return
                                if (endedTrackId != endedId) {
                                    endedTrackId = endedId
                                    next()
                                }
                            }
                        }
                    })
                }
            }
        }, ContextCompat.getMainExecutor(app))
        // Reconcile interrupted jobs once per process; never clear live reservations on rotation.
        viewModelScope.launch { if (graph.reconcileOnce.compareAndSet(false, true)) graph.db.music().markInterrupted() }
        viewModelScope.launch {
            val entitlement = graph.billing.restore()
            _premiumUntilMs.value = entitlement.expiresAtMs?.takeIf { entitlement.active(System.currentTimeMillis()) }
        }
        viewModelScope.launch {
            while (true) {
                controller?.let { c ->
                    _player.update {
                        it.copy(
                            positionMs = c.currentPosition.coerceAtLeast(0),
                            durationMs = if (c.duration == C.TIME_UNSET) 0 else c.duration.coerceAtLeast(0),
                        )
                    }
                }
                delay(500)
            }
        }
    }

    fun search(query: String, explore: Boolean = false) {
        if (query.isBlank()) { _message.value = "نام آهنگ یا خواننده را بنویس"; return }
        searchJob?.cancel(); _results.value = emptyList(); _scores.value = emptyMap()
        _searching.value = true
        searchJob = viewModelScope.launch {
            try {
                graph.search.search(query, firstPlayableOnly = !explore).collect { event -> when (event) {
                    is SearchEvent.Candidate -> {
                        _results.update { list -> (list + event.track).distinctBy { it.provisionalId } }
                        _scores.update { it + (event.track.provisionalId to event.score) }
                    }
                    is SearchEvent.Playable -> graph.requests[event.audio.url] = event.audio
                    is SearchEvent.Finished -> _message.value = if (event.foundPlayable) "نتیجه آماده است"
                        else "چیزی پیدا نشد؛ املای نام آهنگ یا خواننده را بررسی کن"
                    else -> Unit
                } }
            } finally { _searching.value = false }
        }
    }

    /**
     * جستجو با متن آهنگ: عبارتِ شنیده‌شده به جستجوی سایت‌ها می‌رود و فقط
     * صفحه‌هایی نگه داشته می‌شوند که واقعاً همان مصرع را در متنشان دارند.
     */
    fun searchLyrics(phrase: String) {
        if (phrase.isBlank()) { _message.value = "چند کلمه از متن آهنگ را بنویس"; return }
        searchJob?.cancel(); _results.value = emptyList(); _scores.value = emptyMap()
        _searching.value = true
        searchJob = viewModelScope.launch {
            val gate = Semaphore(3)
            val workers = graph.sources.filter { it.id != "demo" }.map { source ->
                launch {
                    gate.withPermit {
                        val found = try { (source as? HtmlMusicSource)?.searchByLyrics(phrase) }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { null }
                        if (!found.isNullOrEmpty()) {
                            _results.update { list ->
                                (list + found).distinctBy {
                                    PersianText.normalize(it.title) + "|" + PersianText.normalize(it.artist)
                                }
                            }
                        }
                    }
                }
            }
            workers.joinAll()
            _searching.value = false
            _message.value = if (_results.value.isEmpty()) "هیچ آهنگی با این متن پیدا نشد؛ متن را دقیق‌تر و کامل‌تر بنویس"
                else "نتیجه آماده است"
        }
    }

    private suspend fun audio(candidate: TrackCandidate): ResolvedAudio {
        val saved = graph.db.music().track(candidate.provisionalId)
        if (saved?.localPath != null && File(saved.localPath).isFile)
            return ResolvedAudio(candidate, Uri.fromFile(File(saved.localPath)).toString(), validated = true)
        // Prefer an already resolved+validated link of this exact result…
        graph.requests.values.firstOrNull {
            it.track.provisionalId == candidate.provisionalId && it.validated
        }?.let { return it }
        // …then the same recording validated from another source (safe source
        // switch: identical normalized title), else resolve it fresh.
        graph.requests.values.firstOrNull {
            it.validated && PersianText.normalize(it.track.title) == PersianText.normalize(candidate.title)
        }?.let { return it }
        return graph.resolveValidated(candidate) ?: error("NO_PLAYABLE_AUDIO")
    }

    fun play(candidate: TrackCandidate) = playAll(listOf(candidate), 0)

    /** Plays every track in an album in order, or in one pre-shuffled order. */
    fun playAlbum(albumId: String, shuffle: Boolean) = action {
        val albumQueue = graph.library.collectionTracksOnce(albumId).map { it.candidate() }
        if (albumQueue.isEmpty()) {
            _message.value = "این آلبوم هنوز آهنگی ندارد"
            return@action
        }
        val queue = if (shuffle) albumQueue.shuffled() else albumQueue
        _player.update { it.copy(shuffle = false, repeatAll = false) }
        playAllInternal(queue, 0)
    }

    /** Starts playback; the mini-player appears and the full player opens on demand. */
    fun playAll(queue: List<TrackCandidate>, index: Int) = action {
        require(queue.isNotEmpty()); require(index in queue.indices)
        playAllInternal(queue, index)
    }

    private fun item(candidate: TrackCandidate, resolved: ResolvedAudio) =
        MediaItem.Builder().setMediaId(candidate.provisionalId).setUri(resolved.url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(candidate.title).setArtist(candidate.artist).build())
            .build()

    fun togglePlayPause() { controller?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun seekTo(ms: Long) { controller?.seekTo(ms) }
    fun closePlayer() { _showPlayer.value = false }
    fun openPlayer() { _showPlayer.value = true }

    fun next() = action {
        val state = _player.value; if (state.queue.isEmpty()) return@action
        val nextIndex = when {
            state.shuffle -> (state.queue.indices - state.queueIndex).randomOrNull() ?: state.queueIndex
            state.queueIndex + 1 < state.queue.size -> state.queueIndex + 1
            state.repeatAll -> 0
            else -> { controller?.pause(); return@action }
        }
        playAllInternal(state.queue, nextIndex)
    }

    fun previous() = action {
        val state = _player.value; if (state.queue.isEmpty()) return@action
        if ((controller?.currentPosition ?: 0) > 3000) { controller?.seekTo(0); return@action }
        val prevIndex = if (state.queueIndex - 1 >= 0) state.queueIndex - 1
            else if (state.repeatAll) state.queue.size - 1 else state.queueIndex
        playAllInternal(state.queue, prevIndex)
    }

    private suspend fun playAllInternal(queue: List<TrackCandidate>, index: Int) {
        val resolved = audio(queue[index]); graph.requests[resolved.url] = resolved
        val control = controller ?: error("PLAYER_CONNECTING")
        endedTrackId = null
        control.setMediaItem(item(queue[index], resolved)); control.prepare(); control.play()
        val playbackTrack = if (resolved.track.coverUrl != null) resolved.track else queue[index]
        _player.update {
            it.copy(candidate = playbackTrack, coverUrl = resolved.track.coverUrl, isPlaying = true,
                queue = queue, queueIndex = index, positionMs = 0)
        }
        _lyrics.value = null
        graph.library.save(queue[index])
    }

    /** On-demand lyrics from the result's own source page, if it carries one. */
    fun fetchLyrics() {
        val candidate = _player.value.candidate ?: return
        if (_lyricsLoading.value || _lyrics.value != null) return
        if (!candidate.pageUrl.startsWith("https://")) { _message.value = "برای این آهنگ متن در دسترس نیست"; return }
        _lyricsLoading.value = true
        viewModelScope.launch {
            try {
                val source = graph.sources.firstOrNull { it.id == candidate.sourceId } as? HtmlMusicSource
                _lyrics.value = source?.lyrics(candidate)
                if (_lyrics.value == null) _message.value = "متن آهنگ در صفحهٔ منبع پیدا نشد"
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _message.value = "دریافت متن آهنگ کامل نشد" }
            finally { _lyricsLoading.value = false }
        }
    }

    fun toggleShuffle() = action { _player.update { it.copy(shuffle = !it.shuffle) } }
    fun toggleRepeat() = action { _player.update { it.copy(repeatAll = !it.repeatAll) } }

    fun favorite(candidate: TrackCandidate) = action {
        graph.library.favorite(candidate); _message.value = "علاقه‌مندی به‌روز شد"
    }

    fun removeFromLibrary(trackId: String) = action {
        graph.library.removeFromLibrary(trackId)
        _message.value = "آهنگ از فهرست آهنگ‌ها برداشته شد"
    }

    fun newAlbum(title: String) = action {
        graph.library.newAlbum(title); _message.value = "آلبوم «$title» ساخته شد"
    }

    fun addToAlbum(albumId: String, candidate: TrackCandidate) = action {
        graph.library.addToAlbum(albumId, candidate); _message.value = "به آلبوم اضافه شد"
    }

    fun removeFromAlbum(albumId: String, trackId: String) = action {
        graph.library.removeFromAlbum(albumId, trackId); _message.value = "از آلبوم حذف شد"
    }

    fun deleteAlbum(albumId: String) = action {
        graph.library.deleteAlbum(albumId); _message.value = "آلبوم حذف شد"
    }

    fun download(candidate: TrackCandidate) = action {
        // Resolve first: an unresolvable track must not consume a quota slot.
        val resolved = graph.requests.values.firstOrNull {
            it.track.provisionalId == candidate.provisionalId && it.validated
        } ?: graph.requests.values.firstOrNull {
            it.validated && PersianText.normalize(it.track.title) == PersianText.normalize(candidate.title)
        } ?: graph.resolveValidated(candidate) ?: error("NO_PLAYABLE_AUDIO")
        val entitlement = graph.billing.restore()
        val job = graph.downloads.reserve(candidate, entitlement.active(System.currentTimeMillis()))
        graph.downloadRequests[job.id] = resolved
        ContextCompat.startForegroundService(
            getApplication(),
            Intent(getApplication(), FileDownloadService::class.java).putExtra("downloadId", job.id)
        )
        _message.value = "دانلود در صف قرار گرفت"
    }

    fun retryDownload(job: DownloadEntity) = action {
        val track = graph.db.music().track(job.trackId) ?: error("TRACK_MISSING")
        graph.downloads.requeue(job.id)
        val resolved = graph.resolveValidated(track.candidate()) ?: error("NO_PLAYABLE_AUDIO")
        graph.downloadRequests[job.id] = resolved
        ContextCompat.startForegroundService(
            getApplication(),
            Intent(getApplication(), FileDownloadService::class.java).putExtra("downloadId", job.id)
        )
    }

    fun share(track: TrackEntity) = action {
        val path = track.localPath ?: error("FIRST_DOWNLOAD_TRACK")
        AudioFiles(getApplication()).share(File(path))
    }

    /** Debug builds: activate the clearly labeled test subscription. Release
     *  builds keep the unconfigured provider and never fake a purchase. */
    fun activatePremium() = action {
        when (val result = graph.billing.purchaseMonthly()) {
            is PurchaseResult.Purchased -> {
                _premiumUntilMs.value = result.entitlement.expiresAtMs
                _message.value = "اشتراک آزمایشی فعال شد؛ دانلود نامحدود در مدت اعتبار"
            }
            else -> _message.value = "پرداخت واقعی هنوز به فروشگاه متصل نشده است"
        }
    }

    fun deactivatePremium() = action {
        (graph.billing as? TestBillingProvider)?.deactivate()
        _premiumUntilMs.value = null
        _message.value = "اشتراک آزمایشی پایان یافت؛ سهمیهٔ رایگان ۵۰ دانلود فعال شد"
    }

    private fun action(block: suspend () -> Unit) { viewModelScope.launch {
        try { block() } catch (e: CancellationException) { throw e }
        catch (e: Exception) { _message.value = when (e.message) {
            "FREE_LIMIT_REACHED" -> "سهمیهٔ ۵۰ دانلود رایگان پر شده؛ برای آهنگ تازه به اشتراک نیاز داری"
            "FIRST_DOWNLOAD_TRACK" -> "ابتدا آهنگ را دانلود کن"
            "PLAYER_CONNECTING" -> "پخش‌کننده در حال اتصال است؛ دوباره تلاش کن"
            "NO_PLAYABLE_AUDIO" -> "پخش این نتیجه ممکن نشد؛ فایل صوتی معتبری پیدا نشد"
            "TRACK_MISSING" -> "آهنگ پیدا نشد"
            else -> "عملیات کامل نشد؛ دوباره تلاش کن"
        } }
    } }

    override fun onCleared() { MediaController.releaseFuture(controllerFuture); super.onCleared() }
}
