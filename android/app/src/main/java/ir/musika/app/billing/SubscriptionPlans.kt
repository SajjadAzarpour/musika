package ir.musika.app.billing

/** Product catalog and local entitlement limits. Bazaar remains the authority for prices and ownership. */
data class SubscriptionPlan(
    val productId: String,
    val title: String,
    val level: Int,
    val downloadLimit: Int?,
    val albumLimit: Int?,
    val searchConcurrency: Int,
)

val monthlySubscriptionPlans = listOf(
    SubscriptionPlan("_30_low", "پایه", 1, downloadLimit = 50, albumLimit = 5, searchConcurrency = 3),
    SubscriptionPlan("_30_med", "استاندارد", 2, downloadLimit = 150, albumLimit = 10, searchConcurrency = 4),
    SubscriptionPlan("_30_high", "پیشرفته", 3, downloadLimit = 500, albumLimit = 20, searchConcurrency = 5),
    SubscriptionPlan("_30_ultra", "اولترا", 4, downloadLimit = null, albumLimit = null, searchConcurrency = 6),
)

fun planForProduct(productId: String?): SubscriptionPlan? = monthlySubscriptionPlans.firstOrNull { it.productId == productId }
fun planForLevel(level: Int): SubscriptionPlan? = monthlySubscriptionPlans.firstOrNull { it.level == level }

/** Existing subscribers may buy only a strictly higher tier. Ownership is checked separately by Bazaar. */
internal fun canPurchasePlan(target: SubscriptionPlan, current: SubscriptionPlan?): Boolean =
    current == null || target.level > current.level
