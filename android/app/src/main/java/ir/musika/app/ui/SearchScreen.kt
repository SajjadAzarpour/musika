package ir.musika.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.SearchOutcome
import ir.musika.engine.TrackCandidate
import ir.musika.engine.TrackMatcher
import ir.musika.engine.SearchResultGrouping
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private enum class SearchFilter { ALL, FAVORITES, DOWNLOADED }
private data class SearchPlayback(val id: String? = null, val preparingId: String? = null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(vm: MainViewModel, askNotifications: () -> Unit) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val lyricsMode by vm.lyricsMode.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val scores by vm.scores.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val loadingMore by vm.loadingMoreResults.collectAsStateWithLifecycle()
    val canLoadMore by vm.canLoadMoreResults.collectAsStateWithLifecycle()
    val outcome by vm.searchOutcome.collectAsStateWithLifecycle()
    val submittedQuery by vm.submittedQuery.collectAsStateWithLifecycle()
    val submittedLyricsMode by vm.submittedLyricsMode.collectAsStateWithLifecycle()
    val history by vm.recentSearches.collectAsStateWithLifecycle()
    val saved by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val offline by vm.availableDownloads.collectAsStateWithLifecycle()
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val preparing by vm.preparingDownloads.collectAsStateWithLifecycle()
    // Progress ticks in the player do not recompose the discovery/results list.
    val playbackFlow = remember(vm) { vm.player.map { SearchPlayback(it.candidate?.provisionalId, it.preparingId) }.distinctUntilChanged() }
    val playback by playbackFlow.collectAsStateWithLifecycle(initialValue = SearchPlayback())
    var menuTrack by remember { mutableStateOf<TrackCandidate?>(null) }
    var playlistTrack by remember { mutableStateOf<TrackCandidate?>(null) }
    var showAllDownloads by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    val listState = rememberLazyListState()
    val focus = LocalFocusManager.current
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val currentSearchBusy by rememberUpdatedState(searching || loadingMore)
    val currentCanLoadMore by rememberUpdatedState(canLoadMore)
    val runSearch = { focus.clearFocus(); if (lyricsMode) vm.searchLyrics(query) else vm.search(query, explore = true) }
    val retrySearch = { focus.clearFocus(); if (submittedLyricsMode) vm.searchLyrics(submittedQuery) else vm.search(submittedQuery, explore = true) }
    val savedById = remember(saved) { saved.associateBy { it.id } }
    val jobsByTrack = remember(jobs) { jobs.asReversed().associateBy { it.trackId } }
    val resultEntities = remember(results, saved, offline) {
        val offlineById = offline.associateBy { it.id }
        results.associate { candidate -> candidate.provisionalId to (offlineById[candidate.provisionalId]
            ?: offline.firstOrNull { SearchResultGrouping.sameResult(it.candidate(), candidate) }
            ?: savedById[candidate.provisionalId]
            ?: saved.firstOrNull { SearchResultGrouping.sameResult(it.candidate(), candidate) }) }
    }
    val offlineIds = remember(offline) { offline.mapTo(hashSetOf()) { it.id } }
    val ranked = remember(results, scores, submittedQuery, submittedLyricsMode) {
        if (submittedLyricsMode) results else results.sortedByDescending { scores[it.provisionalId] ?: TrackMatcher.score(submittedQuery, it) }
    }
    val shown = remember(ranked, filter, resultEntities, offlineIds) {
        ranked.filter { track -> when (filter) {
            SearchFilter.ALL -> true
            SearchFilter.FAVORITES -> resultEntities[track.provisionalId]?.favorite == true
            SearchFilter.DOWNLOADED -> resultEntities[track.provisionalId]?.id in offlineIds
        } }
    }
    val activeJobs = remember(jobs) { jobs.filter { it.state in setOf("QUEUED", "RUNNING") }.sortedBy { it.createdAt } }
    val pendingDownloads = remember(preparing, activeJobs) { preparing.values.filter { t -> activeJobs.none { it.trackId == t.provisionalId } } }
    val downloadCount = activeJobs.size + pendingDownloads.size
    val browse = outcome == SearchOutcome.IDLE || query.isBlank()
    val editing = submittedQuery.isNotBlank() && (query.trim() != submittedQuery || lyricsMode != submittedLyricsMode)
    val topResult = if (!searching && filter == SearchFilter.ALL) shown.firstOrNull() else null

    LaunchedEffect(searching, submittedQuery, submittedLyricsMode) {
        if (searching) { filter = SearchFilter.ALL; listState.scrollToItem(0) }
    }

    LaunchedEffect(listState, submittedQuery, submittedLyricsMode) {
        var triggeredNearEnd = false
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val nearEnd = info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 6
            nearEnd to listState.isScrollInProgress
        }.distinctUntilChanged().collect { (nearEnd, scrolling) ->
            if (!nearEnd) triggeredNearEnd = false
            else if (scrolling && !triggeredNearEnd && !currentSearchBusy && currentCanLoadMore) {
                triggeredNearEnd = true
                vm.loadMoreSearchResults()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchComposer(query, lyricsMode, vm::setSearchQuery, vm::setLyricsMode, runSearch, fieldFocus)
        LazyColumn(Modifier.weight(1f).imePadding(), state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (activeJobs.isNotEmpty() || pendingDownloads.isNotEmpty()) {
                item(key = "downloads-header") {
                    Surface(modifier = if (downloadCount > 1) Modifier.clickable { showAllDownloads = !showAllDownloads } else Modifier,
                        color = SurfaceElevated, shape = CardShape) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Download, null, tint = Accent, modifier = Modifier.size(20.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text("${persianNumber(downloadCount)} دانلود فعال", style = MaterialTheme.typography.titleSmall)
                            }
                            if (downloadCount > 1) Icon(if (showAllDownloads) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                if (showAllDownloads) "جمع‌کردن دانلودها" else "دیدن همهٔ دانلودها", tint = TextSecondary)
                        }
                    }
                }
                items(if (showAllDownloads) activeJobs else activeJobs.take(1), key = { "download:" + it.id }) { job ->
                    DownloadProgressCard(savedById[job.trackId]?.title.orEmpty(), savedById[job.trackId]?.artist.orEmpty(), job)
                }
                items(if (showAllDownloads) pendingDownloads else pendingDownloads.take(if (activeJobs.isEmpty()) 1 else 0), key = { "preparing:" + it.provisionalId }) { track ->
                    DownloadProgressCard(track.title, track.artist, null, preparing = true)
                }
            }
            if (browse) {
                item(key = "discover-hero") { SearchDiscoveryHero(lyricsMode) }
                if (history.isNotEmpty()) {
                    item(key = "history-title") {
                        SectionHeader("جستجوهای اخیر", action = { IconButton(onClick = vm::clearSearchHistory) { Icon(Icons.Rounded.DeleteOutline, "پاک‌کردن جستجوهای اخیر", tint = TextMuted) } })
                    }
                    item(key = "history") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(history, key = { "${it.lyrics}:${it.query}" }) { entry ->
                                SearchHistoryChip(entry,
                                    onSearch = { focus.clearFocus(); if (entry.lyrics) vm.searchLyrics(entry.query) else vm.search(entry.query, explore = true) },
                                    onRemove = { vm.removeSearchHistory(entry) },
                                    modifier = Modifier.animateItem(fadeInSpec = tween(150), placementSpec = tween(180), fadeOutSpec = tween(100)))
                            }
                        }
                    }
                }
                if (!lyricsMode) {
                    item(key = "artists-title") {
                        SectionHeader("خواننده‌ها")
                    }
                    item(key = "artists") {
                        val names = listOf("معین", "شادمهر", "داریوش", "گوگوش", "سیاوش قمیشی")
                        val colors = listOf(Color(0xFF7355B6), Color(0xFF347D75), Color(0xFFB05D45), Color(0xFFAB507C), Color(0xFF4675A6))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(names.size, key = { names[it] }) { index ->
                                SearchArtistTile(names[index], colors[index]) { focus.clearFocus(); vm.search(names[index], explore = true) }
                            }
                        }
                    }
                    item(key = "moods-title") { SectionHeader("حال‌وهوا") }
                    item(key = "moods") { SearchDiscoveryTiles { term -> focus.clearFocus(); vm.search(term, explore = true) } }
                }
            } else {
                item(key = "query-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("«$submittedQuery»", style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        AnimatedVisibility(editing, enter = fadeIn(tween(160)), exit = fadeOut(tween(100))) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Edit, null, tint = Warning, modifier = Modifier.size(15.dp))
                                Text("ویرایش‌شده", color = Warning, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                if (searching || (results.isNotEmpty() && outcome in setOf(SearchOutcome.STOPPED, SearchOutcome.FAILED))) {
                    item(key = "search-status") { SearchStatusCard(outcome, results.size, vm::cancelSearch, retrySearch) }
                }
                if (results.isNotEmpty()) {
                    item(key = "result-filters") {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SearchFilter.entries.forEach { option ->
                                val label = when (option) { SearchFilter.ALL -> "همه"; SearchFilter.FAVORITES -> "علاقه‌مندی"; SearchFilter.DOWNLOADED -> "دانلودشده" }
                                FilterChip(filter == option, onClick = { filter = option }, label = { Text(label) },
                                    leadingIcon = if (option == SearchFilter.ALL) null else ({ Icon(if (option == SearchFilter.FAVORITES) Icons.Rounded.FavoriteBorder else Icons.Rounded.DownloadForOffline, null, modifier = Modifier.size(16.dp)) }),
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Accent, selectedLabelColor = OnAccent, selectedLeadingIconColor = OnAccent))
                            }
                        }
                    }
                    item(key = "result-summary") {
                        SectionHeader("${persianNumber(shown.size)} آهنگ", action = {
                            IconButton(onClick = { vm.playAll(shown, 0) }, enabled = shown.isNotEmpty()) {
                                Icon(Icons.Rounded.PlayArrow, "پخش همهٔ نتیجه‌ها", modifier = Modifier.size(25.dp), tint = Accent)
                            }
                        })
                    }
                    if (shown.isEmpty()) item(key = "filter-empty") {
                        SearchEmptyPanel(if (filter == SearchFilter.FAVORITES) "علاقه‌مندی خالی است" else "دانلودی نیست", "",
                            if (filter == SearchFilter.FAVORITES) Icons.Rounded.FavoriteBorder else Icons.Rounded.DownloadForOffline,
                            "دیدن همهٔ نتیجه‌ها", Icons.Rounded.FilterAltOff) { filter = SearchFilter.ALL }
                    }
                    topResult?.let { track ->
                        item(key = "top:" + track.provisionalId) {
                            val entity = resultEntities[track.provisionalId]
                            val job = jobsByTrack[entity?.id ?: track.provisionalId]
                            val pending = preparing.values.any { SearchResultGrouping.sameResult(it, track) }
                            val current = playback.id == track.provisionalId || (entity != null && playback.id == entity.id)
                            SearchTopResult(track.copy(coverUrl = track.coverUrl ?: entity?.coverUrl), entity?.favorite == true, current,
                                playback.preparingId == track.provisionalId,
                                onPlay = { if (current) vm.openPlayer() else vm.playAll(shown, shown.indexOf(track)) },
                                onFavorite = { vm.favorite(entity?.candidate() ?: track) }, onMore = { menuTrack = track },
                                downloaded = entity?.id in offlineIds) {
                                SongQuickActions(vm, track, job, pending, entity?.id in offlineIds, askNotifications) { playlistTrack = track }
                            }
                        }
                    }
                    items(if (topResult == null) shown else shown.drop(1), key = { it.provisionalId }) { track ->
                        val entity = resultEntities[track.provisionalId]
                        val job = jobsByTrack[entity?.id ?: track.provisionalId]
                        val pending = preparing.values.any { SearchResultGrouping.sameResult(it, track) }
                        val current = playback.id == track.provisionalId || (entity != null && playback.id == entity.id)
                        val isOffline = entity?.id in offlineIds
                        Surface(shape = CardShape, color = if (current) AccentDeep.copy(alpha = 0.65f) else SurfaceColor,
                            border = BorderStroke(1.dp, if (current || isOffline) Accent.copy(alpha = if (current) 0.3f else 0.16f) else Border.copy(alpha = 0.5f)),
                            modifier = Modifier.animateItem(fadeInSpec = tween(170), placementSpec = tween(180), fadeOutSpec = tween(110))) {
                            Column(Modifier.padding(horizontal = 12.dp).padding(top = 3.dp, bottom = 6.dp)) {
                                MusicTrackRow(track.copy(coverUrl = track.coverUrl ?: entity?.coverUrl),
                                    onPlay = { if (current) vm.openPlayer() else vm.playAll(shown, shown.indexOf(track)) }, onMore = { menuTrack = track },
                                    isCurrent = current, isLoading = playback.preparingId == track.provisionalId,
                                    downloaded = entity?.id in offlineIds, favorite = entity?.favorite == true,
                                    onFavorite = { vm.favorite(entity?.candidate() ?: track) })
                                SongQuickActions(vm, track, job, pending, isOffline, askNotifications) { playlistTrack = track }
                            }
                        }
                    }
                } else if (!searching) {
                    item(key = "search-empty") {
                        when (outcome) {
                            SearchOutcome.FAILED -> SearchEmptyPanel("ارتباط برقرار نشد", "", Icons.Rounded.WifiOff, "تلاش دوباره", Icons.Rounded.Refresh, retrySearch)
                            SearchOutcome.STOPPED -> SearchEmptyPanel("متوقف شد", "", Icons.Rounded.PauseCircleOutline, "تلاش دوباره", Icons.Rounded.Refresh, retrySearch)
                            else -> SearchEmptyPanel("نتیجه‌ای نبود", "", Icons.Rounded.SearchOff,
                                "ویرایش عبارت", Icons.Rounded.Edit) { fieldFocus.requestFocus(); keyboard?.show() }
                        }
                    }
                }
                if (loadingMore || (!searching && canLoadMore)) {
                    item(key = "search-pagination") {
                        if (loadingMore) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp).semantics {
                                    contentDescription = "دریافت نتیجه‌های بیشتر"
                                }, strokeWidth = 2.dp, color = Accent)
                                IconAction("توقف جستجو", Icons.Rounded.Close, vm::cancelSearch)
                            }
                        } else {
                            OutlinedButton(onClick = vm::loadMoreSearchResults, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Rounded.ExpandMore, null, modifier = Modifier.size(20.dp))
                                Text("بیشتر", Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
    menuTrack?.let { SongActionsSheet(vm, it, askNotifications, showQuickActions = false) { menuTrack = null } }
    playlistTrack?.let { SongActionsSheet(vm, it, askNotifications, initialPlaylistMode = true) { playlistTrack = null } }
}
