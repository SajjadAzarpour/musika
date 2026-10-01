package ir.musika.app.billing

import androidx.activity.result.ActivityResultRegistry
import ir.musika.engine.Entitlement

sealed interface PurchaseResult {
    data object NotConfigured : PurchaseResult
    data object Cancelled : PurchaseResult
    data class Failed(val code: String) : PurchaseResult
    data class Purchased(val entitlement: Entitlement) : PurchaseResult
}
interface BillingProvider {
    val configured: Boolean
    suspend fun purchaseSubscription(registry: ActivityResultRegistry): PurchaseResult
    suspend fun restore(): Entitlement
    suspend fun subscriptionPrice(): String?
}
