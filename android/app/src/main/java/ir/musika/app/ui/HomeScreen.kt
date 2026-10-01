package ir.musika.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.engine.TrackCandidate
import java.util.Calendar

@Composable
fun HomeScreen(vm: MainViewModel, onSearch: (String) -> Unit, onLibrary: (Int) -> Unit, askNotifications: () -> Unit) {
    val recent by vm.recentTracks.collectAsStateWithLifecycle()
    val favorites by vm.favoriteTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloaded by vm.homeTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val player by vm.player.collectAsStateWithLifecycle()
    var menuTrack by remember { mutableStateOf<TrackCandidate?>(null) }
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) { in 5..11 -> "صبح‌ات با موسیقی"; in 12..17 -> "روزت با موسیقی"; else -> "شب‌ات با موسیقی" }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(true, onClick = {}, label = { Text("موسیقی") }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent, selectedLabelColor = OnAccent))
                AssistChip(onClick = { onLibrary(0) }, label = { Text("علاقه‌مندی") })
                AssistChip(onClick = { onLibrary(2) }, label = { Text("دانلودها") })
            }
        }
        item { Text(greeting, style = MaterialTheme.typography.headlineLarge) }
        if (recent.isNotEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.take(6).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { track ->
                            Surface(onClick = { vm.play(track) }, color = SurfaceElevated, shape = RoundedCornerShape(6.dp), modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TrackCover(track.coverUrl, 54.dp)
                                    Text(displayTitle(track.title), Modifier.weight(1f).padding(8.dp), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF184E32), Color(0xFF24342B)))).clickable { onSearch("") }) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("موسیقی، به زبان تو", style = MaterialTheme.typography.titleLarge)
                        Text("آهنگ‌های ایرانی را پیدا کن؛ حتی با چند کلمه از متنشان.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { onSearch("") }, contentPadding = PaddingValues(0.dp)) { Text("کشف آهنگ‌ها", color = TextPrimary); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp)) }
                    }
                    Icon(Icons.Rounded.Headphones, null, tint = Accent, modifier = Modifier.padding(start = 12.dp).size(62.dp))
                }
            }
        }
        val active = jobs.count { it.state in setOf("RUNNING", "QUEUED") }
        if (active > 0) item {
            Surface(onClick = { onLibrary(2) }, color = SurfaceElevated, shape = CardShape) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Download, null, tint = Accent)
                    Text("${persianNumber(active)} دانلود در جریان است", Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyMedium)
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "دیدن دانلودها", tint = TextSecondary)
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { SectionHeader("اخیراً شنیدی") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(recent.take(12), key = { it.provisionalId }) { track ->
                        Column(Modifier.width(138.dp).clickable { vm.play(track) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TrackCover(track.coverUrl, 138.dp)
                            Text(displayTitle(track.title), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Text(track.artist, color = TextSecondary, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item { SectionHeader("برای هر حال‌وهوا") }
        item { DiscoverGrid(onSearch) }
        if (favorites.isNotEmpty()) {
            item { SectionHeader("آهنگ‌های محبوب تو", action = { TextButton(onClick = { onLibrary(0) }) { Text("همه", color = TextSecondary) } }) }
            items(favorites.take(5), key = { "favorite:" + it.id }) { track ->
                MusicTrackRow(track.candidate(), onPlay = { vm.playAll(favorites.map { it.candidate() }, favorites.indexOf(track)) }, onMore = { menuTrack = track.candidate() },
                    isCurrent = player.candidate?.provisionalId == track.id, isLoading = player.preparingId == track.id, downloaded = track.localPath != null)
            }
        } else if (downloaded.any { it.localPath != null }) {
            item { SectionHeader("همراهت، حتی آفلاین", action = { TextButton(onClick = { onLibrary(2) }) { Text("همه", color = TextSecondary) } }) }
            items(downloaded.filter { it.localPath != null }.take(4), key = { "offline:" + it.id }) { track ->
                MusicTrackRow(track.candidate(), { vm.play(track.candidate()) }, { menuTrack = track.candidate() }, downloaded = true)
            }
        }
    }
    menuTrack?.let { SongActionsSheet(vm, it, askNotifications) { menuTrack = null } }
}
