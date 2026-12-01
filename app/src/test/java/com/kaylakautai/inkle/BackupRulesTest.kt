package com.kaylakautai.inkle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The app backs up nothing on purpose: its data is in Firestore, and the rest on the device
 * (the Firestore cache, sign-in tokens, install IDs) must not be restored onto another phone.
 * These tests stop that being undone by accident, for example by adding an `<include>` or by
 * leaving a transfer mode without rules (a mode with no rules is fully backed up).
 */
class BackupRulesTest {

    private val domains = listOf("root", "file", "database", "sharedpref", "external")

    private fun parse(path: String): Element {
        // Gradle runs unit tests from the module directory.
        val file = File("src/main/$path")
        assertTrue("Expected ${file.absolutePath} to exist", file.exists())
        return DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(file).documentElement
    }

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length)
            .map { childNodes.item(it) }
            .filter { it.nodeType == Node.ELEMENT_NODE && it.nodeName == tag }
            .map { it as Element }

    private fun assertExcludesEverything(section: Element) {
        assertTrue("<${section.nodeName}> must not <include> anything", section.children("include").isEmpty())
        val excluded = section.children("exclude")
            .filter { it.getAttribute("path") == "." }
            .map { it.getAttribute("domain") }
        assertEquals(
            "<${section.nodeName}> must exclude every domain, so nothing is backed up",
            domains.sorted(),
            excluded.sorted()
        )
    }

    @Test
    fun manifest_turnsBackupOff() {
        val application = parse("AndroidManifest.xml").children("application").single()

        assertEquals("false", application.getAttribute("android:allowBackup"))
    }

    @Test
    fun manifest_pointsAtBothRuleFiles() {
        val application = parse("AndroidManifest.xml").children("application").single()

        assertEquals("@xml/data_extraction_rules", application.getAttribute("android:dataExtractionRules"))
        assertEquals("@xml/backup_rules", application.getAttribute("android:fullBackupContent"))
    }

    @Test
    fun android12AndUp_cloudBackupExcludesEverything() {
        val rules = parse("res/xml/data_extraction_rules.xml")

        assertExcludesEverything(rules.children("cloud-backup").single())
    }

    @Test
    fun android12AndUp_deviceTransferExcludesEverything() {
        val rules = parse("res/xml/data_extraction_rules.xml")

        // A missing section means that mode is fully enabled, so it has to be present.
        assertExcludesEverything(rules.children("device-transfer").single())
    }

    @Test
    fun android11AndLower_excludesEverything() {
        assertExcludesEverything(parse("res/xml/backup_rules.xml"))
    }
}
