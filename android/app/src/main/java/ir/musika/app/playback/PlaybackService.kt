package ir.musika.app.playback

import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.*
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.*
import android.net.Uri
import ir.musika.app.MusikaApplication
import ir.musika.engine.*
import java.io.File
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession?=null
    override fun onCreate() {
        super.onCreate()
        val graph=(application as MusikaApplication).graph
        val factory=DataSource.Factory { ScopedDataSource(this,graph.requests) }
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(VisualizerAudioProcessor(graph.visualizer)))
                    .build()
            }
        }
        val player=ExoPlayer.Builder(this, renderers).setMediaSourceFactory(DefaultMediaSourceFactory(factory)).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true)
            setHandleAudioBecomingNoisy(true)
        }
        session=MediaSession.Builder(this,player).setCallback(object: MediaSession.Callback {
            override fun onAddMediaItems(session: MediaSession,controller: MediaSession.ControllerInfo,items: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> {
                // Only media explicitly registered by our UI can enter the player.
                val approved=items.filter { graph.requests.containsKey(it.localConfiguration?.uri.toString()) }.toMutableList()
                return Futures.immediateFuture(approved)
            }
        }).build()
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo)=session
    override fun onDestroy() { session?.run { player.release();release() };session=null;super.onDestroy() }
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
