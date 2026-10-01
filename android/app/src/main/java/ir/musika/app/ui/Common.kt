package ir.musika.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import ir.musika.app.artistNameForDisplay
import ir.musika.engine.PersianText
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun DemoBadge() {
    Surface(
        shape = RoundedCornerShape(50),
        color = Warning.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, Warning.copy(alpha = 0.22f)),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(6.dp).background(Warning, CircleShape))
            Text("نمونهٔ محلی", style = MaterialTheme.typography.labelSmall, color = Warning)
        }
    }
}

@Composable
fun ArtworkPlaceholder(size: Dp = 48.dp) {
    Box(
        Modifier.size(size)
            .clip(ArtworkShape)
            .background(Brush.linearGradient(listOf(AccentDeep, SurfaceHighlight))),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.align(Alignment.TopEnd).size(size * 0.72f)
                .offset(x = size * 0.18f, y = -size * 0.22f)
                .background(Accent.copy(alpha = 0.12f), CircleShape),
        )
        Icon(Icons.Rounded.MusicNote, null, tint = Accent, modifier = Modifier.size(size * 0.46f))
    }
}

/** Cover art when the source page provides one; neutral placeholder otherwise. */
@Composable
fun TrackCover(coverUrl: String?, size: Dp) {
    if (coverUrl.isNullOrBlank()) { ArtworkPlaceholder(size); return }
    var loaded by remember(coverUrl) { mutableStateOf(false) }
    val context = LocalContext.current
    val imageRequest = remember(coverUrl, context) {
        ImageRequest.Builder(context).data(coverUrl).crossfade(180).build()
    }
    Box(Modifier.size(size).clip(ArtworkShape)) {
        if (!loaded) ArtworkPlaceholder(size)
        AsyncImage(
            model = imageRequest, contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            onSuccess = { loaded = true }, onError = { loaded = false },
        )
    }
}

@Composable
fun PlaybackIcon(
    isPlaying: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: androidx.compose.ui.graphics.Color = Accent,
) {
    Crossfade(targetState = isPlaying, animationSpec = tween(140), label = "playback-icon") { playing ->
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint,
        )
    }
}

@Composable
fun FavoriteIconButton(favorite: Boolean, onClick: () -> Unit, contentDescription: String? = null) {
    val tint by animateColorAsState(
        targetValue = if (favorite) Accent else TextMuted,
        animationSpec = tween(180),
        label = "favorite-tint",
    )
    val pulse = rememberSuccessPulse(favorite)
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        val sparkle = ParticleAccent(pulse, Modifier.matchParentSize(), style = ParticleStyle.BURST, durationMs = 700)
        IconButton(onClick = onClick, modifier = Modifier.graphicsLayer {
            scaleX = 1f + sin(PI * sparkle.value).toFloat() * 0.12f
            scaleY = scaleX
        }) {
            Crossfade(targetState = favorite, animationSpec = tween(130), label = "favorite-icon") { selected ->
                Icon(
                    if (selected) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = contentDescription
                        ?: if (selected) "حذف از علاقه‌مندی" else "افزودن به علاقه‌مندی",
                    tint = tint,
                )
            }
        }
    }
}

@Composable
fun TrackRow(
    title: String,
    artist: String,
    favorite: Boolean,
    coverUrl: String? = null,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    extra: (@Composable RowScope.() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(tween(180)),
        shape = CardShape,
        border = BorderStroke(1.dp, Border.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrackCover(coverUrl, 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(displayTitle(title), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    artistNameForDisplay(artist)?.let { name ->
                        Text(name, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Surface(shape = CircleShape, color = Accent.copy(alpha = 0.12f)) {
                    IconButton(onClick = onPlay) { Icon(Icons.Rounded.PlayArrow, "پخش $title", tint = Accent) }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FavoriteIconButton(favorite, onFavorite)
                extra?.invoke(this)
            }
        }
    }
}

fun displayTitle(raw: String): String = PersianText.cleanDisplayTitle(raw).ifBlank { "آهنگ بدون عنوان" }

/** Icon actions retain a spoken label, a long-press tooltip and a 48 dp touch target. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IconAction(label: String, icon: ImageVector, onClick: () -> Unit,
                        enabled: Boolean = true, selected: Boolean? = null, busy: Boolean = false,
                        tint: Color = TextSecondary) {
    TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } }, state = rememberTooltipState()) {
        IconButton(onClick = onClick, enabled = enabled,
            modifier = Modifier.size(48.dp).background(if (selected == true) AccentDeep else Color.Transparent, CircleShape)
                .semantics { contentDescription = label; selected?.let { this.selected = it } }) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = tint)
            else Icon(icon, null, tint = if (!enabled) TextMuted else if (selected == true) Accent else tint,
                modifier = Modifier.size(23.dp))
        }
    }
}

@Composable
fun SectionHeader(title: String, action: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        action?.invoke()
    }
}

@Composable
fun EmptyState(text: String, icon: ImageVector = Icons.Rounded.MusicNote) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        border = BorderStroke(1.dp, Border.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(48.dp).background(AccentDeep, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Accent, modifier = Modifier.size(23.dp))
            }
            Text(text, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun DownloadChip(state: String) {
    val label = when (state) {
        "QUEUED" -> "در صف"
        "RUNNING" -> "در حال دانلود"
        "COMPLETED" -> "کامل شد"
        "FAILED" -> "ناموفق"
        "INTERRUPTED" -> "قطع‌شده"
        "CANCELLED" -> "لغوشده"
        else -> state
    }
    val stateColor = when (state) {
        "COMPLETED", "RUNNING" -> Accent
        "FAILED", "INTERRUPTED" -> Danger
        else -> TextSecondary
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = stateColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, stateColor.copy(alpha = 0.18f)),
    ) {
        Text(label, Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = stateColor)
    }
}
