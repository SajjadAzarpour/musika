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
    suspend fun save(audio: ResolvedAudio, onProgress: suspend (Long, Long?) -> Unit = { _, _ -> }): File = withContext(Dispatchers.IO) {
        val directory=File(context.filesDir,"music").apply { mkdirs() }
        val temp=File(directory,audio.track.provisionalId+".part")
        val jobContext=currentCoroutineContext()
        try {
            suspend fun copy(input: java.io.InputStream, expected: Long? = null) {
                val size = expected?.takeIf { it > 0 }
                var lastUpdate = android.os.SystemClock.elapsedRealtime()
                onProgress(0, size)
                temp.outputStream().use { out ->
                    val buffer=ByteArray(32768);var total=0L
                    while (true) {
                        jobContext.ensureActive()
                        val n=input.read(buffer);if(n<0) break
                        total+=n;check(total<=300L*1024*1024) { "FILE_TOO_LARGE" }
                        out.write(buffer,0,n)
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastUpdate >= 500) {
                            onProgress(total, size)
                            lastUpdate = now
                        }
                    }
                    out.fd.sync()
                    onProgress(total, size)
                }
            }
            when {
                audio.url=="asset:///demo.wav" -> context.assets.open("demo.wav").use { copy(it) }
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
                        response.body?.byteStream()?.use { copy(it, expected) } ?: error("EMPTY_BODY")
                        if(expected>=0) check(temp.length()==expected) { "TRUNCATED_FILE" }
                    }
                }
                else -> error("UNSUPPORTED_DOWNLOAD_SCHEME")
            }
            ensureActive()
            val prefix=temp.inputStream().use { input -> val buffer=ByteArray(4096);val n=input.read(buffer);buffer.copyOf(maxOf(n,0)) }
            val ext=AudioSniffer.extension(prefix) ?: error("NOT_AUDIO")
            // Replace any source-site ID3 branding with clean موزیکا metadata.
            retagAsMusika(temp, ext, audio.track)
            // Validate an actual audio track, not only the declared MIME or extension.
            val extractor=MediaExtractor()
            try {
                extractor.setDataSource(temp.path)
                check((0 until extractor.trackCount).any { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")==true }) { "NO_AUDIO_TRACK" }
            } finally { extractor.release() }
            val result=File(directory,downloadFileName(audio.track)+"."+ext)
            check(temp.renameTo(result)) { "ATOMIC_PROMOTION_FAILED" }
            result
        } catch(e: Exception) { temp.delete();throw e }
    }

    /** User-facing file name: «آهنگ - خواننده» when the artist is known, else the
     *  cleaned title. Never contains the provisional hash or any site identity. */
    fun downloadFileName(track: TrackCandidate): String {
        val title=PersianText.cleanDisplayTitle(track.title).ifBlank { "آهنگ" }
        val artist=PersianText.cleanDisplayTitle(track.artist)
        val raw=if (artist.isBlank() || artist=="نامشخص") title else "$artist - $title"
        val cleaned=raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]")," ").replace(Regex("\\s+")," ").trim().take(120)
        return cleaned.ifBlank { "آهنگ" }
    }

    /** Replaces ID3v2 (start) and ID3v1 (end) frames that sites fill with their
     *  own name/links with a clean tag: title, artist and album «موزیکا». */
    private fun retagAsMusika(file: File, ext: String, track: TrackCandidate) {
        if (ext != "mp3") return
        runCatching {
            val title=PersianText.cleanDisplayTitle(track.title).ifBlank { "آهنگ" }
            val artist=PersianText.cleanDisplayTitle(track.artist).ifBlank { "موزیکا" }
            val tag=id3Tag(title, artist)
            val header=ByteArray(10)
            java.io.RandomAccessFile(file,"rw").use { raf ->
                if (raf.length()<20) return
                raf.readFully(header)
                var cutStart=0L
                if (String(header,0,3,Charsets.US_ASCII)=="ID3") {
                    val size=(header[6].toInt() and 0x7F).shl(21) or (header[7].toInt() and 0x7F).shl(14) or
                        (header[8].toInt() and 0x7F).shl(7) or (header[9].toInt() and 0x7F)
                    cutStart=10L+size
                }
                var cutEnd=0L
                if (raf.length()>=128L+cutStart) {
                    val tail=ByteArray(3)
                    raf.seek(raf.length()-128)
                    raf.readFully(tail)
                    if (String(tail,Charsets.US_ASCII)=="TAG") cutEnd=128L
                }
                if (cutStart>file.length() || cutEnd>file.length()) return
                val bodyLen=file.length()-cutStart-cutEnd
                // Malformed tag math: keep the original file untouched.
                if (bodyLen<=0L) return
                val replacement=File(file.parentFile, file.name+".retag")
                java.io.FileOutputStream(replacement).use { out ->
                    out.write(tag)
                    java.io.RandomAccessFile(file,"r").use { src ->
                        src.seek(cutStart)
                        val buffer=ByteArray(64*1024); var remaining=bodyLen
                        while (remaining>0) {
                            val n=src.read(buffer,0,buffer.size.toLong().coerceAtMost(remaining).toInt())
                            if (n<0) break
                            out.write(buffer,0,n); remaining-=n
                        }
                    }
                    out.fd.sync()
                }
                check(replacement.renameTo(file)) { "RETAG_REPLACE_FAILED" }
            }
        }
    }

    private fun id3TextFrame(id: String, text: String): ByteArray {
        val textBytes=text.toByteArray(Charsets.UTF_16LE)
        val data=byteArrayOf(0x01,0xFF.toByte(),0xFE.toByte())+textBytes+byteArrayOf(0,0)
        val size=data.size
        val out=java.io.ByteArrayOutputStream()
        out.write(id.toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf((size shr 24).toByte(),(size shr 16).toByte(),(size shr 8).toByte(),size.toByte()))
        out.write(0); out.write(0)
        out.write(data)
        return out.toByteArray()
    }

    private fun id3Tag(title: String, artist: String): ByteArray {
        val frames=id3TextFrame("TIT2",title)+id3TextFrame("TPE1",artist)+id3TextFrame("TALB","موزیکا")
        val size=frames.size
        val syncsafe=byteArrayOf(((size shr 21) and 0x7F).toByte(),((size shr 14) and 0x7F).toByte(),((size shr 7) and 0x7F).toByte(),(size and 0x7F).toByte())
        return "ID3".toByteArray(Charsets.US_ASCII)+byteArrayOf(3,0,0)+syncsafe+frames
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
