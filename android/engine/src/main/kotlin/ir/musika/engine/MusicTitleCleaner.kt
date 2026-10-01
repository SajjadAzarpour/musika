package ir.musika.engine

import java.text.Normalizer

/** Removes recognizable publishing boilerplate, never guesses artist/song boundaries.
 * Compiled expressions and a bounded pass count keep this cheap at display time. */
internal object MusicTitleCleaner {
    private val spaces = Regex("[\\s\\u00a0\\u200c]+")
    private val directionMarks = Regex("[\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]")
    private val prefix = Regex("^(?:دانلود\\s+(?:(?:[آا]هنگ|موزیک|موسیقی|ترانه)\\s*)?(?:جدید(?:\\s+|$))?|(?:[آا]هنگ|موزیک|ترانه)\\s+جدید\\s+|download\\s+(?:new\\s+)?(?:song|music|track)\\s+)", RegexOption.IGNORE_CASE)
    // Search-result headings often append SEO copy and a repeated singer/title after the real name.
    // Drop that entire promotional tail wherever it appears, while keeping the actual title before it.
    private val promotionalTail = Regex(
        """(?:^|[\s،,;:|–—-]+)(?:دانلود(?:\s+(?:[آا]هنگ|موزیک|موسیقی|ترانه))?|(?:[آا]هنگ|موزیک|موسیقی|ترانه)\s+جدید|download(?:\s+new)?\s+(?:song|music|track)|new\s+(?:song|music|track))(?:\s+.*)?$""",
        RegexOption.IGNORE_CASE,
    )
    private val extras = Regex("(?:\\s*[+|–—-]\\s*|\\s+)(?:همراه\\s+با\\s+|به\\s+همراه\\s+)?(?:متن\\s+(?:[آا]هنگ|ترانه)|پخش\\s+[آا]نلاین|لینک\\s+مستقیم)\\s*$")
    private val quality = Regex("""(?:\s+|\s*[+|–—-]\s*)[\[(]?(?:با\s+(?:(?:دو|بهترین)\s+)?)?کیفیت\s+(?:اصلی|عالی|بالا|اورجینال|[0-9۰-۹]{2,4}\s*(?:kbps|kb/s)?(?:\s*(?:و|[+،/])\s*[0-9۰-۹]{2,4}\s*(?:kbps|kb/s)?)?)(?:\s*[\])])?""", RegexOption.IGNORE_CASE)
    private val bitrate = Regex("(?:\\s*[+|–—-]\\s*|\\s+)[\\[(]?(?:128|320|۱۲۸|۳۲۰)\\s*(?:kbps|kb/s)[\\])]?\\s*$", RegexOption.IGNORE_CASE)
    private val siteSuffix = Regex("\\s*[|–—-]\\s*(?:سایت\\s+)?(?:موزیک\\s*فا|آپ\\s*موزیک[سز]?|رز\\s*موزیک|نکس\\s*وان\\s*موزیک|نیک\\s*موزیک|بیر\\s*موزیک|موزیک\\s*دل|تهران\\s*موزیک|موزیک\\s*من|(?:https?://)?(?:www\\.)?[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:ir|com|net|org)(?:/)?)\\s*$", RegexOption.IGNORE_CASE)

    fun clean(raw: String): String {
        var title = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .replace('ي', 'ی').replace('ك', 'ک')
            .replace(directionMarks, "")
            .replace(spaces, " ").trim()
        repeat(3) {
            title = title.replace(prefix, "").replace(promotionalTail, "").replace(siteSuffix, "")
                .replace(extras, "").replace(quality, " ").replace(bitrate, "")
                .replace(spaces, " ").trim().trim('|', '+', '-', '–', '—', ':').trim()
        }
        return title
    }
}
