package ir.musika.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.musika.app.PlayerUiState
import ir.musika.app.artistNameForDisplay
import ir.musika.app.playback.PlaybackSpectrum

private val PlayerPanel = Color(0xFF192623)
private val PlayerOutline = Color.White.copy(alpha = 0.08f)

/** Cached ambient gradients use no blur, extra artwork decoding or per-frame animation. */
internal fun Modifier.playerAtmosphere(): Modifier = drawWithCache {
    val base = Brush.verticalGradient(listOf(Color(0xFF203831), Color(0xFF101C1B), Color(0xFF0B1110)))
    val glow = Brush.radialGradient(listOf(Color(0xFF709B85).copy(alpha = 0.15f), Color.Transparent),
        center = androidx.compose.ui.geometry.Offset(size.width * 0.25f, size.height * 0.24f),
        radius = size.width.coerceAtLeast(size.height * 0.55f))
    val edge = Brush.radialGradient(listOf(Color(0xFF91A8CB).copy(alpha = 0.07f), Color.Transparent),
        center = androidx.compose.ui.geometry.Offset(size.width, size.height * 0.42f), radius = size.width * 0.8f)
    onDrawBehind { drawRect(base); drawRect(glow); drawRect(edge) }
}

@Composable
internal fun PlayerHeader(queueSize: Int, queueIndex: Int, onClose: () -> Unit, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        PlayerUtilityButton(Icons.Rounded.KeyboardArrowDown, "بستن پخش‌کننده", onClose)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("موزیکا", color = TextPrimary.copy(alpha = 0.9f), style = MaterialTheme.typography.labelLarge)
            if (queueSize > 1) Text("${persianNumber((queueIndex + 1).coerceIn(1, queueSize))} از ${persianNumber(queueSize)}",
                color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        }
        PlayerUtilityButton(Icons.Rounded.MoreHoriz, "گزینه‌های آهنگ", onMore)
    }
}

@Composable
internal fun PlayerArtwork(coverUrl: String?, size: Dp, playing: Boolean) {
    val scale = animateFloatAsState(if (playing) 1f else 0.975f, tween(380), label = "player-art-scale")
    Surface(shape = RoundedCornerShape(26.dp), color = PlayerPanel, shadowElevation = 20.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = Modifier.size(size).graphicsLayer { scaleX = scale.value; scaleY = scale.value }) {
        TrackCover(coverUrl, size)
    }
}

@Composable
internal fun PlayerTrackHeading(title: String, artist: String, favorite: Boolean, downloaded: Boolean,
                                 compact: Boolean, onFavorite: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(displayTitle(title), color = TextPrimary, fontSize = if (compact) 22.sp else 25.sp,
                lineHeight = if (compact) 30.sp else 34.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val artistName = artistNameForDisplay(artist)
            if (artistName != null || downloaded) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (downloaded) Icon(Icons.Rounded.DownloadForOffline, "دانلودشده", tint = Accent, modifier = Modifier.size(15.dp))
                    artistName?.let { Text(it, color = TextSecondary, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
        Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.04f), border = BorderStroke(1.dp, PlayerOutline)) {
            FavoriteIconButton(favorite, onFavorite)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerTimeline(trackId: String, positionMs: Long, durationMs: Long, visualizerActive: Boolean,
                             compact: Boolean, onSeek: (Long) -> Unit, spectrum: PlaybackSpectrum) {
    var dragging by remember(trackId) { mutableStateOf(false) }
    var dragPosition by remember(trackId) { mutableFloatStateOf(0f) }
    val duration = durationMs.coerceAtLeast(1)
    val fraction = if (dragging) dragPosition else (positionMs.toFloat() / duration).coerceIn(0f, 1f)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(if (compact) 108.dp else 120.dp)) {
                PlayerVisualizer(trackId, positionMs = positionMs, active = visualizerActive, spectrum = spectrum,
                    modifier = Modifier.fillMaxWidth().height(if (compact) 60.dp else 72.dp).padding(horizontal = 6.dp))
                Slider(value = fraction, onValueChange = { dragging = true; dragPosition = it },
                    onValueChangeFinished = { onSeek((dragPosition * duration).toLong()); dragging = false },
                    valueRange = 0f..1f, enabled = durationMs > 0,
                    modifier = Modifier.fillMaxWidth().height(48.dp).align(Alignment.BottomCenter).semantics {
                        contentDescription = "موقعیت پخش آهنگ"
                        stateDescription = playerMusicTime(if (dragging) (dragPosition * duration).toLong() else positionMs)
                    },
                    colors = SliderDefaults.colors(thumbColor = TextPrimary, activeTrackColor = Accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.12f)),
                    thumb = { Surface(shape = CircleShape, color = if (durationMs > 0) TextPrimary else TextMuted, shadowElevation = 3.dp,
                        modifier = Modifier.size(if (dragging) 16.dp else 12.dp)) {} },
                    track = { state -> SliderDefaults.Track(state, thumbTrackGapSize = 0.dp,
                        drawStopIndicator = null, modifier = Modifier.height(4.dp),
                        colors = SliderDefaults.colors(activeTrackColor = Accent, inactiveTrackColor = Color.White.copy(alpha = 0.12f))) })
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(playerMusicTime(if (dragging) (dragPosition * duration).toLong() else positionMs),
                    color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                Text(if (durationMs > 0) playerMusicTime(durationMs) else "—", color = TextSecondary,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
internal fun PlayerTransportControls(player: PlayerUiState, busy: Boolean, compact: Boolean,
                                      onPlayPause: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
                                      onShuffle: () -> Unit, onRepeat: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val buttonScale = animateFloatAsState(if (pressed) 0.92f else 1f,
        spring(dampingRatio = 0.75f, stiffness = 500f), label = "player-play-press")
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().height(if (compact) 82.dp else 92.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PlayerModeButton(Icons.Rounded.Shuffle, if (player.shuffle) "خاموش‌کردن پخش درهم" else "پخش درهم",
                player.shuffle, compact, onShuffle)
            IconButton(onClick = onPrevious, enabled = !busy, modifier = Modifier.size(if (compact) 44.dp else 48.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "آهنگ قبلی", tint = if (busy) TextMuted else TextPrimary, modifier = Modifier.size(32.dp))
            }
            Box(Modifier.size(if (compact) 72.dp else 86.dp).background(Accent.copy(alpha = 0.10f), CircleShape),
                contentAlignment = Alignment.Center) {
                FilledIconButton(onClick = onPlayPause, enabled = !busy, interactionSource = interaction,
                    modifier = Modifier.size(if (compact) 60.dp else 72.dp)
                        .graphicsLayer { scaleX = buttonScale.value; scaleY = buttonScale.value },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Accent, contentColor = OnAccent,
                        disabledContainerColor = Accent.copy(alpha = 0.65f))) {
                    if (busy) CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp, color = OnAccent)
                    else PlaybackIcon(player.isPlaying, if (player.isPlaying) "مکث" else "پخش", Modifier.size(36.dp), OnAccent)
                }
            }
            IconButton(onClick = onNext, enabled = !busy, modifier = Modifier.size(if (compact) 44.dp else 48.dp)) {
                Icon(Icons.Rounded.SkipNext, "آهنگ بعدی", tint = if (busy) TextMuted else TextPrimary, modifier = Modifier.size(32.dp))
            }
            PlayerModeButton(Icons.Rounded.Repeat, if (player.repeatAll) "خاموش‌کردن تکرار" else "تکرار صف",
                player.repeatAll, compact, onRepeat)
        }
    }
}

@Composable
internal fun PlayerActionRail(downloaded: Boolean, downloading: Boolean, retry: Boolean,
                               onDownload: () -> Unit, onPlaylist: () -> Unit, onLyrics: () -> Unit, onQueue: () -> Unit) {
    Surface(color = Color.White.copy(alpha = 0.035f), shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, PlayerOutline), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDownload, enabled = !downloaded && !downloading,
                modifier = Modifier.semantics { if (downloading) contentDescription = "دانلود در جریان است" }) {
                if (downloading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Accent)
                else Icon(when { downloaded -> Icons.Rounded.DownloadDone; retry -> Icons.Rounded.Refresh; else -> Icons.Rounded.Download },
                    when { downloaded -> "دانلودشده"; retry -> "تلاش دوباره برای دانلود"; else -> "دانلود آهنگ" },
                    tint = if (downloaded) Accent else TextSecondary, modifier = Modifier.size(23.dp))
            }
            IconButton(onClick = onPlaylist) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "افزودن به پلی‌لیست", tint = TextSecondary) }
            IconButton(onClick = onLyrics) { Icon(Icons.Rounded.Lyrics, "متن آهنگ", tint = TextSecondary, modifier = Modifier.size(23.dp)) }
            IconButton(onClick = onQueue) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, "صف پخش", tint = TextSecondary) }
        }
    }
}

@Composable
internal fun PlayerLyricsPreview(lyrics: String, onOpen: () -> Unit) {
    Surface(onClick = onOpen, shape = RoundedCornerShape(20.dp), color = PlayerPanel,
        border = BorderStroke(1.dp, PlayerOutline), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("متن آهنگ", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = Accent)
                Icon(Icons.Rounded.OpenInFull, "بازکردن متن آهنگ", tint = TextSecondary, modifier = Modifier.size(16.dp))
            }
            Text(lyrics.take(180), style = MaterialTheme.typography.bodyLarge, color = TextPrimary.copy(alpha = 0.85f),
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PlayerUtilityButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.045f)) {
        IconButton(onClick = onClick) { Icon(icon, description, tint = TextPrimary, modifier = Modifier.size(25.dp)) }
    }
}

@Composable
private fun PlayerModeButton(icon: ImageVector, description: String, active: Boolean, compact: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(if (compact) 44.dp else 48.dp).semantics { selected = active }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, description, tint = if (active) Accent else TextSecondary, modifier = Modifier.size(21.dp))
            Box(Modifier.size(3.dp).background(if (active) Accent else Color.Transparent, CircleShape))
        }
    }
}

private fun playerMusicTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
