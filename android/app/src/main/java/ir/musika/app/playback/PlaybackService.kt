package ir.musika.app.playback

import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.*
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.*
import android.net.Uri
import ir.musika.app.MusikaApplication
import ir.musika.engine.*
import java.io.File
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.*

@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession?=null
    private val playbackScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pendingPlay: Job? = null
    override fun onCreate() {
        super.onCreate()
        val graph=(application as MusikaApplication).graph
        val factory=DataSource.Factory { ScopedDataSource(this,graph.requests) }
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean,
            ): AudioSink? {
                val sink = super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)
                    ?: return null
                return SpectrumAudioSink(sink, graph.playbackSpectrum)
            }
        }
        val player=ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory)).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true)
            setHandleAudioBecomingNoisy(true)
            addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    graph.playbackSpectrum.clear()
                }
            })
        }
        // This also covers resumes from notification and headset controls. Check on IO,
        // then replace the stream only at an explicit play request, preserving its position.
        val offlineFirstPlayer = object : ForwardingPlayer(player) {
            private fun requestPlay() {
                pendingPlay?.cancel()
                pendingPlay = playbackScope.launch {
                    val original = player.currentMediaItem ?: return@launch
                    val registered = graph.requests[original.localConfiguration?.uri.toString()] ?: return@launch
                    val saved = graph.library.downloadedTrack(registered.track)
                    if (player.currentMediaItem != original) return@launch
                    if (saved != null) {
                        val uri = Uri.fromFile(File(saved.localPath!!))
                        if (uri != original.localConfiguration?.uri) {
                            val position = if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition.coerceAtLeast(0)
                            graph.requests[uri.toString()] = ResolvedAudio(registered.track, uri.toString(), validated = true)
                            player.setMediaItem(original.buildUpon().setUri(uri).build(), position)
                            player.prepare()
                        }
                    }
                    if (player.playbackState == Player.STATE_IDLE || player.playerError != null) player.prepare()
                    player.play()
                }
            }

            override fun play() = requestPlay()
            override fun pause() { pendingPlay?.cancel(); player.pause() }
            override fun stop() { pendingPlay?.cancel(); player.stop() }
            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (playWhenReady) requestPlay() else { pendingPlay?.cancel(); player.playWhenReady = false }
            }
        }
        session=MediaSession.Builder(this,offlineFirstPlayer).setCallback(object: MediaSession.Callback {
            override fun onAddMediaItems(session: MediaSession,controller: MediaSession.ControllerInfo,items: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> {
                // Only media explicitly registered by our UI can enter the player.
                val approved=items.filter { graph.requests.containsKey(it.localConfiguration?.uri.toString()) }.toMutableList()
                return Futures.immediateFuture(approved)
            }
        }).build()
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo)=session
    override fun onDestroy() {
        playbackScope.cancel()
        session?.run { player.release();release() }
        session=null
        super.onDestroy()
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private class ScopedDataSource(private val context: android.content.Context,private val registry: Map<String,ResolvedAudio>) : DataSource {
    private var delegate: DataSource?=null
    private val listeners=mutableListOf<TransferListener>()
    override fun addTransferListener(listener: TransferListener) { listeners.add(listener);delegate?.addTransferListener(listener) }
    override fun open(dataSpec: DataSpec): Long {
        val uri=dataSpec.uri; val raw=uri.toString()
        val audio=registry[raw] ?: throw java.io.IOException("Unregistered media")
        delegate=when (uri.scheme) {
            "asset" -> { require(raw=="asset:///demo.wav");DefaultDataSource.Factory(context).createDataSource() }
            "file" -> {
                val root=File(context.filesDir,"music").canonicalFile
                val file=File(uri.path ?: "").canonicalFile
                require(file.path.startsWith(root.path+File.separator))
                DefaultDataSource.Factory(context).createDataSource()
            }
            "https" -> {
                val scope=NetworkScope(audio.allowedHosts,audio.allowedHosts)
                scope.requireAllowed(raw,media=true)
                val http=SafeHttp(scope)
                // No automatic redirects. Resolver must return an already validated final URL.
                OkHttpDataSource.Factory(http.client.newBuilder().callTimeout(0,java.util.concurrent.TimeUnit.SECONDS).build())
                    .setDefaultRequestProperties(SafeHttp.filterHeaders(audio.requestHeaders)).createDataSource()
            }
            else -> throw java.io.IOException("Media scheme forbidden")
        }
        listeners.forEach { delegate!!.addTransferListener(it) }
        return delegate!!.open(dataSpec)
    }
    override fun read(buffer: ByteArray,offset: Int,length: Int)=delegate?.read(buffer,offset,length) ?: C.RESULT_END_OF_INPUT
    override fun getUri(): Uri?=delegate?.uri
    override fun getResponseHeaders(): Map<String,List<String>> = delegate?.responseHeaders ?: emptyMap()
    override fun close() { delegate?.close();delegate=null }
}
