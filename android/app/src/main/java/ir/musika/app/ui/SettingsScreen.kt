package ir.musika.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val freeUsed by vm.freeUsed.collectAsStateWithLifecycle(initialValue = 0)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionHeader("تنظیمات") }
        item {
            Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("اشتراک موزیکا پلاس", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text("۹۰٬۰۰۰ تومان در ماه", style = MaterialTheme.typography.headlineSmall, color = Accent)
                    Text("دانلود نامحدود در مدت اعتبار اشتراک؛ سهمیهٔ رایگان: ۵۰ آهنگ یکتا",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(12.dp))
                    Text("سهمیهٔ رایگان مصرف‌شده: ${persianNumber(freeUsed)} از ۵۰",
                        style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(
                        progress = { (freeUsed / 50.0).toFloat() },
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = Accent, trackColor = SurfaceElevated,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = vm::premium, Modifier.fillMaxWidth(), shape = ButtonShape) {
                        Text("بررسی خرید اشتراک")
                    }
                    Text("اتصال پرداخت واقعی در این نسخه فعال نیست؛ با اتصال فروشگاه رسمی فعال می‌شود.",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }
        item {
            Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("منابع جستجو", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "منابع زنده فقط پس از آزمون و تأیید هر منبع فعال می‌شوند. فهرست ۲۰ نامزد فعلی:",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    val sources = vm.sources
                    if (sources.isEmpty()) {
                        Text("فهرست منابع در دسترس نیست.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    } else {
                        sources.forEach { source ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(source.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text(if (source.enabled) "فعال" else "خاموش",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (source.enabled) Accent else TextSecondary)
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("حریم خصوصی و داده‌ها", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "کتابخانه، علاقه‌مندی‌ها و فایل‌های دانلودشده فقط روی گوشی تو ذخیره می‌شوند. حذف برنامه، این داده‌ها را پاک می‌کند. " +
                            "وقتی منابع زنده فعال شوند، درخواست جستجو مستقیم به سایت منبع می‌رود؛ این برنامه سرور واسط و تحلیل‌گر ندارد.",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                    )
                }
            }
        }
        item {
            Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("درباره", style = MaterialTheme.typography.titleMedium)
                    Text("موزیکا ${ir.musika.app.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                    Text("آهنگ‌های «نمونهٔ محلی» صداهای کوتاه ساخته‌شده برای همین بسته‌اند و آهنگ تجاری نیستند.",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }
    }
}
