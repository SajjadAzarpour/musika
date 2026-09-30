package ir.musika.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel

@Composable
fun HomeScreen(vm: MainViewModel, onOpenSearch: () -> Unit) {
    val tracks by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val freeUsed by vm.freeUsed.collectAsStateWithLifecycle(initialValue = 0)
    val premiumUntilMs by vm.premiumUntilMs.collectAsStateWithLifecycle()
    val premiumActive = (premiumUntilMs ?: 0L) > System.currentTimeMillis()
    val suggestions = listOf("معین", "داریوش", "شادمهر", "سیاوش قمیشی", "هم‌مسیر")

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionHeader("خوش آمدی") }
        item {
            Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("جستجوی سریع", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "یکی را انتخاب کن یا در جستجو نام آهنگ یا خواننده را بنویس.",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.take(3).forEach { name ->
                            AssistChip(onClick = { vm.search(name, explore = true); onOpenSearch() }, label = { Text(name) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.drop(3).forEach { name ->
                            AssistChip(onClick = { vm.search(name, explore = true); onOpenSearch() }, label = { Text(name) })
                        }
                    }
                }
            }
        }
        if (!premiumActive && freeUsed > 0) {
            item {
                Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("دانلودهای رایگان باقی‌مانده: ${persianNumber(50 - freeUsed)} از ۵۰",
                            style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator(
                            progress = { (freeUsed / 50.0).toFloat() },
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            color = Accent, trackColor = SurfaceElevated,
                        )
                    }
                }
            }
        }
        item { SectionHeader("ادامهٔ شنیدن") }
        if (tracks.isEmpty()) {
            item { EmptyState("هنوز چیزی پخش نکرده‌ای. از جستجو شروع کن؛ علاقه‌مندی‌ها و آهنگ‌های دانلودشده همین‌جا دیده می‌شوند.") }
        } else {
            items(count = minOf(5, tracks.size), key = { tracks[it].id }) { i ->
                val track = tracks[i]
                TrackRow(
                    title = track.title, artist = track.artist, favorite = track.favorite,
                    onPlay = { vm.play(track.candidate()) },
                    onFavorite = { vm.favorite(track.candidate()) },
                )
            }
        }
    }
}
