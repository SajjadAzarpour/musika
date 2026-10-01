package ir.musika.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import ir.musika.app.ui.*
import ir.musika.app.billing.planForProduct
import ir.musika.engine.SearchResultGrouping

class MainActivity : ComponentActivity() {
    private val mainViewModel: MainViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MusikaRoot(mainViewModel) { productId, upgradeFromProductId ->
                lifecycleScope.launch { mainViewModel.activatePremium(productId, activityResultRegistry, upgradeFromProductId) }
            }
        }
    }
}

@Composable
fun MusikaRoot(vm: MainViewModel, onPurchase: (String, String?) -> Unit) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.setUiVisible(true); vm.refreshSubscription() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { vm.setUiVisible(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSubscriptions by rememberSaveable { mutableStateOf(false) }
    var subscriptionStartProductId by rememberSaveable { mutableStateOf<String?>(null) }
    var settingsReturnTab by rememberSaveable { mutableIntStateOf(0) }
    var librarySection by rememberSaveable { mutableIntStateOf(0) }
    val player by vm.player.collectAsStateWithLifecycle()
    val showPlayer by vm.showPlayer.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val welcomeProductId by vm.subscriptionWelcome.collectAsStateWithLifecycle()
    val quotaPrompt by vm.downloadQuotaPrompt.collectAsStateWithLifecycle()
    val favorites by vm.favoriteTracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val snackbar = remember { SnackbarHostState() }
    val stateHolder = rememberSaveableStateHolder()
    val context = LocalContext.current
    LaunchedEffect(message) {
        if (message.isNotBlank()) { snackbar.showSnackbar(message); vm.clearMessage(message) }
    }
    BackHandler(enabled = showSubscriptions || (tab != 0 && !showPlayer)) {
        if (showSubscriptions) showSubscriptions = false else tab = if (tab == 3) settingsReturnTab else 0
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MusikaTheme {
            val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            val askNotifications: () -> Unit = {
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val openLibrary: (Int) -> Unit = { section -> librarySection = section; tab = 2 }
            val discover: (String) -> Unit = { query -> if (query.isNotBlank()) vm.search(query, explore = true); tab = 1 }
            LightMotionHost {
                Surface(Modifier.fillMaxSize(), color = Background) {
                    Box {
                        CompositionLocalProvider(LocalDecorationVisible provides !showPlayer) {
                            Scaffold(
                                containerColor = Background, contentWindowInsets = WindowInsets(0),
                                snackbarHost = { if (!showPlayer) SnackbarHost(snackbar) },
                                topBar = {
                                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (showSubscriptions) IconButton(onClick = { showSubscriptions = false }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
                                        else if (tab == 0) Spacer(Modifier.weight(1f))
                                        else if (tab == 3) IconButton(onClick = { tab = settingsReturnTab }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "بازگشت") }
                                        else Box(Modifier.size(36.dp).background(Accent, CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.MusicNote, "موزیکا", tint = OnAccent, modifier = Modifier.size(21.dp))
                                        }
                                        if (showSubscriptions || tab != 0) Text(if (showSubscriptions) "اشتراک‌ها" else when (tab) { 1 -> "جستجو"; 2 -> "کتابخانهٔ تو"; else -> "تنظیمات" },
                                            modifier = Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.titleLarge)
                                        if (!showSubscriptions && tab != 3) IconButton(onClick = { settingsReturnTab = tab; tab = 3 }) { Icon(Icons.Rounded.Settings, "تنظیمات", tint = TextPrimary) }
                                    }
                                },
                                bottomBar = {
                                    if (!showSubscriptions) Column {
                                        player.candidate?.let { current ->
                                            val favorite = remember(current, favorites) { favorites.any { it.id == current.provisionalId || SearchResultGrouping.sameResult(it.candidate(), current) } }
                                            MiniPlayer(player, favorite, onFavorite = { vm.favorite(current) },
                                                onToggle = vm::togglePlayPause, onOpen = vm::openPlayer, onNext = vm::next)
                                        }
                                        NavigationBar(containerColor = Color(0xFF101310), tonalElevation = 0.dp) {
                                            listOf("خانه" to Icons.Rounded.Home, "جستجو" to Icons.Rounded.Search, "کتابخانه" to Icons.Rounded.LibraryMusic).forEachIndexed { i, (label, icon) ->
                                                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, label) }, label = null,
                                                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Accent, indicatorColor = AccentDeep,
                                                        unselectedIconColor = TextMuted))
                                            }
                                        }
                                    }
                                },
                            ) { padding ->
                                Box(Modifier.fillMaxSize().padding(padding)) {
                                    Crossfade(showSubscriptions to tab, animationSpec = tween(150), label = "main-navigation") { (subscriptions, screen) ->
                                        CompositionLocalProvider(LocalDecorationVisible provides (!showPlayer && subscriptions == showSubscriptions && screen == tab)) {
                                            stateHolder.SaveableStateProvider(if (subscriptions) "subscriptions" else "tab-$screen") {
                                                if (subscriptions) SubscriptionScreen(vm, onPurchase, subscriptionStartProductId) { showSubscriptions = false }
                                                else when (screen) {
                                                    0 -> HomeScreen(vm, discover, openLibrary, { subscriptionStartProductId = null; showSubscriptions = true }, askNotifications)
                                                    1 -> SearchScreen(vm, askNotifications)
                                                    2 -> LibraryScreen(vm, askNotifications, librarySection, { librarySection = it })
                                                    else -> SettingsScreen(vm) { subscriptionStartProductId = null; showSubscriptions = true }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        AnimatedVisibility(visible = showPlayer && player.candidate != null,
                            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 8 },
                            exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 8 }) {
                            PlayerOverlay(vm, askNotifications)
                        }
                        if (showPlayer && player.candidate != null) {
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
                        }
                        planForProduct(welcomeProductId)?.let { plan ->
                            SubscriptionWelcomeDialog(plan, onContinue = {
                                vm.dismissSubscriptionWelcome()
                                showSubscriptions = false
                                vm.closePlayer()
                                tab = 1
                            }, onDismiss = vm::dismissSubscriptionWelcome)
                        }
                        quotaPrompt?.let { prompt ->
                            QuotaReachedDialog(prompt, onSubscriptions = {
                                val current = planForProduct(prompt.productId)
                                subscriptionStartProductId = ir.musika.app.billing.monthlySubscriptionPlans
                                    .firstOrNull { it.level > (current?.level ?: 0) }?.productId
                                vm.dismissDownloadQuotaPrompt()
                                vm.closePlayer()
                                showSubscriptions = true
                            }, onDismiss = vm::dismissDownloadQuotaPrompt)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(player: PlayerUiState, favorite: Boolean, onFavorite: () -> Unit, onToggle: () -> Unit, onOpen: () -> Unit, onNext: () -> Unit) {
    val track = player.candidate ?: return
    Surface(shape = RoundedCornerShape(10.dp), color = SurfaceHighlight,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth().clickable(onClick = onOpen)) {
        Column {
            Row(Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TrackCover(player.coverUrl, 44.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(displayTitle(track.title), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    artistNameForDisplay(track.artist)?.let { artist ->
                        Text(artist, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                FavoriteIconButton(favorite, onFavorite)
                IconButton(onClick = onToggle, enabled = !player.isBuffering && player.preparingId == null) {
                    if (player.isBuffering || player.preparingId != null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = TextPrimary)
                    else PlaybackIcon(player.isPlaying, "پخش یا مکث", Modifier.size(28.dp), TextPrimary)
                }
                if (player.queue.size > 1) IconButton(onClick = onNext, enabled = player.preparingId == null) { Icon(Icons.Rounded.SkipNext, "آهنگ بعدی", tint = TextPrimary) }
            }
            LinearProgressIndicator(progress = { if (player.durationMs > 0) (player.positionMs.toFloat() / player.durationMs).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().height(2.dp), color = TextPrimary, trackColor = TextPrimary.copy(alpha = 0.12f))
        }
    }
}
