package ir.musika.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val freeUsed by vm.freeUsed.collectAsStateWithLifecycle(initialValue = 0)
    val premiumUntilMs by vm.premiumUntilMs.collectAsStateWithLifecycle()
    val premiumActive = (premiumUntilMs ?: 0L) > System.currentTimeMillis()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SectionHeader("تنظیمات") }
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
                                Text("موسیقی، بدون محدودیت", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("۹۰٬۰۰۰ تومان", style = MaterialTheme.typography.headlineSmall, color = Accent)
                        Text("در ماه", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Text("دانلود نامحدود در مدت اعتبار اشتراک؛ سهمیهٔ رایگان: ۵۰ آهنگ یکتا",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (premiumActive) {
                        Surface(
                            shape = CardShape,
                            color = Accent.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, Accent.copy(alpha = 0.2f)),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("اشتراک فعال است", style = MaterialTheme.typography.titleMedium, color = Accent)
                                Text("حالت آزمایشی — بدون پرداخت واقعی", style = MaterialTheme.typography.labelSmall, color = Accent.copy(alpha = 0.85f))
                                Text(
                                    "تا تاریخ " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(premiumUntilMs!!)) +
                                        " دانلود نامحدود داری؛ فایل‌های قبلی پس از پایان اشتراک حذف نمی‌شوند.",
                                    style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                                )
                            }
                        }
                        OutlinedButton(onClick = vm::deactivatePremium, Modifier.fillMaxWidth(), shape = ButtonShape) {
                            Text("پایان اشتراک آزمایشی")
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
                        Button(onClick = vm::activatePremium, Modifier.fillMaxWidth(), shape = ButtonShape) {
                            Text("فعال‌سازی اشتراک (آزمایشی — بدون پرداخت)")
                        }
                        Text("در نسخهٔ آزمایشی، اشتراک بدون اتصال به فروشگاه فعال می‌شود تا حالت کامل قابل تست باشد. پرداخت واقعی پس از اتصال فروشگاه رسمی جایگزین می‌شود.",
                            style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
    }
}
