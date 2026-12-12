package com.ldacmanager.android.util

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

class BackupPrivacyTest {
    private val main = File("src/main")
    private fun xml(path: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(main.resolve(path)).documentElement

    private fun assertExclusions(section: Element) {
        val rules = section.getElementsByTagName("exclude")
        val excluded = (0 until rules.length).map { index ->
            val rule = rules.item(index) as Element
            rule.getAttribute("domain") to rule.getAttribute("path")
        }
        assertTrue("Device settings", "sharedpref" to "ldac_manager_preferences.xml" in excluded)
        assertTrue("Settings rollback copy", "sharedpref" to "ldac_manager_preferences.xml.bak" in excluded)
        assertTrue("Private history", "root" to "no_backup/diagnostics" in excluded)
        assertFalse("Unrelated preferences should remain eligible", "sharedpref" to "." in excluded)
    }

    @Test fun manifestSelectsBothBackupRuleResources() {
        val app = xml("AndroidManifest.xml").getElementsByTagName("application").item(0) as Element
        assertEquals("@xml/backup_rules", app.getAttribute("android:fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", app.getAttribute("android:dataExtractionRules"))
        assertEquals("true", app.getAttribute("android:allowBackup"))
    }

    @Test fun cloudAndTransferExcludeSensitivePathsIndependently() {
        val root = xml("res/xml/data_extraction_rules.xml")
        for (mode in listOf("cloud-backup", "device-transfer")) {
            assertExclusions(root.getElementsByTagName(mode).item(0) as Element)
        }
    }

    @Test fun legacyBackupExcludesSamePaths() {
        assertExclusions(xml("res/xml/backup_rules.xml"))
    }
}
