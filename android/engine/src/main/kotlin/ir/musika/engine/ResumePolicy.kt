package ir.musika.engine

sealed interface ResumeDecision {
    data object Append : ResumeDecision
    data object Restart : ResumeDecision
    data object Reject : ResumeDecision
}
object ResumePolicy {
    fun decide(offset: Long, status: Int, contentRange: String?, oldEtag: String?, newEtag: String?): ResumeDecision {
        if (offset == 0L) return if (status == 200 || (status == 206 && start(contentRange) == 0L)) ResumeDecision.Restart else ResumeDecision.Reject
        if (status == 200) return ResumeDecision.Restart // Range ignored; NEVER append a full response.
        if (status != 206 || start(contentRange) != offset) return ResumeDecision.Reject
        if (oldEtag.isNullOrBlank() || oldEtag.startsWith("W/")) return ResumeDecision.Restart
        if (newEtag != oldEtag) return ResumeDecision.Restart
        return ResumeDecision.Append
    }
    private fun start(range: String?): Long? = range?.let {
        Regex("bytes ([0-9]+)-[0-9]+/[0-9*]+").matchEntire(it.trim())?.groupValues?.get(1)?.toLongOrNull()
    }
}
object AudioSniffer {
    fun extension(bytes: ByteArray): String? {
        if (bytes.size < 12) return null
        fun tag(at: Int, s: String) = bytes.copyOfRange(at, at+s.length).toString(Charsets.US_ASCII) == s
        return when {
            tag(0, "ID3") -> "mp3"
            (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xE0) == 0xE0 -> "mp3"
            tag(0, "fLaC") -> "flac"
            tag(0, "OggS") -> "ogg"
            tag(0, "RIFF") && tag(8, "WAVE") -> "wav"
            tag(4, "ftyp") -> "m4a" // Container only; Android MediaExtractor must confirm an AUDIO track.
            else -> null
        }
    }
}
