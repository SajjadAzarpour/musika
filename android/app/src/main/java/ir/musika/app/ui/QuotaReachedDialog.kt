package ir.musika.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.musika.app.DownloadQuotaPrompt
import ir.musika.app.billing.planForProduct

@Composable
internal fun QuotaReachedDialog(prompt: DownloadQuotaPrompt, onSubscriptions: () -> Unit, onDismiss: () -> Unit) {
    val plan = planForProduct(prompt.productId)
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("سهمیهٔ دانلودت پر شد") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (plan == null) "سهمیهٔ رایگان ${persianNumber(prompt.limit)} دانلود است. با پلاس آهنگ‌های بیشتری همراهت داشته باش."
                    else "سهمیهٔ ${plan.title}: ${persianNumber(prompt.limit)} دانلود در ۳۰ روز. با طرح بالاتر، جای بیشتری برای موسیقی داری.")
                LinearProgressIndicator(progress = { ((prompt.used + prompt.reserved).toFloat() / prompt.limit).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(), color = Accent)
                if (prompt.reserved > 0) Text("${persianNumber(prompt.reserved)} دانلود در صف یا در حال انجام است؛ لغو یا ناموفق‌شدن آن‌ها سهمیه را آزاد می‌کند.",
                    style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        },
        confirmButton = { TextButton(onClick = onSubscriptions) { Text(if (plan == null) "دیدن اشتراک‌ها" else "ارتقای اشتراک") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("فعلاً نه") } })
}
