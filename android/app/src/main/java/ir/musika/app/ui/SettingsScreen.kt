package ir.musika.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.BuildConfig

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val freeUsed by vm.freeUsed.collectAsStateWithLifecycle(initialValue = 0)
    val premiumActive by vm.premiumActive.collectAsStateWithLifecycle()
    val billingBusy by vm.billingBusy.collectAsStateWithLifecycle()
    val billingMessage by vm.billingMessage.collectAsStateWithLifecycle()
    val recent by vm.recentTracks.collectAsStateWithLifecycle()
    val searches by vm.recentSearches.collectAsStateWithLifecycle()
    var clearing by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SectionHeader("اشتراک و دانلود") }
        item {
            Card(
                shape = CardShape,
                border = BorderStroke(1.dp, Border.copy(alpha = 0.58f)),
                colors = CardDefaults.cardColors(containerColor = SurfaceColor),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.fillMaxWidth().clip(CardShape)
                            .background(Brush.linearGradient(listOf(SurfaceElevated, AccentDeep)))
                            .padding(16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(52.dp).background(Accent.copy(alpha = 0.13f), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Star, null, tint = Accent, modifier = Modifier.size(27.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("موزیکا پلاس", style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                    MonthlySubscriptionPlans()
                    HorizontalDivider(color = Border)
                    if (premiumActive) {
                        Surface(
                            shape = CardShape,
                            color = Accent.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Accent.copy(alpha = 0.2f)),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("اشتراک فعال است", style = MaterialTheme.typography.titleMedium, color = Accent)
                                Text("تأییدشده توسط کافه‌بازار", style = MaterialTheme.typography.labelSmall, color = Accent.copy(alpha = 0.85f))
                                Text(
                                    "دانلود نامحدود · فایل‌ها پس از پایان اشتراک باقی می‌مانند.",
                                    style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                                )
                            }
                        }
                    } else {
                        val progress by animateFloatAsState(
                            targetValue = (freeUsed / 50f).coerceIn(0f, 1f),
                            animationSpec = tween(260),
                            label = "settings-download-progress",
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("سهمیهٔ رایگان", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Text("${persianNumber(freeUsed)} از ۵۰", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = Accent, trackColor = SurfaceElevated,
                        )
                    }
                    OutlinedButton(onClick = { vm.refreshSubscription(showMessage = true) },
                        modifier = Modifier.fillMaxWidth(), shape = ButtonShape,
                        enabled = vm.billingConfigured && !billingBusy) {
                        Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (billingBusy) "در حال بررسی…" else "بازیابی اشتراک")
                    }
                    if (billingMessage.isNotBlank()) {
                        Text(billingMessage, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
        item {
            Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("سابقهٔ تو", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { clearing = "listening" }, enabled = recent.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.History, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("شنیدن · ${persianNumber(recent.size)}", Modifier.weight(1f))
                        Icon(Icons.Rounded.DeleteOutline, "پاک‌کردن سابقهٔ شنیدن", tint = TextSecondary)
                    }
                    TextButton(onClick = { clearing = "search" }, enabled = searches.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("جستجو · ${persianNumber(searches.size)}", Modifier.weight(1f))
                        Icon(Icons.Rounded.DeleteOutline, "پاک‌کردن جستجوهای اخیر", tint = TextSecondary)
                    }
                }
            }
        }
        item { Text("Musika · ${BuildConfig.VERSION_NAME}", color = TextMuted, style = MaterialTheme.typography.labelSmall) }
    }
    if (clearing != null) AlertDialog(onDismissRequest = { clearing = null },
        title = { Text("پاک‌کردن سابقه؟") }, text = { Text("فقط سابقهٔ انتخاب‌شده پاک می‌شود. علاقه‌مندی، پلی‌لیست‌ها و دانلودها باقی می‌مانند.") },
        confirmButton = { TextButton(onClick = { if (clearing == "listening") vm.clearListeningHistory() else vm.clearSearchHistory(); clearing = null }) { Text("پاک‌کردن", color = Danger) } },
        dismissButton = { TextButton(onClick = { clearing = null }) { Text("انصراف") } })
}
