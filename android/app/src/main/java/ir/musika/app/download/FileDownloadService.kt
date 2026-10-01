package ir.musika.app.download

import android.app.*
import android.content.Intent
import androidx.core.app.NotificationCompat
import ir.musika.app.MusikaApplication
import ir.musika.app.R
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Start ONLY from a foreground user action; no boot-time crawler/downloader. */
class FileDownloadService : Service() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val gate=Semaphore(2)
    private val active=java.util.concurrent.ConcurrentHashMap<String,Job>()
    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("downloads","دانلودهای موزیکا",NotificationManager.IMPORTANCE_LOW))
    }
    override fun onStartCommand(intent: Intent?,flags: Int,startId: Int): Int {
        val id=intent?.getStringExtra("downloadId") ?: run { stopSelf();return START_NOT_STICKY }
        val n=NotificationCompat.Builder(this,"downloads").setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("موزیکا").setContentText("در حال دانلود آهنگ؛ اینترنت شما مصرف می‌شود").setOngoing(true).build()
        startForeground(201,n)
        if(active.containsKey(id)) return START_NOT_STICKY
        val graph=(application as MusikaApplication).graph
        val work=scope.launch(start=CoroutineStart.LAZY) {
            try {
                gate.withPermit {
                    graph.db.music().updateDownload(id,"RUNNING")
                    val audio=graph.downloadRequests[id] ?: error("RESOLVE_AGAIN_REQUIRED")
                    val file=AudioFiles(this@FileDownloadService).save(audio) { bytes, total ->
                        graph.db.music().updateProgress(id, bytes, total)
                    }
                    withContext(NonCancellable) { graph.downloads.completed(id,file.path) }
                }
            } catch(e: CancellationException) {
                withContext(NonCancellable) { graph.downloads.failed(id,"INTERRUPTED") };throw e
            } catch(e: Exception) { graph.downloads.failed(id,e.javaClass.simpleName) }
            finally {
                graph.downloadRequests.remove(id);active.remove(id)
                if(active.isEmpty()) { stopForeground(STOP_FOREGROUND_REMOVE);stopSelf() }
            }
        }
        active[id]=work;work.start()
        return START_NOT_STICKY
    }
    override fun onTimeout(startId: Int,fgsType: Int) { scope.cancel();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf() }
    override fun onDestroy() { scope.cancel();super.onDestroy() }
}
