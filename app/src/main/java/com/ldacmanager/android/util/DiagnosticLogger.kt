package com.ldacmanager.android.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DiagnosticLogger {

    private const val MAX_ENTRIES = 200

    private val _entries =
        MutableStateFlow<List<String>>(emptyList())

    val entries = _entries.asStateFlow()

    @Synchronized
    fun log(message: String) {
        val time = SimpleDateFormat(
            "HH:mm:ss",
            Locale.getDefault()
        ).format(Date())

        _entries.value = (
                listOf("[$time] $message") + _entries.value
                ).take(MAX_ENTRIES)
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
    }
}