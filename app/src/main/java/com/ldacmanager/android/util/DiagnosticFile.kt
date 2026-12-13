package com.ldacmanager.android.util

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

// Directory resolution is lazy because Android can create noBackupFilesDir on access.
/**
 * Stage a complete snapshot before replacement so a partial write cannot become the next startup history.
 */
internal class DiagnosticFile(private val root: () -> File) : HistoryStore {
    private val directory by lazy { File(root(), "diagnostics") }
    private val file get() = File(directory, "history.txt")
    private val staging get() = File(directory, "history.tmp")

    override fun read(): List<String> {
        Files.deleteIfExists(staging.toPath())
        val target = file
        if (!target.exists()) return emptyList()
        // Bound allocation even if the file was damaged. Ignore an incomplete last line.
        val limit = DiagnosticHistory.LIMIT * (DiagnosticText.MAX_MESSAGE * 4 + 32)
        if (target.length() > limit) return emptyList()
        val text = target.readText(Charsets.UTF_8)
        return text.substringBeforeLast('\n', "").lineSequence()
            .filter { it.isNotBlank() && '\uFFFD' !in it }
            .take(DiagnosticHistory.LIMIT).toList()
    }

    override fun write(lines: List<String>, current: () -> Boolean) {
        Files.createDirectories(directory.toPath())
        val temp = staging
        try {
            FileOutputStream(temp).use { output ->
                output.write(lines.joinToString("\n", postfix = "\n").toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            if (current()) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp.toPath())
        }
    }

    override fun clear() {
        Files.deleteIfExists(file.toPath())
        Files.deleteIfExists(staging.toPath())
    }
}
