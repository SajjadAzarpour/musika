package ir.musika.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.musika.app.SearchOutcome
import ir.musika.app.storage.RecentSearch
import ir.musika.engine.TrackCandidate

@Composable
internal fun SearchComposer(query: String, lyricsMode: Boolean, onQuery: (String) -> Unit,
                            onMode: (Boolean) -> Unit, onSearch: () -> Unit, fieldFocus: FocusRequester) {
    var focused by remember { mutableStateOf(false) }
    val outline by animateColorAsState(if (focused) Accent else Color.White, tween(160), label = "search-focus")
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clip(ButtonShape).background(SurfaceElevated).selectableGroup().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(false, true).forEach { lyrics ->
                val selected = lyrics == lyricsMode
                val color by animateColorAsState(if (selected) Accent else Color.Transparent, tween(170), label = "search-mode-color")
                val contentColor by animateColorAsState(if (selected) OnAccent else TextSecondary, tween(170), label = "search-mode-text")
                Row(Modifier.weight(1f).clip(ButtonShape).background(color)
                    .selectable(selected, role = Role.Tab, onClick = { onMode(lyrics) }).heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(if (lyrics) Icons.Rounded.FormatQuote else Icons.Rounded.MusicNote, null, tint = contentColor, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (lyrics) "با متن آهنگ" else "آهنگ و خواننده", color = contentColor,
                        style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Surface(shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(2.dp, outline)) {
            Row(Modifier.fillMaxWidth().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(query, onQuery, modifier = Modifier.weight(1f).focusRequester(fieldFocus).onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = if (lyricsMode) "متن آهنگ برای جستجو" else "نام آهنگ یا خواننده برای جستجو" },
                    placeholder = { Text(if (lyricsMode) "کلماتی که یادت مونده…" else "نام آهنگ یا خواننده…", style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(if (lyricsMode) Icons.Rounded.FormatQuote else Icons.Rounded.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, "پاک‌کردن عبارت جستجو", modifier = Modifier.size(20.dp)) } },
                    singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) onSearch() }),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedTextColor = Color.Black, unfocusedTextColor = Color.Black,
                        focusedLeadingIconColor = Color.DarkGray, unfocusedLeadingIconColor = Color.DarkGray,
                        focusedTrailingIconColor = Color.DarkGray, unfocusedTrailingIconColor = Color.DarkGray,
                        focusedPlaceholderColor = Color.DarkGray, unfocusedPlaceholderColor = Color.DarkGray,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = AccentDeep))
                FilledIconButton(onClick = onSearch, enabled = query.isNotBlank(), modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Accent, contentColor = OnAccent,
                        disabledContainerColor = Color(0xFFE8E8E8), disabledContentColor = Color(0xFF9A9A9A))) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "جستجوی ${if (lyricsMode) "متن آهنگ" else "آهنگ یا خواننده"}")
                }
            }
        }
        Crossfade(lyricsMode, animationSpec = tween(160), label = "search-guidance") { lyrics ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.TipsAndUpdates, null, tint = Accent, modifier = Modifier.size(15.dp))
                Text(if (lyrics) "چند کلمهٔ پشت‌سرهم از متن آهنگ بنویس." else "اسم آهنگ یا خواننده را بنویس و دکمهٔ سبز را بزن.",
                    color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** A short entrance only: the artwork stays still after the transition. */
@Composable
internal fun SearchDiscoveryHero(lyricsMode: Boolean) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val entrance by animateFloatAsState(if (appeared) 1f else 0f, tween(280), label = "search-hero-entrance")
    Surface(shape = RoundedCornerShape(20.dp), color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = entrance; translationY = (1f - entrance) * 12.dp.toPx() }) {
        Crossfade(lyricsMode, animationSpec = tween(180), label = "search-hero-mode") { lyrics ->
            Row(Modifier.background(Brush.linearGradient(listOf(Color(0xFF1D5338), Color(0xFF17352C), SurfaceColor))).padding(20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (lyrics) "از خاطره تا آهنگ" else "پیدا کن. پلی کن.", color = Accent, style = MaterialTheme.typography.labelMedium)
                    Text(if (lyrics) "اسمش یادت نیست؟\nبا متن پیداش کن" else "آهنگ بعدی‌ات\nاینجاست", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(if (lyrics) "همان کلماتی را بنویس که از آهنگ در ذهنت مانده." else "از آهنگ‌های آشنا تا حال‌وهوای تازه؛ با یک جستجو شروع کن.",
                        color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.size(76.dp).rotate(-12f).background(Color.Black.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
                    if (lyrics) Icon(Icons.Rounded.FormatQuote, null, tint = Accent, modifier = Modifier.size(46.dp))
                    else Canvas(Modifier.size(66.dp)) {
                        val center = Offset(size.width / 2, size.height / 2)
                        drawCircle(Color.White.copy(alpha = 0.14f), radius = size.minDimension * 0.46f, style = Stroke(1.dp.toPx()))
                        drawCircle(Color.White.copy(alpha = 0.1f), radius = size.minDimension * 0.33f, style = Stroke(1.dp.toPx()))
                        drawCircle(Accent, radius = size.minDimension * 0.16f)
                        drawCircle(OnAccent, radius = size.minDimension * 0.045f)
                        listOf(0.22f, 0.43f, 0.62f, 0.35f, 0.52f).forEachIndexed { i, height ->
                            val x = center.x - 16.dp.toPx() + i * 8.dp.toPx()
                            val y = size.height * height * 0.35f
                            drawLine(Accent.copy(alpha = 0.85f), Offset(x, center.y - y), Offset(x, center.y + y), 3.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchHistoryChip(entry: RecentSearch, onSearch: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = ButtonShape, color = SurfaceElevated, border = BorderStroke(1.dp, Border)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.widthIn(max = 220.dp).clickable(onClick = onSearch).heightIn(min = 48.dp).padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (entry.lyrics) Icons.Rounded.FormatQuote else Icons.Rounded.History,
                    if (entry.lyrics) "جستجو با متن آهنگ" else "جستجو با نام آهنگ یا خواننده", tint = TextSecondary, modifier = Modifier.size(18.dp))
                Text(entry.query, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, "حذف «${entry.query}» از جستجوهای اخیر", tint = TextMuted, modifier = Modifier.size(16.dp)) }
        }
    }
}

@Composable
internal fun SearchArtistTile(name: String, color: Color, onSearch: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, tween(110), label = "search-artist-press")
    Column(Modifier.width(104.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(CardShape)
        .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onSearch).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(72.dp).background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.35f))), CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            Text(name.take(1), color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Box(Modifier.align(Alignment.BottomEnd).size(24.dp).background(SurfaceElevated, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, tint = Accent, modifier = Modifier.size(15.dp))
            }
        }
        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SearchDiscoveryTiles(onSearch: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        discoverCategories.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { category ->
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(110), label = "search-category-press")
                    Surface(onClick = { onSearch(category.query) }, interactionSource = interaction,
                        modifier = Modifier.weight(1f).graphicsLayer { scaleX = scale; scaleY = scale }, shape = RoundedCornerShape(16.dp), color = Color.Transparent) {
                        Box(Modifier.heightIn(min = 122.dp).background(Brush.linearGradient(listOf(category.color, category.color.copy(alpha = 0.48f))))) {
                            Box(Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = 16.dp).rotate(-14f).size(70.dp)
                                .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                Icon(category.icon, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(34.dp))
                            }
                            Column(Modifier.padding(16.dp).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(category.title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(if (category.query == category.title) "جستجوی آهنگ‌ها" else category.query, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchStatusCard(outcome: SearchOutcome, count: Int, onCancel: () -> Unit, onRetry: () -> Unit) {
    val running = outcome == SearchOutcome.SEARCHING
    Surface(shape = CardShape, color = AccentDeep.copy(alpha = 0.55f), border = BorderStroke(1.dp, Accent.copy(alpha = 0.16f))) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (running) CircularProgressIndicator(Modifier.size(24.dp), color = Accent, strokeWidth = 2.dp)
            else Icon(if (outcome == SearchOutcome.FAILED) Icons.Rounded.WifiOff else Icons.Rounded.PauseCircleOutline, null, tint = Warning)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(when (outcome) { SearchOutcome.SEARCHING -> if (count > 0) "${persianNumber(count)} آهنگ پیدا شد" else "داریم آهنگت را پیدا می‌کنیم…";
                    SearchOutcome.FAILED -> "جستجو کامل نشد"; else -> "جستجو متوقف شد" }, style = MaterialTheme.typography.titleSmall)
                Text(if (running) if (count > 0) "هنوز داریم می‌گردیم؛ همین حالا هم می‌توانی پخش کنی." else "نتیجه‌ها به‌تدریج اینجا ظاهر می‌شوند."
                    else "آهنگ‌های پیدا‌شده در دسترس‌اند.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            TextButton(onClick = if (running) onCancel else onRetry) { Text(if (running) "توقف" else "دوباره", color = TextPrimary) }
        }
    }
}

@Composable
internal fun SearchEmptyPanel(title: String, message: String, icon: ImageVector, actionLabel: String, onAction: () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = SurfaceColor, border = BorderStroke(1.dp, Border)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(66.dp).background(AccentDeep, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Accent, modifier = Modifier.size(30.dp))
            }
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(message, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            OutlinedButton(onClick = onAction, shape = ButtonShape) { Text(actionLabel) }
        }
    }
}

@Composable
internal fun SearchTopResult(track: TrackCandidate, favorite: Boolean, current: Boolean, loading: Boolean,
                             onPlay: () -> Unit, onFavorite: () -> Unit, onMore: () -> Unit, footer: @Composable () -> Unit) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val entrance by animateFloatAsState(if (appeared) 1f else 0f, tween(220), label = "search-top-result")
    Surface(shape = RoundedCornerShape(20.dp), color = Color.Transparent, border = BorderStroke(1.dp, Accent.copy(alpha = 0.25f)),
        modifier = Modifier.graphicsLayer { alpha = entrance; scaleX = 0.98f + entrance * 0.02f; scaleY = scaleX }) {
        Column(Modifier.background(Brush.linearGradient(listOf(AccentDeep, Color(0xFF20372B), SurfaceElevated))).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Accent, modifier = Modifier.size(16.dp))
                Text("شروع با این آهنگ", Modifier.padding(start = 6.dp), color = Accent, style = MaterialTheme.typography.labelMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TrackCover(track.coverUrl, 80.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(displayTitle(track.title), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(track.artist.ifBlank { "هنرمند نامشخص" }, color = TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onPlay, enabled = !loading, modifier = Modifier.weight(1f), shape = ButtonShape, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                    if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = OnAccent, strokeWidth = 2.dp)
                    else Icon(if (current) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(22.dp))
                    Text(if (loading) "آماده‌سازی…" else if (current) "پخش‌کننده" else "پخش آهنگ", Modifier.weight(1f).padding(start = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                FavoriteIconButton(favorite, onFavorite)
                IconButton(onClick = onMore) { Icon(Icons.Rounded.MoreVert, "گزینه‌های آهنگ", tint = TextPrimary) }
            }
            footer()
        }
    }
}
