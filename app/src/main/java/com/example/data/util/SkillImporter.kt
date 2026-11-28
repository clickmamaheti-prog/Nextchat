package com.example.data.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.SkillEntity
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.StringReader
import java.util.UUID
import java.util.zip.ZipInputStream

data class SkillImportResult(
    val imported: List<SkillEntity>,
    val errors: List<String>
)

class SkillImporter(
    private val context: Context? = null
) {

    fun importFromUris(uris: List<Uri>): SkillImportResult {
        val ctx = context ?: return SkillImportResult(
            imported = emptyList(),
            errors = listOf("Context aplikasi tidak tersedia untuk membaca file.")
        )
        val imported = mutableListOf<SkillEntity>()
        val errors = mutableListOf<String>()

        uris.forEach { uri ->
            val displayName = resolveDisplayName(ctx, uri)
            val result = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { stream ->
                    importFromStream(displayName, stream)
                } ?: SkillImportResult(
                    imported = emptyList(),
                    errors = listOf("$displayName: Gagal membuka stream file.")
                )
            }.getOrElse { err ->
                SkillImportResult(
                    imported = emptyList(),
                    errors = listOf("$displayName: ${err.localizedMessage ?: "Gagal membaca file."}")
                )
            }
            imported.addAll(result.imported)
            errors.addAll(result.errors)
        }

        return SkillImportResult(imported = imported, errors = errors)
    }

    fun importFromStream(fileName: String, inputStream: InputStream): SkillImportResult {
        val cleanName = fileName.trim().ifBlank { "skill.txt" }
        val ext = cleanName.substringAfterLast('.', "").lowercase()
        if (ext !in SUPPORTED_EXTENSIONS) {
            return SkillImportResult(
                imported = emptyList(),
                errors = listOf("$cleanName: Format .$ext tidak didukung.")
            )
        }

        if (ext == "zip") {
            return importZipArchive(cleanName, inputStream)
        }

        val bytes = readBoundedBytes(inputStream, MAX_SINGLE_FILE_BYTES)
            ?: return SkillImportResult(
                imported = emptyList(),
                errors = listOf("$cleanName: Ukuran file melebihi batas 512 KB.")
            )

        if (bytes.isEmpty()) {
            return SkillImportResult(
                imported = emptyList(),
                errors = listOf("$cleanName: File kosong.")
            )
        }

        if (containsBinaryNullBytes(bytes)) {
            return SkillImportResult(
                imported = emptyList(),
                errors = listOf("$cleanName: File berisi data biner yang tidak valid untuk skill teks.")
            )
        }

        val rawText = bytes.toString(Charsets.UTF_8).trim()
        if (rawText.isBlank()) {
            return SkillImportResult(
                imported = emptyList(),
                errors = listOf("$cleanName: Konten skill kosong.")
            )
        }

        return parseSingleSkill(cleanName, ext, rawText).fold(
            onSuccess = { SkillImportResult(listOf(it), emptyList()) },
            onFailure = { SkillImportResult(emptyList(), listOf("$cleanName: ${it.message ?: "Struktur tidak valid."}")) }
        )
    }

    private fun importZipArchive(zipName: String, inputStream: InputStream): SkillImportResult {
        val imported = mutableListOf<SkillEntity>()
        val errors = mutableListOf<String>()
        val virtualRoot = File("/virtual_skill_sandbox").canonicalFile
        var entryCount = 0
        var totalUncompressedBytes = 0L

        return runCatching {
            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val entryName = entry.name
                    if (!isSafeZipEntryPath(virtualRoot, entryName)) {
                        return SkillImportResult(
                            imported = emptyList(),
                            errors = listOf("$zipName: Ditolak demi keamanan — terdeteksi path traversal berbahaya ($entryName).")
                        )
                    }

                    if (!entry.isDirectory) {
                        entryCount++
                        if (entryCount > MAX_ZIP_ENTRIES) {
                            return SkillImportResult(
                                imported = imported,
                                errors = errors + "$zipName: Terlalu banyak file di dalam arsip ZIP (maks $MAX_ZIP_ENTRIES)."
                            )
                        }

                        val leafName = entryName.substringAfterLast('/')
                        val ext = leafName.substringAfterLast('.', "").lowercase()
                        if (ext in SINGLE_FILE_EXTENSIONS && !leafName.startsWith("._")) {
                            val remaining = (MAX_ZIP_TOTAL_BYTES - totalUncompressedBytes).coerceAtMost(MAX_SINGLE_FILE_BYTES.toLong()).toInt()
                            val bytes = readBoundedBytes(zis, remaining)
                            if (bytes == null) {
                                errors.add("$zipName -> $leafName: Melebihi batas ukuran ZIP aman (2 MB total).")
                            } else {
                                totalUncompressedBytes += bytes.size
                                if (bytes.isNotEmpty() && !containsBinaryNullBytes(bytes)) {
                                    val text = bytes.toString(Charsets.UTF_8).trim()
                                    if (text.isNotBlank()) {
                                        parseSingleSkill(
                                            fileName = "$zipName/$leafName",
                                            ext = ext,
                                            rawText = text,
                                            formatOverride = "ZIP→${ext.uppercase()}"
                                        ).onSuccess { imported.add(it) }
                                            .onFailure { errors.add("$leafName: ${it.message}") }
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (imported.isEmpty() && errors.isEmpty()) {
                SkillImportResult(
                    imported = emptyList(),
                    errors = listOf("$zipName: Tidak ditemukan file skill yang valid (.md, .txt, .json, .yaml, .xml, .toml, .js, .ts, .py) di dalam ZIP.")
                )
            } else {
                SkillImportResult(imported = imported, errors = errors)
            }
        }.getOrElse { err ->
            SkillImportResult(
                imported = imported,
                errors = errors + "$zipName: Arsip ZIP rusak atau tidak dapat dibaca (${err.localizedMessage ?: "invalid zip"})."
            )
        }
    }

    private fun parseSingleSkill(
        fileName: String,
        ext: String,
        rawText: String,
        formatOverride: String? = null
    ): Result<SkillEntity> = runCatching {
        val now = System.currentTimeMillis()
        val leafName = fileName.substringAfterLast('/')
        val baseTitle = leafName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
            .replaceFirstChar { it.uppercase() }

        val (name, description, bodyContent) = when (ext) {
            "json" -> parseJsonSkill(baseTitle, rawText)
            "yaml", "yml" -> parseYamlSkill(baseTitle, rawText)
            "xml" -> parseXmlSkill(baseTitle, rawText)
            "toml" -> parseTomlSkill(baseTitle, rawText)
            "md", "txt" -> parseMarkdownOrTextSkill(baseTitle, rawText)
            "js", "ts", "py" -> parseCodeDefinitionSkill(baseTitle, ext, rawText)
            else -> throw IllegalArgumentException("Format .$ext tidak didukung.")
        }

        SkillEntity(
            id = "skill_${UUID.randomUUID()}",
            name = name.trim().ifBlank { baseTitle }.take(80),
            description = description.trim().ifBlank { "Skill eksternal dari $leafName" }.take(220),
            sourceFileName = fileName.take(140),
            format = formatOverride ?: ext.uppercase(),
            content = bodyContent.take(MAX_STORED_SKILL_CHARS),
            isEnabled = true,
            createdAt = now,
            updatedAt = now
        )
    }

    private fun parseJsonSkill(defaultName: String, raw: String): Triple<String, String, String> {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val name = obj.optString("name").ifBlank { obj.optString("title") }.ifBlank { defaultName }
            val desc = obj.optString("description").ifBlank { obj.optString("summary") }
            val prompt = obj.optString("instructions")
                .ifBlank { obj.optString("prompt") }
                .ifBlank { obj.optString("content") }
                .ifBlank { obj.toString(2) }
            Triple(name, desc, prompt)
        } else if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            Triple(defaultName, "Daftar definisi skill JSON (${arr.length()} entri)", arr.toString(2))
        } else {
            throw IllegalArgumentException("JSON harus diawali '{' atau '['.")
        }
    }

    private fun parseYamlSkill(defaultName: String, raw: String): Triple<String, String, String> {
        val lines = raw.lines().filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
        val hasStructure = lines.any { it.contains(":") || it.trimStart().startsWith("-") }
        require(hasStructure) { "Struktur YAML tidak valid." }

        var name = defaultName
        var desc = ""
        for (line in lines.take(25)) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("name:", ignoreCase = true) ->
                    name = trimmed.substringAfter(":").trim().trim('"', '\'')
                trimmed.startsWith("title:", ignoreCase = true) && name == defaultName ->
                    name = trimmed.substringAfter(":").trim().trim('"', '\'')
                trimmed.startsWith("description:", ignoreCase = true) ->
                    desc = trimmed.substringAfter(":").trim().trim('"', '\'')
            }
        }
        return Triple(name, desc, raw)
    }

    private fun parseXmlSkill(defaultName: String, raw: String): Triple<String, String, String> {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(raw))

        var name = ""
        var desc = ""
        var currentTag = ""
        var event = parser.eventType
        var rootSeen = false

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    rootSeen = true
                    currentTag = parser.name.lowercase()
                }
                XmlPullParser.TEXT -> {
                    val txt = parser.text?.trim().orEmpty()
                    if (txt.isNotEmpty()) {
                        if ((currentTag == "name" || currentTag == "title") && name.isBlank()) {
                            name = txt
                        } else if ((currentTag == "description" || currentTag == "summary") && desc.isBlank()) {
                            desc = txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> currentTag = ""
            }
            event = parser.next()
        }
        require(rootSeen) { "Dokumen XML tidak memiliki elemen root." }
        return Triple(name.ifBlank { defaultName }, desc, raw)
    }

    private fun parseTomlSkill(defaultName: String, raw: String): Triple<String, String, String> {
        val meaningful = raw.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val valid = meaningful.any {
            (it.startsWith("[") && it.endsWith("]")) || it.contains("=")
        }
        require(valid) { "Struktur TOML tidak valid (tidak ditemukan section atau pasangan key = value)." }

        var name = defaultName
        var desc = ""
        for (line in meaningful.take(30)) {
            if (!line.contains("=")) continue
            val key = line.substringBefore("=").trim().lowercase()
            val value = line.substringAfter("=").trim().trim('"', '\'')
            if ((key == "name" || key == "title") && value.isNotEmpty()) name = value
            if (key == "description" && value.isNotEmpty()) desc = value
        }
        return Triple(name, desc, raw)
    }

    private fun parseMarkdownOrTextSkill(defaultName: String, raw: String): Triple<String, String, String> {
        var name = defaultName
        var desc = ""
        val lines = raw.lines()

        // Extract YAML frontmatter if present
        if (lines.firstOrNull()?.trim() == "---") {
            val endIdx = lines.drop(1).indexOfFirst { it.trim() == "---" }
            if (endIdx > 0) {
                lines.subList(1, endIdx + 1).forEach { fmLine ->
                    val trimmed = fmLine.trim()
                    if (trimmed.startsWith("name:", ignoreCase = true)) {
                        name = trimmed.substringAfter(":").trim().trim('"', '\'')
                    } else if (trimmed.startsWith("description:", ignoreCase = true)) {
                        desc = trimmed.substringAfter(":").trim().trim('"', '\'')
                    }
                }
            }
        }

        if (name == defaultName) {
            val heading = lines.firstOrNull { it.trimStart().startsWith("#") }
                ?.trimStart('#', ' ')
                ?.trim()
            if (!heading.isNullOrBlank()) name = heading
        }

        if (desc.isBlank()) {
            desc = lines.firstOrNull { line ->
                val t = line.trim()
                t.isNotEmpty() && t != "---" && !t.startsWith("#") && !t.startsWith("name:") && !t.startsWith("description:")
            }.orEmpty()
        }

        return Triple(name, desc, raw)
    }

    private fun parseCodeDefinitionSkill(
        defaultName: String,
        ext: String,
        raw: String
    ): Triple<String, String, String> {
        // Code files (.js, .ts, .py) are strictly stored as declarative reference/context only — never executed.
        val firstDocLine = raw.lines()
            .map { it.trim() }
            .firstOrNull { line ->
                line.startsWith("//") || line.startsWith("#") || line.startsWith("*") || line.startsWith("\"\"\"")
            }
            ?.trimStart('/', '#', '*', '"', ' ')
            ?.trim()
            .orEmpty()

        val desc = if (firstDocLine.isNotBlank()) {
            "$firstDocLine (Referensi statis .${ext}, tidak dieksekusi)"
        } else {
            "Definisi skill .${ext} (konteks statis aman, tidak dieksekusi)"
        }

        val wrappedContent = buildString {
            appendLine("[Static Skill Reference (${ext.uppercase()}) — Read-only context, never executed]")
            append(raw)
        }
        return Triple(defaultName, desc, wrappedContent)
    }

    private fun resolveDisplayName(ctx: Context, uri: Uri): String {
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "imported_skill.txt"
    }

    private fun containsBinaryNullBytes(bytes: ByteArray): Boolean = bytes.any { it == 0.toByte() }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    companion object {
        val SINGLE_FILE_EXTENSIONS = setOf("md", "txt", "json", "yaml", "yml", "xml", "toml", "js", "ts", "py")
        val SUPPORTED_EXTENSIONS = SINGLE_FILE_EXTENSIONS + "zip"
        const val MAX_SINGLE_FILE_BYTES = 512 * 1024
        const val MAX_ZIP_TOTAL_BYTES = 2 * 1024 * 1024
        const val MAX_ZIP_ENTRIES = 25
        const val MAX_STORED_SKILL_CHARS = 24_000

        fun isSafeZipEntryPath(virtualRoot: File, entryName: String): Boolean {
            if (entryName.isBlank()) return false
            if (entryName.startsWith("/") || entryName.startsWith("\\")) return false
            if (entryName.contains("..") || entryName.contains('\\')) return false
            return runCatching {
                val target = File(virtualRoot, entryName).canonicalFile
                target.path.startsWith(virtualRoot.canonicalPath + File.separator) ||
                    target.path == virtualRoot.canonicalPath
            }.getOrDefault(false)
        }
    }
}
