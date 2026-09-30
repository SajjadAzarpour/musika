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
    var explore by rememberSaveable { mutableStateOf(false) }
    val results by vm.results.collectAsStateWithLifecycle()
    val scores by vm.scores.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val runSearch = {
        focusManager.clearFocus()
        vm.search(query, explore)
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
                label = { Text("نام آهنگ یا خواننده") },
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = explore, onClick = { explore = !explore }, label = { Text("جستجوی همهٔ نتایج") })
                Spacer(Modifier.width(8.dp))
                Text("فقط بهترین نتیجه آمادهٔ پخش می‌شود", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        if (searching) item { Row { CircularProgressIndicator(Modifier.size(28.dp), color = Accent) } }
        if (results.isEmpty() && !searching) {
            item {
                EmptyState("نتیجه‌ای نیست. در این نسخه، منبع نمونهٔ محلی فعال است؛ «موزیکا»، «پاییز» یا «شب» را امتحان کن.")
            }
        }
        items(results, key = { it.provisionalId }) { track ->
            ResultCard(
                track = track,
                score = scores[track.provisionalId] ?: 0.0,
                onPlay = { vm.play(track) },
                onFavorite = { vm.favorite(track) },
                onDownload = { askNotifications(); vm.download(track) },
                onShare = { vm.shareLink(track) },
            )
        }
    }
}

@Composable
private fun ResultCard(
    track: TrackCandidate,
    score: Double,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
) {
    Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkPlaceholder()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(displayTitle(track.title), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(track.artist.ifBlank { "هنرمند نامشخص" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Button(onClick = onPlay, shape = ButtonShape, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    Text("پخش")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                DemoBadge()
                MatchBadge(score)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDownload) { Text("دانلود") }
                TextButton(onClick = onFavorite) { Text("علاقه‌مندی") }
                TextButton(onClick = onShare) { Text("اشتراک لینک") }
            }
        }
    }
}
