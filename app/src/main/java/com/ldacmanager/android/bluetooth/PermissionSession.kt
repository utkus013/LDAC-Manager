package com.ldacmanager.android.bluetooth

// Shared by all main-looper Bluetooth clients. A regrant never revives an old callback.
/**
 * Tokens distinguish two grants separated by revocation even when both callbacks see permission granted.
 */
internal class PermissionSession(private val granted: () -> Boolean) {
    private var token: Any? = null
    private val listeners = mutableSetOf<() -> Unit>()

    fun onLoss(listener: () -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }

    fun revoke() {
        if (token == null) return
        token = null
        listeners.toList().forEach { it() }
    }

    fun current(): Any? {
        if (!granted()) revoke()
        else if (token == null) token = Any()
        return token
    }

    fun valid(expected: Any) = current() === expected
}
