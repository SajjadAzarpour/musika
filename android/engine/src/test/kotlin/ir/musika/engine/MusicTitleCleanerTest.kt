package ir.musika.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicTitleCleanerTest {
    @Test fun removesPublishingTextAndHandlesPersianSpellingAndSpacing() {
        val cases = mapOf(
            "  دانلود اهنگ جدید محسن یگانه به نام دریا + متن آهنگ | موزیک فا " to "محسن یگانه به نام دریا",
            "\u200fدانلود\u00a0آهنگ جدید دریا با دو کیفیت 320 و 128 + متن ترانه" to "دریا",
            "دانلود موزیک جدید دریا با کیفیت عالی" to "دریا",
            "Download New Song Ali - Darya | music.example.com" to "Ali - Darya",
            "دریا + پخش آنلاین - www.musicdel.ir" to "دریا",
            "دانلود آهنگ دریا + کیفیت ۳۲۰ و ۱۲۸" to "دریا",
            "دانلود آهنگ دریا (کیفیت 320)" to "دریا",
        )
        cases.forEach { (raw, expected) -> assertEquals(raw, expected, PersianText.cleanDisplayTitle(raw)) }
    }

    @Test fun preservesRecordingVariantsAndRealSongNames() {
        val cases = mapOf(
            "دانلود آهنگ جدید دریا ریمیکس + متن آهنگ" to "دریا ریمیکس",
            "دانلود آهنگ دریا با کیفیت 320 ریمیکس" to "دریا ریمیکس",
            "دانلود آهنگ دریا اجرای زنده + متن ترانه" to "دریا اجرای زنده",
            "دانلود آهنگ دریا (کاور) با کیفیت 128" to "دریا (کاور)",
            "جدید" to "جدید",
            "آهنگ عشق" to "آهنگ عشق",
            "علی - دریا" to "علی - دریا",
            "کیفیت زندگی" to "کیفیت زندگی",
            "LIVE REMIX COVER DEMO" to "LIVE REMIX COVER DEMO",
            "دانلود آهنگ دریا + متن آهنگ (ریمیکس)" to "دریا + متن آهنگ (ریمیکس)",
        )
        cases.forEach { (raw, expected) -> assertEquals(raw, expected, PersianText.cleanDisplayTitle(raw)) }
    }

    @Test fun repeatedCleaningIsStableAndEmptyInputIsSafe() {
        val raw = "دانلود آهنگ جدید دریا + متن آهنگ | موزیک فا"
        val cleaned = PersianText.cleanDisplayTitle(raw)
        assertEquals(cleaned, PersianText.cleanDisplayTitle(cleaned))
        assertEquals("", PersianText.cleanDisplayTitle(""))
        assertEquals("", PersianText.cleanDisplayTitle("دانلود آهنگ"))
    }
}
