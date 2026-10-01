package ir.musika.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.artistNameForDisplay
import ir.musika.engine.SearchResultGrouping

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerOverlay(vm: MainViewModel, askNotifications: () -> Unit) {
    val player by vm.player.collectAsStateWithLifecycle()
    val saved by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val preparing by vm.preparingDownloads.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val lyricsLoading by vm.lyricsLoading.collectAsStateWithLifecycle()
    val candidate = player.candidate ?: return
    val entity = remember(saved, candidate) { saved.firstOrNull { it.id == candidate.provisionalId } ?: saved.firstOrNull { SearchResultGrouping.sameResult(it.candidate(), candidate) } }
    val favorite = entity?.favorite == true
    val job = jobs.firstOrNull { it.trackId == (entity?.id ?: candidate.provisionalId) }
    val pending = preparing.values.any { SearchResultGrouping.sameResult(it, candidate) }
    val downloaded = remember(entity?.localPath, job?.state) { entity?.localPath?.let { java.io.File(it).isFile } == true }
    var dragging by remember(candidate.provisionalId) { mutableStateOf(false) }
    var dragPosition by remember(candidate.provisionalId) { mutableFloatStateOf(0f) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    BackHandler { vm.closePlayer() }
    val duration = player.durationMs.coerceAtLeast(1)
    val busy = player.isBuffering || player.preparingId != null
    val sliderValue = if (dragging) dragPosition else player.positionMs.toFloat() / duration
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF294035), Color(0xFF1B2820), Background)))) {
        val artSize = (maxWidth - 56.dp).coerceAtMost(if (maxHeight < 700.dp) 250.dp else 340.dp)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::closePlayer) { Icon(Icons.Rounded.KeyboardArrowDown, "بستن پخش‌کننده", tint = TextPrimary) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (player.queue.size > 1) "صف پخش · ${persianNumber(player.queue.size)}" else "در حال پخش",
                        style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                }
                IconButton(onClick = { showMenu = true }) { Icon(Icons.Rounded.MoreVert, "گزینه‌های آهنگ", tint = TextPrimary) }
            }
            Spacer(Modifier.height(24.dp))
            TrackCover(player.coverUrl, artSize)
            Spacer(Modifier.height(12.dp))
            PlayerVisualizer(candidate.provisionalId,
                active = player.isPlaying && !busy && !showMenu && !showQueue && !showLyrics,
                modifier = Modifier.width(artSize).height(64.dp))
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(displayTitle(candidate.title), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    artistNameForDisplay(candidate.artist)?.let { artist ->
                        Text(artist, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    }
                }
                FavoriteIconButton(favorite, { vm.favorite(entity?.candidate() ?: candidate) })
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column {
                    Slider(value = sliderValue.coerceIn(0f, 1f), onValueChange = { dragging = true; dragPosition = it },
                        onValueChangeFinished = { vm.seekTo((dragPosition * duration).toLong()); dragging = false }, enabled = player.durationMs > 0,
                        colors = SliderDefaults.colors(thumbColor = TextPrimary, activeTrackColor = TextPrimary, inactiveTrackColor = TextPrimary.copy(alpha = 0.2f)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(musicTime(if (dragging) (dragPosition * duration).toLong() else player.positionMs), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        Text(if (player.durationMs > 0) musicTime(player.durationMs) else "—", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = vm::toggleShuffle) { Icon(Icons.Rounded.Shuffle, if (player.shuffle) "خاموش‌کردن پخش درهم" else "پخش درهم", tint = if (player.shuffle) Accent else TextSecondary) }
                        IconButton(onClick = vm::previous, enabled = !busy) { Icon(Icons.Rounded.SkipPrevious, "قبلی", tint = TextPrimary, modifier = Modifier.size(32.dp)) }
                        FilledIconButton(onClick = vm::togglePlayPause, enabled = !busy, modifier = Modifier.size(68.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = TextPrimary, contentColor = Color.Black, disabledContainerColor = TextPrimary.copy(alpha = 0.7f))) {
                            if (busy) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp, color = Color.Black)
                            else PlaybackIcon(player.isPlaying, "پخش یا مکث", Modifier.size(38.dp), Color.Black)
                        }
                        IconButton(onClick = vm::next, enabled = !busy) { Icon(Icons.Rounded.SkipNext, "بعدی", tint = TextPrimary, modifier = Modifier.size(32.dp)) }
                        IconButton(onClick = vm::toggleRepeat) { Icon(Icons.Rounded.Repeat, if (player.repeatAll) "خاموش‌کردن تکرار" else "تکرار صف", tint = if (player.repeatAll) Accent else TextSecondary) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { askNotifications(); if (job?.state in setOf("FAILED", "INTERRUPTED")) vm.retryDownload(job!!) else vm.download(candidate) },
                    enabled = !downloaded && !pending && job?.state !in setOf("QUEUED", "RUNNING")) {
                    Icon(if (downloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                        if (downloaded) "دانلودشده" else if (job?.state in setOf("FAILED", "INTERRUPTED")) "تلاش دوباره برای دانلود" else "دانلود",
                        tint = if (downloaded) Accent else TextPrimary)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, "صف پخش · ${persianNumber(player.queue.size)} آهنگ", tint = TextPrimary)
                }
            }
            if (pending || job?.state in setOf("QUEUED", "RUNNING", "FAILED", "INTERRUPTED")) {
                DownloadProgressDetails(job, pending)
                Spacer(Modifier.height(14.dp))
            }
            Surface(onClick = { showLyrics = true; vm.fetchLyrics() }, shape = CardShape, color = AccentDeep, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("متن آهنگ", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Icon(Icons.Rounded.OpenInFull, null, modifier = Modifier.size(18.dp))
                    }
                    lyrics?.take(150)?.let { preview ->
                        Spacer(Modifier.height(10.dp))
                        Text(preview, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    if (showMenu) SongActionsSheet(vm, candidate, askNotifications) { showMenu = false }
    if (showLyrics) ModalBottomSheet(onDismissRequest = { showLyrics = false }, containerColor = Color(0xFF254D34), sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text("متن آهنگ", style = MaterialTheme.typography.titleLarge)
            Text(displayTitle(candidate.title), Modifier.padding(top = 4.dp, bottom = 20.dp), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            when {
                lyricsLoading -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = TextPrimary); Text("در حال دریافت متن…", Modifier.padding(12.dp)) }
                lyrics != null -> Text(lyrics!!, Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), style = MaterialTheme.typography.titleMedium)
                else -> { Text("متن این آهنگ در دسترس نیست.", color = TextSecondary); TextButton(onClick = vm::fetchLyrics) { Text("تلاش دوباره") } }
            }
        }
    }
    if (showQueue) ModalBottomSheet(onDismissRequest = { showQueue = false }, containerColor = SurfaceColor, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp), state = rememberLazyListState(initialFirstVisibleItemIndex = player.queueIndex.coerceAtLeast(0)), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
            item { SectionHeader("صف پخش · ${persianNumber(player.queue.size)}") }
            itemsIndexed(player.queue, key = { index, track -> "$index:${track.provisionalId}" }) { index, track ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        MusicTrackRow(track, { vm.playQueueIndex(index); showQueue = false },
                            isCurrent = index == player.queueIndex, isLoading = player.preparingId == track.provisionalId)
                    }
                    if (index != player.queueIndex) IconButton(onClick = { vm.removeQueueIndex(index) }, enabled = player.preparingId == null) { Icon(Icons.Rounded.Close, "برداشتن از صف", tint = TextSecondary) }
                }
            }
        }
    }
}

private fun musicTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
