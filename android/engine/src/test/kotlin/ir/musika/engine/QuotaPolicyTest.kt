package ir.musika.engine

import org.junit.Assert.*
import org.junit.Test

class QuotaPolicyTest {
    @Test fun freeAndTierBoundariesIncludeInFlightReservations() {
        assertTrue(QuotaPolicy.canReserve(5, false, 4, 0))
        assertFalse(QuotaPolicy.canReserve(5, false, 4, 1))
        assertTrue(QuotaPolicy.canReserve(50, false, 49, 0))
        assertFalse(QuotaPolicy.canReserve(50, false, 49, 1))
        assertTrue(QuotaPolicy.canReserve(150, false, 149, 0))
        assertFalse(QuotaPolicy.canReserve(500, false, 500, 0))
    }

    @Test fun acquiredTrackCanBeRetriedWithoutConsumingAnotherSlot() {
        assertTrue(QuotaPolicy.canReserve(5, true, 5, 0))
    }

    @Test fun nullLimitIsUnlimitedAndRemainingReflectsReservations() {
        assertTrue(QuotaPolicy.canReserve(null, false, 10_000, 20_000))
        assertNull(QuotaPolicy.remaining(null, 10_000))
        assertEquals(2, QuotaPolicy.remaining(5, 2, 1))
        assertEquals(0, QuotaPolicy.remaining(5, 4, 1))
    }

    @Test fun subscriptionWindowIsExactlyThirtyDays() {
        assertEquals(2_592_000_000L, QuotaPolicy.SUBSCRIPTION_WINDOW_MS)
        val now = 10_000_000_000L
        assertTrue(QuotaPolicy.isInSubscriptionWindow(now - QuotaPolicy.SUBSCRIPTION_WINDOW_MS, now))
        assertTrue(QuotaPolicy.isInSubscriptionWindow(now - 1, now))
        assertFalse(QuotaPolicy.isInSubscriptionWindow(now - QuotaPolicy.SUBSCRIPTION_WINDOW_MS - 1, now))
        assertFalse(QuotaPolicy.isInSubscriptionWindow(now + 1, now))
    }

    @Test fun albumCapsApplyAtTheLimitWhileUnlimitedPlansHaveNoCap() {
        assertTrue(QuotaPolicy.canCreateAlbum(2, 1))
        assertFalse(QuotaPolicy.canCreateAlbum(2, 2))
        assertTrue(QuotaPolicy.canCreateAlbum(5, 4))
        assertTrue(QuotaPolicy.canCreateAlbum(null, 50_000))
    }
}
