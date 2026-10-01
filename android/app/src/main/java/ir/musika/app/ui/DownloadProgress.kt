package ir.musika.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.musika.app.artistNameForDisplay
import ir.musika.app.storage.DownloadEntity
import java.util.Locale

private fun bytesLabel(bytes: Long): String {
    val value = bytes.coerceAtLeast(0)
    return when {
        value >= 1024 * 1024 -> String.format(Locale.ROOT, "%.1f مگابایت", value / 1048576.0)
        value >= 1024 -> String.format(Locale.ROOT, "%.0f کیلوبایت", value / 1024.0)
        else -> "$value بایت"
    }.map { if (it in '0'..'9') "۰۱۲۳۴۵۶۷۸۹"[it - '0'] else it }.joinToString("")
}

@Composable
fun DownloadProgressDetails(job: DownloadEntity?, preparing: Boolean = false) {
    val total = job?.totalBytes?.takeIf { it > 0 }
    val received = job?.downloadedBytes ?: 0
    val running = job?.state == "RUNNING"
    val completed = job?.state == "COMPLETED"
    val completionPulse = rememberSuccessPulse(completed)
    val ratio = if (completed) 1f else if (total != null) (received.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
    val progress by animateFloatAsState(if (completed) 1f else ratio.coerceAtMost(0.99f), tween(220), label = "downloadProgress")
    val label = when {
        preparing -> "آماده‌سازی…"
        running && total != null && received >= total -> "ذخیره‌سازی…"
        else -> when (job?.state) {
            "QUEUED" -> "در صف"
            "RUNNING" -> "دانلود…"
            "COMPLETED" -> "کامل شد"
            "FAILED" -> "ناموفق"
            "INTERRUPTED" -> "قطع شد"
            "CANCELLED" -> "لغو شد"
            else -> "آماده‌سازی…"
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                color = if (job?.state in listOf("FAILED", "INTERRUPTED")) Danger else Accent)
            if (completed) Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                ParticleAccent(completionPulse, Modifier.matchParentSize(), style = ParticleStyle.BURST, durationMs = 650)
                Icon(Icons.Rounded.CheckCircle, null, tint = Accent, modifier = Modifier.size(18.dp))
            }
            if (total != null && !preparing) {
                // 100% is reserved for a validated, saved file.
                val percent = if (completed) 100 else (ratio * 100).toInt().coerceAtMost(99)
                Text("${persianNumber(percent)}٪", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
        }
        if (preparing || (running && total == null)) {
            LinearProgressIndicator(Modifier.fillMaxWidth().height(5.dp), color = Accent, trackColor = Border)
        } else {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(5.dp), color = Accent, trackColor = Border)
        }
        if (!preparing && (received > 0 || total != null)) {
            Text(if (total != null) "${bytesLabel(received)} از ${bytesLabel(total)}" else "${bytesLabel(received)} دریافت شده",
                style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
fun DownloadProgressCard(title: String, artist: String, job: DownloadEntity?, preparing: Boolean = false,
                         onRetry: (() -> Unit)? = null, onPlay: (() -> Unit)? = null) {
    Card(modifier = Modifier.fillMaxWidth(), shape = CardShape,
        border = BorderStroke(1.dp, Accent.copy(alpha = 0.22f)),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkPlaceholder(size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(displayTitle(title), style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    artistNameForDisplay(artist)?.let { name ->
                        Text(name, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
                    }
                }
                if (onPlay != null) IconButton(onClick = onPlay) { Icon(Icons.Rounded.PlayArrow, "پخش", tint = Accent) }
                if (onRetry != null) IconButton(onClick = onRetry, enabled = !preparing) { Icon(Icons.Rounded.Refresh, "تلاش دوباره", tint = Accent) }
            }
            DownloadProgressDetails(job, preparing)
        }
    }
}
