package ir.musika.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.artistNameForDisplay
import ir.musika.app.storage.CollectionEntity
import ir.musika.app.storage.TrackEntity
import ir.musika.engine.TrackCandidate
import ir.musika.engine.PersianText
import ir.musika.engine.SearchResultGrouping

@Composable
fun LibraryScreen(vm: MainViewModel, askNotifications: () -> Unit, section: Int, onSection: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("علاقه‌مندی", "پلی‌لیست‌ها", "دانلودها").forEachIndexed { i, label ->
                FilterChip(section == i, onClick = { onSection(i) }, label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent, selectedLabelColor = OnAccent))
            }
        }
        when (section) { 0 -> FavoritesSection(vm, askNotifications); 1 -> PlaylistsSection(vm, askNotifications); else -> DownloadsSection(vm, askNotifications) }
    }
}

@Composable
private fun FavoritesSection(vm: MainViewModel, askNotifications: () -> Unit) {
    val favorites by vm.favoriteTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val offline by vm.availableDownloads.collectAsStateWithLifecycle()
    val offlineIds = remember(favorites, offline) {
        favorites.filter { favorite -> offline.any { SearchResultGrouping.sameResult(it.candidate(), favorite.candidate()) } }.mapTo(hashSetOf()) { it.id }
    }
    val player by vm.player.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var offlineOnly by rememberSaveable { mutableStateOf(false) }
    var alphabetical by rememberSaveable { mutableStateOf(false) }
    var menuTrack by remember { mutableStateOf<TrackCandidate?>(null) }
    val shown = remember(favorites, query, offlineOnly, alphabetical, offlineIds) {
        val term = PersianText.normalize(query)
        val filtered = favorites.filter { (!offlineOnly || it.id in offlineIds) && (term.isBlank() || PersianText.normalize(displayTitle(it.title)).contains(term) || PersianText.normalize(it.artist).contains(term)) }
        if (alphabetical) filtered.sortedBy { displayTitle(it.title) } else filtered
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Surface(color = Color.Transparent, shape = CardShape, modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF514095), Color(0xFF233828))), CardShape)) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(52.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("علاقه‌مندی‌های تو", style = MaterialTheme.typography.titleLarge)
                        Text("${persianNumber(favorites.size)} آهنگ", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    FilledIconButton(onClick = { if (shown.isNotEmpty()) vm.playAll(shown.map { it.candidate() }, 0) }, enabled = shown.isNotEmpty(), modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Rounded.PlayArrow, "پخش علاقه‌مندی‌ها", modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
        if (favorites.isNotEmpty()) {
            item {
                OutlinedTextField(query, { query = it }, placeholder = { Text("پیداکردن در علاقه‌مندی‌ها") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "پاک‌کردن") } }, singleLine = true, shape = InputShape, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconAction("فقط دانلودشده‌ها", Icons.Rounded.DownloadForOffline, { offlineOnly = !offlineOnly }, selected = offlineOnly)
                    IconAction(if (alphabetical) "مرتب‌سازی: نام آهنگ" else "مرتب‌سازی: تازه‌ترین",
                        Icons.AutoMirrored.Rounded.Sort, { alphabetical = !alphabetical }, selected = alphabetical)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { if (shown.isNotEmpty()) vm.playAll(shown.map { it.candidate() }, shown.indices.random(), shuffle = true) }, enabled = shown.isNotEmpty()) { Icon(Icons.Rounded.Shuffle, "پخش درهم", tint = Accent) }
                }
            }
        }
        if (shown.isEmpty()) item { EmptyState(
            if (favorites.isEmpty()) "علاقه‌مندی خالی است" else "نتیجه‌ای نبود",
            if (favorites.isEmpty()) Icons.Rounded.FavoriteBorder else Icons.Rounded.Search,
        ) }
        items(shown, key = { it.id }) { track ->
            MusicTrackRow(track.candidate(), onPlay = { vm.playAll(shown.map { it.candidate() }, shown.indexOf(track)) }, onMore = { menuTrack = track.candidate() },
                isCurrent = player.candidate?.provisionalId == track.id, isLoading = player.preparingId == track.id,
                downloaded = track.id in offlineIds, favorite = true, onFavorite = { vm.favorite(track.candidate()) })
        }
    }
    menuTrack?.let { SongActionsSheet(vm, it, askNotifications) { menuTrack = null } }
}

@Composable
private fun PlaylistsSection(vm: MainViewModel, askNotifications: () -> Unit) {
    val playlists by vm.collectionSummaries.collectAsStateWithLifecycle(initialValue = emptyList())
    var create by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<CollectionEntity?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { SectionHeader("پلی‌لیست‌ها", action = { IconAction("ساخت پلی‌لیست", Icons.Rounded.Add, { create = true }, tint = TextPrimary) }) }
        if (playlists.isEmpty()) item { EmptyState("پلی‌لیستی نیست", Icons.Rounded.LibraryMusic) }
        items(playlists, key = { it.id }) { playlist ->
            Surface(onClick = { open = CollectionEntity(playlist.id, playlist.title) }, color = Color.Transparent) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TrackCover(playlist.coverUrl, 66.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(playlist.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${persianNumber(playlist.trackCount)} آهنگ", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    IconButton(onClick = { vm.playAlbum(playlist.id, shuffle = false) }, enabled = playlist.trackCount > 0) { Icon(Icons.Rounded.PlayArrow, "پخش پلی‌لیست", tint = if (playlist.trackCount > 0) Accent else TextMuted) }
                }
            }
        }
    }
    if (create) AlertDialog(onDismissRequest = { create = false }, title = { Text("پلی‌لیست جدید") },
        text = { OutlinedTextField(name, { name = it.take(80) }, singleLine = true, label = { Text("اسم پلی‌لیست") }) },
        confirmButton = { TextButton(onClick = { vm.newAlbum(name); create = false; name = "" }, enabled = name.isNotBlank()) { Text("ساختن") } },
        dismissButton = { TextButton(onClick = { create = false }) { Text("انصراف") } })
    open?.let { PlaylistDetail(vm, it, askNotifications) { open = null } }
}

@Composable
private fun PlaylistDetail(vm: MainViewModel, playlist: CollectionEntity, askNotifications: () -> Unit, onClose: () -> Unit) {
    val flow = remember(playlist.id) { vm.graph.db.music().collectionTracks(playlist.id) }
    val tracks by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    val offline by vm.availableDownloads.collectAsStateWithLifecycle()
    val offlineIds = remember(tracks, offline) {
        tracks.filter { track -> offline.any { SearchResultGrouping.sameResult(it.candidate(), track.candidate()) } }.mapTo(hashSetOf()) { it.id }
    }
    val allTracks by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val recent by vm.recentTracks.collectAsStateWithLifecycle()
    val player by vm.player.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var menuTrack by remember { mutableStateOf<TrackCandidate?>(null) }
    val addCandidates = remember(allTracks, recent, tracks) { (allTracks.map { it.candidate() } + recent).distinctBy { it.provisionalId }.filter { t -> tracks.none { it.id == t.provisionalId } } }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { if (adding) adding = false else onClose() }
        Surface(Modifier.fillMaxSize(), color = Background) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (adding) adding = false else onClose() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
                    Text(if (adding) "افزودن آهنگ" else "پلی‌لیست", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (!adding) IconButton(onClick = { deleting = true }) { Icon(Icons.Rounded.DeleteOutline, "حذف پلی‌لیست", tint = TextSecondary) }
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (adding) {
                        if (addCandidates.isEmpty()) item { EmptyState("آهنگی برای افزودن نیست.", Icons.Rounded.MusicOff) }
                        items(addCandidates, key = { it.provisionalId }) { t ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackCover(t.coverUrl, 48.dp)
                                Column(Modifier.weight(1f).padding(12.dp)) {
                                    Text(displayTitle(t.title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    artistNameForDisplay(t.artist)?.let { artist ->
                                        Text(artist, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                IconButton(onClick = { vm.addToAlbum(playlist.id, t) }) { Icon(Icons.Rounded.AddCircleOutline, "افزودن آهنگ", tint = Accent) }
                            }
                        }
                    } else {
                        item {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                TrackCover(tracks.firstOrNull { it.coverUrl != null }?.coverUrl, 190.dp)
                                Text(playlist.title, Modifier.fillMaxWidth().padding(top = 20.dp), style = MaterialTheme.typography.headlineLarge)
                                Text("${persianNumber(tracks.size)} آهنگ", Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconAction("افزودن آهنگ", Icons.Rounded.Add, { adding = true })
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = { vm.playAlbum(playlist.id, true) }, enabled = tracks.isNotEmpty()) { Icon(Icons.Rounded.Shuffle, "پخش درهم", tint = Accent) }
                                    FilledIconButton(onClick = { vm.playAlbum(playlist.id, false) }, enabled = tracks.isNotEmpty(), modifier = Modifier.size(56.dp)) { Icon(Icons.Rounded.PlayArrow, "پخش پلی‌لیست", modifier = Modifier.size(32.dp)) }
                                }
                            }
                        }
                        if (tracks.isEmpty()) item { EmptyState("پلی‌لیست خالی است") }
                        items(tracks, key = { it.id }) { track ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    MusicTrackRow(track.candidate(), { vm.playAll(tracks.map { it.candidate() }, tracks.indexOf(track)) }, { menuTrack = track.candidate() },
                                        isCurrent = player.candidate?.provisionalId == track.id, downloaded = track.id in offlineIds)
                                }
                                IconAction("برداشتن از پلی‌لیست", Icons.Rounded.RemoveCircleOutline, { vm.removeFromAlbum(playlist.id, track.id) })
                            }
                        }
                    }
                }
                if (!adding && player.candidate != null) TextButton(onClick = { onClose(); vm.openPlayer() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.GraphicEq, "بازکردن پخش‌کننده", tint = Accent)
                }
            }
        }
        if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("حذف پلی‌لیست؟") }, text = { Text("فایل آهنگ‌ها و علاقه‌مندی‌ها حفظ می‌شوند.") },
            confirmButton = { TextButton(onClick = { vm.deleteAlbum(playlist.id); onClose() }) { Text("حذف", color = Danger) } }, dismissButton = { TextButton(onClick = { deleting = false }) { Text("انصراف") } })
        menuTrack?.let { SongActionsSheet(vm, it, askNotifications) { menuTrack = null } }
    }
}

@Composable
private fun DownloadsSection(vm: MainViewModel, askNotifications: () -> Unit) {
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val tracks by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val offline by vm.availableDownloads.collectAsStateWithLifecycle()
    val offlineIds = remember(offline) { offline.mapTo(hashSetOf()) { it.id } }
    val preparing by vm.preparingDownloads.collectAsStateWithLifecycle()
    val byId = remember(tracks) { tracks.associateBy { it.id } }
    val ordered = remember(jobs) {
        jobs.filter { it.state in setOf("QUEUED", "RUNNING") }.sortedBy { it.createdAt } +
            jobs.filter { it.state !in setOf("QUEUED", "RUNNING") }
    }
    val activeCount = jobs.count { it.state in setOf("QUEUED", "RUNNING") }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { SectionHeader("دانلودها") }
        if (jobs.isEmpty() && preparing.isEmpty()) item { EmptyState("دانلودی نیست", Icons.Rounded.Download) }
        items(preparing.values.filter { candidate -> jobs.none { it.trackId == candidate.provisionalId } }, key = { "preparing:" + it.provisionalId }) { track ->
            DownloadProgressCard(track.title, track.artist, null, preparing = true)
        }
        if (activeCount > 0) item { Text("فعال · ${persianNumber(activeCount)}", color = Accent, style = MaterialTheme.typography.titleSmall) }
        itemsIndexed(ordered, key = { _, job -> job.id }) { index, job ->
            if (index == activeCount) {
                Text("دانلودهای قبلی", Modifier.padding(bottom = 12.dp), color = TextSecondary, style = MaterialTheme.typography.titleSmall)
            }
            val track = byId[job.trackId]
            val pending = preparing.containsKey(job.trackId)
            val canPlay = track?.id in offlineIds
            DownloadProgressCard(
                title = track?.title.orEmpty(), artist = track?.artist.orEmpty(), job = job, preparing = pending,
                onPlay = if (canPlay) ({ track?.let { vm.play(it.candidate()) } }) else null,
                onRetry = if (job.state in setOf("FAILED", "INTERRUPTED", "CANCELLED")) ({ askNotifications(); vm.retryDownload(job) }) else null,
            )
        }
    }
}
