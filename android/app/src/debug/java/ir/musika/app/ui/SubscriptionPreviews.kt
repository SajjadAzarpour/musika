package ir.musika.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.musika.app.billing.monthlySubscriptionPlans

/** Presentation previews only; these never modify billing or grant application access. */
@Preview(name = "Subscription price layout", widthDp = 320, heightDp = 580, fontScale = 1.5f)
@Composable
fun SubscriptionPriceLayoutPreview() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MusikaTheme {
            Surface(Modifier.fillMaxSize(), color = Background) {
                SubscriptionScreenContent(monthlySubscriptionPlans.associate { it.productId to "۱٬۲۳۴٬۵۶۷ ریال" },
                    false, false, "", true, null, 1, 0, 1, { _, _ -> }, {}, {})
            }
        }
    }
}

@Preview(name = "Subscription active", widthDp = 360, heightDp = 740)
@Composable
fun ActiveSubscriptionPreview() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MusikaTheme {
            Surface(Modifier.fillMaxSize(), color = Background) {
                SubscriptionScreenContent(emptyMap(), false, false, "", true,
                    monthlySubscriptionPlans[2], 42, 2, 4, { _, _ -> }, {}, {})
            }
        }
    }
}

@Preview(name = "Subscription welcome", widthDp = 360, heightDp = 740)
@Composable
fun SubscriptionWelcomePreview() {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MusikaTheme {
            Surface(Modifier.fillMaxSize(), color = Background) {
                Column(Modifier.padding(16.dp)) { SubscriptionHomeCard(monthlySubscriptionPlans[2], {}) }
                SubscriptionWelcomeDialog(monthlySubscriptionPlans[2], {}, {})
            }
        }
    }
}
