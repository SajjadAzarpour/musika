package ir.musika.app.billing

import android.content.Context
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

/**
 * DEBUG-ONLY stand-in for the real store subscription. Activates a 30-day
 * entitlement without any payment so the full download flow can be tested.
 * Never wired into release builds (see AppGraph). The UI must always label
 * this state as «حالت آزمایشی» so it is never mistaken for a real purchase.
 */
class TestBillingProvider(context: Context) : BillingProvider {
    private val prefs = context.getSharedPreferences("musika_test_billing", Context.MODE_PRIVATE)
    private val monthMs = 30L * 24 * 60 * 60 * 1000

    override suspend fun purchaseMonthly(): PurchaseResult {
        val until = System.currentTimeMillis() + monthMs
        prefs.edit().putLong("expiresAt", until).apply()
        return PurchaseResult.Purchased(
            Entitlement(verified = true, expiresAtMs = until, refreshedAtMs = System.currentTimeMillis())
        )
    }

    override suspend fun restore(): Entitlement {
        val until = prefs.getLong("expiresAt", 0L)
        return if (until > System.currentTimeMillis()) {
            Entitlement(verified = true, expiresAtMs = until)
        } else Entitlement()
    }

    fun deactivate() { prefs.edit().clear().apply() }
}
