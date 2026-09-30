package ir.musika.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ir.musika.engine.PersianText
import ir.musika.engine.TrackCandidate

/** Match score in percent with the reason the ranking picked this row (P0: «چرا این نتیجه؟»). */
@Composable
fun MatchBadge(score: Double) {
    val percent = (score * 100).toInt()
    val label = when {
        percent >= 80 -> "تطابق قوی"
        percent >= 50 -> "تطابق عنوان"
        else -> "تطابق جزئی"
    }
    Surface(shape = RoundedCornerShape(8.dp), color = Accent.copy(alpha = 0.14f)) {
        Text("$label ${persianNumber(percent)}٪", Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall, color = Accent)
    }
}

@Composable
fun DemoBadge() {
    Surface(shape = RoundedCornerShape(8.dp), color = Warning.copy(alpha = 0.16f)) {
        Text("نمونهٔ محلی", Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall, color = Warning)
    }
}

@Composable
fun ArtworkPlaceholder(size: Dp = 48.dp) {
    Box(
        Modifier.size(size).background(Accent.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Rounded.MusicNote, null, tint = Accent) }
}

@Composable
fun TrackRow(
    title: String,
    artist: String,
    favorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    extra: (@Composable RowScope.() -> Unit)? = null,
) {
    Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkPlaceholder()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist.ifBlank { "هنرمند نامشخص" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                IconButton(onClick = onPlay) { Icon(Icons.Rounded.PlayArrow, "پخش $title", tint = Accent) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onFavorite) {
                    Icon(
                        if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (favorite) "حذف از علاقه‌مندی" else "افزودن به علاقه‌مندی",
                        tint = if (favorite) Danger else TextSecondary,
                    )
                }
                extra?.invoke(this)
            }
        }
    }
}

fun displayTitle(raw: String): String = PersianText.cleanDisplayTitle(raw)

@Composable
fun SectionHeader(title: String, action: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        action?.invoke()
    }
}

@Composable
fun EmptyState(text: String) {
    Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
        Text(text, Modifier.fillMaxWidth().padding(24.dp), color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun DownloadChip(state: String) {
    val label = when (state) {
        "QUEUED" -> "در صف"
        "RUNNING" -> "در حال دانلود"
        "COMPLETED" -> "کامل شد"
        "FAILED" -> "ناموفق"
        "INTERRUPTED" -> "قطع‌شده"
        "CANCELLED" -> "لغوشده"
        else -> state
    }
    Surface(shape = RoundedCornerShape(8.dp), color = if (state == "COMPLETED") Accent.copy(alpha = 0.14f) else SurfaceElevated) {
        Text(label, Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (state == "COMPLETED") Accent else TextSecondary)
    }
}

fun formatMs(ms: Long): String {
    val totalSeconds = ms / 1000
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
