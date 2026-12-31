package com.example.data.ai

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.model.DocumentAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

private const val TAG = "FileInspector"
const val MAX_ATTACHMENT_BYTES: Long = 1024L * 1024L * 1024L // 1 GB limit for local picker & unpacker
private const val MAX_INLINE_TEXT_CHARS = 28_000
private const val MAX_ARCHIVE_ENTRIES_LISTED = 120
private const val MAX_ARCHIVE_TEXT_PREVIEW_BYTES = 64 * 1024
private const val MAX_TOTAL_ARCHIVE_PREVIEW_CHARS = 22_000

private val ARCHIVE_EXTENSIONS = setOf(
    "zip", "7z", "tar", "gz", "tgz", "mcpack", "mcaddon", "mcworld", "mctemplate",
    "jar", "apk", "aab", "docx", "xlsx", "pptx", "epub"
)

private val TEXT_EXTENSIONS = setOf(
    "txt", "md", "json", "mcfunction", "molang", "lang", "yml", "yaml", "xml", "csv",
    "java", "kt", "kts", "js", "mjs", "ts", "tsx", "jsx", "py", "cs", "cpp", "c", "h",
    "hpp", "gd", "lua", "luau", "html", "htm", "css", "scss", "sql", "sh", "bat", "gradle",
    "properties", "toml", "ini", "cfg", "conf", "env", "log", "svg", "mcmeta"
)

object FileInspector {

    /**
     * Reads any user-selected file up to 1 GB.
     * - Archives (.zip, .mcpack, .mcaddon, .jar, .apk, etc.) are unpacked on-device via ZipInputStream.
     * - Text/code/JSON/MCFunction files are safely read (capped snippet for AI context).
     * - PDFs up to 12 MB are copied for inline Gemini multimodal PDF inspection.
     * - Larger binaries still attach cleanly with metadata & header summary.
     */
    suspend fun inspectSelectedFile(context: Context, uri: Uri): Result<DocumentAttachment> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                var displayName = "file"
                var fileSize = -1L
                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx) ?: displayName
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            fileSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

                if (fileSize > MAX_ATTACHMENT_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Ukuran file melebihi batas maksimal 1 GB (${formatSize(fileSize)}).")
                    )
                }

                val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val mimeType = resolver.getType(uri)
                    ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                    ?: "application/octet-stream"

                if (mimeType.startsWith("image/")) {
                    val savedPath = ImageUtils.persistAndScaleImage(context, uri)
                        ?: return@withContext Result.failure(IllegalStateException("Gagal memproses gambar."))
                    return@withContext Result.success(
                        DocumentAttachment(
                            uriString = savedPath,
                            displayName = displayName,
                            mimeType = mimeType,
                            sizeBytes = fileSize.coerceAtLeast(0L),
                            isImage = true
                        )
                    )
                }

                if (ext == "pdf" || mimeType == "application/pdf") {
                    if (fileSize in 1..(12L * 1024L * 1024L)) {
                        val folder = File(context.filesDir, "attachments").apply { mkdirs() }
                        val copy = File(folder, "doc_${UUID.randomUUID()}.pdf")
                        resolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(copy).use { output -> input.copyTo(output) }
                        } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca PDF."))
                        return@withContext Result.success(
                            DocumentAttachment(
                                uriString = Uri.fromFile(copy).toString(),
                                displayName = displayName,
                                mimeType = "application/pdf",
                                sizeBytes = copy.length(),
                                isPdf = true
                            )
                        )
                    } else {
                        return@withContext Result.success(
                            DocumentAttachment(
                                uriString = uri.toString(),
                                displayName = displayName,
                                mimeType = "application/pdf",
                                sizeBytes = fileSize.coerceAtLeast(0L),
                                isPdf = false,
                                textContent = "Catatan: File PDF '$displayName' berukuran ${formatSize(fileSize.coerceAtLeast(0L))}. Ukuran ini melewati batas pengiriman inline langsung ke AI cloud (~12 MB), namun file berhasil terbaca."
                            )
                        )
                    }
                }

                if (ext == "7z" || mimeType.contains("7z")) {
                    val cacheDir = File(context.cacheDir, "archives").apply { mkdirs() }
                    val tmp = File(cacheDir, "inspect_${UUID.randomUUID()}.7z")
                    try {
                        resolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(tmp).use { output -> input.copyTo(output) }
                        } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca arsip 7z."))
                        val doc = ArchiveEngine.inspectSevenZipSummary(tmp, displayName, tmp.length())
                        return@withContext Result.success(doc)
                    } finally {
                        runCatching { tmp.delete() }
                    }
                }

                if (ext == "tar" || ext == "tgz" || displayName.lowercase(Locale.ROOT).endsWith(".tar.gz") || ext == "gz") {
                    val isGz = ext != "tar"
                    val doc = resolver.openInputStream(uri)?.use { raw ->
                        ArchiveEngine.inspectTarSummary(raw, isGz, displayName, fileSize.coerceAtLeast(0L), uri.toString())
                    } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca arsip TAR/GZ."))
                    return@withContext Result.success(doc)
                }

                if (ext in ARCHIVE_EXTENSIONS || mimeType.contains("zip") || mimeType.contains("java-archive")) {
                    val unpacked = unpackArchiveSummary(context, uri, displayName, fileSize.coerceAtLeast(0L))
                    return@withContext Result.success(unpacked)
                }

                if (ext in TEXT_EXTENSIONS || mimeType.startsWith("text/") || mimeType.contains("json") || mimeType.contains("xml")) {
                    val snippet = resolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        val chars = CharArray(MAX_INLINE_TEXT_CHARS)
                        val count = reader.read(chars)
                        if (count > 0) String(chars, 0, count) else ""
                    } ?: ""
                    val truncatedNote = if (fileSize > MAX_INLINE_TEXT_CHARS) {
                        "\n\n[Catatan: file berukuran ${formatSize(fileSize)}, menampilkan $MAX_INLINE_TEXT_CHARS karakter pertama.]"
                    } else {
                        ""
                    }
                    return@withContext Result.success(
                        DocumentAttachment(
                            uriString = uri.toString(),
                            displayName = displayName,
                            mimeType = mimeType,
                            sizeBytes = fileSize.coerceAtLeast(0L),
                            textContent = snippet + truncatedNote
                        )
                    )
                }

                // Generic binary file fallback (read metadata & first bytes hex signature)
                val headerHex = resolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArray(32)
                    val read = stream.read(buf)
                    if (read > 0) buf.take(read).joinToString(" ") { "%02X".format(it) } else ""
                } ?: ""

                Result.success(
                    DocumentAttachment(
                        uriString = uri.toString(),
                        displayName = displayName,
                        mimeType = mimeType,
                        sizeBytes = fileSize.coerceAtLeast(0L),
                        textContent = "Metadata File:\n- Nama: $displayName\n- Ekstensi: .$ext\n- MIME: $mimeType\n- Ukuran: ${formatSize(fileSize.coerceAtLeast(0L))}\n- Header Hex (32 byte awal): $headerHex"
                    )
                )
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "File too large to inspect in memory", e)
                Result.failure(IllegalStateException("File terlalu besar untuk dibongkar di RAM perangkat."))
            } catch (e: Exception) {
                Log.e(TAG, "Failed inspecting file", e)
                Result.failure(e)
            }
        }

    private fun unpackArchiveSummary(
        context: Context,
        uri: Uri,
        displayName: String,
        sizeBytes: Long
    ): DocumentAttachment {
        val entries = mutableListOf<String>()
        val previews = StringBuilder()
        var totalEntries = 0
        var previewBudget = MAX_TOTAL_ARCHIVE_PREVIEW_CHARS

        context.contentResolver.openInputStream(uri)?.use { rawStream ->
            ZipInputStream(rawStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    totalEntries++
                    val name = entry.name
                    if (entries.size < MAX_ARCHIVE_ENTRIES_LISTED) {
                        val sizeStr = if (entry.size > 0) " (${formatSize(entry.size)})" else ""
                        entries.add(if (entry.isDirectory) "📁 $name" else "📄 $name$sizeStr")
                    }

                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (!entry.isDirectory && ext in TEXT_EXTENSIONS && previewBudget > 200) {
                        val readBuf = ByteArray(4096)
                        val collected = StringBuilder()
                        var bytesReadTotal = 0
                        while (bytesReadTotal < MAX_ARCHIVE_TEXT_PREVIEW_BYTES && collected.length < previewBudget) {
                            val r = zis.read(readBuf)
                            if (r <= 0) break
                            collected.append(String(readBuf, 0, r, Charsets.UTF_8))
                            bytesReadTotal += r
                        }
                        if (collected.isNotBlank()) {
                            val chunk = collected.toString().take(previewBudget.coerceAtMost(3500))
                            previews.append("\n### Isi: $name\n```$ext\n$chunk\n```\n")
                            previewBudget -= chunk.length
                        }
                    }

                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        val summary = buildString {
            append("## Hasil Bongkar Arsip: $displayName\n")
            append("- Ukuran total: ${formatSize(sizeBytes)}\n")
            append("- Jumlah entri file/folder: $totalEntries\n\n")
            append("### Daftar Isi (maks $MAX_ARCHIVE_ENTRIES_LISTED entri)\n")
            append(entries.joinToString("\n"))
            if (totalEntries > MAX_ARCHIVE_ENTRIES_LISTED) {
                append("\n... (+${totalEntries - MAX_ARCHIVE_ENTRIES_LISTED} entri lainnya)")
            }
            if (previews.isNotEmpty()) {
                append("\n\n### Cuplikan Isi File Penting\n")
                append(previews.toString())
            }
        }

        return DocumentAttachment(
            uriString = uri.toString(),
            displayName = displayName,
            mimeType = "application/zip",
            sizeBytes = sizeBytes,
            isArchive = true,
            archiveEntriesCount = totalEntries,
            textContent = summary
        )
    }

    /**
     * Saves AI-generated text/code file to Downloads/AstraOpus (API 29+) or app files directory.
     */
    suspend fun saveGeneratedFileToDownloads(
        context: Context,
        fileName: String,
        content: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val safeName = sanitizeFileName(fileName)
            val ext = safeName.substringAfterLast('.', "txt").lowercase(Locale.ROOT)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "text/plain"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AstraOpus")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal membuat file di Downloads."))
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: return@withContext Result.failure(IllegalStateException("Gagal menulis isi file."))
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Download/AstraOpus/$safeName")
            } else {
                val folder = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "AstraOpus")
                    .apply { mkdirs() }
                val dest = File(folder, safeName)
                dest.writeText(content, Charsets.UTF_8)
                Result.success(dest.absolutePath)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving generated file", e)
            Result.failure(e)
        }
    }

    fun shareGeneratedFile(context: Context, fileName: String, content: String) {
        try {
            val safeName = sanitizeFileName(fileName)
            val dir = File(context.filesDir, "attachments").apply { mkdirs() }
            val file = File(dir, safeName)
            file.writeText(content, Charsets.UTF_8)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val ext = safeName.substringAfterLast('.', "txt").lowercase(Locale.ROOT)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "text/plain"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Bagikan $safeName"))
        } catch (e: Exception) {
            Log.e(TAG, "Failed sharing generated file", e)
        }
    }

    /**
     * Quick deterministic local syntax check used by Auto-Fix pass to catch JSON & bracket mismatches.
     */
    fun detectQuickSyntaxIssues(markdownResponse: String): List<String> {
        val issues = mutableListOf<String>()
        val fileBlockRegex = Regex("```(?:file:([^\\n`]+)|([a-zA-Z0-9_+-]+))\\n([\\s\\S]*?)```")
        for (match in fileBlockRegex.findAll(markdownResponse)) {
            val label = match.groupValues[1].ifBlank { match.groupValues[2] }.trim()
            val body = match.groupValues[3]
            val lower = label.lowercase(Locale.ROOT)

            if (lower.endsWith(".json") || lower == "json" || lower.endsWith(".mcmeta")) {
                val trimmed = body.trim()
                try {
                    if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
                } catch (e: Exception) {
                    issues.add("Error sintaks JSON pada '$label': ${e.message}")
                }
            }

            if (lower.endsWith(".kt") || lower.endsWith(".java") || lower.endsWith(".js") ||
                lower.endsWith(".ts") || lower.endsWith(".cs") || lower.endsWith(".cpp")
            ) {
                val openCurly = body.count { it == '{' }
                val closeCurly = body.count { it == '}' }
                if (openCurly != closeCurly) {
                    issues.add("Jumlah kurung kurawal tidak seimbang pada '$label' ({=$openCurly, }=$closeCurly).")
                }
            }
        }
        return issues
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return cleaned.ifBlank { "output.txt" }
    }
}
