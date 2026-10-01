package ir.musika.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.artistNameForDisplay
import ir.musika.engine.TrackCandidate

@Composable
fun HomeScreen(vm: MainViewModel, onSearch: (String) -> Unit, onLibrary: (Int) -> Unit, askNotifications: () -> Unit) {
    val recent by vm.recentTracks.collectAsStateWithLifecycle()
    val favorites by vm.favoriteTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val downloaded by vm.homeTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val player by vm.player.collectAsStateWithLifecycle()
    var menuTrack by remember { mutableStateOf<TrackCandidate?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HomeBrandMark()
                    Text("موزیکا", style = MaterialTheme.typography.headlineMedium)
                }
                Surface(shape = CircleShape, color = SurfaceElevated) {
                    IconButton(onClick = { onLibrary(0) }) { Icon(Icons.Rounded.FavoriteBorder, "علاقه‌مندی‌ها", tint = TextPrimary) }
                }
                Surface(shape = CircleShape, color = SurfaceElevated) {
                    IconButton(onClick = { onLibrary(2) }) { Icon(Icons.Rounded.Download, "دانلودها", tint = TextPrimary) }
                }
            }
        }
        item {
            Surface(onClick = { onSearch("") }, shape = CardShape, color = SurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, Accent.copy(alpha = 0.15f))) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(50.dp).clip(CircleShape).background(AccentDeep), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Search, null, tint = Accent, modifier = Modifier.size(25.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("پیدا کردن آهنگ", style = MaterialTheme.typography.titleMedium)
                        Text("نام، خواننده یا متن آهنگ", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Accent)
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
                            artistNameForDisplay(track.artist)?.let { artist ->
                                Text(artist, color = TextSecondary, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                            }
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

@Composable
private fun HomeBrandMark() {
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrance.animateTo(1f, animationSpec = tween(460, easing = FastOutSlowInEasing))
    }
    Box(
        Modifier
            .size(60.dp)
            .graphicsLayer {
                scaleX = 0.86f + entrance.value * 0.14f
                scaleY = scaleX
                rotationZ = -9f * (1f - entrance.value)
                alpha = 0.76f + entrance.value * 0.24f
            }
            .background(Accent.copy(alpha = 0.12f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(Brush.linearGradient(listOf(Color(0xFF72F79A), Accent, Color(0xFF12A84A))), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = OnAccent, modifier = Modifier.size(30.dp))
        }
    }
}
