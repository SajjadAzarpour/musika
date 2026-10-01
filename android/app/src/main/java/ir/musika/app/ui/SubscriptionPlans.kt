package ir.musika.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.musika.app.MainViewModel
import ir.musika.app.billing.SubscriptionPlan
import ir.musika.app.billing.monthlySubscriptionPlans
import ir.musika.app.billing.planForProduct
import ir.musika.app.billing.canPurchasePlan

@Composable
fun SubscriptionScreen(vm: MainViewModel, onPurchase: (String, String?) -> Unit, preferredProductId: String? = null, onBack: () -> Unit) {
    val prices by vm.subscriptionPrices.collectAsStateWithLifecycle()
    val busy by vm.billingBusy.collectAsStateWithLifecycle()
    val purchasing by vm.purchaseInProgress.collectAsStateWithLifecycle()
    val message by vm.billingMessage.collectAsStateWithLifecycle()
    val premiumActive by vm.premiumActive.collectAsStateWithLifecycle()
    val entitlement by vm.subscriptionEntitlement.collectAsStateWithLifecycle()
    val freeUsed by vm.freeUsed.collectAsStateWithLifecycle(initialValue = 0)
    val paidUsed by vm.subscriptionDownloadUsed.collectAsStateWithLifecycle(initialValue = 0)
    val albums by vm.collections.collectAsStateWithLifecycle(initialValue = emptyList())
    val jobs by vm.downloads.collectAsStateWithLifecycle(initialValue = emptyList())
    val activePlan = if (premiumActive) planForProduct(entitlement.productId) else null
    val reserved = jobs.count { it.state in setOf("QUEUED", "RUNNING") && if (activePlan != null) it.reserveSubscriptionSlot else it.reserveFreeSlot }
    LaunchedEffect(Unit) { vm.refreshSubscription() }

    SubscriptionScreenContent(prices, busy, purchasing, message, vm.billingConfigured, activePlan,
        if (activePlan != null) paidUsed else freeUsed, reserved, albums.count { it.kind == "PERSONAL_ALBUM" },
        onPurchase, { vm.refreshSubscription(showMessage = true) }, onBack, preferredProductId)
}

@Composable
internal fun SubscriptionScreenContent(
    prices: Map<String, String>, busy: Boolean, purchasing: Boolean, message: String,
    configured: Boolean, activePlan: SubscriptionPlan?, used: Int, reserved: Int, albumCount: Int,
    onPurchase: (String, String?) -> Unit, onRestore: () -> Unit, onBack: () -> Unit,
    preferredProductId: String? = null,
) {
    var selectedProductId by rememberSaveable { mutableStateOf(activePlan?.productId ?: "_30_low") }
    var showInfo by remember { mutableStateOf(false) }
    var upgradeConfirmation by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(activePlan?.productId, preferredProductId) {
        val preferred = planForProduct(preferredProductId)?.takeIf { canPurchasePlan(it, activePlan) }
        selectedProductId = preferred?.productId ?: activePlan?.productId ?: selectedProductId
        upgradeConfirmation = null
    }
    val selected = planForProduct(selectedProductId) ?: monthlySubscriptionPlans.first()
    val selectedActive = activePlan?.productId == selected.productId
    val upgrading = activePlan != null && canPurchasePlan(selected, activePlan)
    val purchaseEnabled = configured && !busy && !prices[selected.productId].isNullOrBlank() && canPurchasePlan(selected, activePlan)
    val style = subscriptionStyle(selected)
    val price = prices[selected.productId]
    val compact = LocalConfiguration.current.screenWidthDp < 360 || LocalDensity.current.fontScale > 1.25f
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).selectableGroup(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { SubscriptionHero(selected) }
            if (activePlan != null) item {
                Text(if (monthlySubscriptionPlans.any { it.level > activePlan.level }) "طرح فعال: ${activePlan.title} · می‌توانی به طرح بالاتر ارتقا بدهی."
                    else "طرح فعال: ${activePlan.title} · بالاترین طرح موزیکا",
                    color = subscriptionStyle(activePlan).color, style = MaterialTheme.typography.bodySmall)
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("طرح مناسب تو", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("ماهانه", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                    IconAction("بازیابی اشتراک از بازار", Icons.Rounded.Restore, onRestore,
                        enabled = configured && !busy, busy = busy && !purchasing)
                    IconAction("اطلاعات اشتراک", Icons.Rounded.Info, { showInfo = true })
                }
            }
            items(monthlySubscriptionPlans, key = { it.productId }) { plan ->
                SubscriptionPlanCard(plan, selectedProductId == plan.productId, activePlan?.productId == plan.productId,
                    prices[plan.productId], busy && prices.isEmpty(), !purchasing && (activePlan == null || plan.level >= activePlan.level)) { selectedProductId = plan.productId }
            }
            item { Text("سرعت جستجو به اینترنت و منابع موسیقی هم بستگی دارد.",
                color = TextMuted, style = MaterialTheme.typography.bodySmall) }
            item { SubscriptionUsage(activePlan, used, reserved, albumCount) }
            item {
                if (message.isNotBlank() && (selectedActive || !price.isNullOrBlank())) Surface(shape = CardShape, color = SurfaceElevated) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Info, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        Text(message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }
        Surface(color = SurfaceColor, shadowElevation = 0.dp, border = BorderStroke(1.dp, Border.copy(alpha = 0.55f))) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (selectedActive) "${selected.title} فعال است" else if (upgrading) "ارتقا به ${selected.title}" else "اشتراک ${selected.title}", style = MaterialTheme.typography.titleMedium)
                        Text(if (upgrading) "طرح فعلی: ${activePlan?.title}" else "کافه‌بازار", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    if (!selectedActive && !compact) Column(Modifier.widthIn(max = 160.dp), horizontalAlignment = Alignment.End) {
                        Text(price ?: "—", color = style.color, style = MaterialTheme.typography.titleMedium)
                        Text("ماهانه", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                    } else if (selectedActive) Icon(Icons.Rounded.Verified, null, tint = style.color)
                }
                if (!selectedActive && compact) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(price ?: "—", modifier = Modifier.weight(1f), color = style.color, style = MaterialTheme.typography.titleMedium)
                    Text("ماهانه", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = {
                        if (selectedActive) onBack()
                        else if (upgrading) upgradeConfirmation = requireNotNull(activePlan).productId to selected.productId
                        else onPurchase(selected.productId, null)
                    },
                    enabled = selectedActive || purchaseEnabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = ButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = style.color, contentColor = Background),
                ) {
                    if (busy && !selectedActive) {
                        CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp, color = TextSecondary)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(when {
                        selectedActive -> "ادامهٔ موسیقی"
                        purchasing -> "پرداخت…"
                        busy -> "دریافت قیمت…"
                        price.isNullOrBlank() -> "قیمت در دسترس نیست"
                        upgrading -> "ارتقا به ${selected.title}"
                        else -> "فعال‌کردن ${selected.title}"
                    })
                }
                if (!selectedActive && !busy && price.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (message.isNotBlank()) Text(message, modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        else Spacer(Modifier.weight(1f))
                        IconAction("بررسی دوبارهٔ بازار", Icons.Rounded.Refresh, onRestore, enabled = configured)
                    }
                }
            }
        }
    }
    if (showInfo) AlertDialog(onDismissRequest = { showInfo = false },
        title = { Text("اشتراک ماهانه") },
        text = { Text("سهمیهٔ دانلود بر اساس ۳۰ روز گذشته است.\n\nفایل‌ها پس از پایان اشتراک باقی می‌مانند.\n\nارتقا با خرید جداگانهٔ طرح بالاتر انجام می‌شود؛ برنامه اشتراک قبلی را لغو نمی‌کند و مصرف ۳۰ روز گذشته پاک نمی‌شود.") },
        confirmButton = { TextButton(onClick = { showInfo = false }) { Text("باشه") } })
    upgradeConfirmation?.let { (fromId, targetId) ->
        val target = planForProduct(targetId)
        if (target != null && activePlan?.productId == fromId && canPurchasePlan(target, activePlan)) {
            AlertDialog(onDismissRequest = { upgradeConfirmation = null },
                title = { Text("ارتقا به ${target.title}") },
                text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("طرح فعلی: ${activePlan.title}\nطرح جدید: ${target.title}\nقیمت ماهانه: ${prices[targetId] ?: "—"}")
                    Text("این یک خرید جداگانه است؛ هزینه و مدت باقی‌ماندهٔ طرح قبلی منتقل نمی‌شود و برنامه اشتراک قبلی را خودکار لغو نمی‌کند.",
                        style = MaterialTheme.typography.bodySmall)
                    Text("مصرف ۳۰ روز گذشته حفظ می‌شود و سقف طرح جدید اعمال خواهد شد.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } },
                confirmButton = { TextButton(onClick = {
                    upgradeConfirmation = null
                    onPurchase(targetId, fromId)
                }, enabled = configured && !busy && !prices[targetId].isNullOrBlank()) { Text("ادامه در بازار") } },
                dismissButton = { TextButton(onClick = { upgradeConfirmation = null }) { Text("انصراف") } })
        }
    }
}

@Composable
private fun SubscriptionHero(displayedPlan: SubscriptionPlan) {
    val color = subscriptionStyle(displayedPlan).color
    Surface(shape = RoundedCornerShape(26.dp), color = SurfaceColor, border = BorderStroke(1.dp, color.copy(alpha = 0.23f))) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(color.copy(alpha = 0.18f), Color.Transparent)))
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("موزیکا پلاس", color = color, style = MaterialTheme.typography.labelLarge)
                    Text("موسیقی بیشتر،\nهمیشه همراهت", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.size(76.dp).drawWithCache {
                    val glow = Brush.radialGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent))
                    onDrawBehind {
                        drawCircle(glow)
                        repeat(5) { index ->
                            drawCircle(color.copy(alpha = 0.12f + index * 0.035f), (2 + index).dp.toPx(),
                                Offset(size.width * (0.15f + index * 0.15f), size.height * (0.88f - index * 0.17f)))
                        }
                    }
                }, contentAlignment = Alignment.Center) { PlanEmblem(displayedPlan, 64.dp) }
            }
            Text("دانلود بیشتر، آرشیو بزرگ‌تر و جستجوی سریع‌تر.",
                style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
internal fun SubscriptionUsage(plan: SubscriptionPlan?, used: Int, reserved: Int, albumCount: Int) {
    val downloadLimit = if (plan != null) plan.downloadLimit else 5
    val albumLimit = if (plan != null) plan.albumLimit else 2
    val color = if (plan != null) subscriptionStyle(plan).color else TextSecondary
    Surface(shape = CardShape, color = SurfaceElevated.copy(alpha = 0.6f)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (plan == null) "رایگان" else plan.title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                if (plan != null) Icon(Icons.Rounded.Verified, "اشتراک تأییدشده", Modifier.size(17.dp), tint = color)
            }
            UsageLine(Icons.Rounded.Download, if (plan == null) "دانلود در کل" else "دانلود / ۳۰ روز", used, reserved, downloadLimit, color)
            UsageLine(Icons.Rounded.LibraryMusic, "پلی‌لیست", albumCount, 0, albumLimit, color)
        }
    }
}

@Composable
private fun UsageLine(icon: ImageVector, title: String, used: Int, reserved: Int, limit: Int?, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text("${persianNumber(used)} / ${limit?.let(::persianNumber) ?: "∞"}",
                style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr), color = color)
        }
        if (limit != null) LinearProgressIndicator(progress = { ((used + reserved).toFloat() / limit).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape), color = color, trackColor = Border.copy(alpha = 0.45f))
        if (reserved > 0) Text("${persianNumber(reserved)} دانلود در صف", style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}

@Composable
private fun SubscriptionPlanCard(plan: SubscriptionPlan, selected: Boolean, active: Boolean, price: String?, loading: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val style = subscriptionStyle(plan)
    val compact = LocalConfiguration.current.screenWidthDp < 360 || LocalDensity.current.fontScale > 1.25f
    val outline by animateColorAsState(if (selected) style.color.copy(alpha = 0.85f) else Border, tween(180), label = "plan-outline")
    val background by animateColorAsState(if (selected) style.color.copy(alpha = 0.12f) else SurfaceColor, tween(180), label = "plan-fill")
    Surface(Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect),
        shape = RoundedCornerShape(24.dp), color = background, border = BorderStroke(if (selected) 1.5.dp else 1.dp, outline)) {
        Column(Modifier.background(Brush.linearGradient(listOf(style.color.copy(alpha = if (selected) 0.09f else 0.04f), Color.Transparent)))
            .animateContentSize(tween(220)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(42.dp)) {
                    PlanEmblem(plan, 42.dp)
                    ParticleAccent(plan.productId.takeIf { selected }, Modifier.matchParentSize(), style.color,
                        ParticleStyle.ORBIT, durationMs = 1000)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(plan.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (compact) Text(if (active) "فعال" else if (selected) "انتخاب تو" else "ماهانه",
                        color = if (selected || active) style.color else TextSecondary, style = MaterialTheme.typography.labelSmall)
                }
                if (!compact) Surface(shape = CircleShape, color = style.color.copy(alpha = if (selected || active) 0.18f else 0.06f)) {
                    Text(if (active) "فعال" else if (selected) "انتخاب تو" else "ماهانه",
                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = if (selected || active) style.color else TextSecondary,
                        style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(when (plan.level) {
                1 -> "شروعی راحت برای شنیدن‌های روزمره"
                2 -> "جای بیشتر برای آهنگ‌های محبوبت"
                3 -> "برای کشف و ذخیرهٔ موسیقی بیشتر"
                else -> "آرشیوت را بدون سقف بزرگ‌تر کن"
            }, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            val benefits: @Composable (Modifier) -> Unit = { metricModifier ->
                PlanMetric(plan.downloadLimit?.let { "${persianNumber(it)} آهنگ" } ?: "نامحدود",
                    "دانلود در ۳۰ روز", style.color, metricModifier)
            }
            if (compact) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                benefits(Modifier.fillMaxWidth())
                PlanMetric(plan.albumLimit?.let { "${persianNumber(it)} پلی‌لیست" } ?: "نامحدود",
                    "ساخت پلی‌لیست", style.color, Modifier.fillMaxWidth())
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                benefits(Modifier.weight(1f))
                PlanMetric(plan.albumLimit?.let { "${persianNumber(it)} پلی‌لیست" } ?: "نامحدود",
                    "ساخت پلی‌لیست", style.color, Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(when (plan.level) {
                    1 -> "جستجو سریع‌تر از رایگان"
                    2 -> "جستجو سریع‌تر از پایه"
                    3 -> "جستجو سریع‌تر از استاندارد"
                    else -> "بیشترین سرعت جستجو"
                }, style = MaterialTheme.typography.labelMedium, color = style.color)
                Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(4) { index -> Box(Modifier.weight(1f).height(3.dp).background(
                        if (index < plan.level) style.color.copy(alpha = 0.8f) else Border, CircleShape)) }
                }
            }
            HorizontalDivider(color = style.color.copy(alpha = 0.14f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(price ?: if (loading) "دریافت قیمت…" else "قیمت در دسترس نیست",
                    modifier = Modifier.weight(1f), color = if (price == null) TextMuted else style.color,
                    style = if (price == null) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium)
                if (!price.isNullOrBlank()) Text("ماهانه", color = TextMuted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun PlanMetric(amount: String, description: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.065f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(amount, style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.SemiBold)
        Text(description, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
