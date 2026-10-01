package ir.musika.app.billing

import ir.cafebazaar.poolakey.entity.PurchaseInfo
import ir.cafebazaar.poolakey.entity.PurchaseState
import ir.musika.engine.Entitlement

/** Only receives purchases whose signatures have already been verified by Poolakey. */
internal class VerifiedSubscriptionPolicy(private val productIds: Set<String>, private val packageName: String) {
    constructor(productId: String, packageName: String) : this(setOf(productId).filter(String::isNotBlank).toSet(), packageName)

    fun matches(purchase: PurchaseInfo): Boolean = productIds.isNotEmpty() && packageName.isNotBlank() &&
        purchase.productId in productIds && purchase.packageName == packageName &&
        purchase.purchaseState == PurchaseState.PURCHASED && purchase.purchaseToken.isNotBlank()

    fun entitlement(purchases: List<PurchaseInfo>, nowMs: Long): Entitlement {
        val activePlan = purchases.asSequence().filter(::matches)
            .mapNotNull { purchase -> planForProduct(purchase.productId) }
            .maxByOrNull { it.level } ?: return Entitlement()
        // A short quota authorization lease, NOT the store's expiry date.
        // Subscription renewal/expiry cannot be derived from purchaseTime.
        return Entitlement(
            verified = true,
            expiresAtMs = nowMs + 60_000,
            refreshedAtMs = nowMs,
            productId = activePlan.productId,
            level = activePlan.level,
        )
    }
}
