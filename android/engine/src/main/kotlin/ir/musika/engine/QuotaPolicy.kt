package ir.musika.engine

/** Pure policy. The Room repository performs reservation + count in ONE transaction. */
object QuotaPolicy {
    const val FREE_LIMIT = 5
    const val SUBSCRIPTION_WINDOW_MS = 30L * 24 * 60 * 60 * 1000
    fun subscriptionWindowStart(nowMs: Long): Long = nowMs - SUBSCRIPTION_WINDOW_MS
    fun isInSubscriptionWindow(acquiredAtMs: Long, nowMs: Long): Boolean =
        acquiredAtMs >= subscriptionWindowStart(nowMs) && acquiredAtMs <= nowMs

    fun canCreateAlbum(limit: Int?, existingAlbums: Int): Boolean {
        require(existingAlbums >= 0)
        require(limit == null || limit >= 0)
        return limit == null || existingAlbums < limit
    }

    /** A null limit means unlimited. Reservations are counted with completions atomically by storage. */
    fun canReserve(limit: Int?, alreadyAcquired: Boolean, committed: Int, reserved: Int): Boolean {
        require(committed >= 0 && reserved >= 0)
        require(limit == null || limit >= 0)
        return alreadyAcquired || limit == null || committed + reserved < limit
    }

    fun remaining(limit: Int?, committed: Int, reserved: Int = 0): Int? {
        require(committed >= 0 && reserved >= 0)
        require(limit == null || limit >= 0)
        return limit?.let { (it - committed - reserved).coerceAtLeast(0) }
    }
}

data class Entitlement(
    val verified: Boolean = false,
    val expiresAtMs: Long? = null,
    val refreshedAtMs: Long? = null,
    val productId: String? = null,
    val level: Int = 0,
) {
    fun active(nowMs: Long): Boolean = verified && expiresAtMs != null && expiresAtMs > nowMs
}
