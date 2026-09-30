package ir.musika.engine
import org.junit.Test
import org.junit.Assert.*
import org.jsoup.Jsoup
class HtmlSourceTest {
 @Test fun extractsOnlyWhitelistedAudio() {
    val html=javaClass.getResource("/fixtures/detail.html")!!.readText()
    val result=HtmlMusicSource.extractAudio(Jsoup.parse(html,"https://example.com/track/1"),TrackCandidate("fixture","https://example.com/track/1","پاییز"),"audio[src], a[href]",setOf("cdn.example.com"))
    assertEquals(2,result.size);assertEquals(320,result.first().bitrateKbps)
 }
 @Test fun searchDoesNotClaimArtistMetadata() {
    val html=javaClass.getResource("/fixtures/search.html")!!.readText()
    val result=HtmlMusicSource.parseSearch(Jsoup.parse(html,"https://example.com/"),"fixture","article h2 a")
    assertEquals(2,result.size);assertEquals("",result.first().artist)
 }
}
