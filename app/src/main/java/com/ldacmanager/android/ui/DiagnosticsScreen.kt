package com.ldacmanager.android.ui

import android.content.ClipData
import android.os.PersistableBundle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ldacmanager.android.util.Cleanup
import com.ldacmanager.android.util.DiagnosticLogger
import kotlinx.coroutines.launch

@Composable
internal fun DiagnosticsScreen(logs: List<String>, onBack: () -> Unit, onClear: () -> Unit) {
    val status by DiagnosticLogger.status.collectAsState()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val cleanup by DiagnosticLogger.cleanup.collectAsState()
    History(logs, status, onBack, onClear, copy = {
        scope.launch {
            val snapshot = DiagnosticLogger.entries.value
            if (snapshot.isEmpty()) return@launch
            val clip = ClipData.newPlainText("LDAC Manager logs", snapshot.joinToString("\n"))
            clip.description.extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
            clipboard.setClipEntry(ClipEntry(clip))
        }
    }, cleanup = cleanup, retry = DiagnosticLogger::retryClear)
}

@Composable
internal fun History(
    logs: List<String>, status: String?, back: () -> Unit, clear: () -> Unit, copy: () -> Unit,
    cleanup: Cleanup = Cleanup.IDLE, retry: () -> Unit = {}
) {
    var confirming by rememberSaveable { mutableStateOf<Cleanup?>(null) }
    val colors = MaterialTheme.colorScheme
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { pad ->
        Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                item { PageHeader("Diagnostics", back) }
                item {
                    Spacer(Modifier.height(12.dp))
                    Panel {
                        Text("${logs.size} / 200 entries", Modifier.padding(start = 18.dp, top = 16.dp),
                            style = MaterialTheme.typography.titleMedium)
                        Text("Stored locally · Newest first", Modifier.padding(horizontal = 18.dp),
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        if (status != null) Text(status, Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                            color = colors.error)
                        FlowRow(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(copy, enabled = logs.isNotEmpty()) {
                                LineIcon(Symbol.COPY, LocalContentColor.current)
                                Spacer(Modifier.width(8.dp))
                                Text("Copy logs")
                            }
                            TextButton({ confirming = cleanup }, enabled = cleanup == Cleanup.FAILED ||
                            (cleanup == Cleanup.IDLE && logs.isNotEmpty())) {
                                LineIcon(Symbol.DELETE, LocalContentColor.current)
                                Spacer(Modifier.width(8.dp))
                                Text("Clear history")
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                if (logs.isEmpty()) item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 32.dp)) {
                        Text("No diagnostic history", style = MaterialTheme.typography.titleMedium)
                        Text("Connection and restoration events will appear here.",
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                items(logs) { entry ->
                    SelectionContainer {
                        Text(entry, Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodySmall, fontSize = 13.sp, lineHeight = 19.sp,
                            letterSpacing = 0.sp, fontFamily = FontFamily.Monospace)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
    confirming?.let { request ->
        val retrying = request == Cleanup.FAILED
        ClearConfirmation({ confirming = null }, if (retrying) retry else clear, retrying)
    }
}

@Composable
internal fun ClearConfirmation(dismiss: () -> Unit, clear: () -> Unit, retrying: Boolean = false) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Clear diagnostic history?") },
        text = {
            Text(if (retrying) "Retry deleting the previously cleared logs. New entries will be kept."
                else "This will delete the currently retained diagnostic logs.",
                Modifier.verticalScroll(rememberScrollState()))
        },
        dismissButton = { TextButton(dismiss) { Text("Cancel") } },
        confirmButton = {
            TextButton({ dismiss(); clear() }) { Text("Clear history", color = MaterialTheme.colorScheme.error) }
        }
    )
}
