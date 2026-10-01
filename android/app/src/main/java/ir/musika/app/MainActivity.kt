package ir.musika.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import ir.musika.app.ui.*

class MainActivity : ComponentActivity() {
    private val mainViewModel: MainViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MusikaRoot(mainViewModel) }
    }
}

@Composable
fun MusikaRoot(vm: MainViewModel) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshSubscription() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val player by vm.player.collectAsStateWithLifecycle()
    val showPlayer by vm.showPlayer.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MusikaTheme {
            val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            val askNotifications: () -> Unit = {
                if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            Surface(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Background, Color(0xFF0A1725)))),
                color = Color.Transparent,
            ) {
                Scaffold(
                    containerColor = Color.Transparent,
                    topBar = { MusikaTopBar(message) },
                    bottomBar = {
                        Column {
                            AnimatedVisibility(
                                visible = player.candidate != null,
                                enter = fadeIn(tween(140)) + expandVertically(animationSpec = tween(180)),
                                exit = fadeOut(tween(100)) + shrinkVertically(animationSpec = tween(140)),
                            ) {
                                player.candidate?.let { current ->
                                MiniPlayer(
                                    title = current.title,
                                    artist = current.artist,
                                    coverUrl = current.coverUrl,
                                    isPlaying = player.isPlaying,
                                    positionMs = player.positionMs,
                                    durationMs = player.durationMs,
                                    onToggle = vm::togglePlayPause,
                                    onOpen = vm::openPlayer,
                                )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                                color = SurfaceColor,
                                border = BorderStroke(1.dp, Border.copy(alpha = 0.48f)),
                            ) {
                                NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
                                    listOf(
                                        "خانه" to Icons.Rounded.Home,
                                        "جستجو" to Icons.Rounded.Search,
                                        "کتابخانه" to Icons.Rounded.LibraryMusic,
                                        "تنظیمات" to Icons.Rounded.Settings,
                                    ).forEachIndexed { i, (label, icon) ->
                                        NavigationBarItem(
                                            selected = tab == i,
                                            onClick = { tab = i },
                                            icon = { Icon(icon, label) },
                                            label = { Text(label) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = Accent,
                                                selectedTextColor = Accent,
                                                indicatorColor = Accent.copy(alpha = 0.12f),
                                                unselectedIconColor = TextMuted,
                                                unselectedTextColor = TextMuted,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        Crossfade(targetState = tab, animationSpec = tween(150), label = "main-tab-content") { selectedTab ->
                            when (selectedTab) {
                                0 -> HomeScreen(vm)
                                1 -> SearchScreen(vm, askNotifications)
                                2 -> LibraryScreen(vm, askNotifications)
                                else -> SettingsScreen(vm)
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = showPlayer && player.candidate != null,
                    enter = fadeIn(tween(150)) + slideInVertically(
                        initialOffsetY = { fullHeight -> fullHeight / 14 }, animationSpec = tween(190),
                    ),
                    exit = fadeOut(tween(120)) + slideOutVertically(
                        targetOffsetY = { fullHeight -> fullHeight / 16 }, animationSpec = tween(160),
                    ),
                ) {
                    PlayerOverlay(vm, askNotifications)
                }
            }
        }
    }
}

@Composable
private fun MusikaTopBar(message: String) {
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(42.dp).background(Brush.linearGradient(listOf(Accent.copy(alpha = 0.24f), SurfaceElevated)), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MusicNote, null, tint = Accent, modifier = Modifier.size(23.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("موزیکا", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Text("دنیای آهنگ‌های تو", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        AnimatedVisibility(visible = message.isNotBlank(), enter = fadeIn(tween(140)), exit = fadeOut(tween(100))) {
            Text(message, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun MiniPlayer(
    title: String, artist: String, coverUrl: String?, isPlaying: Boolean,
    positionMs: Long, durationMs: Long,
    onToggle: () -> Unit, onOpen: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, Border.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
    ) {
        Column {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                TrackCover(coverUrl, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist.ifBlank { "هنرمند نامشخص" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (durationMs > 0) {
                    Text("${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
                        Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                Surface(shape = CircleShape, color = Accent.copy(alpha = 0.12f)) {
                    IconButton(onClick = onToggle) {
                        PlaybackIcon(isPlaying, "پخش یا مکث", Modifier.size(22.dp))
                    }
                }
            }
            if (durationMs > 0) {
                LinearProgressIndicator(
                    progress = { (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) },
                    Modifier.fillMaxWidth().height(3.dp),
                    color = Accent, trackColor = Border,
                )
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val total = ms / 1000
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}
