package ir.musika.app.billing

import ir.cafebazaar.poolakey.entity.PurchaseInfo
import ir.cafebazaar.poolakey.entity.PurchaseState
import ir.musika.engine.Entitlement

/** Only receives purchases whose signatures have already been verified by Poolakey. */
internal class VerifiedSubscriptionPolicy(private val productId: String, private val packageName: String) {
    fun matches(purchase: PurchaseInfo): Boolean = productId.isNotBlank() && packageName.isNotBlank() &&
        purchase.productId == productId && purchase.packageName == packageName &&
        purchase.purchaseState == PurchaseState.PURCHASED && purchase.purchaseToken.isNotBlank()

    fun entitlement(purchases: List<PurchaseInfo>, nowMs: Long): Entitlement {
        if (purchases.none(::matches)) return Entitlement()
        // A short quota authorization lease, NOT the store's expiry date.
        // Subscription renewal/expiry cannot be derived from purchaseTime.
        return Entitlement(verified = true, expiresAtMs = nowMs + 60_000, refreshedAtMs = nowMs)
    }
}
