package ir.musika.engine

/** Presentation grouping only; source IDs and download accounting stay intact. */
object SearchResultGrouping {
    private val namedSong = Regex("^(.+?)\\s+به\\s+نام\\s+(.+)$")
    private val artistSeparator = Regex("\\s+[|–—-]\\s+")
    private val versionWords = Regex("\\b(?:remix|live|cover|demo)\\b|ریمیکس|اجرای زنده|کاور|بازخوانی|دمو|تیزر", RegexOption.IGNORE_CASE)
    private data class Identity(val title: String, val artist: String, val captions: Set<String>, val variants: Set<Variant>)

    private fun identity(track: TrackCandidate): Identity {
        val cleanTitle = PersianText.cleanDisplayTitle(track.title)
        val named = namedSong.matchEntire(cleanTitle)?.takeIf {
            track.artist.isBlank() || PersianText.normalize(it.groupValues[1]) == PersianText.normalize(track.artist)
        }
        val artist = PersianText.normalize(track.artist.ifBlank { named?.groupValues?.get(1).orEmpty() })
        val parts = cleanTitle.split(artistSeparator)
        val metadataTitle = named?.groupValues?.get(2) ?: when {
            artist.isNotBlank() && parts.size == 2 && PersianText.normalize(parts[0]) == artist -> parts[1]
            artist.isNotBlank() && parts.size == 2 && PersianText.normalize(parts[1]) == artist -> parts[0]
            else -> cleanTitle
        }
        val title = PersianText.normalize(metadataTitle)
        val variants = PersianText.variants(cleanTitle) +
            setOf(track.variant).filter { it !in setOf(Variant.UNKNOWN, Variant.ORIGINAL) }
        val core = PersianText.normalize(title.replace(versionWords, " ")).ifBlank { title }
        val captions = if (artist.isBlank()) setOf(core) else setOf("$artist $core", "$core $artist")
        return Identity(core, artist, captions, variants)
    }

    fun sameResult(a: TrackCandidate, b: TrackCandidate): Boolean {
        if (a.sourceId == b.sourceId && a.pageUrl == b.pageUrl) return true
        return sameResult(a, identity(a), b, identity(b))
    }

    private fun sameResult(a: TrackCandidate, ai: Identity, b: TrackCandidate, bi: Identity): Boolean {
        if (a.sourceId == b.sourceId && a.pageUrl == b.pageUrl) return true
        if (!compatible(a, ai, b, bi)) return false
        if (ai.title.isBlank() || bi.title.isBlank()) return false
        if (ai.artist.isNotBlank() && bi.artist.isNotBlank()) return ai.artist == bi.artist && ai.title == bi.title
        // With unknown artist data, match exact cleaned captions only; never use
        // fuzzy word overlap or infer that two different singers are the same.
        return ai.captions.any { it in bi.captions }
    }

    private fun compatible(a: TrackCandidate, ai: Identity, b: TrackCandidate, bi: Identity): Boolean =
        a.isComingSoon == b.isComingSoon && ai.variants == bi.variants &&
            (a.durationMs == null || b.durationMs == null || kotlin.math.abs(a.durationMs - b.durationMs) <= 1500)

    fun collapse(candidates: List<TrackCandidate>, playableIds: Set<String> = emptySet()): List<TrackCandidate> {
        val identities = candidates.distinctBy { it.provisionalId }.map { it to identity(it) }
        val groups = mutableListOf<MutableList<Pair<TrackCandidate, Identity>>>()
        for (entry in identities) {
            // Known singer/title metadata anchors a group, allowing reversed captions.
            // Every known singer must agree; ambiguous captions cannot bridge singers.
            val group = groups.firstOrNull { members ->
                val known = members.filter { it.second.artist.isNotBlank() }
                val anchors = known.ifEmpty { members }
                members.all { compatible(entry.first, entry.second, it.first, it.second) } &&
                    anchors.all { sameResult(entry.first, entry.second, it.first, it.second) }
            }
            if (group == null) groups += mutableListOf(entry) else group += entry
        }
        return groups.map { group ->
            group.maxWith(compareBy<Pair<TrackCandidate, Identity>>(
                { it.first.provisionalId in playableIds }, { it.second.artist.isNotBlank() }, { it.first.coverUrl != null },
            )).first
        }
    }
}
