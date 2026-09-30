package ir.musika.engine

/** Local-only adaptive ranking; a ranking score is not a public popularity metric. */
data class SourceHealth(val successes: Int = 0, val failures: Int = 0, val meanLatencyMs: Double = 1500.0, val cooldownUntil: Long = 0) {
    fun rank(now: Long): Double = if (now < cooldownUntil) -1.0 else
        ((successes + 2.0) / (successes + failures + 4.0)) / (meanLatencyMs.coerceAtLeast(200.0) / 1000.0)
    fun success(latencyMs: Long) = copy(successes = successes + 1, meanLatencyMs = 0.8 * meanLatencyMs + 0.2 * latencyMs)
    fun failure(now: Long, retryAfterMs: Long = 0) = copy(failures = failures + 1, cooldownUntil = now + maxOf(retryAfterMs, if ((failures+1) % 3 == 0) 60_000 else 0))
}
