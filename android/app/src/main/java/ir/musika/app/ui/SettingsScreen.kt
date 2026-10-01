package ir.musika.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.BuildConfig
import ir.musika.app.billing.planForProduct

@Composable
fun SettingsScreen(vm: MainViewModel, onSubscriptions: () -> Unit) {
    val freeUsed by vm.freeUsed.collectAsStateWithLifecycle(initialValue = 0)
    val premiumActive by vm.premiumActive.collectAsStateWithLifecycle()
    val entitlement by vm.subscriptionEntitlement.collectAsStateWithLifecycle()
    val subscriptionUsed by vm.subscriptionDownloadUsed.collectAsStateWithLifecycle(initialValue = 0)
    val albums by vm.collections.collectAsStateWithLifecycle(initialValue = emptyList())
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val billingBusy by vm.billingBusy.collectAsStateWithLifecycle()
    val billingMessage by vm.billingMessage.collectAsStateWithLifecycle()
    val recent by vm.recentTracks.collectAsStateWithLifecycle()
    val searches by vm.recentSearches.collectAsStateWithLifecycle()
    val plan = if (premiumActive) planForProduct(entitlement.productId) else null
    val reserved = remember(jobs, plan) { jobs.count {
        it.state in setOf("QUEUED", "RUNNING") && if (plan != null) it.reserveSubscriptionSlot else it.reserveFreeSlot
    } }
    var clearing by remember { mutableStateOf<String?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { SubscriptionHomeCard(plan, onSubscriptions) }
        item { SubscriptionUsage(plan, if (plan != null) subscriptionUsed else freeUsed, reserved,
            albums.count { it.kind == "PERSONAL_ALBUM" }) }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("اشتراک‌ها", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconAction("دیدن طرح‌های اشتراک", Icons.Rounded.WorkspacePremium, onSubscriptions, tint = Accent)
                IconAction("بازیابی اشتراک از بازار", Icons.Rounded.Restore,
                    { vm.refreshSubscription(showMessage = true) }, enabled = vm.billingConfigured && !billingBusy,
                    busy = billingBusy)
            }
            if (billingMessage.isNotBlank()) Text(billingMessage, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        item { SectionHeader("سابقه") }
        item {
            Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                Column(Modifier.fillMaxWidth().padding(8.dp)) {
                    TextButton(onClick = { clearing = "listening" }, enabled = recent.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.History, null, modifier = Modifier.size(20.dp))
                        Text("شنیدن", Modifier.weight(1f).padding(horizontal = 12.dp))
                        Text(persianNumber(recent.size), color = TextSecondary)
                        Spacer(Modifier.width(12.dp))
                        Icon(Icons.Rounded.DeleteOutline, "پاک‌کردن سابقهٔ شنیدن", tint = TextSecondary)
                    }
                    TextButton(onClick = { clearing = "search" }, enabled = searches.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Search, null, modifier = Modifier.size(20.dp))
                        Text("جستجو", Modifier.weight(1f).padding(horizontal = 12.dp))
                        Text(persianNumber(searches.size), color = TextSecondary)
                        Spacer(Modifier.width(12.dp))
                        Icon(Icons.Rounded.DeleteOutline, "پاک‌کردن جستجوهای اخیر", tint = TextSecondary)
                    }
                }
            }
        }
        item { Text("Musika · ${BuildConfig.VERSION_NAME}", color = TextMuted, style = MaterialTheme.typography.labelSmall) }
    }
    if (clearing != null) AlertDialog(onDismissRequest = { clearing = null },
        title = { Text(if (clearing == "listening") "پاک‌کردن سابقهٔ شنیدن؟" else "پاک‌کردن جستجوها؟") },
        text = { Text("فقط سابقه حذف می‌شود.") },
        confirmButton = { TextButton(onClick = {
            if (clearing == "listening") vm.clearListeningHistory() else vm.clearSearchHistory()
            clearing = null
        }) { Text("پاک‌کردن", color = Danger) } },
        dismissButton = { TextButton(onClick = { clearing = null }) { Text("انصراف") } })
}
