package me.azraftaohid.snapnote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class BackupRulesTest {
    private fun xmlFile(name: String): File {
        val candidates =
            listOf(
                File("src/main/res/xml/$name"),
                File("app/src/main/res/xml/$name"),
            )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate $name from ${File(".").absolutePath}")
    }

    private fun parseRoot(file: File): Element {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        doc.documentElement.normalize()
        return doc.documentElement
    }

    private fun Element.childElements(): List<Element> {
        val result = mutableListOf<Element>()
        val nodes = childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node.nodeType == Node.ELEMENT_NODE) {
                result.add(node as Element)
            }
        }
        return result
    }

    private fun assertStrictDatastoreAllowList(
        container: Element,
        label: String,
    ) {
        val children = container.childElements()
        assertEquals("$label must contain exactly one rule element", 1, children.size)
        val rule = children.single()
        assertEquals("$label must use an <include> allow-list rule", "include", rule.tagName)
        assertEquals("$label domain must be 'file'", "file", rule.getAttribute("domain"))
        assertEquals("$label path must be 'datastore/'", "datastore/", rule.getAttribute("path"))
    }

    @Test
    fun backupRulesXml_isStrictDatastoreAllowList() {
        val root = parseRoot(xmlFile("backup_rules.xml"))
        assertEquals("full-backup-content", root.tagName)
        assertStrictDatastoreAllowList(root, "backup_rules.xml")
    }

    @Test
    fun dataExtractionRulesXml_isStrictDatastoreAllowListForCloudBackupAndDeviceTransfer() {
        val root = parseRoot(xmlFile("data_extraction_rules.xml"))
        assertEquals("data-extraction-rules", root.tagName)

        val sections = root.childElements()
        assertEquals(
            "data_extraction_rules.xml must declare cloud-backup and device-transfer sections",
            setOf("cloud-backup", "device-transfer"),
            sections.map { it.tagName }.toSet(),
        )
        assertTrue(sections.size == 2)

        sections.forEach { section ->
            assertStrictDatastoreAllowList(section, "data_extraction_rules.xml/<${section.tagName}>")
        }
    }
}
