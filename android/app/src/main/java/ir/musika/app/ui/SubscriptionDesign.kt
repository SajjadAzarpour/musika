package ir.musika.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import ir.musika.app.billing.SubscriptionPlan

internal data class SubscriptionStyle(val color: Color, val icon: ImageVector)

internal fun subscriptionStyle(plan: SubscriptionPlan?): SubscriptionStyle = when (plan?.level) {
    1 -> SubscriptionStyle(Color(0xFF78EAA7), Icons.Rounded.MusicNote)
    2 -> SubscriptionStyle(Color(0xFF6CCFEB), Icons.Rounded.Equalizer)
    3 -> SubscriptionStyle(Color(0xFFFFCA86), Icons.Rounded.AutoAwesome)
    else -> SubscriptionStyle(Color(0xFFC4AEFF), Icons.Rounded.AllInclusive)
}

/** Vector ornament; no bitmap, blur, audio processing or continuous animation. */
@Composable
internal fun PlanEmblem(plan: SubscriptionPlan?, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    val style = subscriptionStyle(plan)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(style.color.copy(alpha = 0.2f), style.color.copy(alpha = 0.025f))), radius)
            drawCircle(style.color.copy(alpha = 0.25f), radius * 0.93f, style = Stroke(1.dp.toPx()))
            drawCircle(style.color.copy(alpha = 0.12f), radius * 0.74f, style = Stroke(1.dp.toPx()))
            drawArc(style.color.copy(alpha = 0.75f), -60f, 100f, false, style = Stroke(1.5.dp.toPx()))
            drawCircle(style.color, 2.dp.toPx(), Offset(this.size.width * 0.16f, this.size.height * 0.19f))
        }
        Icon(style.icon, null, tint = style.color, modifier = Modifier.size(size * 0.44f))
    }
}

@Composable
internal fun SubscriptionHomeCard(plan: SubscriptionPlan?, onClick: () -> Unit) {
    val style = subscriptionStyle(plan)
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = SurfaceColor,
        border = BorderStroke(1.dp, style.color.copy(alpha = 0.26f))) {
        Box {
            Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(style.color.copy(alpha = 0.08f), Color.Transparent)))
                .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlanEmblem(plan, 46.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("موزیکا پلاس",
                        style = MaterialTheme.typography.titleMedium)
                    if (plan != null) Text(plan.title, style = MaterialTheme.typography.labelSmall, color = style.color)
                    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Download, "دانلود بیشتر", tint = style.color, modifier = Modifier.size(16.dp))
                        Icon(Icons.Rounded.LibraryMusic, "پلی‌لیست بیشتر", tint = style.color, modifier = Modifier.size(16.dp))
                        Icon(Icons.Rounded.Bolt, "جستجوی سریع‌تر", tint = style.color, modifier = Modifier.size(16.dp))
                    }
                }
                Icon(if (plan != null) Icons.Rounded.Verified else Icons.AutoMirrored.Rounded.ArrowForward,
                    if (plan != null) "دیدن اشتراک فعال" else "دیدن طرح‌ها", tint = style.color, modifier = Modifier.size(21.dp))
            }
            ParticleAccent(plan?.productId ?: Unit, Modifier.matchParentSize(), style.color, durationMs = 2000)
        }
    }
}

@Composable
internal fun PlusBadge(plan: SubscriptionPlan) {
    val color = subscriptionStyle(plan).color
    Surface(shape = CircleShape, color = color.copy(alpha = 0.13f), border = BorderStroke(1.dp, color.copy(alpha = 0.25f))) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = color, modifier = Modifier.size(12.dp))
            Text("پلاس", color = color, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun SubscriptionWelcomeDialog(plan: SubscriptionPlan, onContinue: () -> Unit, onDismiss: () -> Unit) {
    val progress = remember(plan.productId) { Animatable(0f) }
    var appeared by remember(plan.productId) { mutableStateOf(false) }
    val motionEnabled = LocalDecorationBudget.current.enabled
    LaunchedEffect(plan.productId, motionEnabled) {
        progress.snapTo(1f)
        if (motionEnabled && !appeared) {
            appeared = true
            progress.snapTo(0f)
            progress.animateTo(1f, tween(1000, easing = FastOutSlowInEasing))
        }
    }
    val style = subscriptionStyle(plan)
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = SurfaceColor,
            border = BorderStroke(1.dp, style.color.copy(alpha = 0.35f))) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.fillMaxWidth().height(136.dp), contentAlignment = Alignment.Center) {
                    ParticleAccent(plan.productId, Modifier.matchParentSize(), style.color, ParticleStyle.BURST, durationMs = 900)
                    PlanEmblem(plan, 112.dp, Modifier.graphicsLayer {
                        scaleX = 0.82f + 0.18f * progress.value; scaleY = scaleX
                        alpha = 0.3f + 0.7f * progress.value
                    })
                    Surface(Modifier.align(Alignment.BottomCenter), shape = CircleShape, color = style.color) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.Verified, null, tint = Background, modifier = Modifier.size(16.dp))
                            Text("${plan.title} فعال شد", color = Background, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Text("خوش اومدی به پلاس", style = MaterialTheme.typography.titleLarge,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WelcomeBenefit(Icons.Rounded.Download, plan.downloadLimit?.let { persianNumber(it) } ?: "∞", "دانلود / ۳۰ روز", style.color, Modifier.weight(1f))
                    WelcomeBenefit(Icons.Rounded.LibraryMusic, plan.albumLimit?.let { persianNumber(it) } ?: "∞", "پلی‌لیست", style.color, Modifier.weight(1f))
                }
                Button(onClick = onContinue, modifier = Modifier.fillMaxWidth(), shape = ButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = style.color, contentColor = Background)) {
                    Text("کشف موسیقی")
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun WelcomeBenefit(icon: ImageVector, amount: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(CardShape).background(color.copy(alpha = 0.06f)).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Text(amount, style = MaterialTheme.typography.titleLarge, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
