package ir.musika.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.R
import ir.musika.app.artistNameForDisplay
import ir.musika.app.storage.DownloadEntity
import ir.musika.engine.SearchResultGrouping
import ir.musika.engine.PersianText
import ir.musika.engine.TrackCandidate

@Composable
fun MusicTrackRow(track: TrackCandidate, onPlay: () -> Unit, onMore: (() -> Unit)? = null,
                  isCurrent: Boolean = false, isLoading: Boolean = false, downloaded: Boolean = false,
                  favorite: Boolean = false, onFavorite: (() -> Unit)? = null) {
    val artist = artistNameForDisplay(track.artist)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
        .background(if (downloaded) Accent.copy(alpha = 0.06f) else Color.Transparent)
        .clickable(onClick = onPlay).padding(horizontal = if (downloaded) 6.dp else 0.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TrackCover(track.coverUrl, 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(displayTitle(track.title), color = if (isCurrent) Accent else TextPrimary,
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (downloaded || artist != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (downloaded) {
                        Icon(Icons.Rounded.DownloadForOffline, "دانلودشده", tint = Accent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    artist?.let { name ->
                        Text(name, style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (isLoading) CircularProgressIndicator(Modifier.padding(10.dp).size(20.dp), strokeWidth = 2.dp, color = Accent)
        else if (isCurrent) Icon(Icons.Rounded.GraphicEq, "آهنگ فعلی", tint = Accent, modifier = Modifier.padding(10.dp).size(20.dp))
        if (onFavorite != null) FavoriteIconButton(favorite, onFavorite)
        if (onMore != null) IconButton(onClick = onMore) { Icon(Icons.Rounded.MoreVert, "گزینه‌های ${displayTitle(track.title)}", tint = TextSecondary) }
    }
}

data class DiscoverCategory(
    val title: String,
    val color: Color,
    val icon: ImageVector,
    val imageRes: Int,
    val searchQueries: List<String>,
) {
    init {
        val normalizedQueries = searchQueries.map(PersianText::normalize)
        require(searchQueries.size == 30 && normalizedQueries.distinct().size == 30)
        require(normalizedQueries.all { query -> query.isNotBlank() && PersianText.tokens(query).size <= 4 })
    }
}

/** Three compact searches per singer/topic keep the site search focused. */
private fun moodQueries(topics: List<String>): List<String> = topics.flatMap { topic ->
    listOf(topic, "آهنگ $topic", "موزیک $topic")
}

private fun remixQueries(artists: List<String>): List<String> = artists.flatMap { artist ->
    listOf("ریمیکس $artist", "ریمیکس شاد $artist", "ریمیکس جدید $artist")
}

val discoverCategories = listOf(
    DiscoverCategory("پاپ ایرانی", Color(0xFFB12C6B), Icons.Rounded.Mic, R.drawable.mood_pop_iranian,
        moodQueries(listOf("محسن یگانه", "بهنام بانی", "ماکان بند", "علی یاسینی", "اشوان", "حامیم", "بابک جهانبخش", "مهدی احمدوند", "آرون افشار", "گرشا رضایی"))),
    DiscoverCategory("خاطره‌بازی", Color(0xFF7355B6), Icons.Rounded.Album, R.drawable.mood_nostalgia,
        moodQueries(listOf("معین", "داریوش", "ابی", "گوگوش", "هایده", "مهستی", "فریدون فروغی", "فرهاد", "ویگن", "حبیب"))),
    DiscoverCategory("آرام و عاشقانه", Color(0xFF176C74), Icons.Rounded.Favorite, R.drawable.mood_romantic,
        moodQueries(listOf("رضا بهرام", "احسان خواجه‌امیری", "روزبه بمانی", "محمد علیزاده", "حمید هیراد", "راغب", "مسیح و آرش", "شهاب رمضان", "علیرضا طلیسچی", "حامیم"))),
    DiscoverCategory("ریمیکس", Color(0xFFC65A19), Icons.Rounded.Headphones, R.drawable.mood_remix,
        remixQueries(listOf("محسن یگانه", "ماکان بند", "بهنام بانی", "شادمهر", "علی یاسینی", "اشوان", "حامیم", "سینا درخشنده", "مهدی احمدوند", "ابی"))),
    DiscoverCategory("بی‌کلام", Color(0xFF54826A), Icons.Rounded.GraphicEq, R.drawable.mood_instrumental,
        moodQueries(listOf("بیژن مرتضوی", "انوشیروان روحانی", "ناصر چشم‌آذر", "مجید انتظامی", "فریدون شهبازیان", "فرهاد فخرالدینی", "همایون خرم", "پرویز یاحقی", "احمد پژمان", "کیهان کلهر"))),
    DiscoverCategory("موسیقی سنتی", Color(0xFF9C6B21), Icons.Rounded.MusicNote, R.drawable.mood_traditional,
        moodQueries(listOf("محمدرضا شجریان", "همایون شجریان", "شهرام ناظری", "علیرضا قربانی", "سالار عقیلی", "کیهان کلهر", "حسین علیزاده", "پرویز مشکاتیان", "عبدالوهاب شهیدی", "محمدرضا لطفی"))),
    DiscoverCategory("محلی ایرانی", Color(0xFF408080), Icons.Rounded.Explore, R.drawable.mood_local,
        moodQueries(listOf("ناصر رزازی", "حسین صفامنش", "مظهر خالقی", "حسن زیرک", "عثمان هورامی", "رحیم شهریاری", "علی پرمهر", "امید جهان", "محمود جهان", "علی تکتا"))),
    DiscoverCategory("رپ فارسی", Color(0xFF345995), Icons.Rounded.GraphicEq, R.drawable.mood_rap,
        moodQueries(listOf("حصین", "سورنا", "بهزاد لیتو", "فدایی", "سینا ساعی", "پوتک", "شایع", "هیچکس", "عرفان", "بهرام"))),
    DiscoverCategory("شاد و پرانرژی", Color(0xFFB55834), Icons.Rounded.Bolt, R.drawable.mood_party,
        moodQueries(listOf("بهنام بانی", "شهرام شب‌پره", "سینا درخشنده", "مهدی جهانی", "ایوان بند", "آرون افشار", "پازل بند", "محسن ابراهیم‌زاده", "فرزاد فرزین", "ساسی"))),
    DiscoverCategory("غمگین و دلتنگ", Color(0xFF5C527A), Icons.Rounded.Cloud, R.drawable.mood_romantic,
        moodQueries(listOf("محسن چاوشی", "شادمهر عقیلی", "علی یاسینی", "رضا بهرام", "احسان خواجه‌امیری", "روزبه بمانی", "مهدی احمدوند", "حامیم", "محسن یگانه", "داریوش"))),
    DiscoverCategory("شب و جاده", Color(0xFF27425F), Icons.Rounded.Nightlight, R.drawable.mood_nostalgia,
        moodQueries(listOf("ابی", "داریوش", "سیاوش قمیشی", "فرهاد", "فرزاد فرزین", "رضا صادقی", "محسن چاوشی", "شادمهر عقیلی", "بنیامین بهادری", "محمد اصفهانی"))),
    DiscoverCategory("فیلم و سریال", Color(0xFF66503B), Icons.Rounded.LocalMovies, R.drawable.mood_traditional,
        moodQueries(listOf("مجید انتظامی", "ناصر چشم‌آذر", "فریدون شهبازیان", "بابک بیات", "فرهاد فخرالدینی", "همایون خرم", "انوشیروان روحانی", "احمد پژمان", "لوریس چکناواریان", "پرویز یاحقی"))),
    DiscoverCategory("دههٔ ۸۰ و ۹۰", Color(0xFF71505F), Icons.Rounded.AutoAwesome, R.drawable.mood_nostalgia,
        moodQueries(listOf("شادمهر عقیلی", "بنیامین بهادری", "احسان خواجه‌امیری", "محسن یگانه", "رضا صادقی", "فرزاد فرزین", "مهدی احمدوند", "بابک جهانبخش", "علی لهراسبی", "محسن چاوشی"))),
    DiscoverCategory("بندری و رقص", Color(0xFF9E4D32), Icons.Rounded.Celebration, R.drawable.mood_party,
        moodQueries(listOf("امید جهان", "شهرام شب‌پره", "اندی", "منصور", "لیلا فروهر", "ساسی", "عارف", "محمود جهان", "حسن شمایلی", "رضا نظری"))),
    DiscoverCategory("موسیقی کردی", Color(0xFF416254), Icons.Rounded.Explore, R.drawable.mood_local,
        moodQueries(listOf("ناصر رزازی", "حسین صفامنش", "مظهر خالقی", "حسن زیرک", "عثمان هورامی", "علی‌اصغر کردستانی", "شهرام ناظری", "کامکارها", "جمال رضایی", "علی اکبری"))),
)

@Composable
internal fun DiscoverMoodCard(category: DiscoverCategory, onSearch: (String) -> Unit, modifier: Modifier = Modifier,
                              height: androidx.compose.ui.unit.Dp = 112.dp) {
    var previousQuery by remember(category.title) { mutableStateOf<String?>(null) }
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            val options = category.searchQueries.filterNot { it == previousQuery }
            val query = options.random()
            previousQuery = query
            onSearch(query)
        },
        interactionSource = interaction,
        modifier = modifier.height(height).then(pressMotion(interaction)),
        shape = RoundedCornerShape(16.dp),
        color = category.color,
    ) {
        Box(Modifier.fillMaxSize()) {
            Image(painterResource(category.imageRes), contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
                Color.Black.copy(alpha = 0.08f), category.color.copy(alpha = 0.22f), Color.Black.copy(alpha = 0.76f)
            ))))
            Box(Modifier.align(Alignment.TopStart).padding(10.dp).size(32.dp)
                .background(Color.Black.copy(alpha = 0.24f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(category.icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Text(category.title, Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 10.dp),
                color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun DiscoverGrid(onSearch: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        discoverCategories.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { category ->
                    val interaction = remember { MutableInteractionSource() }
                    DiscoverMoodCard(category, onSearch, Modifier.weight(1f), 112.dp)
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f).height(112.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionsSheet(vm: MainViewModel, track: TrackCandidate, askNotifications: () -> Unit,
                     initialPlaylistMode: Boolean = false, showQuickActions: Boolean = true, onDismiss: () -> Unit) {
    val saved by vm.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
    val offline by vm.availableDownloads.collectAsStateWithLifecycle()
    val albums by vm.collections.collectAsStateWithLifecycle(initialValue = emptyList())
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val preparing by vm.preparingDownloads.collectAsStateWithLifecycle()
    val entity = offline.firstOrNull { it.id == track.provisionalId }
        ?: offline.firstOrNull { SearchResultGrouping.sameResult(it.candidate(), track) }
        ?: saved.firstOrNull { it.id == track.provisionalId }
        ?: saved.firstOrNull { SearchResultGrouping.sameResult(it.candidate(), track) }
    val job = jobs.firstOrNull { it.trackId == (entity?.id ?: track.provisionalId) }
    val pending = preparing.values.any { SearchResultGrouping.sameResult(it, track) }
    val busy = pending || job?.state in setOf("QUEUED", "RUNNING")
    val downloaded = entity != null && offline.any { it.id == entity.id }
    var playlistMode by remember(track.provisionalId, initialPlaylistMode) { mutableStateOf(initialPlaylistMode) }
    var newTitle by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceColor, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            item {
                Row(Modifier.padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TrackCover(track.coverUrl ?: entity?.coverUrl, 64.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(displayTitle(track.title), style = MaterialTheme.typography.titleMedium, maxLines = 2)
                        artistNameForDisplay(track.artist)?.let { artist ->
                            Text(artist, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
                HorizontalDivider(color = Border)
            }
            if (playlistMode) {
                item {
                    Text("افزودن به پلی‌لیست", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 18.dp))
                    OutlinedTextField(newTitle, { newTitle = it.take(80) }, label = { Text("نام پلی‌لیست جدید") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { vm.newAlbumWithTrack(newTitle, entity?.candidate() ?: track); onDismiss() }, enabled = newTitle.isNotBlank()) { Text("ساختن و افزودن آهنگ") }
                }
                items(albums.size, key = { albums[it].id }) { i ->
                    SheetAction(Icons.AutoMirrored.Rounded.PlaylistPlay, albums[i].title) { vm.addToAlbum(albums[i].id, entity?.candidate() ?: track); onDismiss() }
                }
            } else {
                item { SheetAction(if (entity?.favorite == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (entity?.favorite == true) "برداشتن از علاقه‌مندی" else "افزودن به علاقه‌مندی") { vm.favorite(entity?.candidate() ?: track); onDismiss() } }
                if (showQuickActions) item { SheetAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "افزودن به پلی‌لیست") { playlistMode = true } }
                item { SheetAction(Icons.Rounded.QueuePlayNext, "پخش بعد از آهنگ فعلی") { vm.enqueue(track, playNext = true); onDismiss() } }
                item { SheetAction(Icons.AutoMirrored.Rounded.QueueMusic, "افزودن به صف پخش") { vm.enqueue(track); onDismiss() } }
                if (showQuickActions) item {
                    SheetAction(if (downloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                        if (downloaded) "دانلودشده" else if (busy) "دانلود در جریان است" else "دانلود آهنگ", enabled = !downloaded && !busy) {
                        askNotifications()
                        if (job?.state in setOf("FAILED", "INTERRUPTED", "CANCELLED")) vm.retryDownload(job!!) else vm.download(track)
                    }
                    if (busy || job?.state in setOf("FAILED", "INTERRUPTED", "CANCELLED")) DownloadProgressDetails(job, pending)
                }
                if (downloaded) item { SheetAction(Icons.Rounded.Share, "اشتراک فایل آهنگ") { entity?.let(vm::share); onDismiss() } }
            }
        }
    }
}

@Composable
internal fun SongQuickActions(vm: MainViewModel, track: TrackCandidate, job: DownloadEntity?, pending: Boolean,
                              downloaded: Boolean, askNotifications: () -> Unit, onAddToPlaylist: () -> Unit) {
    val busy = pending || job?.state in setOf("QUEUED", "RUNNING")
    val retry = job?.state in setOf("FAILED", "INTERRUPTED", "CANCELLED")
    Column {
        if (!downloaded && (busy || retry)) DownloadProgressDetails(job, pending)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                askNotifications()
                if (retry) vm.retryDownload(job!!) else vm.download(track)
            }, enabled = !downloaded && !busy,
                modifier = Modifier.semantics { if (busy) contentDescription = "دانلود در جریان است" }) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Accent)
                else Icon(when { downloaded -> Icons.Rounded.DownloadDone; retry -> Icons.Rounded.Refresh; else -> Icons.Rounded.Download },
                    when { downloaded -> "دانلودشده"; retry -> "تلاش دوباره برای دانلود"; else -> "دانلود آهنگ" },
                    tint = if (downloaded) Accent else TextSecondary)
            }
            IconButton(onClick = onAddToPlaylist) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, "افزودن به پلی‌لیست", tint = TextSecondary)
            }
        }
    }
}

@Composable
fun SheetAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (enabled) TextPrimary else TextMuted)
        Spacer(Modifier.width(16.dp))
        Text(label, color = if (enabled) TextPrimary else TextMuted, style = MaterialTheme.typography.bodyMedium)
    }
}
