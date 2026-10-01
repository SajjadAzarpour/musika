package ir.musika.app.billing

import ir.cafebazaar.poolakey.entity.PurchaseInfo
import ir.cafebazaar.poolakey.entity.PurchaseState
import org.junit.Assert.*
import org.junit.Test

class VerifiedSubscriptionPolicyTest {
    private val policy = VerifiedSubscriptionPolicy("plus_monthly", "ir.musika.app")
    private val purchase = PurchaseInfo("order", "token", "payload", "ir.musika.app",
        PurchaseState.PURCHASED, 1L, "plus_monthly", "signed inventory", "signature")

    @Test fun currentInventoryAuthorizesOnlyTheConfiguredAppAndSubscription() {
        assertTrue(policy.matches(purchase))
        assertFalse(policy.matches(purchase.copy(packageName = "another.app")))
        assertFalse(policy.matches(purchase.copy(productId = "another_product")))
        assertFalse(policy.matches(purchase.copy(purchaseState = PurchaseState.REFUNDED)))
        assertFalse(policy.matches(purchase.copy(purchaseToken = " ")))
        assertFalse(VerifiedSubscriptionPolicy("", "ir.musika.app").matches(purchase))
    }

    @Test fun missingOrRefundedInventoryCannotGrantAccess() {
        assertFalse(policy.entitlement(emptyList(), 100_000).active(100_000))
        assertFalse(policy.entitlement(listOf(purchase.copy(purchaseState = PurchaseState.REFUNDED)), 100_000).verified)
    }

    @Test fun quotaLeaseIsShortAndIndependentOfTheOriginalPurchaseTime() {
        val entitlement = policy.entitlement(listOf(purchase), 100_000)
        assertEquals(100_000L, entitlement.refreshedAtMs)
        assertTrue(entitlement.active(159_999))
        assertFalse(entitlement.active(160_000))
        assertEquals(entitlement, policy.entitlement(listOf(purchase.copy(purchaseTime = 99_999)), 100_000))
    }

    @Test fun matchingSubscriptionIsFoundAmongOtherProducts() {
        assertTrue(policy.entitlement(listOf(purchase.copy(productId = "other"), purchase), 100_000).active(100_000))
    }
}
