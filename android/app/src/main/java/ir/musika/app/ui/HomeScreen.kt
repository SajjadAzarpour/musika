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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.artistNameForDisplay
import ir.musika.app.billing.planForProduct
import ir.musika.engine.TrackCandidate
import ir.musika.engine.SearchResultGrouping
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun HomeScreen(vm: MainViewModel, onSearch: (String) -> Unit, onLibrary: (Int) -> Unit, onSubscriptions: () -> Unit, askNotifications: () -> Unit) {
    val recent by vm.recentTracks.collectAsStateWithLifecycle()
    val favorites by vm.favoriteTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val offline by vm.availableDownloads.collectAsStateWithLifecycle()
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val preparing by vm.preparingDownloads.collectAsStateWithLifecycle()
    val premiumActive by vm.premiumActive.collectAsStateWithLifecycle()
    val entitlement by vm.subscriptionEntitlement.collectAsStateWithLifecycle()
    val newMusic by vm.homeNewMusic.collectAsStateWithLifecycle()
    val activePlan = if (premiumActive) planForProduct(entitlement.productId) else null
    val playbackFlow = remember(vm) { vm.player.map { it.candidate?.provisionalId to it.preparingId }.distinctUntilChanged() }
    val playback by playbackFlow.collectAsStateWithLifecycle(initialValue = null to null)
    var menuTrack by remember { mutableStateOf<TrackCandidate?>(null) }
    var playlistTrack by remember { mutableStateOf<TrackCandidate?>(null) }
    val offlineMatches = remember(recent, favorites, offline, newMusic.tracks) {
        val byId = offline.associateBy { it.id }
        (recent.take(12) + favorites.take(5).map { it.candidate() } + offline.take(4).map { it.candidate() } + newMusic.tracks).associate { track ->
            track.provisionalId to (byId[track.provisionalId] ?: offline.firstOrNull { SearchResultGrouping.sameResult(it.candidate(), track) })
        }
    }
    val jobsByTrack = remember(jobs) { jobs.asReversed().associateBy { it.trackId } }
    LaunchedEffect(vm) { vm.refreshHomeNewMusic() }
    val quickActions: @Composable (TrackCandidate) -> Unit = { track ->
        val entity = offlineMatches[track.provisionalId]
        SongQuickActions(vm, track, jobsByTrack[entity?.id ?: track.provisionalId],
            preparing.values.any { SearchResultGrouping.sameResult(it, track) }, entity != null, askNotifications) { playlistTrack = track }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth < 360.dp || LocalDensity.current.fontScale > 1.25f
                val actions: @Composable RowScope.() -> Unit = {
                    Surface(shape = CircleShape, color = SurfaceElevated) {
                        IconButton(onClick = { onLibrary(0) }) { Icon(Icons.Rounded.FavoriteBorder, "علاقه‌مندی‌ها", tint = TextPrimary) }
                    }
                    Surface(shape = CircleShape, color = SurfaceElevated) {
                        IconButton(onClick = { onLibrary(2) }) { Icon(Icons.Rounded.Download, "دانلودها", tint = TextPrimary) }
                    }
                    Surface(shape = CircleShape, color = SurfaceElevated) {
                        IconButton(onClick = onSubscriptions) { Icon(Icons.Rounded.WorkspacePremium, "اشتراک‌ها", tint = activePlan?.let { subscriptionStyle(it).color } ?: Accent) }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            HomeBrandMark()
                            Column {
                                Text("موزیکا", style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                                activePlan?.let { PlusBadge(it) }
                            }
                        }
                        if (!stacked) actions()
                    }
                    if (stacked) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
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
                        Text("جستجو", style = MaterialTheme.typography.titleMedium)
                        Text("نام، خواننده یا متن آهنگ", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Accent)
                }
            }
        }
        item { SubscriptionHomeCard(activePlan, onSubscriptions) }
        val active = jobs.count { it.state in setOf("RUNNING", "QUEUED") }
        if (active > 0) item {
            Surface(onClick = { onLibrary(2) }, color = SurfaceElevated, shape = CardShape) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Download, "دانلودهای فعال", tint = Accent)
                    Text(persianNumber(active), Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyMedium)
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "دیدن دانلودها", tint = TextSecondary)
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { SectionHeader("اخیراً شنیدی") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(recent.take(12), key = { it.provisionalId }) { track ->
                        Column(Modifier.width(138.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(Modifier.clickable { vm.play(track) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box {
                                    TrackCover(track.coverUrl, 138.dp)
                                    if (offlineMatches[track.provisionalId] != null) {
                                        Icon(Icons.Rounded.DownloadForOffline, "دانلودشده", tint = Accent,
                                            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                                .background(SurfaceColor, CircleShape).padding(4.dp).size(18.dp))
                                    }
                                }
                                Text(displayTitle(track.title), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                artistNameForDisplay(track.artist)?.let { artist ->
                                    Text(artist, color = TextSecondary, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            quickActions(track)
                        }
                    }
                }
            }
        }
        item {
            SectionHeader("تازه‌های موسیقی", action = {
                IconAction(
                    label = "تازه‌سازی آهنگ‌ها",
                    icon = Icons.Rounded.Refresh,
                    onClick = { vm.refreshHomeNewMusic(force = true) },
                    enabled = !newMusic.loading,
                    busy = newMusic.loading,
                    tint = Accent,
                )
            })
        }
        if (newMusic.tracks.isNotEmpty()) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(newMusic.tracks.take(10), key = { "new:${it.provisionalId}" }) { track ->
                    Column(Modifier.width(138.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(Modifier.clickable { vm.play(track) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box {
                                TrackCover(track.coverUrl, 138.dp)
                                if (offlineMatches[track.provisionalId] != null) {
                                    Icon(Icons.Rounded.DownloadForOffline, "دانلودشده", tint = Accent,
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                            .background(SurfaceColor, CircleShape).padding(4.dp).size(18.dp))
                                }
                            }
                            Text(displayTitle(track.title), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium)
                            artistNameForDisplay(track.artist)?.let { artist ->
                                Text(artist, color = TextSecondary, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        quickActions(track)
                    }
                }
            }
        } else if (newMusic.loading) item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Accent)
                Spacer(Modifier.width(10.dp))
                Text("در حال پیدا کردن آهنگ‌های تازه", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        } else if (newMusic.failed) item {
            Surface(onClick = { vm.refreshHomeNewMusic(force = true) }, shape = CardShape,
                color = SurfaceElevated, border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.MusicNote, null, tint = TextSecondary)
                    Text("فعلاً آهنگی پیدا نشد", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Icon(Icons.Rounded.Refresh, "تلاش دوباره", tint = Accent)
                }
            }
        }
        item { SectionHeader("حال‌وهوا") }
        item { DiscoverGrid(onSearch) }
        if (favorites.isNotEmpty()) {
            item { SectionHeader("علاقه‌مندی", action = { IconAction("همهٔ علاقه‌مندی‌ها", Icons.AutoMirrored.Rounded.ArrowForward, { onLibrary(0) }) }) }
            items(favorites.take(5), key = { "favorite:" + it.id }) { track ->
                Column {
                    MusicTrackRow(track.candidate(), onPlay = { vm.playAll(favorites.map { it.candidate() }, favorites.indexOf(track)) }, onMore = { menuTrack = track.candidate() },
                        isCurrent = playback.first == track.id, isLoading = playback.second == track.id, downloaded = offlineMatches[track.id] != null)
                    quickActions(track.candidate())
                }
            }
        } else if (offline.isNotEmpty()) {
            item { SectionHeader("آفلاین", action = { IconAction("همهٔ دانلودها", Icons.AutoMirrored.Rounded.ArrowForward, { onLibrary(2) }) }) }
            items(offline.take(4), key = { "offline:" + it.id }) { track ->
                Column {
                    MusicTrackRow(track.candidate(), { vm.play(track.candidate()) }, { menuTrack = track.candidate() }, downloaded = true)
                    quickActions(track.candidate())
                }
            }
        }
    }
    menuTrack?.let { SongActionsSheet(vm, it, askNotifications, showQuickActions = false) { menuTrack = null } }
    playlistTrack?.let { SongActionsSheet(vm, it, askNotifications, initialPlaylistMode = true) { playlistTrack = null } }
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
        ParticleAccent(Unit, Modifier.matchParentSize(), style = ParticleStyle.ORBIT, durationMs = 2000)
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
