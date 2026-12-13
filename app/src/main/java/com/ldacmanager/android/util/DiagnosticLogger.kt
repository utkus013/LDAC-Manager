package com.ldacmanager.android.util

import android.content.Context
import java.util.concurrent.Executors

/**
 * Expose the same private history to cold service starts and the UI without requiring an Activity.
 */
object DiagnosticLogger {
    private val history = DiagnosticHistory(Executors.newSingleThreadExecutor { task ->
        Thread(task, "LDAC diagnostics")
    })
    val entries = history.entries
    internal val cleanup = history.cleanup
    internal fun retryClear() { runCatching { history.retryClear() } }
    val status = history.status

    fun initialize(app: Context) {
        runCatching { history.initialize(DiagnosticFile { app.noBackupFilesDir }) }
    }

    fun log(message: String) {
        runCatching { history.log(message) }
    }

    fun device(address: String, message: String) {
        runCatching { history.log(message, address) }
    }

    fun clear() {
        runCatching { history.clear() }
    }
}
