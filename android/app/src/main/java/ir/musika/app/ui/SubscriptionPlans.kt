package ir.musika.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ir.musika.app.billing.monthlySubscriptionPlans

@Composable
fun MonthlySubscriptionPlans() {
    var selectedProductId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedPlan = monthlySubscriptionPlans.firstOrNull { it.productId == selectedProductId }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("اشتراک‌های ماهانه", style = MaterialTheme.typography.titleMedium)
        Text("چهار طرح، هر کدام با اعتبار ۳۰ روز", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            monthlySubscriptionPlans.forEach { plan ->
                val selected = selectedProductId == plan.productId
                val outline by animateColorAsState(if (selected) Accent else Border, tween(160), label = "plan-outline")
                val background by animateColorAsState(if (selected) AccentDeep else SurfaceElevated, tween(160), label = "plan-background")
                Surface(
                    modifier = Modifier.fillMaxWidth().selectable(
                        selected = selected, role = Role.RadioButton,
                        onClick = { selectedProductId = plan.productId },
                    ),
                    shape = ButtonShape,
                    color = background,
                    border = BorderStroke(1.dp, outline),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(38.dp).background(Accent.copy(alpha = 0.1f), CircleShape),
                            contentAlignment = Alignment.Center) {
                            Text(persianNumber(plan.level), color = Accent, style = MaterialTheme.typography.titleMedium)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(plan.title, style = MaterialTheme.typography.titleMedium)
                            Text("اشتراک ماهانه · ۳۰ روز", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        RadioButton(selected = selected, onClick = null)
                    }
                }
            }
        }
        Surface(shape = ButtonShape, color = SurfaceElevated) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(selectedPlan?.let { "طرح انتخاب‌شده: ${it.title}" } ?: "یک طرح را انتخاب کن",
                    style = MaterialTheme.typography.titleMedium)
                Text("قیمت و امکانات هر طرح به‌زودی اعلام می‌شود.",
                    style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth(), shape = ButtonShape) {
            Text("خرید اشتراک به‌زودی")
        }
    }
}
