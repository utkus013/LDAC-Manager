package com.ldacmanager.android.ui

import android.content.ClipData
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
                            val clip = ClipData.newPlainText("LDAC Manager logs", logs.joinToString("\n"))
                            scope.launch { clipboard.setClipEntry(ClipEntry(clip)) }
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

        if (logs.isEmpty()) {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .padding(20.dp)
            ) {
                Text("No diagnostic events recorded.")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement =
                    Arrangement.spacedBy(10.dp)
            ) {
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
