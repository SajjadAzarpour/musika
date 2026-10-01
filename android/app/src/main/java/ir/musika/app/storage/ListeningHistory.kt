package ir.musika.app.storage

import android.content.Context
import ir.musika.engine.TrackCandidate
import ir.musika.engine.SearchResultGrouping
import ir.musika.engine.Variant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Small local history, separate from the user's explicitly saved library. */
data class RecentSearch(val query: String, val lyrics: Boolean = false)

class ListeningHistory(context: Context) {
    private val prefs = context.getSharedPreferences("listening_history", Context.MODE_PRIVATE)
    private val _recent = MutableStateFlow(readTracks())
    val recent = _recent.asStateFlow()
    private val _searches = MutableStateFlow(readSearches())
    val searches = _searches.asStateFlow()

    fun played(track: TrackCandidate) {
        _recent.value = (listOf(track) + _recent.value.filterNot {
            it.provisionalId == track.provisionalId || SearchResultGrouping.sameResult(it, track)
        }).take(30)
        val array = JSONArray()
        _recent.value.forEach { t ->
            array.put(JSONObject().put("source", t.sourceId).put("url", t.pageUrl)
                .put("title", t.title).put("artist", t.artist).put("variant", t.variant.name)
                .put("cover", t.coverUrl ?: JSONObject.NULL))
        }
        prefs.edit().putString("recent", array.toString()).apply()
    }

    fun searched(query: String, lyrics: Boolean = false) {
        val clean = query.trim().take(150)
        if (clean.isBlank()) return
        _searches.value = (listOf(RecentSearch(clean, lyrics)) + _searches.value.filterNot {
            it.query.equals(clean, ignoreCase = true) && it.lyrics == lyrics
        }).take(12)
        saveSearches()
    }

    fun removeSearch(entry: RecentSearch) {
        _searches.value = _searches.value.filterNot { it == entry }
        saveSearches()
    }

    private fun saveSearches() {
        val array = JSONArray()
        _searches.value.forEach { array.put(JSONObject().put("query", it.query).put("lyrics", it.lyrics)) }
        prefs.edit().putString("searches", array.toString()).apply()
    }

    fun clearSearches() { _searches.value = emptyList(); prefs.edit().remove("searches").apply() }
    fun clearRecent() { _recent.value = emptyList(); prefs.edit().remove("recent").apply() }

    private fun readSearches(): List<RecentSearch> = runCatching {
        val array = JSONArray(prefs.getString("searches", "[]"))
        (0 until minOf(array.length(), 12)).mapNotNull { index ->
            // Older releases stored strings; retain those entries when upgrading.
            val value = array.opt(index)
            val entry = when (value) {
                is String -> RecentSearch(value.trim().take(150))
                is JSONObject -> RecentSearch(value.optString("query").trim().take(150), value.optBoolean("lyrics"))
                else -> null
            }
            entry?.takeIf { it.query.isNotBlank() }
        }.distinct()
    }.getOrDefault(emptyList())

    private fun readTracks(): List<TrackCandidate> = runCatching {
        val array = JSONArray(prefs.getString("recent", "[]"))
        (0 until minOf(array.length(), 30)).mapNotNull { index ->
            runCatching {
                val t = array.getJSONObject(index)
                TrackCandidate(t.getString("source"), t.getString("url"), t.getString("title"),
                    t.optString("artist"), Variant.valueOf(t.optString("variant", "UNKNOWN")),
                    coverUrl = if (t.isNull("cover")) null else t.optString("cover").takeIf { it.isNotBlank() })
            }.getOrNull()
        }
    }.getOrDefault(emptyList())
}
