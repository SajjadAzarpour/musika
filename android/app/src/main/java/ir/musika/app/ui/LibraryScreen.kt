package ir.musika.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.storage.CollectionEntity
import ir.musika.app.storage.DownloadEntity
import ir.musika.app.storage.TrackEntity

@Composable
fun LibraryScreen(vm: MainViewModel, askNotifications: () -> Unit) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val sections = listOf("آهنگ‌ها", "آلبوم‌ها", "دانلودها")

    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = section, containerColor = Background, contentColor = Accent) {
            sections.forEachIndexed { i, label ->
                Tab(selected = section == i, onClick = { section = i }, text = { Text(label) })
            }
        }
        when (section) {
            0 -> TracksSection(vm, askNotifications)
            1 -> AlbumsSection(vm)
            else -> DownloadsSection(vm, askNotifications)
        }
    }
}

@Composable
private fun TracksSection(vm: MainViewModel, askNotifications: () -> Unit) {
    var onlyFavorites by remember { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<TrackEntity?>(null) }
    val tracks by vm.libraryTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val shown = if (onlyFavorites) tracks.filter { it.favorite } else tracks

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader("همهٔ آهنگ‌ها", action = {
                    Surface(shape = RoundedCornerShape(50), color = SurfaceElevated) {
                        Text(persianNumber(shown.size), Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                })
                FilterChip(
                    selected = onlyFavorites, onClick = { onlyFavorites = !onlyFavorites },
                    label = { Text("فقط علاقه‌مندی") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Accent.copy(alpha = 0.14f),
                        selectedLabelColor = Accent,
                        labelColor = TextSecondary,
                    ),
                )
            }
        }
        if (shown.isEmpty()) {
            item { EmptyState("کتابخانه خالی است. آهنگ را از جستجو پخش یا دانلود کن تا این‌جا بیاید.") }
        }
        items(shown, key = { it.id }) { track ->
            TrackRow(
                title = track.title,
                artist = track.artist.ifBlank { "هنرمند نامشخص" } + if (track.localPath != null) " • دانلودشده" else "",
                favorite = track.favorite,
                onPlay = { vm.play(track.candidate()) },
                onFavorite = { vm.favorite(track.candidate()) },
                extra = {
                    IconButton(onClick = { pendingRemoval = track }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "حذف از فهرست آهنگ‌ها", tint = TextSecondary)
                    }
                    IconButton(onClick = { askNotifications(); vm.download(track.candidate()) }) {
                        Icon(Icons.Rounded.Download, contentDescription = "دانلود", tint = Accent)
                    }
                    val canShare = track.localPath?.let { java.io.File(it).isFile } == true
                    IconButton(onClick = { vm.share(track) }, enabled = canShare) {
                        Icon(Icons.Rounded.Share, contentDescription = "اشتراک فایل",
                            tint = if (canShare) Accent else TextSecondary)
                    }
                },
            )
        }
    }

    pendingRemoval?.let { track ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text("حذف از فهرست آهنگ‌ها؟") },
            text = {
                Text("«${track.title}» از فهرست آهنگ‌ها برداشته شود؟ فایل دانلودشده و عضویت در آلبوم‌ها حفظ می‌شود.")
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeFromLibrary(track.id)
                    pendingRemoval = null
                }) {
                    Text("حذف از فهرست", color = Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) { Text("انصراف") }
            },
        )
    }
}

@Composable
private fun AlbumsSection(vm: MainViewModel) {
    val albums by vm.collections.collectAsStateWithLifecycle(initialValue = emptyList())
    var createDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var openAlbum by remember { mutableStateOf<CollectionEntity?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionHeader("آلبوم‌های من", action = {
                Button(onClick = { createDialog = true }, shape = ButtonShape) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text("آلبوم تازه")
                }
            })
        }
        if (albums.isEmpty()) {
            item { EmptyState("هنوز آلبومی نساخته‌ای. آلبوم شخصی خودت را بساز و آهنگ‌ها را در آن جمع کن.") }
        }
        items(albums, key = { it.id }) { album ->
            Card(
                shape = CardShape,
                border = BorderStroke(1.dp, Border.copy(alpha = 0.55f)),
                colors = CardDefaults.cardColors(containerColor = SurfaceColor),
                modifier = Modifier.fillMaxWidth(),
                onClick = { openAlbum = album },
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArtworkPlaceholder(52.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(album.title, style = MaterialTheme.typography.titleMedium)
                        Text("آلبوم شخصی", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    IconButton(onClick = { vm.playAlbum(album.id, shuffle = false) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "پخش آلبوم ${album.title}", tint = Accent)
                    }
                    IconButton(onClick = { vm.playAlbum(album.id, shuffle = true) }) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "پخش درهم آلبوم ${album.title}", tint = Accent)
                    }
                }
            }
        }
    }

    if (createDialog) {
        AlertDialog(
            onDismissRequest = { createDialog = false },
            title = { Text("آلبوم تازه") },
            text = { OutlinedTextField(newTitle, { newTitle = it }, Modifier.fillMaxWidth(), label = { Text("نام آلبوم") }, singleLine = true) },
            confirmButton = {
                TextButton(
                    onClick = { vm.newAlbum(newTitle); createDialog = false; newTitle = "" },
                    enabled = newTitle.isNotBlank(),
                ) { Text("ساختن") }
            },
            dismissButton = { TextButton(onClick = { createDialog = false }) { Text("انصراف") } },
        )
    }
    openAlbum?.let { album -> AlbumDetailDialog(vm, album, onClose = { openAlbum = null }) }
}

@Composable
private fun AlbumDetailDialog(vm: MainViewModel, album: CollectionEntity, onClose: () -> Unit) {
    val allTracks by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    var albumTracks by remember(album.id) { mutableStateOf<List<TrackEntity>>(emptyList()) }
    LaunchedEffect(album.id) { albumTracks = vm.graph.library.collectionTracksOnce(album.id) }
    var addMode by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val candidatesForAdd = allTracks.filter { t -> albumTracks.none { it.id == t.id } }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(album.title) },
        text = {
            Column {
                if (albumTracks.isEmpty()) Text("این آلبوم خالی است.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                albumTracks.forEach { track ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                        TextButton(onClick = { vm.play(track.candidate()) }) { Text("پخش") }
                        IconButton(onClick = {
                            vm.removeFromAlbum(album.id, track.id)
                            albumTracks = albumTracks.filterNot { it.id == track.id }
                        }) { Icon(Icons.Rounded.Delete, "حذف از آلبوم", tint = TextSecondary) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (addMode) {
                    if (candidatesForAdd.isEmpty()) Text("آهنگ تازه‌ای برای افزودن نیست.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    candidatesForAdd.forEach { track ->
                        TextButton(onClick = {
                            vm.addToAlbum(album.id, track.candidate())
                            albumTracks = albumTracks + track
                        }) { Text("+ " + track.title, maxLines = 1) }
                    }
                } else {
                    TextButton(onClick = { addMode = true }) { Text("افزودن آهنگ…") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("بستن") } },
        dismissButton = {
            if (confirmDelete) {
                TextButton(onClick = { vm.deleteAlbum(album.id); onClose() }) { Text("تأیید حذف آلبوم", color = Danger) }
            } else {
                TextButton(onClick = { confirmDelete = true }) { Text("حذف آلبوم…", color = TextSecondary) }
            }
        },
    )
}

@Composable
private fun DownloadsSection(vm: MainViewModel, askNotifications: () -> Unit) {
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val tracks by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { SectionHeader("دانلودها") }
        if (jobs.isEmpty()) {
            item { EmptyState("دانلودی در جریان نیست. از جستجو یا کتابخانه، دانلود را شروع کن.") }
        }
        items(jobs, key = { it.id }) { job ->
            val track = tracks.firstOrNull { it.id == job.trackId }
            Card(
                shape = CardShape,
                border = BorderStroke(1.dp, Border.copy(alpha = 0.55f)),
                colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    ArtworkPlaceholder(size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track?.title ?: "آهنگ", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DownloadChip(job.state)
                            job.error?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = TextSecondary) }
                        }
                    }
                    val canPlay = track?.localPath?.let { java.io.File(it).isFile } == true
                    IconButton(
                        onClick = { track?.let { vm.play(it.candidate()) } },
                        enabled = canPlay,
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "پخش ${track?.title ?: "آهنگ"}",
                            tint = if (canPlay) Accent else TextSecondary,
                        )
                    }
                    if (job.state in setOf("FAILED", "INTERRUPTED")) {
                        IconButton(onClick = { askNotifications(); vm.retryDownload(job) }) {
                            Icon(Icons.Rounded.Refresh, "تلاش دوباره", tint = Accent)
                        }
                    }
                }
            }
        }
    }
}
