package ir.musika.app.billing

/** Presentation catalog only. Product selection is not wired to billing yet. */
data class SubscriptionPlan(val productId: String, val title: String, val level: Int)

val monthlySubscriptionPlans = listOf(
    SubscriptionPlan("_30_low", "پایه", 1),
    SubscriptionPlan("_30_med", "استاندارد", 2),
    SubscriptionPlan("_30_high", "پیشرفته", 3),
    SubscriptionPlan("_30_ultra", "اولترا", 4),
)
