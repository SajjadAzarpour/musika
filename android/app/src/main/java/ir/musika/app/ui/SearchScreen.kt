package ir.musika.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
    val scores by vm.scores.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val runSearch = {
        focusManager.clearFocus()
        if (lyricsMode) vm.searchLyrics(query) else vm.search(query, explore)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                Modifier.fillMaxWidth(),
                label = { Text(if (lyricsMode) "چند کلمه از متن آهنگ" else "نام آهنگ یا خواننده") },
                singleLine = true, shape = InputShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch() }),
            )
        }
        item {
            Button(onClick = { runSearch() }, Modifier.fillMaxWidth().height(52.dp), shape = ButtonShape) {
                Icon(Icons.Rounded.Search, null)
                Spacer(Modifier.width(8.dp))
                Text("جستجو")
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !lyricsMode, onClick = { lyricsMode = false },
                    label = { Text("نام آهنگ/خواننده") },
                )
                FilterChip(
                    selected = lyricsMode, onClick = { lyricsMode = true },
                    label = { Text("جستجو با متن آهنگ") },
                )
            }
        }
        if (!lyricsMode) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = explore, onClick = { explore = !explore }, label = { Text("جستجوی همهٔ نتایج") })
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (explore) "نتیجه‌های همهٔ منابع نشان داده می‌شوند" else "فقط بهترین نتیجه آمادهٔ پخش می‌شود",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                    )
                }
            }
        }
        if (searching) item { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(28.dp), color = Accent); Spacer(Modifier.width(12.dp)); Text("در حال جستجو…", color = TextSecondary) } }
        if (results.isEmpty() && !searching && lyricsMode) {
            item { EmptyState("چند کلمهٔ پیوسته از متن آهنگ را بنویس (نه کل آهنگ، نه کلمات پراکنده). نمونه:") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    popular.take(3).forEach { name ->
                        AssistChip(onClick = { query = name; vm.search(name, explore = true) }, label = { Text(name) })
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    popular.drop(3).forEach { name ->
                        AssistChip(onClick = { query = name; vm.search(name, explore = true) }, label = { Text(name) })
                    }
                }
            }
        }
        items(results, key = { it.provisionalId }) { track ->
            ResultCard(
                track = track,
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
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onDownload: () -> Unit,
) {
    Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrackCover(track.coverUrl, 56.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(displayTitle(track.title), style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    Text(track.artist.ifBlank { "هنرمند نامشخص" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Button(onClick = onPlay, shape = ButtonShape, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    Text("پخش")
                }
            }
            Spacer(Modifier.height(8.dp))
            if (track.sourceId == "demo") {
                Row { DemoBadge() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDownload) { Text("دانلود") }
                TextButton(onClick = onFavorite) { Text("علاقه‌مندی") }
            }
        }
    }
}
