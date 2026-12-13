package com.ldacmanager.android.ui

// Serialized on the main looper. State changes invalidate the snapshot in progress,
// but its acquisition must finish before the next one starts.
/**
 * Collapse repeated refreshes into one fetch. A changed input reserves one replacement and suppresses publication of the old result.
 */
internal class RefreshCoordinator<T>(
    private val fetch: ((Result<T>) -> Unit) -> Unit,
    private val publish: (Result<T>) -> Unit
) {
    private var active: Any? = null
    val running get() = active != null
    private var pending = false
    private var disposed = false

    fun request(changed: Boolean = false) {
        if (disposed) return
        if (active != null) {
            if (changed) pending = true
            return
        }
        val token = Any()
        active = token
        fetch { result ->
            if (active !== token) return@fetch
            active = null
            if (pending) {
                pending = false
                request()
            } else {
                publish(result)
            }
        }
    }

    fun dispose() {
        disposed = true
        invalidate()
    }

    fun invalidate() {
        pending = false
        active = null
    }
}
