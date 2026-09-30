package ir.musika.app

import android.app.Application
import androidx.room.Room
import ir.musika.app.storage.*
import ir.musika.app.billing.UnconfiguredBillingProvider
import ir.musika.engine.*
import java.util.concurrent.ConcurrentHashMap

class MusikaApplication : Application() { val graph by lazy { AppGraph(this) } }
class AppGraph(app: Application) {
    val db=Room.databaseBuilder(app,MusikaDatabase::class.java,"musika.db").build()
    val library=LibraryRepository(db)
    val downloads=DownloadRepository(db)
    val billing=UnconfiguredBillingProvider()
    val reconcileOnce=java.util.concurrent.atomic.AtomicBoolean(false)
    val requests=ConcurrentHashMap<String,ResolvedAudio>()
    val downloadRequests=ConcurrentHashMap<String,ResolvedAudio>()
    val demo=DemoSource()
    val search=SearchCoordinator(listOf(demo), validate = { audio ->
        if (audio.url=="asset:///demo.wav") audio.copy(validated=true,mimeType="audio/wav") else null
    })
}
class DemoSource : MusicSource {
    override val id="demo"
    private val samples=listOf(
        TrackCandidate(id,"demo:autumn","پاییز آرام","موزیکا",Variant.ORIGINAL),
        TrackCandidate(id,"demo:night","شب روشن","موزیکا",Variant.ORIGINAL),
        TrackCandidate(id,"demo:road","هم‌مسیر","موزیکا",Variant.ORIGINAL))
    override suspend fun search(query: String) = samples.filter { TrackMatcher.score(query,it)>0 || query=="موزیکا" }
    override suspend fun resolve(candidate: TrackCandidate): List<ResolvedAudio> {
        require(candidate.sourceId == id) { "Wrong demo source" }
        return listOf(ResolvedAudio(candidate,"asset:///demo.wav",validated=true,mimeType="audio/wav"))
    }
}
