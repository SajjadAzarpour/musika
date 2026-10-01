package ir.musika.app

import ir.musika.engine.PersianText

private val undisclosedArtistLabels = setOf(
    "نامشخص",
    "هنرمند نامشخص",
    "خواننده نامشخص",
    "خواننده ناشناس",
    "هنرمند ناشناس",
    "ناشناس",
    "unknown",
    "unknown artist",
    "unknown singer",
).map(PersianText::normalize).toSet()

/** Returns only a real artist name; missing-name placeholders should stay visually empty. */
internal fun artistNameForDisplay(raw: String): String? {
    val artist = raw.trim()
    if (artist.isBlank() || PersianText.normalize(artist) in undisclosedArtistLabels) return null
    return artist
}
