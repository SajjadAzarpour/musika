package ir.musika.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel

@Composable
fun HomeScreen(vm: MainViewModel) {
    val tracks by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val freeUsed by vm.freeUsed.collectAsStateWithLifecycle(initialValue = 0)
    val premiumUntilMs by vm.premiumUntilMs.collectAsStateWithLifecycle()
    val premiumActive = (premiumUntilMs ?: 0L) > System.currentTimeMillis()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { WelcomeCard(hasLibrary = tracks.isNotEmpty()) }
        if (!premiumActive && freeUsed > 0) {
            item {
                val progress by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = (freeUsed / 50f).coerceIn(0f, 1f),
                    animationSpec = androidx.compose.animation.core.tween(280),
                    label = "free-download-progress",
                )
                Card(
                    shape = CardShape,
                    border = BorderStroke(1.dp, Border.copy(alpha = 0.55f)),
                    colors = CardDefaults.cardColors(containerColor = SurfaceColor),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("سهمیهٔ دانلود", style = MaterialTheme.typography.titleMedium)
                                Text("دانلودهای رایگان باقی‌مانده", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Surface(shape = RoundedCornerShape(50), color = Accent.copy(alpha = 0.12f)) {
                                Text("${persianNumber(50 - freeUsed)} از ۵۰", Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.labelSmall, color = Accent)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            Modifier.fillMaxWidth().padding(top = 14.dp).height(5.dp).clip(CircleShape),
                            color = Accent, trackColor = SurfaceElevated,
                        )
                    }
                }
            }
        }
        item {
            SectionHeader("ادامهٔ شنیدن", action = {
                if (tracks.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(50), color = SurfaceElevated) {
                        Text("${persianNumber(minOf(tracks.size, 5))} آهنگ", Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            })
        }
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

@Composable
private fun WelcomeCard(hasLibrary: Boolean) {
    Box(
        Modifier.fillMaxWidth()
            .clip(CardShape)
            .background(Brush.linearGradient(listOf(SurfaceElevated, AccentDeep)))
    ) {
        Box(
            Modifier.align(Alignment.TopStart).offset(x = 28.dp, y = (-48).dp)
                .size(148.dp).background(Accent.copy(alpha = 0.055f), CircleShape),
        )
        Row(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Accent.copy(alpha = 0.18f)),
                ) {
                    Text("موزیکا کنارته", Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall, color = Accent)
                }
                Text("هر لحظه، یک آهنگ", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (hasLibrary) "از جایی که دوست داری، ادامه بده." else "آهنگ‌هایی که دوست داری را یک‌جا نگه دار.",
                    style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                )
            }
            Box(
                Modifier.size(68.dp).background(Accent.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MusicNote, null, tint = Accent, modifier = Modifier.size(34.dp))
            }
        }
    }
}
