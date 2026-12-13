package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.AssociationDirectory
import com.ldacmanager.android.bluetooth.PermissionSession

internal enum class PresenceEvent {
    CONNECTED, DISCONNECTED, BLE_NEAR, BLE_AWAY, REMOVED, OTHER
}

// Application-scoped, main-looper confined. There is no time-based reconnect lockout.
/**
 * Merge audio and companion edges per address. A pending legacy loss probe makes readiness hints ambiguous.
 */
internal class PresenceAdapter(
    private val sdk: Int,
    private val session: PermissionSession,
    private val directory: AssociationDirectory,
    private val enabled: (String) -> Boolean,
    private val savedAddresses: () -> List<String>,
    private val disable: (String) -> Unit,
    private val probe: (String, (Boolean?) -> Unit) -> Unit,
    private val schedule: (String, Arrival) -> Unit,
    private val disconnect: (String) -> Unit,
    private val log: (String) -> Unit,
    private val denied: () -> Unit = {}
) {
    private val connected = mutableMapOf<String, Arrival>()

    // An unresolved disappearance cannot establish a fresh audio generation.
    fun generation(address: String): Arrival? =
        if (address in pending) null else connected[address]

    private class Probe(val appeared: Boolean, val arrival: Arrival)
    private val pending = mutableMapOf<String, Probe>()
    private val identities = mutableMapOf<Int, String>()

    init {
        session.onLoss { reset() }
    }

    private fun reset() {
        connected.clear()
        pending.clear()
        identities.clear()
    }

    fun forget(address: String) {
        connected.remove(address)
        pending.remove(address)
    }

    private fun remember(id: Int, address: String) {
        val old = identities.entries.firstOrNull { it.value == address && it.key != id }
        if (old != null) {
            identities.remove(old.key)
            forget(address)
            disconnect(address)
        }
        identities[id] = address
    }

    private fun permission(): Any? {
        val token = session.current()
        if (token == null) denied()
        return token
    }

    private fun transition(address: String, up: Boolean, arrival: Arrival) {
        val earlier = pending.remove(address)
        if (!up) {
            connected.remove(address)
            disconnect(address)
        } else if (enabled(address) && address !in connected) {
            val generation = earlier?.takeIf { it.appeared }?.arrival ?: arrival
            connected[address] = generation
            schedule(address, generation)
        }
    }

    fun audio(address: String, up: Boolean, delivered: Long = System.nanoTime()) {
        if (session.current() == null) return
        transition(address.uppercase(), up, Arrival(Origin.A2DP, delivered))
    }

    private inline fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (_: Exception) {
            log("Companion identity check unavailable")
        }
    }

    fun modern(id: Int, event: PresenceEvent, delivered: Long = System.nanoTime()) {
        if (event == PresenceEvent.OTHER) return
        log("Companion event: ${event.name}")
        if (event == PresenceEvent.BLE_NEAR || event == PresenceEvent.BLE_AWAY) return
        guarded {
            if (permission() == null) return
            if (event == PresenceEvent.REMOVED) {
                removed(id)
                return
            }
            val address = directory.resolve(id = id)?.address ?: return
            if (!enabled(address)) return
            remember(id, address)
            transition(address, event == PresenceEvent.CONNECTED, Arrival(Origin.BT, delivered))
        }
    }

    fun legacy(address: String, id: Int?, appeared: Boolean, delivered: Long = System.nanoTime()) {
        val arrival = Arrival(if (id == null) Origin.ADDRESS else Origin.INFO, delivered)
        val path = if (id == null) "address" else "association"
        log("Companion $path: " + if (appeared) "appeared" else "disappeared")
        guarded {
            val token = permission() ?: return
            val row = directory.resolve(address, id) ?: return
            val mac = row.address ?: return
            if (!enabled(mac)) return
            row.id?.let { remember(it, mac) }
            if (pending[mac]?.appeared == appeared) return
            if (appeared && mac in connected) {
                val lossPending = pending.remove(mac) != null
                // A 36+ BLE mirror must not reopen an established audio transition.
                if (!lossPending || sdk >= 36) return
                // Older devices may only send this pair for a rapid reconnect.
                connected.remove(mac)
                transition(mac, true, Arrival(arrival.source, delivered, replacesLegacyConnection = true))
                return
            }
            if (appeared && sdk < 36) {
                transition(mac, true, arrival)
                return
            }
            // Legacy callbacks don't identify the transport. On 36+ they can
            // accompany BLE-only events. A newer transition supersedes this snapshot.
            val request = Probe(appeared, arrival)
            pending[mac] = request
            probe(mac) { audio ->
                if (pending[mac] !== request) return@probe
                pending.remove(mac)
                if (!session.valid(token) || !enabled(mac)) return@probe
                if (audio == null && !appeared) {
                    // Adapter shutdown can prevent a snapshot. Re-arm without
                    // cancelling an active operation on an ambiguous BLE hint.
                    connected.remove(mac)
                    return@probe
                }
                if (audio != appeared) return@probe
                guarded {
                    if (directory.resolve(mac, row.id) != null) transition(mac, appeared, arrival)
                }
            }
        }
    }

    private fun removed(id: Int) {
        // The deleted ID may already be absent on a cold service start. Only
        // reconcile addresses with no surviving association, never guess an ID.
        val rows = directory.snapshot()
        val previous = identities.remove(id)
        val matches = rows.filter { it.id == id }
        if (matches.size > 1) return
        val known = previous ?: matches.singleOrNull()?.address
        if (known == null && matches.isNotEmpty()) return
        val addresses = known?.let { listOf(it.uppercase()) } ?: savedAddresses()
        for (mac in addresses) {
            if (rows.any { it.id != id && it.address.equals(mac, true) }) continue
            forget(mac)
            disconnect(mac)
            disable(mac)
        }
    }
}
