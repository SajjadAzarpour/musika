package ir.musika.engine

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSearchTest {
    private fun source(server: MockWebServer): HtmlMusicSource {
        val base = "http://${server.hostName}:${server.port}"
        val scope = NetworkScope(setOf(server.hostName), setOf(server.hostName), allowLoopbackHttp = true)
        return HtmlMusicSource(
            HtmlSourceSpec(id = "t", baseUrl = base, searchTemplate = "$base/?s={query}", mediaHosts = setOf(server.hostName), enabled = true),
            SafeHttp(scope),
        )
    }

    @Test
    fun `keeps only pages that contain the phrase and skips tag listings`() = runBlocking {
        val s = MockWebServer(); s.start()
        val base = "http://${s.hostName}:${s.port}"
        // Search page: one tag listing (must never be fetched) + two posts.
        s.enqueue(MockResponse().setBody("""
            <html><body>
            <h2><a href="$base/tag/%D9%85%D8%AA%D9%86/">متن آهنگ</a></h2>
            <h2><a href="$base/2024/song-a/">دانلود آهنگ آ reserve</a></h2>
            <h2><a href="$base/2024/song-b/">دانلود آهنگ بی کلام</a></h2>
            </body></html>
        """))
        // song-a: contains the phrase → kept, with title/artist/audio parsed.
        s.enqueue(MockResponse().setBody("""
            <html><head><title>دانلود آهنگ علی به نام دریا + متن آهنگ</title></head><body>
            <h1>دانلود آهنگ علی به نام دریا + متن آهنگ</h1>
            <p>سلام این صفحه است و متن ترانه: بگذار برو دلخوش باشیم که دنیا دو روزه است.</p>
            <meta property="og:image" content="$base/img/cover.jpg">
            <a href="$base/dl/darya-320.mp3">دانلود ۳۲۰</a>
            </body></html>
        """))
        // song-b: does NOT contain the phrase → dropped.
        s.enqueue(MockResponse().setBody("<html><body><h1>بی کلام</h1><p>چیز دیگر</p></body></html>"))

        val found = source(s).searchByLyrics("دلخوش باشیم که دنیا دو روزه")

        assertEquals(1, found.size)
        val song = found.first()
        assertEquals("$base/2024/song-a/", song.pageUrl)
        assertTrue(song.title.contains("دریا"))
        assertEquals("علی", song.artist)
        assertEquals("$base/img/cover.jpg", song.coverUrl)
        // Exactly 3 requests: search + song-a + song-b; the tag page is never fetched.
        assertEquals(3, s.requestCount)
        s.shutdown()
    }

    @Test
    fun `returns empty when no page contains the phrase`() = runBlocking {
        val s = MockWebServer(); s.start()
        val base = "http://${s.hostName}:${s.port}"
        s.enqueue(MockResponse().setBody("""<html><body><h2><a href="$base/x/">عنوان</a></h2></body></html>"""))
        s.enqueue(MockResponse().setBody("<html><body><h1>بی‌ربط</h1></body></html>"))
        assertTrue(source(s).searchByLyrics("جمله‌ای که هیچ جا نیست").isEmpty())
        assertEquals(2, s.requestCount)
        s.shutdown()
        Unit
    }
}
