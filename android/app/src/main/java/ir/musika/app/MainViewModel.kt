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
import ir.musika.app.storage.*
import ir.musika.app.download.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

data class PlayerUiState(
    val candidate: TrackCandidate? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeatAll: Boolean = false,
    val queue: List<TrackCandidate> = emptyList(),
    val queueIndex: Int = -1,
)

data class SourceInfo(val id: String, val name: String, val enabled: Boolean)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val graph = (app as MusikaApplication).graph
    val tracks = graph.db.music().observeTracks()
    val collections = graph.db.music().observeCollections()
    val freeUsed = graph.db.music().observeFreeUsed()
    val downloads = graph.db.music().observeDownloads()

    private val _results = MutableStateFlow<List<TrackCandidate>>(emptyList())
    val results = _results.asStateFlow()
    private val _scores = MutableStateFlow<Map<String, Double>>(emptyMap())
    val scores = _scores.asStateFlow()
    private val _message = MutableStateFlow("حالت نمونهٔ محلی فعال است؛ منابع زنده پس از آزمون فعال می‌شوند")
    val message = _message.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching = _searching.asStateFlow()
    private val _player = MutableStateFlow(PlayerUiState())
    val player = _player.asStateFlow()
    private val _showPlayer = MutableStateFlow(false)
    val showPlayer = _showPlayer.asStateFlow()

    private var searchJob: Job? = null
    private var controller: MediaController? = null
    private val controllerFuture = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, ir.musika.app.playback.PlaybackService::class.java))
    ).buildAsync()

    val sources: List<SourceInfo> by lazy { readSources() }

    init {
        controllerFuture.addListener({
            runCatching {
                controller = controllerFuture.get().also { c ->
                    c.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _player.update { it.copy(isPlaying = isPlaying) }
                        }
                    })
                }
            }
        }, ContextCompat.getMainExecutor(app))
        // Reconcile interrupted jobs once per process; never clear live reservations on rotation.
        viewModelScope.launch { if (graph.reconcileOnce.compareAndSet(false, true)) graph.db.music().markInterrupted() }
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

    private fun readSources(): List<SourceInfo> = runCatching {
        val text = getApplication<Application>().assets.open("sources.json").bufferedReader().use { it.readText() }
        val array = org.json.JSONObject(text).getJSONArray("sources")
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            SourceInfo(o.getString("id"), o.optString("displayNameFa", o.getString("id")), o.optBoolean("enabled", false))
        }
    }.getOrDefault(emptyList())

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
                        else "چیزی پیدا نشد؛ «موزیکا» یا «پاییز» یا «شب» را امتحان کن"
                    else -> Unit
                } }
            } finally { _searching.value = false }
        }
    }

    private suspend fun audio(candidate: TrackCandidate): ResolvedAudio {
        val saved = graph.db.music().track(candidate.provisionalId)
        if (saved?.localPath != null && File(saved.localPath).isFile)
            return ResolvedAudio(candidate, Uri.fromFile(File(saved.localPath)).toString(), validated = true)
        check(candidate.sourceId == "demo") { "LIVE_ADAPTER_NOT_ENABLED" }
        return graph.demo.resolve(candidate).first()
    }

    fun play(candidate: TrackCandidate) = playAll(listOf(candidate), 0)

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
        control.setMediaItem(item(queue[index], resolved)); control.prepare(); control.play()
        _player.update {
            it.copy(candidate = queue[index], isPlaying = true, queue = queue, queueIndex = index, positionMs = 0)
        }
        graph.library.save(queue[index])
    }

    fun toggleShuffle() = action { _player.update { it.copy(shuffle = !it.shuffle) } }
    fun toggleRepeat() = action { _player.update { it.copy(repeatAll = !it.repeatAll) } }

    fun favorite(candidate: TrackCandidate) = action {
        graph.library.favorite(candidate); _message.value = "علاقه‌مندی به‌روز شد"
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
        val entitlement = graph.billing.restore()
        val job = graph.downloads.reserve(candidate, entitlement.active(System.currentTimeMillis()))
        try {
            graph.downloadRequests[job.id] = graph.demo.resolve(candidate).first()
            ContextCompat.startForegroundService(
                getApplication(),
                Intent(getApplication(), FileDownloadService::class.java).putExtra("downloadId", job.id)
            )
            _message.value = "دانلود در صف قرار گرفت"
        } catch (e: Exception) { graph.downloads.failed(job.id, "START_FAILED"); throw e }
    }

    fun retryDownload(job: DownloadEntity) = action {
        val track = graph.db.music().track(job.trackId) ?: error("TRACK_MISSING")
        check(track.sourceId == "demo") { "LIVE_ADAPTER_NOT_ENABLED" }
        graph.downloads.requeue(job.id)
        graph.downloadRequests[job.id] = graph.demo.resolve(track.candidate()).first()
        ContextCompat.startForegroundService(
            getApplication(),
            Intent(getApplication(), FileDownloadService::class.java).putExtra("downloadId", job.id)
        )
    }

    fun share(track: TrackEntity) = action {
        val path = track.localPath ?: error("FIRST_DOWNLOAD_TRACK")
        AudioFiles(getApplication()).share(File(path))
    }

    fun shareLink(candidate: TrackCandidate) = action {
        check(candidate.pageUrl.startsWith("https://")) { "NO_PUBLIC_LINK" }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, candidate.pageUrl)
        }
        getApplication<Application>().startActivity(
            Intent.createChooser(send, "اشتراک صفحهٔ منبع").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun premium() = action {
        graph.billing.purchaseMonthly()
        _message.value = "اتصال پرداخت واقعی در این نسخه فعال نیست؛ خریدی انجام نشد"
    }

    private fun action(block: suspend () -> Unit) { viewModelScope.launch {
        try { block() } catch (e: CancellationException) { throw e }
        catch (e: Exception) { _message.value = when (e.message) {
            "FREE_LIMIT_REACHED" -> "سهمیهٔ ۵۰ دانلود رایگان پر شده؛ برای آهنگ تازه به اشتراک نیاز داری"
            "FIRST_DOWNLOAD_TRACK" -> "ابتدا آهنگ را دانلود کن"
            "PLAYER_CONNECTING" -> "پخش‌کننده در حال اتصال است؛ دوباره تلاش کن"
            "LIVE_ADAPTER_NOT_ENABLED" -> "این منبع هنوز آزمون و تأیید نشده؛ فعلاً نمونهٔ محلی فعال است"
            "NO_PUBLIC_LINK" -> "برای این آهنگ صفحهٔ عمومی وجود ندارد"
            "TRACK_MISSING" -> "آهنگ پیدا نشد"
            else -> "عملیات کامل نشد؛ دوباره تلاش کن"
        } }
    } }

    override fun onCleared() { MediaController.releaseFuture(controllerFuture); super.onCleared() }
}
