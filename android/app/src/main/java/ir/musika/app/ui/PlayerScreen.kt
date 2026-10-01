package ir.musika.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.engine.SearchResultGrouping

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerOverlay(vm: MainViewModel, askNotifications: () -> Unit) {
    val player by vm.player.collectAsStateWithLifecycle()
    val saved by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val offline by vm.availableDownloads.collectAsStateWithLifecycle()
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val preparing by vm.preparingDownloads.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val lyricsLoading by vm.lyricsLoading.collectAsStateWithLifecycle()
    val candidate = player.candidate ?: return
    val entity = remember(saved, candidate) {
        saved.firstOrNull { it.id == candidate.provisionalId }
            ?: saved.firstOrNull { SearchResultGrouping.sameResult(it.candidate(), candidate) }
    }
    val downloaded = remember(offline, candidate) { offline.any { SearchResultGrouping.sameResult(it.candidate(), candidate) } }
    val favorite = entity?.favorite == true
    val job = jobs.firstOrNull { it.trackId == (entity?.id ?: candidate.provisionalId) }
    val pending = preparing.values.any { SearchResultGrouping.sameResult(it, candidate) }
    val downloading = pending || job?.state in setOf("QUEUED", "RUNNING")
    val retryDownload = job?.state in setOf("FAILED", "INTERRUPTED", "CANCELLED")
    val busy = player.isBuffering || player.preparingId != null
    var showLyrics by rememberSaveable(candidate.provisionalId) { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showMenu by remember(candidate.provisionalId) { mutableStateOf(false) }
    var showPlaylist by remember(candidate.provisionalId) { mutableStateOf(false) }
    val visualizerActive = player.isPlaying && !busy && !showMenu && !showQueue && !showLyrics && !showPlaylist
    val openLyrics = { showLyrics = true; vm.fetchLyrics() }
    BackHandler { vm.closePlayer() }

    Box(Modifier.fillMaxSize().playerAtmosphere()) {
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            val availableHeight = maxHeight
            val landscape = maxWidth >= 600.dp && maxWidth > maxHeight
            val compact = maxHeight < 700.dp || maxWidth < 360.dp
            val artSize = minOf(maxWidth - 48.dp, (maxHeight * if (compact) 0.32f else 0.36f).coerceAtLeast(150.dp), 340.dp)
            val controls: @Composable () -> Unit = {
                PlayerTrackHeading(candidate.title, candidate.artist, favorite, downloaded, compact,
                    onFavorite = { vm.favorite(entity?.candidate() ?: candidate) })
                Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
                key(candidate.provisionalId) {
                    PlayerTimeline(candidate.provisionalId, player.positionMs, player.durationMs, visualizerActive,
                        compact, vm::seekTo, vm.graph.playbackSpectrum)
                }
                PlayerTransportControls(player, busy, compact, vm::togglePlayPause, vm::previous, vm::next,
                    vm::toggleShuffle, vm::toggleRepeat)
                Spacer(Modifier.height(8.dp))
                PlayerActionRail(downloaded, downloading, retryDownload,
                    onDownload = { askNotifications(); if (retryDownload) vm.retryDownload(job!!) else vm.download(candidate) },
                    onPlaylist = { showPlaylist = true }, onLyrics = openLyrics, onQueue = { showQueue = true })
                if (!downloaded && (downloading || retryDownload)) {
                    Spacer(Modifier.height(16.dp))
                    DownloadProgressDetails(job, pending)
                }
                lyrics?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(18.dp))
                    PlayerLyricsPreview(it, openLyrics)
                }
            }
            Column(Modifier.fillMaxSize().padding(horizontal = if (landscape) 32.dp else 24.dp).padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.widthIn(max = if (landscape) 1000.dp else 520.dp).fillMaxWidth()) {
                    PlayerHeader(player.queue.size, player.queueIndex, vm::closePlayer, onMore = { showMenu = true })
                }
                if (landscape) {
                    Row(Modifier.weight(1f).widthIn(max = 1000.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(top = 18.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            PlayerArtwork(player.coverUrl, minOf(maxWidth, 330.dp, (availableHeight - 100.dp).coerceAtLeast(150.dp)),
                                player.isPlaying && !busy)
                        }
                        Column(Modifier.weight(1f)) { controls() }
                    }
                } else {
                    Column(Modifier.weight(1f).widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(top = if (compact) 12.dp else 20.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        PlayerArtwork(player.coverUrl, artSize, player.isPlaying && !busy)
                        Spacer(Modifier.height(if (compact) 18.dp else 24.dp))
                        controls()
                    }
                }
            }
        }
    }
    if (showMenu) SongActionsSheet(vm, candidate, askNotifications, showQuickActions = false) { showMenu = false }
    if (showPlaylist) SongActionsSheet(vm, candidate, askNotifications, initialPlaylistMode = true) { showPlaylist = false }
    if (showLyrics) ModalBottomSheet(onDismissRequest = { showLyrics = false }, containerColor = Color(0xFF15241F),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("متن آهنگ", style = MaterialTheme.typography.titleLarge, color = Accent)
                Text(displayTitle(candidate.title), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            when {
                lyricsLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = Accent, strokeWidth = 2.dp)
                    Text("در حال دریافت متن…", Modifier.padding(12.dp), color = TextSecondary)
                }
                lyrics != null -> Surface(shape = RoundedCornerShape(18.dp), color = Color.White.copy(alpha = 0.03f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f))) {
                    Text(lyrics!!, Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(18.dp),
                        style = MaterialTheme.typography.titleMedium, color = TextPrimary.copy(alpha = 0.9f))
                }
                else -> {
                    Text("متن این آهنگ در دسترس نیست.", color = TextSecondary)
                    TextButton(onClick = vm::fetchLyrics) { Text("تلاش دوباره") }
                }
            }
        }
    }
    if (showQueue) ModalBottomSheet(onDismissRequest = { showQueue = false }, containerColor = SurfaceColor,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp),
            state = rememberLazyListState(initialFirstVisibleItemIndex = player.queueIndex.coerceAtLeast(0)),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)) {
            item { SectionHeader("صف پخش · ${persianNumber(player.queue.size)}") }
            itemsIndexed(player.queue, key = { index, track -> "$index:${track.provisionalId}" }) { index, track ->
                val isDownloaded = remember(offline, track) { offline.any { SearchResultGrouping.sameResult(it.candidate(), track) } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        MusicTrackRow(track, { vm.playQueueIndex(index); showQueue = false },
                            isCurrent = index == player.queueIndex, isLoading = player.preparingId == track.provisionalId, downloaded = isDownloaded)
                    }
                    if (index != player.queueIndex) IconButton(onClick = { vm.removeQueueIndex(index) }, enabled = player.preparingId == null) {
                        Icon(Icons.Rounded.Close, "برداشتن از صف", tint = TextSecondary)
                    }
                }
            }
        }
    }
}
