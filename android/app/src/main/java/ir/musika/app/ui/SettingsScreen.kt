package ir.musika.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
                    if (premiumActive) {
                        Text("اشتراک فعال است (حالت آزمایشی — بدون پرداخت واقعی)",
                            style = MaterialTheme.typography.titleMedium, color = Accent)
                        Text(
                            "تا تاریخ " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(premiumUntilMs!!)) +
                                " دانلود نامحدود داری؛ فایل‌های قبلی پس از پایان اشتراک حذف نمی‌شوند.",
                            style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = vm::deactivatePremium, Modifier.fillMaxWidth(), shape = ButtonShape) {
                            Text("پایان اشتراک آزمایشی")
                        }
                    } else {
                        Text("سهمیهٔ رایگان مصرف‌شده: ${persianNumber(freeUsed)} از ۵۰",
                            style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(
                            progress = { (freeUsed / 50.0).toFloat() },
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            color = Accent, trackColor = SurfaceElevated,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = vm::activatePremium, Modifier.fillMaxWidth(), shape = ButtonShape) {
                            Text("فعال‌سازی اشتراک (آزمایشی — بدون پرداخت)")
                        }
                        Text("در نسخهٔ آزمایشی، اشتراک بدون اتصال به فروشگاه فعال می‌شود تا حالت کامل قابل تست باشد. پرداخت واقعی پس از اتصال فروشگاه رسمی جایگزین می‌شود.",
                            style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
        item {
            Card(shape = CardShape, colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("حریم خصوصی و داده‌ها", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "کتابخانه، علاقه‌مندی‌ها و فایل‌های دانلودشده فقط روی گوشی تو ذخیره می‌شوند و با حذف برنامه پاک می‌شوند. " +
                            "جستجو مستقیماً از اینترنت گرفته می‌شود؛ این برنامه سرور واسط، حساب کاربری اجباری یا تحلیل‌گر ندارد.",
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
