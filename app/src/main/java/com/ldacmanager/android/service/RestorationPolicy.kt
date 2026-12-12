package com.ldacmanager.android.service

internal enum class RestorationPolicy {
    BASELINE, READINESS_ASSISTED;

    companion object {
        val buildPolicy = READINESS_ASSISTED
        const val INITIAL_MS = 2000L
        const val NS_PER_MS = 1_000_000L
    }

    fun eligible(scheduled: Long, start: Long, read: Long, now: Long, type: Int) =
        this == READINESS_ASSISTED && type == 4 && scheduled < start &&
            start <= read && read <= now && now - scheduled < INITIAL_MS * NS_PER_MS

    // Anchor only promoted operations. Never replay missed slots back-to-back.
    fun retryMs(promoted: Boolean, attempts: Int, elapsedNs: Long): Long {
        if (this == BASELINE || !promoted) return 2000
        val target = when (attempts) {
            1 -> 2000L
            2 -> 5000L
            3 -> 8000L
            else -> error("Retry budget exhausted")
        }
        val remaining = target - elapsedNs / NS_PER_MS
        return if (remaining > 0) remaining else 2000
    }

    fun verificationMs(early: Boolean, elapsedNs: Long): Long =
        if (this == READINESS_ASSISTED && early)
            maxOf(1500L, 3500L - elapsedNs / NS_PER_MS)
        else 1500L
}

// A new instance for every operation, even when an address is reused.
internal class ReadinessTicket(val connection: Arrival)

internal class EarlyAudioAbsent : IllegalStateException("A2DP not yet available")
