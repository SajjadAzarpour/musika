package ir.musika.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.artistNameForDisplay
import ir.musika.engine.SearchResultGrouping
import ir.musika.engine.TrackCandidate

@Composable
fun MusicTrackRow(track: TrackCandidate, onPlay: () -> Unit, onMore: (() -> Unit)? = null,
                  isCurrent: Boolean = false, isLoading: Boolean = false, downloaded: Boolean = false,
                  favorite: Boolean = false, onFavorite: (() -> Unit)? = null) {
    val artist = artistNameForDisplay(track.artist)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onPlay).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TrackCover(track.coverUrl, 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(displayTitle(track.title), color = if (isCurrent) Accent else TextPrimary,
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (downloaded || artist != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (downloaded) {
                        Icon(Icons.Rounded.DownloadForOffline, "دانلودشده", tint = Accent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    artist?.let { name ->
                        Text(name, style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (isLoading) CircularProgressIndicator(Modifier.padding(10.dp).size(20.dp), strokeWidth = 2.dp, color = Accent)
        else if (isCurrent) Icon(Icons.Rounded.GraphicEq, "آهنگ فعلی", tint = Accent, modifier = Modifier.padding(10.dp).size(20.dp))
        if (onFavorite != null) FavoriteIconButton(favorite, onFavorite)
        if (onMore != null) IconButton(onClick = onMore) { Icon(Icons.Rounded.MoreVert, "گزینه‌های ${displayTitle(track.title)}", tint = TextSecondary) }
    }
}

data class DiscoverCategory(val title: String, val query: String, val color: Color, val icon: ImageVector)
val discoverCategories = listOf(
    DiscoverCategory("پاپ ایرانی", "بهنام بانی", Color(0xFFB12C6B), Icons.Rounded.Mic),
    DiscoverCategory("خاطره‌بازی", "معین", Color(0xFF7355B6), Icons.Rounded.Album),
    DiscoverCategory("آرام و عاشقانه", "رضا بهرام", Color(0xFF176C74), Icons.Rounded.Favorite),
    DiscoverCategory("ریمیکس", "ریمیکس", Color(0xFFC65A19), Icons.Rounded.Headphones),
    DiscoverCategory("موسیقی سنتی", "شجریان", Color(0xFF9C6B21), Icons.Rounded.MusicNote),
    DiscoverCategory("رپ فارسی", "یاس", Color(0xFF345995), Icons.Rounded.GraphicEq),
)

@Composable
fun DiscoverGrid(onSearch: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        discoverCategories.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { category ->
                    Box(Modifier.weight(1f).height(94.dp).clip(RoundedCornerShape(10.dp))
                        .background(category.color).clickable { onSearch(category.query) }) {
                        Box(Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = 14.dp).size(74.dp)
                            .rotate(-18f).background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Icon(category.icon, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(38.dp))
                        }
                        Column(Modifier.padding(14.dp).padding(end = 18.dp)) {
                            Text(category.title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionsSheet(vm: MainViewModel, track: TrackCandidate, askNotifications: () -> Unit, onDismiss: () -> Unit) {
    val saved by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val albums by vm.collections.collectAsStateWithLifecycle(initialValue = emptyList())
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val preparing by vm.preparingDownloads.collectAsStateWithLifecycle()
    val entity = saved.firstOrNull { it.id == track.provisionalId } ?: saved.firstOrNull { SearchResultGrouping.sameResult(it.candidate(), track) }
    val job = jobs.firstOrNull { it.trackId == (entity?.id ?: track.provisionalId) }
    val pending = preparing.values.any { SearchResultGrouping.sameResult(it, track) }
    val busy = pending || job?.state in setOf("QUEUED", "RUNNING")
    val downloaded = entity?.localPath?.let { java.io.File(it).isFile } == true
    var playlistMode by remember(track.provisionalId) { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceColor, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            item {
                Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TrackCover(track.coverUrl ?: entity?.coverUrl, 64.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(displayTitle(track.title), style = MaterialTheme.typography.titleMedium, maxLines = 2)
                        artistNameForDisplay(track.artist)?.let { artist ->
                            Text(artist, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
                HorizontalDivider(color = Border)
            }
            if (playlistMode) {
                item {
                    Text("افزودن به پلی‌لیست", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 18.dp))
                    OutlinedTextField(newTitle, { newTitle = it.take(80) }, label = { Text("نام پلی‌لیست جدید") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { vm.newAlbumWithTrack(newTitle, entity?.candidate() ?: track); onDismiss() }, enabled = newTitle.isNotBlank()) { Text("ساختن و افزودن آهنگ") }
                }
                items(albums.size, key = { albums[it].id }) { i ->
                    SheetAction(Icons.AutoMirrored.Rounded.PlaylistPlay, albums[i].title) { vm.addToAlbum(albums[i].id, entity?.candidate() ?: track); onDismiss() }
                }
            } else {
                item { SheetAction(if (entity?.favorite == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (entity?.favorite == true) "برداشتن از علاقه‌مندی" else "افزودن به علاقه‌مندی") { vm.favorite(entity?.candidate() ?: track); onDismiss() } }
                item { SheetAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "افزودن به پلی‌لیست") { playlistMode = true } }
                item { SheetAction(Icons.Rounded.QueuePlayNext, "پخش بعد از آهنگ فعلی") { vm.enqueue(track, playNext = true); onDismiss() } }
                item { SheetAction(Icons.AutoMirrored.Rounded.QueueMusic, "افزودن به صف پخش") { vm.enqueue(track); onDismiss() } }
                item {
                    SheetAction(if (downloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                        if (downloaded) "دانلودشده" else if (busy) "دانلود در جریان است" else "دانلود آهنگ", enabled = !downloaded && !busy) {
                        askNotifications()
                        if (job?.state in setOf("FAILED", "INTERRUPTED", "CANCELLED")) vm.retryDownload(job!!) else vm.download(track)
                    }
                    if (busy || job?.state in setOf("FAILED", "INTERRUPTED", "CANCELLED")) DownloadProgressDetails(job, pending)
                }
                if (downloaded) item { SheetAction(Icons.Rounded.Share, "اشتراک فایل آهنگ") { entity?.let(vm::share); onDismiss() } }
            }
        }
    }
}

@Composable
fun SheetAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (enabled) TextPrimary else TextMuted)
        Spacer(Modifier.width(16.dp))
        Text(label, color = if (enabled) TextPrimary else TextMuted, style = MaterialTheme.typography.bodyMedium)
    }
}
