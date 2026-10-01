package ir.musika.engine

import org.junit.Assert.*
import org.junit.Test

class SearchResultGroupingTest {
    private fun track(source: String, title: String = "دریا", artist: String = "علی") =
        TrackCandidate(source, "https://$source.example/song", title, artist)

    @Test fun cleansTitleAndNormalizesSpellingBeforeGroupingAcrossSources() {
        val first = track("one", "دانلود آهنگ جدید دریا + متن آهنگ", "علي")
        val second = track("two", "دریا با کیفیت 320", "علی")
        assertTrue(SearchResultGrouping.sameResult(first, second))
        assertEquals(1, SearchResultGrouping.collapse(listOf(first, second)).size)
        assertNotEquals(first.provisionalId, second.provisionalId)
    }

    @Test fun recognizesExplicitSingerAndFullCaptionsInBothOrders() {
        val structured = track("one")
        val named = track("two", "دانلود آهنگ علی به نام دریا + متن آهنگ", "")
        val artistFirst = track("three", "علی - دریا", "")
        val titleFirst = track("four", "دریا - علی", "")
        assertEquals(1, SearchResultGrouping.collapse(listOf(structured, named, artistFirst, titleFirst)).size)
    }

    @Test fun retainsDifferentSingersAndDifferentSongs() {
        assertEquals(3, SearchResultGrouping.collapse(listOf(track("one"), track("two", artist = "رضا"), track("three", title = "باران"))).size)
        assertFalse(SearchResultGrouping.sameResult(track("one"), track("two", "دریا", "")))
        assertFalse(SearchResultGrouping.sameResult(track("one", "علی دریا", ""), track("two", "رضا دریا", "")))
        assertFalse(SearchResultGrouping.sameResult(track("one", "زندگی به نام عشق"), track("two", "عشق")))
        assertFalse(SearchResultGrouping.sameResult(track("one", "علی دریا"), track("two", "دریا")))
        assertTrue(SearchResultGrouping.sameResult(track("one", "علی - دریا"), track("two", "دریا")))
    }

    @Test fun retainsRemixLiveCoverAndDemoAsSeparateVersions() {
        val original = track("one")
        val remix = track("two", "دریا ریمیکس")
        val remixEnglish = track("three", "دریا Remix")
        val live = track("four", "دریا اجرای زنده")
        val cover = track("five").copy(variant = Variant.COVER)
        val demo = track("six").copy(variant = Variant.DEMO)
        assertEquals(5, SearchResultGrouping.collapse(listOf(original, remix, remixEnglish, live, cover, demo)).size)
    }

    @Test fun retainsKnownDifferentDurationsAndUnreleasedResults() {
        val released = track("one").copy(durationMs = 180_000)
        val shorter = track("two").copy(durationMs = 30_000)
        val upcoming = track("three").copy(isComingSoon = true)
        assertEquals(3, SearchResultGrouping.collapse(listOf(released, shorter, upcoming)).size)
        assertEquals(2, SearchResultGrouping.collapse(listOf(released, track("four"), shorter)).size)
    }

    @Test fun prefersValidatedAlternativeThenEnrichedMetadata() {
        val first = track("one", "علی دریا", "")
        val enriched = track("two").copy(coverUrl = "https://two.example/cover.jpg")
        assertEquals(enriched, SearchResultGrouping.collapse(listOf(first, enriched)).single())
        assertEquals(first, SearchResultGrouping.collapse(listOf(first, enriched), setOf(first.provisionalId)).single())
    }

    @Test fun ambiguousCaptionsCannotBridgeDifferentKnownSingers() {
        val unknown = track("one", "علی دریا رضا", "")
        val ali = track("two", "دریا رضا", "علی")
        val reza = track("three", "علی دریا", "رضا")
        assertEquals(2, SearchResultGrouping.collapse(listOf(unknown, ali, reza)).size)
        assertEquals(2, SearchResultGrouping.collapse(listOf(ali, reza, unknown)).size)
    }

    @Test fun blankAndPartiallyOverlappingNamesAreNotCollapsed() {
        assertEquals(2, SearchResultGrouping.collapse(listOf(track("one", ""), track("two", ""))).size)
        assertEquals(2, SearchResultGrouping.collapse(listOf(track("one", "دریا"), track("two", "دریای آبی"))).size)
        assertTrue(SearchResultGrouping.collapse(emptyList()).isEmpty())
    }
}
