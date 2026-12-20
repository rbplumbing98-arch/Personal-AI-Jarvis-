package com.jarvis.assistant

/** Provider ordering shared by the hybrid brain and its unit tests. */
internal object ProviderRouting {
    fun primary(selectedMode: String, configuredOnlineProvider: String): String = when (selectedMode) {
        "hybrid" -> "qwen"
        "local" -> configuredOnlineProvider
        "qwen", "nvidia", "anthropic" -> selectedMode
        else -> "qwen"
    }

    fun candidates(selectedMode: String, configuredOnlineProvider: String): List<String> =
        listOf(primary(selectedMode, configuredOnlineProvider), "qwen", "nvidia", "anthropic").distinct()

    fun isOfflineOnly(selectedMode: String): Boolean = selectedMode == "local"

    fun shouldPreferLocal(selectedMode: String, localModelReady: Boolean): Boolean =
        isOfflineOnly(selectedMode) && localModelReady
}

/** In-memory circuit breaker: avoid retrying a known-unavailable provider on every prompt. */
internal class ProviderCooldown(private val cooldownMs: Long = 300_000L) {
    @Volatile private var retryAfterMs: Long = 0L

    @Synchronized fun recordFailure(nowMs: Long) {
        retryAfterMs = nowMs + cooldownMs
    }

    @Synchronized fun recordSuccess() {
        retryAfterMs = 0L
    }

    @Synchronized fun isCoolingDown(nowMs: Long): Boolean = nowMs < retryAfterMs

    @Synchronized fun remainingMs(nowMs: Long): Long = (retryAfterMs - nowMs).coerceAtLeast(0L)
}
