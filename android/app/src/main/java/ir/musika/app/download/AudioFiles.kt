package ir.musika.app.download

import android.content.*
import androidx.core.content.FileProvider
import android.media.MediaExtractor
import android.media.MediaFormat
import ir.musika.engine.*
import kotlinx.coroutines.*
import okhttp3.Request
import java.io.File

class AudioFiles(private val context: Context) {
    /** Raw, independently shareable files. Never expose a Media3 cache as a downloaded song. */
    suspend fun save(audio: ResolvedAudio): File = withContext(Dispatchers.IO) {
        val directory=File(context.filesDir,"music").apply { mkdirs() }
        val temp=File(directory,audio.track.provisionalId+".part")
        val jobContext=currentCoroutineContext()
        try {
            fun copy(input: java.io.InputStream) {
                temp.outputStream().use { out ->
                    val buffer=ByteArray(32768);var total=0L
                    while (true) {
                        jobContext.ensureActive()
                        val n=input.read(buffer);if(n<0) break
                        total+=n;check(total<=300L*1024*1024) { "FILE_TOO_LARGE" }
                        out.write(buffer,0,n)
                    }
                    out.fd.sync()
                }
            }
            when {
                audio.url=="asset:///demo.wav" -> context.assets.open("demo.wav").use(::copy)
                audio.url.startsWith("https://") -> {
                    val scope=NetworkScope(audio.allowedHosts,audio.allowedHosts)
                    scope.requireAllowed(audio.url,media=true)
                    val client=SafeHttp(scope).client.newBuilder().callTimeout(0,java.util.concurrent.TimeUnit.SECONDS).build()
                    val req=Request.Builder().url(audio.url).apply { SafeHttp.filterHeaders(audio.requestHeaders).forEach { (k,v)->header(k,v) } }.build()
                    client.newCall(req).execute().use { response ->
                        check(response.code==200) { "DOWNLOAD_HTTP_${response.code}" }
                        val type=response.header("Content-Type").orEmpty()
                        check(!type.contains("html") && !type.contains("json")) { "NOT_AUDIO" }
                        val expected=response.body?.contentLength() ?: -1
                        check(expected<=300L*1024*1024) { "FILE_TOO_LARGE" }
                        response.body?.byteStream()?.use(::copy) ?: error("EMPTY_BODY")
                        if(expected>=0) check(temp.length()==expected) { "TRUNCATED_FILE" }
                    }
                }
                else -> error("UNSUPPORTED_DOWNLOAD_SCHEME")
            }
            ensureActive()
            val prefix=temp.inputStream().use { input -> val buffer=ByteArray(4096);val n=input.read(buffer);buffer.copyOf(maxOf(n,0)) }
            val ext=AudioSniffer.extension(prefix) ?: error("NOT_AUDIO")
            // Validate an actual audio track, not only the declared MIME or extension.
            val extractor=MediaExtractor()
            try {
                extractor.setDataSource(temp.path)
                check((0 until extractor.trackCount).any { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")==true }) { "NO_AUDIO_TRACK" }
            } finally { extractor.release() }
            val result=File(directory,audio.track.provisionalId+"."+ext)
            check(temp.renameTo(result)) { "ATOMIC_PROMOTION_FAILED" }
            result
        } catch(e: Exception) { temp.delete();throw e }
    }
    fun share(file: File) {
        val root=File(context.filesDir,"music").canonicalFile
        require(file.canonicalPath.startsWith(root.path+File.separator) && file.isFile)
        val uri=FileProvider.getUriForFile(context,"${context.packageName}.files",file)
        val intent=Intent(Intent.ACTION_SEND).apply {
            type="audio/*";putExtra(Intent.EXTRA_STREAM,uri)
            clipData=ClipData.newRawUri("audio",uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent,"اشتراک آهنگ").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
