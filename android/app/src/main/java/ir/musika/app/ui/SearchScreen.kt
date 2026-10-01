package ir.musika.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.engine.TrackCandidate

@Composable
fun SearchScreen(vm: MainViewModel, askNotifications: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var explore by rememberSaveable { mutableStateOf(true) }
    var lyricsMode by rememberSaveable { mutableStateOf(false) }
    val popular = listOf("معین", "داریوش", "شادمهر", "سیاوش قمیشی", "گوگوش")
    val lyricExamples = listOf("میشی یه زخم قدیمی رو تنم", "تو اگه بری جات میمونه اثر تو")
    val results by vm.results.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val savedTracks by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val focusManager = LocalFocusManager.current
    val runSearch = {
        focusManager.clearFocus()
        if (lyricsMode) vm.searchLyrics(query) else vm.search(query, explore)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionHeader("کشف موسیقی")
                Text("یک آهنگ یا تکه‌ای از متنش را جستجو کن.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        item {
            Card(
                shape = CardShape,
                border = BorderStroke(1.dp, Border.copy(alpha = 0.58f)),
                colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        Modifier.fillMaxWidth(),
                        label = { Text(if (lyricsMode) "چند کلمه از متن آهنگ" else "نام آهنگ یا خواننده") },
                        singleLine = true, shape = InputShape,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Accent,
                            unfocusedBorderColor = Border,
                            focusedLabelColor = Accent,
                            cursorColor = Accent,
                        ),
                    )
                    Button(onClick = { runSearch() }, Modifier.fillMaxWidth().height(50.dp), shape = ButtonShape) {
                        Icon(Icons.Rounded.Search, null)
                        Spacer(Modifier.width(8.dp))
                        Text("جستجو")
                    }
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !lyricsMode, onClick = { lyricsMode = false },
                    label = { Text("نام آهنگ/خواننده") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Accent.copy(alpha = 0.14f),
                        selectedLabelColor = Accent,
                        labelColor = TextSecondary,
                    ),
                )
                FilterChip(
                    selected = lyricsMode, onClick = { lyricsMode = true },
                    label = { Text("جستجو با متن آهنگ") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Accent.copy(alpha = 0.14f),
                        selectedLabelColor = Accent,
                        labelColor = TextSecondary,
                    ),
                )
            }
        }
        if (!lyricsMode) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilterChip(
                        selected = explore, onClick = { explore = !explore }, label = { Text("جستجوی همهٔ نتایج") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Accent.copy(alpha = 0.14f),
                            selectedLabelColor = Accent,
                            labelColor = TextSecondary,
                        ),
                    )
                    Text(
                        if (explore) "نتیجه‌های همهٔ منابع نشان داده می‌شوند" else "فقط بهترین نتیجه آمادهٔ پخش می‌شود",
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                    )
                }
            }
        }
        if (searching) item { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(28.dp), color = Accent); Spacer(Modifier.width(12.dp)); Text("در حال جستجو…", color = TextSecondary) } }
        if (results.isEmpty() && !searching && lyricsMode) {
            item { EmptyState("چند کلمهٔ پیوسته از متن آهنگ را بنویس (نه کل آهنگ، نه کلمات پراکنده). نمونه:") }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    lyricExamples.forEach { line ->
                        AssistChip(onClick = { query = line; vm.searchLyrics(line) }, label = { Text(if (line.length > 24) line.take(22) + "…" else line) })
                    }
                }
            }
        }
        if (results.isEmpty() && !searching && !lyricsMode) {
            item {
                EmptyState("نتیجه‌ای نیست. عبارت دیگری را امتحان کن یا یکی از جستجوهای پرتکرار را انتخاب کن:")
            }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    popular.take(3).forEach { name ->
                        AssistChip(onClick = { query = name; vm.search(name, explore = true) }, label = { Text(name) })
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    popular.drop(3).forEach { name ->
                        AssistChip(onClick = { query = name; vm.search(name, explore = true) }, label = { Text(name) })
                    }
                }
            }
        }
        items(results, key = { it.provisionalId }) { track ->
            ResultCard(
                track = track,
                favorite = savedTracks.any { it.id == track.provisionalId && it.favorite },
                onPlay = { vm.play(track) },
                onFavorite = { vm.favorite(track) },
                onDownload = { askNotifications(); vm.download(track) },
            )
        }
    }
}

@Composable
private fun ResultCard(
    track: TrackCandidate,
    favorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onDownload: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(tween(180)),
        shape = CardShape,
        border = BorderStroke(1.dp, Border.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrackCover(track.coverUrl, 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(displayTitle(track.title), style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    Text(track.artist.ifBlank { "هنرمند نامشخص" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
                }
                Button(onClick = onPlay, shape = ButtonShape, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = OnAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("پخش")
                }
            }
            Spacer(Modifier.height(8.dp))
            if (track.sourceId == "demo") {
                Row { DemoBadge() }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDownload) {
                    Icon(Icons.Rounded.Download, contentDescription = "دانلود", tint = Accent)
                }
                FavoriteIconButton(favorite, onFavorite)
            }
        }
    }
}
