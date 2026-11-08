package ir.musika.engine

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class AudioValidatorTest {
    private fun fixture(ext: String) = javaClass.getResourceAsStream("/fixtures/probe.$ext")!!.use { it.readBytes() }
    private fun response(bytes: ByteArray, mime: String = "audio/mpeg", status: Int = 200) =
        MockResponse().setResponseCode(status).setHeader("Content-Type", mime).setBody(Buffer().write(bytes))
    private fun range(bytes: ByteArray, start: Int, total: Int) = response(bytes, status = 206)
        .setHeader("Content-Range", "bytes $start-${start + bytes.size - 1}/$total")
    private fun withServer(block: suspend (MockWebServer, AudioValidator, ResolvedAudio) -> Unit) = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val http = SafeHttp(NetworkScope(setOf(server.hostName), setOf(server.hostName), allowLoopbackHttp = true), retainCookies = false)
            val track = TrackCandidate("test", server.url("/song").toString(), "موزیکا")
            val audio = ResolvedAudio(track, server.url("/song.mp3").toString(), mapOf("Referer" to track.pageUrl), setOf(server.hostName))
            block(server, AudioValidator { http }, audio)
        } finally { server.shutdown() }
    }

    @Test fun realFramesAreRequiredAndRefererIsPreserved() = withServer { server, validator, audio ->
        server.enqueue(response(fixture("mp3"), "application/octet-stream"))
        val checked = validator.validate(audio)
        assertTrue(checked?.validated == true)
        assertEquals("audio/mpeg", checked?.mimeType)
        assertEquals(audio.track.pageUrl, checked?.requestHeaders?.get("Referer"))
        assertEquals(SafeHttp.USER_AGENT, checked?.requestHeaders?.get("User-Agent"))
        assertTrue(checked?.requestHeaders?.keys?.none { it.equals("Range", ignoreCase = true) } == true)
        val request = server.takeRequest()
        assertEquals("bytes=0-32767", request.getHeader("Range"))
        assertEquals(audio.track.pageUrl, request.getHeader("Referer"))
    }

    @Test fun rejectsEmptyErrorHtmlJsonAndId3Only() = withServer { server, validator, audio ->
        val invalid = listOf(
            response(byteArrayOf()), response(fixture("mp3"), status = 403),
            response(fixture("mp3"), status = 404),
            response("<html>Access denied</html>".toByteArray()),
            response("{\"error\":\"file not available\"}".toByteArray(), "application/json"),
            response("ID3\u0004\u0000\u0000\u0000\u0000\u0000\u0000metadata with no audio".toByteArray()),
            response(fixture("mp3").copyOf(100)),
        )
        invalid.forEach { server.enqueue(it); assertNull(validator.validate(audio)) }
    }

    @Test fun verifiesPartialResponseAndRejectsWrongOffsetsOrLengths() = withServer { server, validator, audio ->
        val bytes = fixture("mp3")
        server.enqueue(range(bytes, 0, bytes.size))
        assertTrue(validator.validate(audio)?.acceptsRanges == true)
        server.enqueue(range(bytes, 1, bytes.size + 1))
        assertNull(validator.validate(audio))
        server.enqueue(range(bytes, 0, bytes.size).setHeader("Content-Range", "bytes 0-${bytes.size + 1}/${bytes.size + 2}"))
        assertNull(validator.validate(audio))
        server.enqueue(response(bytes, status = 206))
        assertNull(validator.validate(audio))
    }

    @Test fun skipsLargeArtworkUsingOneAdditionalBoundedRange() = withServer { server, validator, audio ->
        val tagSize = 40_000
        val tag = ByteArray(tagSize + 10)
        "ID3".toByteArray().copyInto(tag)
        tag[3] = 4
        for (i in 0..3) tag[6 + i] = ((tagSize ushr ((3 - i) * 7)) and 127).toByte()
        val music = fixture("mp3")
        val total = tag.size + music.size
        server.enqueue(range(tag.copyOf(32_768), 0, total).setHeader("ETag", "\"song-1\""))
        server.enqueue(range(music, tag.size, total).setHeader("ETag", "\"song-1\""))
        assertNotNull(validator.validate(audio))
        server.takeRequest()
        val next = server.takeRequest()
        assertEquals("bytes=${tag.size}-${tag.size + 32_767}", next.getHeader("Range"))
        assertEquals("\"song-1\"", next.getHeader("If-Range"))
        assertEquals(2, server.requestCount)
    }

    @Test fun ignoredRangesReadOnlyAPrefixAndMetadataCannotPass() = withServer { server, validator, audio ->
        // A large full response is closed after the bounded read, rather than downloaded.
        val bytes = fixture("mp3") + ByteArray(100_000)
        server.enqueue(response(bytes))
        assertNotNull(validator.validate(audio))
        val tag = ByteArray(32_768)
        "ID3".toByteArray().copyInto(tag)
        tag[3] = 4
        tag[7] = 2; tag[8] = 56; tag[9] = 64 // 40,000 byte metadata tag.
        server.enqueue(range(tag, 0, 50_000))
        server.enqueue(response(fixture("mp3"))) // Server ignored the nonzero range.
        assertNull(validator.validate(audio))
    }

    @Test fun wavNeedsSampleDataAndFlacNeedsACorrectCompleteFrame() = withServer { server, validator, audio ->
        server.enqueue(response(fixture("wav"), "audio/wav"))
        assertNotNull(validator.validate(audio))
        server.enqueue(response(fixture("wav").copyOf(78), "audio/wav"))
        assertNull(validator.validate(audio))
        val flac = fixture("flac")
        server.enqueue(response(flac, "audio/flac"))
        assertNotNull(validator.validate(audio))
        server.enqueue(response(flac.copyOf(42), "audio/flac"))
        assertNull(validator.validate(audio))
        // Corrupt a byte in the first compressed audio frame, leaving its header intact.
        val corrupt = flac.copyOf()
        var offset = 4
        while (true) {
            val header = corrupt[offset].toInt() and 255
            val length = (corrupt[offset + 1].toInt() and 255 shl 16) or
                (corrupt[offset + 2].toInt() and 255 shl 8) or (corrupt[offset + 3].toInt() and 255)
            offset += 4 + length
            if (header and 128 != 0) break
        }
        corrupt[offset + 20] = (corrupt[offset + 20].toInt() xor 1).toByte()
        server.enqueue(response(corrupt, "audio/flac"))
        assertNull(validator.validate(audio))
    }

    @Test fun expiredLinksNeverStartNetworkRequests() = withServer { server, validator, audio ->
        assertNull(validator.validate(audio.copy(expiresAtEpochMs = 1)))
        assertEquals(0, server.requestCount)
    }

    @Test fun mediaProbeDoesNotDependOnPageCookiesAndKeepsTheFinalUrl() = withServer { server, validator, audio ->
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/final.mp3")
            .setHeader("Set-Cookie", "session=page-only; Path=/"))
        server.enqueue(response(fixture("mp3")))
        val checked = validator.validate(audio)
        assertEquals(server.url("/final.mp3").toString(), checked?.url)
        server.takeRequest()
        assertNull(server.takeRequest().getHeader("Cookie"))
    }

    @Test fun fullSiteSearchHidesDeadFilesAndFallsBackToWorkingAudio() = withServer { server, validator, _ ->
        val base = server.url("/").toString().removeSuffix("/")
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path.orEmpty().startsWith("/?s=") -> MockResponse().setBody("""
                    <article><h2><a href="$base/broken">موزیکا خراب</a></h2></article>
                    <article><h2><a href="$base/good">موزیکا سالم</a></h2></article>
                """)
                request.path == "/broken" -> MockResponse().setBody("<a href='$base/missing.mp3'>320</a>")
                request.path == "/good" -> MockResponse().setBody("<a href='$base/blocked.mp3'>320</a><audio src='$base/real.mp3'></audio>")
                request.path == "/real.mp3" -> response(fixture("mp3"))
                else -> MockResponse().setResponseCode(404).setBody("<html>Not found</html>")
            }
        }
        val http = SafeHttp(NetworkScope(setOf(server.hostName), setOf(server.hostName), allowLoopbackHttp = true))
        val source = HtmlMusicSource(HtmlSourceSpec("test", base, "$base/?s={query}", enabled = true), http)
        val engine = SearchCoordinator(listOf(source), validate = validator::validate, staggerMs = 0)
        val events = engine.searchPage("موزیکا", 0, 1).toList()
        val result = events.filterIsInstance<SearchEvent.Playable>().single()
        assertEquals("موزیکا سالم", result.audio.track.title)
        assertEquals("$base/real.mp3", result.audio.url)
        assertTrue(events.none { it is SearchEvent.Candidate })
    }
}
