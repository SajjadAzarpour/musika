package ir.musika.app.billing

import ir.cafebazaar.poolakey.entity.PurchaseInfo
import ir.cafebazaar.poolakey.entity.PurchaseState
import org.junit.Assert.*
import org.junit.Test

class VerifiedSubscriptionPolicyTest {
    private val productIds = setOf("_30_low", "_30_med", "_30_high", "_30_ultra")
    private val policy = VerifiedSubscriptionPolicy(productIds, "ir.musika.app")
    private val purchase = PurchaseInfo("order", "token", "payload", "ir.musika.app",
        PurchaseState.PURCHASED, 1L, "_30_low", "signed inventory", "signature")

    @Test fun currentInventoryAuthorizesOnlyTheConfiguredAppAndSubscription() {
        assertTrue(policy.matches(purchase))
        assertFalse(policy.matches(purchase.copy(packageName = "another.app")))
        assertFalse(policy.matches(purchase.copy(productId = "another_product")))
        assertFalse(policy.matches(purchase.copy(purchaseState = PurchaseState.REFUNDED)))
        assertFalse(policy.matches(purchase.copy(purchaseToken = " ")))
        assertFalse(VerifiedSubscriptionPolicy(emptySet(), "ir.musika.app").matches(purchase))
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

    @Test fun matchingSubscriptionIsFoundAmongOtherProductsAndHighestTierWins() {
        val entitlement = policy.entitlement(listOf(purchase.copy(productId = "other"), purchase,
            purchase.copy(productId = "_30_high")), 100_000)
        assertTrue(entitlement.active(100_000))
        assertEquals("_30_high", entitlement.productId)
        assertEquals(3, entitlement.level)
    }

    @Test fun allFourProductsAreRecognizedButRefundedProductsNeverGrantAccess() {
        productIds.forEach { productId -> assertTrue(policy.matches(purchase.copy(productId = productId))) }
        assertFalse(policy.entitlement(listOf(purchase.copy(productId = "_30_ultra", purchaseState = PurchaseState.REFUNDED)), 100_000).active(100_000))
    }

    @Test fun ultraUsesExactBazaarProductIdAndWinsOverLowerTiers() {
        val ultraId = "_30_ultra"
        val ultra = requireNotNull(planForProduct(ultraId))
        assertEquals("اولترا", ultra.title)
        assertEquals(4, ultra.level)
        assertTrue(canPurchasePlan(ultra, planForLevel(3)))
        assertFalse(canPurchasePlan(ultra, ultra))
        val entitlement = policy.entitlement(listOf(purchase,
            purchase.copy(productId = "_30_high"), purchase.copy(productId = ultraId)), 100_000)
        assertEquals(ultraId, entitlement.productId)
        assertEquals(4, entitlement.level)
    }

    @Test fun presentationBenefitsMatchAllFourEntitlementTiers() {
        assertEquals(productIds, monthlySubscriptionPlans.map { it.productId }.toSet())
        monthlySubscriptionPlans.forEachIndexed { index, plan ->
            assertEquals(index + 1, plan.level)
            assertEquals(index + 3, plan.searchConcurrency)
            assertEquals(listOf(50, 150, 500, null)[index], plan.downloadLimit)
            assertEquals(listOf(5, 10, 20, null)[index], plan.albumLimit)
            val entitlement = policy.entitlement(listOf(purchase.copy(productId = plan.productId)), 100_000)
            assertEquals(plan.level, entitlement.level)
            assertEquals(plan, planForProduct(entitlement.productId))
        }
        assertNull(planForProduct(null))
        assertNull(planForProduct("unknown"))
    }
}
