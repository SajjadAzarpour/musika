package ir.musika.app.billing

import ir.musika.engine.Entitlement

sealed interface PurchaseResult {
    data object NotConfigured : PurchaseResult
    data object Cancelled : PurchaseResult
    data class Failed(val code: String) : PurchaseResult
    data class Purchased(val entitlement: Entitlement) : PurchaseResult
}
interface BillingProvider {
    suspend fun purchaseMonthly(): PurchaseResult
    suspend fun restore(): Entitlement
}
/** Production store integration is intentionally not guessed or mocked as a paid purchase. */
class UnconfiguredBillingProvider : BillingProvider {
    override suspend fun purchaseMonthly() = PurchaseResult.NotConfigured
    override suspend fun restore() = Entitlement()
}
