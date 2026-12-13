package com.ldacmanager.android.bluetooth

internal data class Association(val id: Int?, val address: String?)

// Always resolve from a fresh snapshot. IDs identify association records, not hardware.
/**
 * Require a unique round trip between the address used by preferences and the current association record.
 */
internal class AssociationDirectory(
    private val sdk: Int,
    private val session: PermissionSession,
    private val legacy: () -> List<String>,
    private val records: () -> List<Association>
) {
    fun snapshot(): List<Association> {
        val token = session.current() ?: throw SecurityException("Bluetooth permission required")
        val rows = if (sdk >= 33) records() else legacy().map { Association(null, it) }
        if (!session.valid(token)) throw SecurityException("Bluetooth permission changed")
        return rows
    }

    fun resolve(address: String? = null, id: Int? = null): Association? {
        if (address == null && id == null) return null
        return unique(snapshot(), address, id)
    }

    // Observation cleanup must distinguish an ambiguous match from confirmed absence.
    fun associatedForObservation(address: String): Boolean {
        val rows = snapshot()
        if (rows.none { it.address.equals(address, true) }) return false
        check(unique(rows, address, null) != null) { "Ambiguous companion association" }
        return true
    }

    private fun unique(rows: List<Association>, address: String?, id: Int?): Association? {
        val row = rows.singleOrNull {
            if (id != null) it.id == id else it.address.equals(address, true)
        } ?: return null
        val mac = row.address ?: return null
        if (address != null && !address.equals(mac, true)) return null
        if (rows.count { it.address.equals(mac, true) } != 1) return null
        if (sdk >= 33 && (row.id == null || rows.count { it.id == row.id } != 1)) return null
        return row.copy(address = mac.uppercase())
    }

    fun observe(
        address: String,
        enabled: Boolean,
        byAddress: (String, Boolean) -> Unit,
        byId: (Int, Boolean) -> Unit
    ) {
        val row = resolve(address) ?: error("A unique device association is required")
        if (sdk >= 36) byId(checkNotNull(row.id), enabled)
        else byAddress(address, enabled)
    }
}

// Owned by the activity. Superseding a request or leaving the foreground invalidates it.
internal class ChooserGate {
    private var pending: Any? = null
    fun begin() = Any().also { pending = it }
    fun invalidate() { pending = null }
    fun current(request: Any) = pending === request
    fun claim(request: Any): Boolean {
        if (!current(request)) return false
        invalidate()
        return true
    }
}
