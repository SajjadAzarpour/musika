package ir.musika.engine

import java.text.Normalizer
import java.util.Locale

object PersianText {
    private val diacritics = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]")
    private val punctuation = Regex("[^\\p{L}\\p{N}\\s]")
    private val whitespace = Regex("\\s+")
    fun normalize(value: String): String {
        val text = Normalizer.normalize(value, Normalizer.Form.NFKC)
            .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
            .replace('ـ', ' ').replace('\u200c', ' ').replace('\u200f', ' ')
            .replace('\u200e', ' ').lowercase(Locale.ROOT)
        val digits = buildString {
            for (c in text) append(when (c) {
                in '۰'..'۹' -> '0' + (c - '۰')
                in '٠'..'٩' -> '0' + (c - '٠')
                else -> c
            })
        }
        return digits.replace(diacritics, "").replace(punctuation, " ")
            .replace(whitespace, " ").trim()
    }
    // Never strip LIVE, REMIX, COVER or DEMO: those are distinct recordings.
    fun cleanDisplayTitle(value: String): String = value
        .replace(Regex("^(دانلود\\s+)?(آهنگ|اهنگ|موزیک)\\s+(جدید\\s+)?"), "")
        .replace(Regex("\\s+با کیفیت.*$"), "").trim()
    fun tokens(value: String): Set<String> = normalize(value).split(' ').filter(String::isNotBlank).toSet()
    fun variants(value: String): Set<Variant> {
        val n = normalize(value)
        return buildSet {
            if ("remix" in n || "ریمیکس" in n) add(Variant.REMIX)
            if ("live" in tokens(n) || "اجرای زنده" in n) add(Variant.LIVE)
            if ("cover" in tokens(n) || "کاور" in n || "بازخوانی" in n) add(Variant.COVER)
            if ("demo" in tokens(n) || "دمو" in n || "تیزر" in n) add(Variant.DEMO)
        }
    }
}

object TrackMatcher {
    fun score(query: String, track: TrackCandidate): Double {
        if (track.isComingSoon) return 0.0
        val wantedVariants = PersianText.variants(query)
        val actualVariants = PersianText.variants(track.title) +
            if (track.variant in setOf(Variant.LIVE, Variant.REMIX, Variant.COVER, Variant.DEMO)) setOf(track.variant) else emptySet()
        if (actualVariants.isNotEmpty() && actualVariants != wantedVariants) return 0.0
        if (wantedVariants.isNotEmpty() && !actualVariants.containsAll(wantedVariants)) return 0.0
        val q = PersianText.tokens(query)
        if (q.isEmpty()) return 0.0
        val target = PersianText.tokens(track.title + " " + track.artist)
        return q.intersect(target).size.toDouble() / q.size
    }
    fun safelySameRecording(a: TrackCandidate, b: TrackCandidate): Boolean {
        if (a.sourceId == b.sourceId && a.pageUrl == b.pageUrl) return true
        if (a.artist.isBlank() || b.artist.isBlank()) return false
        if (a.variant == Variant.UNKNOWN || b.variant == Variant.UNKNOWN || a.variant != b.variant) return false
        if (PersianText.normalize(a.artist) != PersianText.normalize(b.artist)) return false
        if (PersianText.normalize(a.title) != PersianText.normalize(b.title)) return false
        val ad = a.durationMs ?: return false
        val bd = b.durationMs ?: return false
        return kotlin.math.abs(ad - bd) <= 1500
    }
}
