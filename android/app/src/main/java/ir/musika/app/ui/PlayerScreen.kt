package ir.musika.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import ir.musika.app.MainViewModel

@Composable
fun PlayerOverlay(vm: MainViewModel, askNotifications: () -> Unit) {
    val player by vm.player.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val lyricsLoading by vm.lyricsLoading.collectAsStateWithLifecycle()
    val candidate = player.candidate ?: return
    BackHandler { vm.closePlayer() }
    var dragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(0f) }
    var showLyrics by remember { mutableStateOf(false) }
    val duration = if (player.durationMs > 0) player.durationMs else 1L
    val sliderValue = if (dragging) dragPosition else (player.positionMs.toFloat() / duration)

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF21384F), SurfaceElevated, Background))
        ),
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = TextPrimary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, TextPrimary.copy(alpha = 0.08f)),
                ) {
                    IconButton(onClick = vm::closePlayer) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "بستن پخش‌کننده", tint = TextPrimary)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (candidate.sourceId == "demo") DemoBadge()
            }
            Text("در حال پخش", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Spacer(Modifier.weight(0.8f))
            Box(
                Modifier.size(252.dp).border(1.dp, Accent.copy(alpha = 0.24f), CircleShape).padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (player.coverUrl != null) {
                    AsyncImage(
                        model = player.coverUrl, contentDescription = "کاور آهنگ",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(AccentDeep, SurfaceElevated)), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = Accent, modifier = Modifier.size(96.dp))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(displayTitle(candidate.title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(candidate.artist.ifBlank { "هنرمند نامشخص" }, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Spacer(Modifier.height(16.dp))

            Slider(
                value = sliderValue.coerceIn(0f, 1f),
                onValueChange = { dragging = true; dragPosition = it },
                onValueChangeFinished = {
                    dragging = false
                    vm.seekTo((dragPosition * duration).toLong())
                },
                colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = SurfaceElevated),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(persianTime(player.positionMs), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(if (player.durationMs > 0) persianTime(player.durationMs) else "…",
                    style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::toggleShuffle) {
                    Icon(Icons.Rounded.Shuffle, "پخش درهم", tint = if (player.shuffle) Accent else TextSecondary)
                }
                IconButton(onClick = { vm.previous() }) { Icon(Icons.Rounded.SkipPrevious, "قبلی", tint = TextPrimary) }
                FilledIconButton(
                    onClick = vm::togglePlayPause,
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Accent, contentColor = OnAccent),
                ) {
                    PlaybackIcon(player.isPlaying, "پخش یا مکث", Modifier.size(40.dp), tint = OnAccent)
                }
                IconButton(onClick = { vm.next() }) { Icon(Icons.Rounded.SkipNext, "بعدی", tint = TextPrimary) }
                IconButton(onClick = vm::toggleRepeat) {
                    Icon(Icons.Rounded.Repeat, "تکرار", tint = if (player.repeatAll) Accent else TextSecondary)
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { askNotifications(); vm.download(candidate) }) {
                    Icon(Icons.Rounded.Download, null, tint = Accent); Spacer(Modifier.width(4.dp)); Text("دانلود")
                }
                TextButton(onClick = { showLyrics = true; vm.fetchLyrics() }) { Text("متن آهنگ") }
            }
            if (player.queue.size > 1) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = TextPrimary.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Border.copy(alpha = 0.6f)),
                ) {
                    Text("صف پخش  •  ${persianNumber(player.queueIndex + 1)} از ${persianNumber(player.queue.size)}",
                        Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }

    if (showLyrics) {
        AlertDialog(
            onDismissRequest = { showLyrics = false },
            title = { Text("متن آهنگ") },
            text = {
                val scroll = rememberScrollState()
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(scroll)) {
                    when {
                        lyricsLoading -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(24.dp), color = Accent)
                            Text("در حال دریافت متن…", color = TextSecondary)
                        }
                        lyrics != null -> Text(lyrics!!, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        else -> Text("متن آهنگی برای این نتیجه پیدا نشد.", color = TextSecondary)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLyrics = false }) { Text("بستن") } },
        )
    }
}

private fun persianTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = (totalSeconds % 60).toString().padStart(2, '0')
    return "$minutes:$seconds"
}
