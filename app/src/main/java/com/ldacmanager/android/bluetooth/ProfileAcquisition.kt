package com.ldacmanager.android.bluetooth

import java.lang.reflect.InvocationTargetException
import java.util.concurrent.TimeoutException

internal class ProfileUnavailable(message: String, cause: Throwable? = null) :
    Exception(message, cause)

internal class ProfileTimeout : TimeoutException("Bluetooth profile acquisition timed out")
internal class CodecUnavailable(message: String, val observedNonLdac: String? = null) : IllegalStateException(message)

// Main-looper confined. Claim the request before invoking any potentially reentrant action.
/**
 * The timeout covers binding only. Once claimed, the action owns completion and late proxies only need closing.
 */
internal class ProfileAcquisition<P, T>(
    private val action: (P) -> T,
    private val close: (P) -> Unit,
    private val deliver: (Result<T>) -> Unit
) {
    private var pending = true
    private var cancelTimer: (() -> Unit)? = null

    fun start(delay: (Long, () -> Unit) -> (() -> Unit), bind: () -> Boolean) {
        cancelTimer = delay(5000) { fail(ProfileTimeout()) }
        val accepted = try {
            bind()
        } catch (e: Exception) {
            if (!pending) throw e
            fail(when (e) {
                is SecurityException, is ReflectiveOperationException,
                is java.util.concurrent.CancellationException -> e
                else -> ProfileUnavailable("A2DP acquisition failed", e)
            })
            return
        }
        if (!accepted) fail(ProfileUnavailable("Could not access A2DP profile"))
    }

    private fun claim(): Boolean {
        if (!pending) return false
        pending = false
        cancelTimer?.invoke()
        cancelTimer = null
        return true
    }

    private fun fail(error: Exception) {
        if (claim()) deliver(Result.failure(error))
    }

    fun disconnected() = fail(ProfileUnavailable("A2DP service disconnected"))

    fun connected(proxy: P) {
        val result = try {
            if (!claim()) return
            Result.success(action(proxy))
        } catch (e: Exception) {
            Result.failure(if (e is InvocationTargetException) e.targetException else e)
        } finally {
            // Cleanup failure must never turn a submitted codec write into a retry.
            try {
                close(proxy)
            } catch (_: Exception) {
                // The service or permission may already be gone.
            }
        }
        deliver(result)
    }
}
