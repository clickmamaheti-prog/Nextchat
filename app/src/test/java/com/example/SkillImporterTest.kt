package com.example

import com.example.data.util.SkillImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SkillImporterTest {

    private val importer = SkillImporter()

    @Test
    fun `imports markdown yaml json xml toml and code definitions safely`() {
        val md = """
            ---
            name: Kotlin Architect
            description: Panduan arsitektur MVVM
            ---
            # Details
            Always use Flow and Room.
        """.trimIndent()
        val mdRes = importer.importFromStream("architect.md", md.byteInputStream())
        assertTrue(mdRes.errors.isEmpty())
        assertEquals("Kotlin Architect", mdRes.imported.single().name)
        assertEquals("MD", mdRes.imported.single().format)

        val json = """{"name":"API Helper","description":"Format REST JSON","instructions":"Return valid JSON."}"""
        val jsonRes = importer.importFromStream("helper.json", json.byteInputStream())
        assertTrue(jsonRes.errors.isEmpty())
        assertEquals("API Helper", jsonRes.imported.single().name)

        val yaml = "name: Security Audit\ndescription: Checks OWASP top 10\nrules:\n  - no hardcoded secrets"
        val yamlRes = importer.importFromStream("security.yaml", yaml.byteInputStream())
        assertTrue(yamlRes.errors.isEmpty())
        assertEquals("Security Audit", yamlRes.imported.single().name)

        val xml = "<skill><name>XML Validator</name><description>Strict schema</description></skill>"
        val xmlRes = importer.importFromStream("schema.xml", xml.byteInputStream())
        assertTrue(xmlRes.errors.isEmpty())
        assertEquals("XML Validator", xmlRes.imported.single().name)

        val toml = "name = \"TOML Formatter\"\ndescription = \"Cargo config helper\"\n[rules]\nstrict = true"
        val tomlRes = importer.importFromStream("cargo.toml", toml.byteInputStream())
        assertTrue(tomlRes.errors.isEmpty())
        assertEquals("TOML Formatter", tomlRes.imported.single().name)

        val py = "# Python data analyzer helper\ndef analyze():\n    return True"
        val pyRes = importer.importFromStream("analyzer.py", py.byteInputStream())
        assertTrue(pyRes.errors.isEmpty())
        assertTrue(pyRes.imported.single().content.contains("never executed"))
    }

    @Test
    fun `extracts valid zip bundle and rejects zip path traversal`() {
        val validZipBytes = buildZip(
            "prompts/review.md" to "# Code Review\nCheck null safety.",
            "config/rules.json" to """{"name":"Lint Rules","description":"Zero warnings","prompt":"Enforce strict lint."}"""
        )
        val validRes = importer.importFromStream("bundle.zip", ByteArrayInputStream(validZipBytes))
        assertTrue(validRes.errors.isEmpty())
        assertEquals(2, validRes.imported.size)

        val maliciousZip = buildZip(
            "../../etc/passwd.md" to "# Attack",
            "safe.md" to "# Safe"
        )
        val badRes = importer.importFromStream("evil.zip", ByteArrayInputStream(maliciousZip))
        assertTrue(badRes.imported.isEmpty())
        assertTrue(badRes.errors.any { it.contains("path traversal", ignoreCase = true) })
    }

    @Test
    fun `rejects malformed json xml empty files and unsupported extensions`() {
        val badJson = importer.importFromStream("broken.json", "{not_valid_json".byteInputStream())
        assertTrue(badJson.imported.isEmpty())
        assertTrue(badJson.errors.isNotEmpty())

        val badXml = importer.importFromStream("broken.xml", "<skill><unclosed></skill>".byteInputStream())
        assertTrue(badXml.imported.isEmpty())
        assertTrue(badXml.errors.isNotEmpty())

        val unsupported = importer.importFromStream("malware.exe", "MZ...".byteInputStream())
        assertTrue(unsupported.imported.isEmpty())
        assertTrue(unsupported.errors.single().contains("tidak didukung"))

        val empty = importer.importFromStream("empty.txt", "".byteInputStream())
        assertTrue(empty.imported.isEmpty())
        assertTrue(empty.errors.isNotEmpty())
    }

    private fun buildZip(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
