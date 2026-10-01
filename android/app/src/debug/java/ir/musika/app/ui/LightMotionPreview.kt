package ir.musika.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.musika.app.storage.DownloadEntity

/** Interactive presentation preview; no database, download, payment or audio access. */
@Preview(name = "Light motion", widthDp = 360, heightDp = 740)
@Composable
fun LightMotionPreview() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MusikaTheme {
            LightMotionHost {
                var favorite by remember { mutableStateOf(false) }
                var completed by remember { mutableStateOf(false) }
                var lyrics by remember { mutableStateOf(false) }
                Surface(Modifier.fillMaxSize(), color = Background) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        Text(if (LocalDecorationBudget.current.enabled) "افکت فعال" else "افکت متوقف",
                            style = MaterialTheme.typography.labelSmall)
                        SearchDiscoveryHero(lyrics)
                        TextButton(onClick = { lyrics = !lyrics }) { Text("تغییر حالت جستجو") }
                        SubscriptionHomeCard(null, {})
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("علاقه‌مندی", Modifier.weight(1f))
                            FavoriteIconButton(favorite, { favorite = !favorite })
                        }
                        DownloadProgressDetails(DownloadEntity("preview", "preview", if (completed) "COMPLETED" else "RUNNING",
                            reserveFreeSlot = false, downloadedBytes = if (completed) 1000 else 740, totalBytes = 1000))
                        TextButton(onClick = { completed = !completed }) { Text("تغییر وضعیت دانلود") }
                    }
                }
            }
        }
    }
}
