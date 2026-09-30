package ir.musika.engine

/** Pure policy. The Room repository performs reservation + count in ONE transaction. */
object QuotaPolicy {
    const val FREE_LIMIT = 50
    const val MONTHLY_TOMAN = 90_000
    const val MONTHLY_RIAL = 900_000
    fun canReserve(isPremium: Boolean, alreadyPurchasedForTrack: Boolean, committed: Int, reserved: Int): Boolean {
        require(committed >= 0 && reserved >= 0)
        return isPremium || alreadyPurchasedForTrack || committed + reserved < FREE_LIMIT
    }
    fun remaining(committed: Int, reserved: Int = 0): Int = (FREE_LIMIT - committed - reserved).coerceAtLeast(0)
}

data class Entitlement(val verified: Boolean = false, val expiresAtMs: Long? = null, val refreshedAtMs: Long? = null) {
    fun active(nowMs: Long): Boolean = verified && expiresAtMs != null && expiresAtMs > nowMs
}
