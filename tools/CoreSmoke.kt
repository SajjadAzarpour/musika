
import ir.navaso.engine.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.concurrent.atomic.AtomicInteger

var assertions=0
fun expect(name: String, result: Boolean) { check(result) { "FAIL: $name" }; assertions++; println("PASS: $name") }
fun main()=runBlocking {
 expect("Arabic yeh/kaf",PersianText.normalize("علي كريمي")=="علی کریمی")
 expect("Persian digits",PersianText.normalize("۳۲۰ ١٢٨")=="320 128")
 expect("Whitespace and ZWNJ",PersianText.normalize("شب‌های   روشن")=="شب های روشن")
 expect("Diacritics",PersianText.normalize("مُوسیقی")=="موسیقی")
 expect("English case",PersianText.normalize("SHADMEHR")=="shadmehr")
 expect("Display title",PersianText.cleanDisplayTitle("دانلود آهنگ جدید پاییز آرام")=="پاییز آرام")
 val track=TrackCandidate("a","https://example.com/1","پاییز آرام","نواسو",Variant.ORIGINAL,durationMs=180000)
 expect("Exact match",TrackMatcher.score("نواسو پاییز آرام",track)==1.0)
 expect("Partial match",TrackMatcher.score("پاییز گمشده",track)==0.5)
 expect("Reject unwanted remix",TrackMatcher.score("پاییز آرام",track.copy(variant=Variant.REMIX))==0.0)
 expect("Reject coming soon",TrackMatcher.score("پاییز",track.copy(isComingSoon=true))==0.0)
 expect("Requested remix accepted",TrackMatcher.score("پاییز ریمیکس",track.copy(title="پاییز ریمیکس",variant=Variant.REMIX))==1.0)
 expect("Same recording",TrackMatcher.safelySameRecording(track,track.copy(sourceId="b",pageUrl="https://another.example/2",durationMs=181000)))
 expect("Missing artist not merged",!TrackMatcher.safelySameRecording(track,track.copy(sourceId="b",artist="")))
 expect("Distinct live version",!TrackMatcher.safelySameRecording(track,track.copy(sourceId="b",variant=Variant.LIVE)))
 expect("Unknown variant not merged",!TrackMatcher.safelySameRecording(track,track.copy(sourceId="b",variant=Variant.UNKNOWN)))
 expect("Before free limit",QuotaPolicy.canReserve(false,false,49,0))
 expect("At free limit",!QuotaPolicy.canReserve(false,false,50,0))
 expect("Reservation fills final slot",!QuotaPolicy.canReserve(false,false,49,1))
 expect("Already acquired no second credit",QuotaPolicy.canReserve(false,true,50,0))
 expect("Premium not numerically capped",QuotaPolicy.canReserve(true,false,50,4))
 expect("Remaining clamped",QuotaPolicy.remaining(51)==0)
 expect("Price units",QuotaPolicy.MONTHLY_TOMAN*10==QuotaPolicy.MONTHLY_RIAL)
 expect("Expired premium denied",!Entitlement(true,100).active(101))
 expect("Unverified premium denied",!Entitlement(false,1000).active(1))
 expect("Active premium allowed",Entitlement(true,1000).active(1))
 expect("Range ignored restarts",ResumePolicy.decide(100,200,null,"x","x")==ResumeDecision.Restart)
 expect("Valid matching range appends",ResumePolicy.decide(100,206,"bytes 100-199/200","x","x")==ResumeDecision.Append)
 expect("Wrong range rejected",ResumePolicy.decide(100,206,"bytes 0-99/200","x","x")==ResumeDecision.Reject)
 expect("Changed ETag restarts",ResumePolicy.decide(100,206,"bytes 100-199/200","x","y")==ResumeDecision.Restart)
 expect("Weak ETag restarts",ResumePolicy.decide(100,206,"bytes 100-199/200","W/x","W/x")==ResumeDecision.Restart)
 expect("416 rejected",ResumePolicy.decide(100,416,null,"x","x")==ResumeDecision.Reject)
 expect("MP3 sniff",AudioSniffer.extension("ID3abcdefghi".toByteArray())=="mp3")
 expect("HTML rejected",AudioSniffer.extension("<html>error</html>".toByteArray())==null)
 expect("WAV sniff",AudioSniffer.extension("RIFFxxxxWAVE".toByteArray())=="wav")
 expect("FLAC sniff",AudioSniffer.extension("fLaCxxxxxxxx".toByteArray())=="flac")
 expect("Robots disallow",!RobotsRules.parse("User-agent: *\nDisallow: /private").allows("/private/1"))
 expect("Robots most specific allow",RobotsRules.parse("User-agent: *\nDisallow: /private\nAllow: /private/public").allows("/private/public/1"))
 expect("Robots complex requires review",RobotsRules.parse("User-agent: *\nDisallow: /*.mp3$").needsReview)
 expect("Cooldown source rank",SourceHealth(cooldownUntil=100).rank(0)<0)
 expect("Successful source rank",SourceHealth(successes=20).rank(0)>SourceHealth(failures=20).rank(0))
 val active=AtomicInteger(0);val peak=AtomicInteger(0);val cancelled=AtomicInteger(0)
 fun source(id:String,wait:Long,wrong:Boolean=false,fail:Boolean=false)=object:MusicSource {
    override val id=id
    override suspend fun search(query:String):List<TrackCandidate> {
        val count=active.incrementAndGet();peak.updateAndGet{maxOf(it,count)}
        try { delay(wait);if(fail)error("fixture failure");return listOf(track.copy(sourceId=id,title=if(wrong)"نام دیگر" else track.title)) }
        catch(e:CancellationException){cancelled.incrementAndGet();throw e}
        finally{active.decrementAndGet()}
    }
    override suspend fun resolve(candidate:TrackCandidate)=listOf(ResolvedAudio(candidate,"https://cdn.example.com/x.mp3"))
 }
 val events=SearchCoordinator(listOf(source("wrong",5,wrong=true),source("right",40),source("slow",500)),{it.copy(validated=true)},concurrency=3,staggerMs=0).search("پاییز").toList()
 expect("Only one first playable",events.filterIsInstance<SearchEvent.Playable>().size==1)
 expect("Wrong fast result loses",events.filterIsInstance<SearchEvent.Playable>().first().audio.track.sourceId=="right")
 expect("Losing slow request cancelled",cancelled.get()>0)
 expect("Terminal finished emitted",events.last()==SearchEvent.Finished(true))
 peak.set(0)
 val multi=SearchCoordinator((1..8).map{source("s$it",20)}, {it.copy(validated=true)},concurrency=2,staggerMs=0).search("پاییز",false).toList()
 expect("Concurrency bounded",peak.get()<=2)
 expect("Explore mode returns all",multi.filterIsInstance<SearchEvent.Playable>().size==8)
 val failureEvents=SearchCoordinator(listOf(source("failed",5,fail=true),source("ok",20)),{it.copy(validated=true)},staggerMs=0).search("پاییز").toList()
 expect("One failure does not kill race",failureEvents.filterIsInstance<SearchEvent.Playable>().size==1)
 val empty=SearchCoordinator(emptyList(),{it}).search("").toList()
 expect("Empty source list terminates",empty.last()==SearchEvent.Finished(false))
 val timeout=SearchCoordinator(listOf(source("timeout",1000)),{it},totalTimeoutMs=20).search("پاییز").toList()
 expect("Total timeout terminates",timeout.last()==SearchEvent.Finished(false))
 println("\nRESULT: $assertions assertions passed. Pure Kotlin core only; Android/HTTP/Room/store not executed.")
}
