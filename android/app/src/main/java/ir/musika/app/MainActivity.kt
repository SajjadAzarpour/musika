package ir.musika.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.musika.app.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MusikaRoot() }
    }
}

@Composable
fun MusikaRoot(vm: MainViewModel = viewModel()) {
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
            Surface(Modifier.fillMaxSize(), color = Background) {
                Scaffold(
                    containerColor = Background,
                    topBar = { MusikaTopBar(message) },
                    bottomBar = {
                        Column {
                            player.candidate?.let { current ->
                                MiniPlayer(
                                    title = current.title,
                                    artist = current.artist,
                                    isPlaying = player.isPlaying,
                                    positionMs = player.positionMs,
                                    durationMs = player.durationMs,
                                    onToggle = vm::togglePlayPause,
                                    onOpen = vm::openPlayer,
                                )
                            }
                            NavigationBar(containerColor = SurfaceColor) {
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
                                    )
                                }
                            }
                        }
                    },
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        when (tab) {
                            0 -> HomeScreen(vm, onOpenSearch = { tab = 1 })
                            1 -> SearchScreen(vm, askNotifications)
                            2 -> LibraryScreen(vm, askNotifications)
                            else -> SettingsScreen(vm)
                        }
                    }
                }
                if (showPlayer && player.candidate != null) {
                    PlayerOverlay(vm, askNotifications)
                }
            }
        }
    }
}

@Composable
private fun MusikaTopBar(message: String) {
    Column(
        Modifier.fillMaxWidth().background(Background).statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text("موزیکا", style = MaterialTheme.typography.headlineLarge, color = Accent)
        Text("موسیقی، به سلیقهٔ تو", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        if (message.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun MiniPlayer(
    title: String, artist: String, isPlaying: Boolean,
    positionMs: Long, durationMs: Long,
    onToggle: () -> Unit, onOpen: () -> Unit,
) {
    Surface(color = SurfaceElevated, modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtworkPlaceholder(size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(artist, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
                        if (durationMs > 0) {
                            Text("${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
                                style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                }
                IconButton(onClick = onToggle) {
                    Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "پخش یا مکث", tint = Accent)
                }
            }
            if (durationMs > 0) {
                LinearProgressIndicator(
                    progress = { (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) },
                    Modifier.fillMaxWidth().height(2.dp),
                    color = Accent, trackColor = Background,
                )
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val total = ms / 1000
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}
