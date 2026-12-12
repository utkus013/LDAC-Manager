package com.ldacmanager.android.ui

import android.content.ClipData
import android.os.PersistableBundle
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.ldacmanager.android.util.DiagnosticLogger
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    logs: List<String>,
    onBack: () -> Unit,
    onClear: () -> Unit
) {
    val status by DiagnosticLogger.status.collectAsState()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostics") },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text("Back")
                    }
                },
                actions = {
                    TextButton(
                        enabled = logs.isNotEmpty(),
                        onClick = {
                            scope.launch {
                                val snapshot = DiagnosticLogger.entries.value
                                if (snapshot.isEmpty()) return@launch
                                val clip = ClipData.newPlainText("LDAC Manager logs", snapshot.joinToString("\n"))
                                clip.description.extras = PersistableBundle().apply {
                                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                                }
                                clipboard.setClipEntry(ClipEntry(clip))
                            }
                        }
                    ) {
                        Text("Copy logs")
                    }
                    TextButton(onClick = onClear) {
                        Text("Clear")
                    }
                }
            )
        }
    ) { padding ->

        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                text = status ?: "Stored locally · Latest 200 entries",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (logs.isEmpty()) item { Text("No diagnostic events recorded.") }
                items(logs) { entry ->
                    SelectionContainer {
                        Text(
                            text = entry,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    HorizontalDivider()
                }
            }
        }
    }
}
