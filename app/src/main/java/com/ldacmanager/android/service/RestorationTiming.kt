package com.ldacmanager.android.service

import com.ldacmanager.android.bluetooth.CodecUnavailable
import com.ldacmanager.android.bluetooth.ProfileTimeout
import com.ldacmanager.android.bluetooth.ProfileUnavailable

internal enum class Origin { BT, ADDRESS, INFO, A2DP, APP }
internal class Arrival(val source: Origin, val time: Long, val replacesLegacyConnection: Boolean = false)

// Main-looper only. No device identifiers, wall times or platform error text.
/**
 * Keep the original arrival as the latency reference when a UI observation advances an existing operation.
 */
internal class RestorationTiming(
    private val arrival: Arrival,
    private val normalized: Long,
    private val now: () -> Long,
    private val policy: RestorationPolicy = RestorationPolicy.BASELINE
) {
    val created = now()
    var accelerated: Long? = null
    var loss: String? = null
    private var firstDue: Long? = null
    private var recoveryDue: Long? = null
    private var noOp: String? = null
    private var firstCheck: Long? = null
    private var firstAttempt: Long? = null
    private val laterAttempts = mutableListOf<Long>()
    private var profileStart = 0L
    private val profiles = mutableListOf<Long?>()
    private var connected: Long? = null
    private var ldac: Long? = null
    private var ui: String? = null
    private var request: Long? = null
    private var returned: Long? = null
    private var verify: Long? = null
    private var result: Long? = null
    private var retries = 0
    private var recoveries = 0
    private var writes = 0
    private var noops = 0

    fun deadline(time: Long) {
        if (firstDue == null) firstDue = time else recoveryDue = time
    }

    fun observe(start: Long, read: Long, type: Int) {
        // A refresh already in flight at delivery cannot describe this generation.
        if (arrival.source == Origin.APP || start <= arrival.time || read < start) return
        val early = firstAttempt?.let { read < it } ?: true
        if (type == 4 && read < (ldac ?: Long.MAX_VALUE)) {
            ldac = read
            if (early) ui = "LDAC@" + offset(read)
        } else if (early && type in 0..3 && ui == null) ui = "off@" + offset(read)
    }

    fun begin(check: Boolean, recovering: Boolean) {
        profileStart = now()
        if (check) {
            verify = profileStart
            result = null
        } else if (firstAttempt == null) firstAttempt = profileStart
        else {
            laterAttempts.add(profileStart)
            if (recovering) recoveries++ else retries++
        }
        profiles.add(null)
    }

    fun acquired() {
        if (profiles.last() == null) profiles[profiles.lastIndex] = now() - profileStart
    }

    fun connected() { if (connected == null) connected = now() }
    fun active() { if (ldac == null) ldac = now() }

    // Bound the unchanged controller call. Only true confirms a returned setter invocation.
    fun apply(call: () -> Boolean): Boolean {
        val start = now()
        val wrote = call()
        val finish = now()
        if (noOp == null && !wrote) noOp = "${offset(start)}-${offset(finish)}"
        if (wrote) {
            writes++
            if (request == null) {
                request = start
                returned = finish
                // A recovery may be the first real write after an initial no-op.
                verify = null
                result = null
            }
        } else noops++
        return wrote
    }

    fun checked() {
        result = now()
        if (firstCheck == null) firstCheck = result
    }

    private fun ms(nanos: Long): String {
        val value = nanos / 1_000_000
        return when {
            value < 100_000 -> value.toString()
            value < 10_000_000 -> "${value / 1000}s"
            else -> "long"
        }
    }
    private fun offset(time: Long?) = time?.let { ms(it - arrival.time) } ?: "-"

    fun detail(): String = buildString {
        append(when {
            policy == RestorationPolicy.BASELINE -> "base"
            accelerated != null -> "fast@${offset(accelerated)}"
            firstAttempt != null -> "fallback"
            else -> "pending"
        })
        firstDue?.let { append(" due=${offset(it)}") }
        recoveryDue?.let { append("/${offset(it)}") }
        loss?.let { append(" loss=$it") }
        if (recoveries > 0) firstCheck?.let { append(" firstV=${offset(it)}") }
        noOp?.let { append(" noop=$it") }
    }

    fun summary(attempts: Int, outcome: String): String {
        val end = now()
        val durations = profiles.joinToString(",") { it?.let(::ms) ?: "?" }
        val wait = firstAttempt?.let { ms(it - created) } ?: "-"
        val toCheck = returned?.let { from -> result?.let { ms(it - from) } } ?: "-"
        fun range(start: Long?, stop: Long?) =
            if (start == null) "-" else "${offset(start)}-${offset(stop)}"
        val line = "Timing ms ${arrival.source} $outcome a=$attempts retry=$retries rec=$recoveries " +
            "writes=$writes same=$noops profiles=${profiles.size}[$durations] ui=${ui ?: "?"} " +
            "n=${offset(normalized)} op=${offset(created)} try=${offset(firstAttempt)} wait=$wait " +
            "bt=${offset(connected)} ldac=${offset(ldac)} req=${range(request, returned)} " +
            "v=${range(verify, result)} r2v=$toCheck end=${offset(end)}"
        // Reserve room for the logger's neutral device prefix.
        val extra = laterAttempts.joinToString(",") { offset(it) }
        return if (extra.isNotEmpty() && line.length + extra.length + 6 <= 236)
            "$line next=$extra" else line
    }
}

internal fun timingFailure(error: Throwable?) = when (error) {
    is CodecUnavailable -> if (error.observedNonLdac != null) "inactive" else "temporary"
    is ProfileTimeout -> "timeout"
    is ProfileUnavailable -> "temporary"
    else -> "permanent"
}
