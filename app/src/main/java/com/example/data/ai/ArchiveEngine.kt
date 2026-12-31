package com.example.data.ai

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.model.DocumentAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val TAG = "ArchiveEngine"
private const val MAX_MOD_PNG_ASSETS = 80
private const val MAX_MOD_SINGLE_PNG_BYTES = 2 * 1024 * 1024L
private const val MAX_ARCHIVE_CONVERT_BYTES = 1024L * 1024L * 1024L // 1 GB max local handling
private const val MAX_TEXT_PREVIEW_BYTES = 48 * 1024
private const val MAX_TOTAL_PREVIEW_CHARS = 20_000
private const val MAX_ENTRIES_LISTED = 120

private val MOD_TEXT_EXTENSIONS = setOf(
    "json", "toml", "yml", "yaml", "mcmeta", "mcfunction", "lang", "info", "properties", "js", "ts", "txt", "md", "xml"
)

enum class ArchiveFormat(
    val ext: String,
    val label: String,
    val mimeType: String
) {
    ZIP("zip", ".zip", "application/zip"),
    SEVEN_Z("7z", ".7z", "application/x-7z-compressed"),
    MCADDON("mcaddon", ".mcaddon", "application/octet-stream"),
    MCPACK("mcpack", ".mcpack", "application/octet-stream"),
    JAR("jar", ".jar", "application/java-archive"),
    TAR_GZ("tar.gz", ".tar.gz", "application/gzip"),
    TAR("tar", ".tar", "application/x-tar")
}

data class VirtualFileEntry(
    val path: String,
    val bytes: ByteArray
)

data class ModInspectionResult(
    val displayName: String,
    val sourceUri: String,
    val sizeBytes: Long,
    val detectedKind: String,
    val modName: String,
    val modId: String,
    val totalEntries: Int,
    val extractedTexturesCount: Int,
    val recipesCount: Int,
    val classesCount: Int,
    val assetsDirPath: String?,
    val aiContextSummary: String
)

enum class McPlatform { JAVA, BEDROCK }

data class McTargetVersion(
    val id: String,
    val label: String,
    val platform: McPlatform,
    val javaPackFormat: Int = 48,
    val javaApiVersion: String = "1.21",
    val bedrockEngine: List<Int> = listOf(1, 21, 0),
    val bedrockScriptVersion: String = "1.14.0",
    val bedrockFormatVersion: String = "1.21.0"
)

data class VersionPatchReport(
    val savedPath: String,
    val modifiedFilesCount: Int,
    val renamedFoldersCount: Int,
    val summaryLines: List<String>,
    val hasCompiledJavaClasses: Boolean
)

data class PickedMergeFile(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val detectedRole: String
)

data class MergeArchiveReport(
    val savedPath: String,
    val shareUri: String,
    val format: ArchiveFormat,
    val totalMergedFiles: Int,
    val linkedBpToRp: Boolean,
    val summaryLines: List<String>
)

val MC_JAVA_TARGET_VERSIONS = listOf(
    McTargetVersion("java_1_21_5", "Java 1.21.5", McPlatform.JAVA, javaPackFormat = 71, javaApiVersion = "1.21.5"),
    McTargetVersion("java_1_21_4", "Java 1.21.4", McPlatform.JAVA, javaPackFormat = 61, javaApiVersion = "1.21.4"),
    McTargetVersion("java_1_21_1", "Java 1.21.1", McPlatform.JAVA, javaPackFormat = 48, javaApiVersion = "1.21"),
    McTargetVersion("java_1_20_6", "Java 1.20.6", McPlatform.JAVA, javaPackFormat = 41, javaApiVersion = "1.20.6"),
    McTargetVersion("java_1_20_4", "Java 1.20.4", McPlatform.JAVA, javaPackFormat = 26, javaApiVersion = "1.20.4"),
    McTargetVersion("java_1_20_1", "Java 1.20.1", McPlatform.JAVA, javaPackFormat = 15, javaApiVersion = "1.20"),
    McTargetVersion("java_1_19_4", "Java 1.19.4", McPlatform.JAVA, javaPackFormat = 12, javaApiVersion = "1.19"),
    McTargetVersion("java_1_18_2", "Java 1.18.2", McPlatform.JAVA, javaPackFormat = 9, javaApiVersion = "1.18"),
    McTargetVersion("java_1_16_5", "Java 1.16.5", McPlatform.JAVA, javaPackFormat = 6, javaApiVersion = "1.16")
)

val MC_BEDROCK_TARGET_VERSIONS = listOf(
    McTargetVersion("be_1_21_60", "Bedrock 1.21.60", McPlatform.BEDROCK, bedrockEngine = listOf(1, 21, 60), bedrockScriptVersion = "1.17.0", bedrockFormatVersion = "1.21.60"),
    McTargetVersion("be_1_21_50", "Bedrock 1.21.50", McPlatform.BEDROCK, bedrockEngine = listOf(1, 21, 50), bedrockScriptVersion = "1.16.0", bedrockFormatVersion = "1.21.50"),
    McTargetVersion("be_1_21_0", "Bedrock 1.21.0", McPlatform.BEDROCK, bedrockEngine = listOf(1, 21, 0), bedrockScriptVersion = "1.14.0", bedrockFormatVersion = "1.21.0"),
    McTargetVersion("be_1_20_80", "Bedrock 1.20.80", McPlatform.BEDROCK, bedrockEngine = listOf(1, 20, 80), bedrockScriptVersion = "1.10.0", bedrockFormatVersion = "1.20.80"),
    McTargetVersion("be_1_20_50", "Bedrock 1.20.50", McPlatform.BEDROCK, bedrockEngine = listOf(1, 20, 50), bedrockScriptVersion = "1.7.0", bedrockFormatVersion = "1.20.50"),
    McTargetVersion("be_1_19_80", "Bedrock 1.19.80", McPlatform.BEDROCK, bedrockEngine = listOf(1, 19, 80), bedrockScriptVersion = "1.1.0", bedrockFormatVersion = "1.19.80")
)

private val JAVA_121_FOLDER_RENAMES = listOf(
    "/functions/" to "/function/",
    "/recipes/" to "/recipe/",
    "/loot_tables/" to "/loot_table/",
    "/advancements/" to "/advancement/",
    "/predicates/" to "/predicate/",
    "/item_modifiers/" to "/item_modifier/",
    "/tags/functions/" to "/tags/function/",
    "/tags/items/" to "/tags/item/",
    "/tags/blocks/" to "/tags/block/",
    "/tags/entity_types/" to "/tags/entity_type/"
)

object ArchiveEngine {

    private val FENCED_FILE_REGEX = Regex("```file:([^\\n`]+)\\r?\\n([\\s\\S]*?)```")

    fun extractFencedFiles(markdown: String): List<VirtualFileEntry> {
        val results = LinkedHashMap<String, VirtualFileEntry>()
        for (match in FENCED_FILE_REGEX.findAll(markdown)) {
            val rawPath = match.groupValues[1].trim()
            val body = match.groupValues[2]
            val safePath = sanitizeRelativePath(rawPath)
            if (safePath.isNotBlank()) {
                results[safePath] = VirtualFileEntry(
                    path = safePath,
                    bytes = body.toByteArray(Charsets.UTF_8)
                )
            }
        }
        return results.values.toList()
    }

    fun isMinecraftProject(entries: List<VirtualFileEntry>): Boolean {
        return entries.any { entry ->
            val p = entry.path.lowercase(Locale.ROOT)
            p.endsWith("manifest.json") ||
                p.endsWith(".mcfunction") ||
                p.endsWith("pack.mcmeta") ||
                p.endsWith("plugin.yml") ||
                p.contains("behavior_pack") ||
                p.contains("resource_pack") ||
                p.startsWith("bp/") ||
                p.startsWith("rp/")
        }
    }

    fun isBedrockAddonProject(entries: List<VirtualFileEntry>): Boolean {
        return entries.any { entry ->
            val p = entry.path.lowercase(Locale.ROOT)
            (p.endsWith("manifest.json") && !p.contains("meta-inf")) ||
                p.contains("behavior_pack") ||
                p.contains("resource_pack") ||
                p.startsWith("bp/") ||
                p.startsWith("rp/")
        }
    }

    fun suggestPrimaryFormat(entries: List<VirtualFileEntry>): ArchiveFormat {
        val lowers = entries.map { it.path.lowercase(Locale.ROOT) }
        return when {
            isBedrockAddonProject(entries) -> ArchiveFormat.MCADDON
            lowers.any {
                it == "fabric.mod.json" ||
                    it == "meta-inf/mods.toml" ||
                    it == "meta-inf/neoforge.mods.toml" ||
                    it == "plugin.yml" ||
                    it == "paper-plugin.yml" ||
                    it.endsWith(".class")
            } -> ArchiveFormat.JAR
            else -> ArchiveFormat.ZIP
        }
    }

    /**
     * Normalizes Bedrock add-on entries into clean `behavior_pack/` and `resource_pack/` folders,
     * guarantees unique UUID v4 values across manifests, and links BP -> RP dependency UUIDs so
     * Minecraft Bedrock imports the single `.mcaddon` smoothly.
     */
    fun normalizeBedrockAddonEntries(entries: List<VirtualFileEntry>): Pair<List<VirtualFileEntry>, Boolean> {
        val mapped = LinkedHashMap<String, VirtualFileEntry>()
        val hasExplicitFolder = entries.any { e ->
            val l = e.path.lowercase(Locale.ROOT)
            l.startsWith("behavior_pack") || l.startsWith("resource_pack") ||
                l.startsWith("bp/") || l.startsWith("rp/") ||
                l.startsWith("behaviors/") || l.startsWith("resources/")
        }

        // If user/AI emitted flat files with a single manifest.json, inspect module type
        val flatFolderPrefix = if (!hasExplicitFolder) {
            val rootManifest = entries.firstOrNull {
                it.path.equals("manifest.json", ignoreCase = true)
            }
            if (rootManifest != null) {
                when (detectBedrockPackTypeFromManifestBytes(rootManifest.bytes)) {
                    "RP" -> "resource_pack/"
                    "BP" -> "behavior_pack/"
                    else -> ""
                }
            } else ""
        } else ""

        for (entry in entries) {
            val clean = sanitizeRelativePath(entry.path)
            if (clean.isBlank()) continue
            val lower = clean.lowercase(Locale.ROOT)
            val normalizedPath = when {
                lower.startsWith("bp/") -> "behavior_pack/${clean.substring(3)}"
                lower.startsWith("behavior/") -> "behavior_pack/${clean.substring(9)}"
                lower.startsWith("behaviors/") -> "behavior_pack/${clean.substring(10)}"
                lower.startsWith("rp/") -> "resource_pack/${clean.substring(3)}"
                lower.startsWith("resource/") -> "resource_pack/${clean.substring(9)}"
                lower.startsWith("resources/") -> "resource_pack/${clean.substring(10)}"
                flatFolderPrefix.isNotEmpty() -> "$flatFolderPrefix$clean"
                else -> clean
            }
            mapped[normalizedPath] = VirtualFileEntry(normalizedPath, entry.bytes)
        }

        // Auto-link BP manifest -> RP manifest UUID and ensure distinct valid UUIDs
        val bpManifestKeys = mapped.keys.filter {
            val l = it.lowercase(Locale.ROOT)
            l.endsWith("/manifest.json") && !l.contains("meta-inf") &&
                (l.contains("behavior") || detectBedrockPackTypeFromManifestBytes(mapped[it]!!.bytes) == "BP")
        }
        val rpManifestKeys = mapped.keys.filter {
            val l = it.lowercase(Locale.ROOT)
            l.endsWith("/manifest.json") && !l.contains("meta-inf") &&
                (l.contains("resource") || detectBedrockPackTypeFromManifestBytes(mapped[it]!!.bytes) == "RP")
        }

        val usedUuids = HashSet<String>()
        fun uniqueUuid(candidate: String): String {
            val trimmed = candidate.trim()
            val isValid = runCatching { UUID.fromString(trimmed) }.isSuccess
            return if (isValid && usedUuids.add(trimmed.lowercase(Locale.ROOT))) {
                trimmed
            } else {
                var fresh = UUID.randomUUID().toString()
                while (!usedUuids.add(fresh.lowercase(Locale.ROOT))) {
                    fresh = UUID.randomUUID().toString()
                }
                fresh
            }
        }

        val rpHeaderInfos = mutableListOf<Pair<String, org.json.JSONArray>>()
        for (rpKey in rpManifestKeys) {
            val raw = mapped[rpKey] ?: continue
            runCatching {
                val root = JSONObject(String(raw.bytes, Charsets.UTF_8))
                val header = root.optJSONObject("header") ?: return@runCatching
                val headerUuid = uniqueUuid(header.optString("uuid", ""))
                header.put("uuid", headerUuid)
                val versionArr = header.optJSONArray("version") ?: org.json.JSONArray().apply {
                    put(1); put(0); put(0)
                }
                root.optJSONArray("modules")?.let { mods ->
                    for (i in 0 until mods.length()) {
                        val m = mods.optJSONObject(i) ?: continue
                        m.put("uuid", uniqueUuid(m.optString("uuid", "")))
                    }
                }
                rpHeaderInfos.add(headerUuid to versionArr)
                mapped[rpKey] = VirtualFileEntry(rpKey, root.toString(2).toByteArray(Charsets.UTF_8))
            }
        }

        var linkedAny = false
        for (bpKey in bpManifestKeys) {
            val raw = mapped[bpKey] ?: continue
            runCatching {
                val root = JSONObject(String(raw.bytes, Charsets.UTF_8))
                val header = root.optJSONObject("header") ?: return@runCatching
                header.put("uuid", uniqueUuid(header.optString("uuid", "")))
                root.optJSONArray("modules")?.let { mods ->
                    for (i in 0 until mods.length()) {
                        val m = mods.optJSONObject(i) ?: continue
                        m.put("uuid", uniqueUuid(m.optString("uuid", "")))
                    }
                }

                if (rpHeaderInfos.isNotEmpty()) {
                    val deps = root.optJSONArray("dependencies") ?: org.json.JSONArray().also {
                        root.put("dependencies", it)
                    }
                    // Keep script module dependencies (e.g. @minecraft/server) and valid existing UUID deps
                    val existingUuids = HashSet<String>()
                    for (i in 0 until deps.length()) {
                        val d = deps.optJSONObject(i) ?: continue
                        val u = d.optString("uuid", "").lowercase(Locale.ROOT)
                        if (u.isNotBlank()) existingUuids.add(u)
                    }
                    for ((rpUuid, rpVer) in rpHeaderInfos) {
                        if (rpUuid.lowercase(Locale.ROOT) !in existingUuids) {
                            deps.put(
                                JSONObject().apply {
                                    put("uuid", rpUuid)
                                    put("version", rpVer)
                                }
                            )
                            linkedAny = true
                        } else {
                            linkedAny = true
                        }
                    }
                }
                mapped[bpKey] = VirtualFileEntry(bpKey, root.toString(2).toByteArray(Charsets.UTF_8))
            }
        }

        return mapped.values.toList() to linkedAny
    }

    private fun detectBedrockPackTypeFromManifestBytes(bytes: ByteArray): String? = runCatching {
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val modules = root.optJSONArray("modules") ?: return null
        var hasRp = false
        var hasBp = false
        for (i in 0 until modules.length()) {
            val t = modules.optJSONObject(i)?.optString("type", "").orEmpty().lowercase(Locale.ROOT)
            when (t) {
                "resources" -> hasRp = true
                "data", "script" -> hasBp = true
            }
        }
        when {
            hasBp -> "BP"
            hasRp -> "RP"
            else -> null
        }
    }.getOrNull()

    fun suggestBaseName(entries: List<VirtualFileEntry>, fallback: String = "astraopus_pack"): String {
        val manifest = entries.firstOrNull { it.path.endsWith("manifest.json", ignoreCase = true) }
        if (manifest != null) {
            runCatching {
                val name = JSONObject(String(manifest.bytes, Charsets.UTF_8))
                    .optJSONObject("header")
                    ?.optString("name", "")
                    .orEmpty()
                if (name.isNotBlank()) return sanitizeBaseName(name)
            }
        }
        val firstName = entries.firstOrNull()?.path
            ?.substringBefore('/')
            ?.substringBeforeLast('.')
            .orEmpty()
        return if (firstName.isNotBlank() && firstName.length >= 2) {
            sanitizeBaseName(firstName)
        } else {
            fallback
        }
    }

    fun mergeWithExtractedAssets(
        aiEntries: List<VirtualFileEntry>,
        assetsDirPath: String?
    ): List<VirtualFileEntry> {
        val map = LinkedHashMap<String, VirtualFileEntry>()
        // Put extracted real PNG assets first so AI JSON/overrides coexist cleanly
        if (!assetsDirPath.isNullOrBlank()) {
            val root = File(assetsDirPath)
            if (root.exists() && root.isDirectory) {
                root.walkTopDown()
                    .filter { it.isFile }
                    .forEach { file ->
                        val rel = file.relativeTo(root).path.replace('\\', '/')
                        val safeRel = sanitizeRelativePath(rel)
                        if (safeRel.isNotBlank() && file.length() <= MAX_MOD_SINGLE_PNG_BYTES) {
                            map[safeRel] = VirtualFileEntry(safeRel, file.readBytes())
                        }
                    }
            }
        }
        for (entry in aiEntries) {
            val safe = sanitizeRelativePath(entry.path)
            if (safe.isNotBlank()) {
                map[safe] = entry.copy(path = safe)
            }
        }
        return map.values.toList()
    }

    /**
     * Packages in-memory virtual files into a real .zip, .7z, .mcaddon, .mcpack, .jar, .tar, or .tar.gz
     * and writes it to Downloads/AstraOpus.
     */
    suspend fun buildArchiveToDownloads(
        context: Context,
        baseName: String,
        format: ArchiveFormat,
        entries: List<VirtualFileEntry>
    ): Result<String> = withContext(Dispatchers.IO) {
        if (entries.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Tidak ada file untuk dipaketkan."))
        }
        val cleanBase = sanitizeBaseName(baseName)
        val finalName = "$cleanBase.${format.ext}"
        val cacheDir = File(context.cacheDir, "archives").apply { mkdirs() }
        val tempOut = File(cacheDir, "out_${UUID.randomUUID()}.${format.ext}")

        try {
            writeEntriesToFile(tempOut, format, entries)
            val savedPath = persistTempFileToDownloads(context, tempOut, finalName, format.mimeType)
            Result.success(savedPath)
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "OOM creating archive", e)
            Result.failure(IllegalStateException("Memori perangkat tidak cukup untuk membuat arsip sebesar ini."))
        } catch (e: Exception) {
            Log.e(TAG, "Failed creating archive $finalName", e)
            Result.failure(e)
        } finally {
            runCatching { tempOut.delete() }
        }
    }

    suspend fun buildArchiveForShare(
        context: Context,
        baseName: String,
        format: ArchiveFormat,
        entries: List<VirtualFileEntry>
    ): Result<Uri> = withContext(Dispatchers.IO) {
        if (entries.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Tidak ada file untuk dibagikan."))
        }
        val cleanBase = sanitizeBaseName(baseName)
        val finalName = "$cleanBase.${format.ext}"
        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        val destFile = File(dir, finalName)

        try {
            writeEntriesToFile(destFile, format, entries)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
            Result.success(uri)
        } catch (e: Exception) {
            Log.e(TAG, "Failed creating archive for share", e)
            Result.failure(e)
        }
    }

    fun launchShareArchive(context: Context, uri: Uri, format: ArchiveFormat, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun launchOpenArchive(context: Context, uri: Uri, format: ArchiveFormat, title: String) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, format.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val opened = runCatching {
            context.startActivity(Intent.createChooser(viewIntent, title))
        }.isSuccess
        if (!opened) {
            launchShareArchive(context, uri, format, title)
        }
    }

    /**
     * Quickly detects whether a picked URI is a Bedrock Behavior Pack, Resource Pack, archive, or regular file.
     */
    suspend fun detectPickedFileRole(
        context: Context,
        uri: Uri,
        displayName: String
    ): String = withContext(Dispatchers.IO) {
        val ext = detectArchiveExtension(displayName)
        val isZipLike = ext in setOf("zip", "mcpack", "mcaddon", "jar")
        if (isZipLike) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { raw ->
                    ZipInputStream(BufferedInputStream(raw)).use { zis ->
                        var e = zis.nextEntry
                        var hasBp = false
                        var hasRp = false
                        var checked = 0
                        while (e != null && checked < 180) {
                            val name = e.name.lowercase(Locale.ROOT)
                            if (!e.isDirectory && name.endsWith("manifest.json") && !name.contains("meta-inf")) {
                                val bytes = readLimitedFrom { b -> zis.read(b) }(24_000)
                                when (detectBedrockPackTypeFromManifestBytes(bytes)) {
                                    "BP" -> hasBp = true
                                    "RP" -> hasRp = true
                                }
                            }
                            zis.closeEntry()
                            checked++
                            e = zis.nextEntry
                        }
                        when {
                            hasBp && hasRp -> "BP + RP Add-on"
                            hasBp -> "Behavior Pack"
                            hasRp -> "Resource Pack"
                            ext == "jar" -> "Mod Java (.jar)"
                            else -> "Arsip (.$ext)"
                        }
                    }
                }
            }.getOrNull() ?: "Arsip (.$ext)"
        } else if (ext in setOf("7z", "tar", "tar.gz", "tgz")) {
            "Arsip (.$ext)"
        } else {
            "File (${ext.uppercase(Locale.ROOT)})"
        }
    }

    /**
     * Merges multiple picked files and/or archives (e.g. separate BP .mcpack + RP .mcpack + loose PNG/JSON/JS)
     * into ONE single ready-to-install .mcaddon (or .zip/.7z/.jar/.mcpack/.tar.gz).
     * Automatically places packs inside behavior_pack/ & resource_pack/ and links BP -> RP UUIDs.
     */
    suspend fun mergeLocalFilesToArchive(
        context: Context,
        files: List<PickedMergeFile>,
        outputBaseName: String,
        targetFormat: ArchiveFormat
    ): Result<MergeArchiveReport> = withContext(Dispatchers.IO) {
        if (files.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Pilih minimal 1 file atau pack untuk digabungkan."))
        }
        val totalSize = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (totalSize > MAX_ARCHIVE_CONVERT_BYTES) {
            return@withContext Result.failure(IllegalArgumentException("Total ukuran file melebihi batas 1 GB."))
        }

        val collected = mutableListOf<VirtualFileEntry>()
        val summary = mutableListOf<String>()
        var bpCount = 0
        var rpCount = 0
        var looseCount = 0

        try {
            for (picked in files) {
                val uri = Uri.parse(picked.uriString)
                val ext = detectArchiveExtension(picked.displayName)
                val isZipLike = ext in setOf("zip", "mcpack", "mcaddon", "jar")

                when {
                    isZipLike -> {
                        val rawEntries = mutableListOf<VirtualFileEntry>()
                        context.contentResolver.openInputStream(uri)?.use { raw ->
                            ZipInputStream(BufferedInputStream(raw)).use { zis ->
                                var e = zis.nextEntry
                                while (e != null) {
                                    if (!e.isDirectory) {
                                        val rel = sanitizeRelativePath(e.name)
                                        if (rel.isNotBlank()) {
                                            rawEntries.add(VirtualFileEntry(rel, zis.readBytes()))
                                        }
                                    }
                                    zis.closeEntry()
                                    e = zis.nextEntry
                                }
                            }
                        } ?: continue

                        val unwrapped = stripCommonTopFolderIfPack(rawEntries)
                        val alreadyCombined = unwrapped.any {
                            val l = it.path.lowercase(Locale.ROOT)
                            l.startsWith("behavior_pack") || l.startsWith("resource_pack")
                        }
                        val prefix = when {
                            targetFormat == ArchiveFormat.MCADDON && alreadyCombined -> ""
                            targetFormat == ArchiveFormat.MCADDON && picked.detectedRole == "Behavior Pack" -> {
                                bpCount++
                                if (bpCount == 1) "behavior_pack/" else "behavior_pack_$bpCount/"
                            }
                            targetFormat == ArchiveFormat.MCADDON && picked.detectedRole == "Resource Pack" -> {
                                rpCount++
                                if (rpCount == 1) "resource_pack/" else "resource_pack_$rpCount/"
                            }
                            else -> ""
                        }
                        for (entry in unwrapped) {
                            collected.add(entry.copy(path = "$prefix${entry.path}"))
                        }
                        summary.add("Digabung: ${picked.displayName} (${unwrapped.size} file → ${prefix.ifBlank { "root" }})")
                    }

                    ext == "7z" -> {
                        val tmp = File(context.cacheDir, "archives/m_${UUID.randomUUID()}.7z").apply {
                            parentFile?.mkdirs()
                        }
                        try {
                            context.contentResolver.openInputStream(uri)?.use { inp ->
                                FileOutputStream(tmp).use { out -> inp.copyTo(out) }
                            } ?: continue
                            var count = 0
                            SevenZFile(tmp).use { sz ->
                                var e = sz.nextEntry
                                while (e != null) {
                                    if (!e.isDirectory) {
                                        val rel = sanitizeRelativePath(e.name)
                                        if (rel.isNotBlank()) {
                                            val bytes = readLimitedFrom { b -> sz.read(b) }(32 * 1024 * 1024)
                                            collected.add(VirtualFileEntry(rel, bytes))
                                            count++
                                        }
                                    }
                                    e = sz.nextEntry
                                }
                            }
                            summary.add("Digabung: ${picked.displayName} ($count file)")
                        } finally {
                            runCatching { tmp.delete() }
                        }
                    }

                    ext == "tar" || ext == "tar.gz" || ext == "tgz" -> {
                        var count = 0
                        context.contentResolver.openInputStream(uri)?.use { raw ->
                            val isGz = ext != "tar"
                            val src = if (isGz) GzipCompressorInputStream(BufferedInputStream(raw)) else BufferedInputStream(raw)
                            TarArchiveInputStream(src).use { tis ->
                                var e = tis.nextTarEntry
                                while (e != null) {
                                    if (!e.isDirectory) {
                                        val rel = sanitizeRelativePath(e.name)
                                        if (rel.isNotBlank()) {
                                            collected.add(VirtualFileEntry(rel, tis.readBytes()))
                                            count++
                                        }
                                    }
                                    e = tis.nextTarEntry
                                }
                            }
                        }
                        summary.add("Digabung: ${picked.displayName} ($count file)")
                    }

                    else -> {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: continue
                        val safeName = sanitizeRelativePath(picked.displayName).ifBlank { "file_${++looseCount}" }
                        collected.add(VirtualFileEntry(safeName, bytes))
                        looseCount++
                        summary.add("Ditambahkan: $safeName (${FileInspector.formatSize(bytes.size.toLong())})")
                    }
                }
            }

            if (collected.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Tidak ada isi file yang bisa digabungkan."))
            }

            val (finalEntries, linkedBpToRp) = if (targetFormat == ArchiveFormat.MCADDON) {
                normalizeBedrockAddonEntries(collected)
            } else {
                // Deduplicate keeping latest
                val dedup = LinkedHashMap<String, VirtualFileEntry>()
                for (entry in collected) {
                    val safe = sanitizeRelativePath(entry.path)
                    if (safe.isNotBlank()) dedup[safe] = entry.copy(path = safe)
                }
                dedup.values.toList() to false
            }

            if (linkedBpToRp) {
                summary.add("UUID Behavior Pack ↔ Resource Pack otomatis ditautkan agar langsung aktif bersamaan di Minecraft.")
            }

            val cleanBase = sanitizeBaseName(outputBaseName.ifBlank { "mod_gabungan" })
            val finalFileName = "$cleanBase.${targetFormat.ext}"
            val shareDir = File(context.filesDir, "attachments").apply { mkdirs() }
            val shareFile = File(shareDir, finalFileName)
            writeEntriesToFile(shareFile, targetFormat, finalEntries)

            val savedPath = persistTempFileToDownloads(context, shareFile, finalFileName, targetFormat.mimeType)
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                shareFile
            )

            Result.success(
                MergeArchiveReport(
                    savedPath = savedPath,
                    shareUri = shareUri.toString(),
                    format = targetFormat,
                    totalMergedFiles = finalEntries.size,
                    linkedBpToRp = linkedBpToRp,
                    summaryLines = summary.take(12)
                )
            )
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalStateException("RAM tidak cukup untuk menggabungkan file sebesar ini."))
        } catch (e: Exception) {
            Log.e(TAG, "mergeLocalFilesToArchive failed", e)
            Result.failure(e)
        }
    }

    private fun stripCommonTopFolderIfPack(entries: List<VirtualFileEntry>): List<VirtualFileEntry> {
        if (entries.isEmpty()) return entries
        val firstFolders = entries.map { e -> e.path.substringBefore('/', "") }.toSet()
        if (firstFolders.size == 1) {
            val common = firstFolders.first()
            val lower = common.lowercase(Locale.ROOT)
            val keepName = lower == "behavior_pack" || lower == "resource_pack"
            if (common.isNotBlank() && !keepName) {
                val hasManifestInside = entries.any {
                    it.path.equals("$common/manifest.json", ignoreCase = true) ||
                        it.path.startsWith("$common/behavior_pack", ignoreCase = true) ||
                        it.path.startsWith("$common/resource_pack", ignoreCase = true)
                }
                if (hasManifestInside) {
                    return entries.map { it.copy(path = it.path.removePrefix("$common/")) }
                }
            }
        }
        return entries
    }

    /**
     * Losslessly converts a local archive (.zip, .jar, .mcpack, .mcaddon, .7z, .tar, .tar.gz)
     * directly into another archive format on-device (offline, zero AI cost).
     */
    suspend fun convertLocalArchive(
        context: Context,
        sourceUri: Uri,
        sourceDisplayName: String,
        targetFormat: ArchiveFormat
    ): Result<String> = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "archives").apply { mkdirs() }
        val srcExt = detectArchiveExtension(sourceDisplayName)
        val tempSrc = File(cacheDir, "src_${UUID.randomUUID()}.$srcExt")
        val tempOut = File(cacheDir, "conv_${UUID.randomUUID()}.${targetFormat.ext}")

        try {
            var copied = 0L
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tempSrc).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        copied += read
                        if (copied > MAX_ARCHIVE_CONVERT_BYTES) {
                            return@withContext Result.failure(
                                IllegalArgumentException("Ukuran arsip melebihi batas 1 GB.")
                            )
                        }
                        out.write(buf, 0, read)
                    }
                }
            } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca file sumber."))

            streamConvertArchiveFiles(tempSrc, srcExt, tempOut, targetFormat)

            val baseName = sourceDisplayName
                .removeSuffix(".tar.gz")
                .removeSuffix(".tgz")
                .substringBeforeLast('.')
                .ifBlank { "converted" }
            val outName = "${sanitizeBaseName(baseName)}.${targetFormat.ext}"
            val savedPath = persistTempFileToDownloads(context, tempOut, outName, targetFormat.mimeType)
            Result.success(savedPath)
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalStateException("RAM perangkat tidak cukup untuk mengonversi arsip ini."))
        } catch (e: Exception) {
            Log.e(TAG, "Local archive conversion failed", e)
            Result.failure(e)
        } finally {
            runCatching { tempSrc.delete() }
            runCatching { tempOut.delete() }
        }
    }

    /**
     * Deterministically patches a Minecraft mod, plugin, datapack, or Bedrock add-on archive
     * to target a different Minecraft version while preserving all binary assets (PNG, sounds, models).
     */
    suspend fun patchModVersionLocally(
        context: Context,
        sourceUri: Uri,
        sourceDisplayName: String,
        targetVersion: McTargetVersion
    ): Result<VersionPatchReport> = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, "archives").apply { mkdirs() }
        val srcExt = detectArchiveExtension(sourceDisplayName)
        val outExt = when {
            targetVersion.platform == McPlatform.BEDROCK && srcExt == "mcpack" -> "mcpack"
            targetVersion.platform == McPlatform.BEDROCK -> "mcaddon"
            srcExt == "jar" -> "jar"
            else -> "zip"
        }
        val outMime = when (outExt) {
            "jar" -> "application/java-archive"
            "zip" -> "application/zip"
            else -> "application/octet-stream"
        }
        val tempOut = File(cacheDir, "patched_${UUID.randomUUID()}.$outExt")
        val tempSrc7z = if (srcExt == "7z") File(cacheDir, "psrc_${UUID.randomUUID()}.7z") else null

        var modifiedFilesCount = 0
        var renamedFoldersCount = 0
        var hasCompiledClasses = false
        val summary = mutableListOf<String>()

        try {
            val useSingular121Folders = targetVersion.platform == McPlatform.JAVA && targetVersion.javaPackFormat >= 48
            val javaVerShort = targetVersion.label.removePrefix("Java ").trim()

            fun transformEntry(originalPath: String, rawBytes: ByteArray): Pair<String, ByteArray> {
                var newPath = sanitizeRelativePath(originalPath)
                val lower = newPath.lowercase(Locale.ROOT)
                if (lower.endsWith(".class")) {
                    hasCompiledClasses = true
                }

                // Rename datapack folders automatically when upgrading/downgrading across Java 1.21
                if (targetVersion.platform == McPlatform.JAVA && lower.startsWith("data/")) {
                    for ((plural, singular) in JAVA_121_FOLDER_RENAMES) {
                        if (useSingular121Folders && newPath.contains(plural)) {
                            newPath = newPath.replace(plural, singular)
                            renamedFoldersCount++
                        } else if (!useSingular121Folders && newPath.contains(singular)) {
                            newPath = newPath.replace(singular, plural)
                            renamedFoldersCount++
                        }
                    }
                }

                val patchedBytes: ByteArray? = when {
                    targetVersion.platform == McPlatform.BEDROCK && lower.endsWith("manifest.json") && !lower.contains("meta-inf") -> {
                        patchBedrockManifest(rawBytes, targetVersion)?.also {
                            modifiedFilesCount++
                            summary.add("Diperbarui: $newPath (min_engine_version → ${targetVersion.bedrockEngine.joinToString(".")})")
                        }
                    }

                    targetVersion.platform == McPlatform.BEDROCK && lower.endsWith(".json") &&
                        (lower.contains("/items/") || lower.contains("/blocks/") || lower.contains("/entities/") || lower.contains("/recipes/")) -> {
                        patchBedrockJsonFormatVersion(rawBytes, targetVersion.bedrockFormatVersion)?.also {
                            modifiedFilesCount++
                        }
                    }

                    targetVersion.platform == McPlatform.JAVA && lower.endsWith("pack.mcmeta") -> {
                        patchJavaPackMcmeta(rawBytes, targetVersion.javaPackFormat)?.also {
                            modifiedFilesCount++
                            summary.add("Diperbarui: $newPath (pack_format → ${targetVersion.javaPackFormat})")
                        }
                    }

                    targetVersion.platform == McPlatform.JAVA && lower == "fabric.mod.json" -> {
                        patchFabricModJson(rawBytes, javaVerShort)?.also {
                            modifiedFilesCount++
                            summary.add("Diperbarui: fabric.mod.json (depends.minecraft → ~$javaVerShort)")
                        }
                    }

                    targetVersion.platform == McPlatform.JAVA &&
                        (lower == "meta-inf/mods.toml" || lower == "meta-inf/neoforge.mods.toml") -> {
                        patchForgeModsToml(rawBytes, javaVerShort)?.also {
                            modifiedFilesCount++
                            summary.add("Diperbarui: $newPath (versionRange Minecraft → $javaVerShort)")
                        }
                    }

                    targetVersion.platform == McPlatform.JAVA &&
                        (lower == "plugin.yml" || lower == "paper-plugin.yml") -> {
                        patchPluginYml(rawBytes, targetVersion.javaApiVersion)?.also {
                            modifiedFilesCount++
                            summary.add("Diperbarui: $newPath (api-version → '${targetVersion.javaApiVersion}')")
                        }
                    }

                    else -> null
                }

                return newPath to (patchedBytes ?: rawBytes)
            }

            ZipOutputStream(BufferedOutputStream(FileOutputStream(tempOut))).use { zos ->
                val seenPaths = HashSet<String>()
                fun writeEntry(path: String, bytes: ByteArray) {
                    if (path.isBlank() || !seenPaths.add(path)) return
                    zos.putNextEntry(ZipEntry(path))
                    zos.write(bytes)
                    zos.closeEntry()
                }

                if (tempSrc7z != null) {
                    context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                        FileOutputStream(tempSrc7z).use { out -> inp.copyTo(out) }
                    } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca file 7z."))
                    SevenZFile(tempSrc7z).use { sz ->
                        var e = sz.nextEntry
                        while (e != null) {
                            if (!e.isDirectory) {
                                val bytes = readLimitedFrom { b -> sz.read(b) }(32 * 1024 * 1024)
                                val (p, outB) = transformEntry(e.name, bytes)
                                writeEntry(p, outB)
                            }
                            e = sz.nextEntry
                        }
                    }
                } else {
                    context.contentResolver.openInputStream(sourceUri)?.use { raw ->
                        ZipInputStream(BufferedInputStream(raw)).use { zis ->
                            var e = zis.nextEntry
                            while (e != null) {
                                if (!e.isDirectory) {
                                    val bytes = zis.readBytes()
                                    val (p, outB) = transformEntry(e.name, bytes)
                                    writeEntry(p, outB)
                                }
                                zis.closeEntry()
                                e = zis.nextEntry
                            }
                        }
                    } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca file mod."))
                }
            }

            if (renamedFoldersCount > 0) {
                summary.add(
                    if (useSingular121Folders) "Folder datapack disesuaikan ke format tunggal 1.21+ ($renamedFoldersCount file)."
                    else "Folder datapack disesuaikan ke format jamak 1.20 kebawah ($renamedFoldersCount file)."
                )
            }
            if (modifiedFilesCount == 0 && renamedFoldersCount == 0) {
                summary.add("Tidak ada file manifest/versi standar yang cocok untuk diubah otomatis. Gunakan tombol Cek & Fix AI untuk analisis mendalam.")
            }

            val base = sourceDisplayName
                .removeSuffix(".tar.gz")
                .removeSuffix(".tgz")
                .substringBeforeLast('.')
                .ifBlank { "mod" }
            val verSlug = targetVersion.id
            val finalName = "${sanitizeBaseName(base)}_${verSlug}.$outExt"
            val savedPath = persistTempFileToDownloads(context, tempOut, finalName, outMime)

            Result.success(
                VersionPatchReport(
                    savedPath = savedPath,
                    modifiedFilesCount = modifiedFilesCount,
                    renamedFoldersCount = renamedFoldersCount,
                    summaryLines = summary.take(12),
                    hasCompiledJavaClasses = hasCompiledClasses
                )
            )
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalStateException("RAM tidak cukup untuk memproses file sebesar ini."))
        } catch (e: Exception) {
            Log.e(TAG, "patchModVersionLocally failed", e)
            Result.failure(e)
        } finally {
            runCatching { tempOut.delete() }
            runCatching { tempSrc7z?.delete() }
        }
    }

    private fun patchBedrockManifest(raw: ByteArray, target: McTargetVersion): ByteArray? = runCatching {
        val root = JSONObject(String(raw, Charsets.UTF_8))
        val header = root.optJSONObject("header") ?: return null
        val engineArr = org.json.JSONArray()
        target.bedrockEngine.forEach { engineArr.put(it) }
        header.put("min_engine_version", engineArr)

        // Bump patch version lightly so Minecraft recognizes update
        header.optJSONArray("version")?.let { verArr ->
            if (verArr.length() == 3) {
                verArr.put(2, verArr.optInt(2, 0) + 1)
            }
        }

        root.optJSONArray("dependencies")?.let { deps ->
            for (i in 0 until deps.length()) {
                val dep = deps.optJSONObject(i) ?: continue
                val moduleName = dep.optString("module_name", "")
                if (moduleName == "@minecraft/server") {
                    dep.put("version", target.bedrockScriptVersion)
                }
            }
        }
        root.toString(2).toByteArray(Charsets.UTF_8)
    }.getOrNull()

    private fun patchBedrockJsonFormatVersion(raw: ByteArray, targetFormatVer: String): ByteArray? = runCatching {
        val text = String(raw, Charsets.UTF_8)
        if (!text.contains("format_version")) return null
        val root = JSONObject(text)
        if (!root.has("format_version")) return null
        val current = root.optString("format_version", "")
        if (current == targetFormatVer || current.isBlank()) return null
        root.put("format_version", targetFormatVer)
        root.toString(2).toByteArray(Charsets.UTF_8)
    }.getOrNull()

    private fun patchJavaPackMcmeta(raw: ByteArray, packFormat: Int): ByteArray? = runCatching {
        val root = JSONObject(String(raw, Charsets.UTF_8))
        val pack = root.optJSONObject("pack") ?: return null
        pack.put("pack_format", packFormat)
        pack.remove("supported_formats")
        root.toString(2).toByteArray(Charsets.UTF_8)
    }.getOrNull()

    private fun patchFabricModJson(raw: ByteArray, javaVersionShort: String): ByteArray? = runCatching {
        val root = JSONObject(String(raw, Charsets.UTF_8))
        val depends = root.optJSONObject("depends") ?: JSONObject().also { root.put("depends", it) }
        depends.put("minecraft", "~$javaVersionShort")
        root.toString(2).toByteArray(Charsets.UTF_8)
    }.getOrNull()

    private fun patchForgeModsToml(raw: ByteArray, javaVersionShort: String): ByteArray? = runCatching {
        val text = String(raw, Charsets.UTF_8)
        val majorMinor = javaVersionShort.split('.').take(2).joinToString(".")
        val regex = Regex("""(modId\s*=\s*"minecraft"[\s\S]{0,180}?versionRange\s*=\s*")([^"]+)(")""")
        val updated = regex.replace(text) { m ->
            "${m.groupValues[1]}[$majorMinor,)${m.groupValues[3]}"
        }
        if (updated == text) return null
        updated.toByteArray(Charsets.UTF_8)
    }.getOrNull()

    private fun patchPluginYml(raw: ByteArray, apiVersion: String): ByteArray? = runCatching {
        val text = String(raw, Charsets.UTF_8)
        val regex = Regex("""(?m)^(api-version\s*:\s*).*$""")
        val majorMinor = apiVersion.split('.').take(2).joinToString(".")
        val updated = if (regex.containsMatchIn(text)) {
            regex.replace(text) { m -> "${m.groupValues[1]}'$majorMinor'" }
        } else {
            "$text\napi-version: '$majorMinor'\n"
        }
        updated.toByteArray(Charsets.UTF_8)
    }.getOrNull()

    /**
     * Inspects a .7z archive from a local temp file and summarizes structure + text previews.
     */
    fun inspectSevenZipSummary(file: File, displayName: String, sizeBytes: Long): DocumentAttachment {
        val entries = mutableListOf<String>()
        val previews = StringBuilder()
        var totalEntries = 0
        var previewBudget = MAX_TOTAL_PREVIEW_CHARS

        SevenZFile(file).use { sevenZ ->
            var entry = sevenZ.nextEntry
            while (entry != null) {
                totalEntries++
                val name = entry.name
                if (entries.size < MAX_ENTRIES_LISTED) {
                    val sz = if (entry.size > 0) " (${FileInspector.formatSize(entry.size)})" else ""
                    entries.add(if (entry.isDirectory) "📁 $name" else "📄 $name$sz")
                }
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (!entry.isDirectory && ext in MOD_TEXT_EXTENSIONS && previewBudget > 200) {
                    val buf = ByteArray(4096)
                    val sb = StringBuilder()
                    var readTotal = 0
                    while (readTotal < MAX_TEXT_PREVIEW_BYTES && sb.length < previewBudget) {
                        val r = sevenZ.read(buf)
                        if (r <= 0) break
                        sb.append(String(buf, 0, r, Charsets.UTF_8))
                        readTotal += r
                    }
                    if (sb.isNotBlank()) {
                        val chunk = sb.toString().take(previewBudget.coerceAtMost(3200))
                        previews.append("\n### Isi: $name\n```$ext\n$chunk\n```\n")
                        previewBudget -= chunk.length
                    }
                }
                entry = sevenZ.nextEntry
            }
        }

        val summary = buildString {
            append("## Hasil Bongkar Arsip 7-Zip: $displayName\n")
            append("- Ukuran total: ${FileInspector.formatSize(sizeBytes)}\n")
            append("- Jumlah entri: $totalEntries\n\n")
            append("### Daftar Isi\n")
            append(entries.joinToString("\n"))
            if (totalEntries > MAX_ENTRIES_LISTED) {
                append("\n... (+${totalEntries - MAX_ENTRIES_LISTED} entri lainnya)")
            }
            if (previews.isNotEmpty()) {
                append("\n\n### Cuplikan Isi File Penting\n")
                append(previews)
            }
        }

        return DocumentAttachment(
            uriString = Uri.fromFile(file).toString(),
            displayName = displayName,
            mimeType = "application/x-7z-compressed",
            sizeBytes = sizeBytes,
            isArchive = true,
            archiveEntriesCount = totalEntries,
            textContent = summary
        )
    }

    /**
     * Inspects a .tar or .tar.gz archive from a stream and summarizes structure + text previews.
     */
    fun inspectTarSummary(
        rawStream: InputStream,
        isGzip: Boolean,
        displayName: String,
        sizeBytes: Long,
        uriString: String
    ): DocumentAttachment {
        val entries = mutableListOf<String>()
        val previews = StringBuilder()
        var totalEntries = 0
        var previewBudget = MAX_TOTAL_PREVIEW_CHARS

        val wrappedStream = if (isGzip) GzipCompressorInputStream(BufferedInputStream(rawStream)) else BufferedInputStream(rawStream)
        TarArchiveInputStream(wrappedStream).use { tis ->
            var entry = tis.nextTarEntry
            while (entry != null) {
                totalEntries++
                val name = entry.name
                if (entries.size < MAX_ENTRIES_LISTED) {
                    val sz = if (entry.size > 0) " (${FileInspector.formatSize(entry.size)})" else ""
                    entries.add(if (entry.isDirectory) "📁 $name" else "📄 $name$sz")
                }
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (!entry.isDirectory && ext in MOD_TEXT_EXTENSIONS && previewBudget > 200) {
                    val buf = ByteArray(4096)
                    val sb = StringBuilder()
                    var readTotal = 0
                    while (readTotal < MAX_TEXT_PREVIEW_BYTES && sb.length < previewBudget) {
                        val r = tis.read(buf)
                        if (r <= 0) break
                        sb.append(String(buf, 0, r, Charsets.UTF_8))
                        readTotal += r
                    }
                    if (sb.isNotBlank()) {
                        val chunk = sb.toString().take(previewBudget.coerceAtMost(3200))
                        previews.append("\n### Isi: $name\n```$ext\n$chunk\n```\n")
                        previewBudget -= chunk.length
                    }
                }
                entry = tis.nextTarEntry
            }
        }

        val summary = buildString {
            append("## Hasil Bongkar Arsip TAR${if (isGzip) ".GZ" else ""}: $displayName\n")
            append("- Ukuran total: ${FileInspector.formatSize(sizeBytes)}\n")
            append("- Jumlah entri: $totalEntries\n\n")
            append("### Daftar Isi\n")
            append(entries.joinToString("\n"))
            if (totalEntries > MAX_ENTRIES_LISTED) {
                append("\n... (+${totalEntries - MAX_ENTRIES_LISTED} entri lainnya)")
            }
            if (previews.isNotEmpty()) {
                append("\n\n### Cuplikan Isi File Penting\n")
                append(previews)
            }
        }

        return DocumentAttachment(
            uriString = uriString,
            displayName = displayName,
            mimeType = if (isGzip) "application/gzip" else "application/x-tar",
            sizeBytes = sizeBytes,
            isArchive = true,
            archiveEntriesCount = totalEntries,
            textContent = summary
        )
    }

    /**
     * Deeply inspects a Minecraft Java mod (.jar / .zip) or Bedrock pack (.mcpack / .mcaddon)
     * and extracts real PNG textures/icons into a local session folder for bundling into the converted output.
     */
    suspend fun inspectModPackage(
        context: Context,
        uri: Uri,
        displayName: String,
        sizeBytes: Long
    ): Result<ModInspectionResult> = withContext(Dispatchers.IO) {
        val assetRoot = File(context.filesDir, "mod_assets/${UUID.randomUUID()}").apply { mkdirs() }
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val isBedrockExt = ext == "mcpack" || ext == "mcaddon" || ext == "mcworld"

        val metadataFiles = mutableListOf<Pair<String, String>>()
        val recipeSamples = mutableListOf<Pair<String, String>>()
        val langSamples = mutableListOf<Pair<String, String>>()
        val scriptSamples = mutableListOf<Pair<String, String>>()
        val classNames = mutableListOf<String>()
        val extractedTexturePaths = mutableListOf<String>()
        var totalEntries = 0
        var recipesCount = 0
        var classesCount = 0
        var hasFabric = false
        var hasForge = false
        var hasNeoForge = false
        var hasPluginYml = false
        var hasBedrockManifest = false
        var modName = displayName.substringBeforeLast('.')
        var modId = sanitizeBaseName(modName)

        try {
            val copyTemp = if (ext == "7z") {
                val tmp = File(context.cacheDir, "archives/mod_${UUID.randomUUID()}.7z").apply {
                    parentFile?.mkdirs()
                }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                } ?: return@withContext Result.failure(IllegalStateException("Gagal membaca file 7z."))
                tmp
            } else null

            fun handleEntry(nameRaw: String, isDir: Boolean, readBytesLimited: (Int) -> ByteArray) {
                if (isDir) return
                totalEntries++
                val name = nameRaw.replace('\\', '/')
                val lower = name.lowercase(Locale.ROOT)

                when {
                    lower == "fabric.mod.json" -> {
                        hasFabric = true
                        val txt = String(readBytesLimited(32_000), Charsets.UTF_8)
                        metadataFiles.add(name to txt.take(3500))
                        runCatching {
                            val obj = JSONObject(txt)
                            modId = obj.optString("id", modId).ifBlank { modId }
                            modName = obj.optString("name", modName).ifBlank { modName }
                        }
                    }
                    lower == "meta-inf/neoforge.mods.toml" -> {
                        hasNeoForge = true
                        val txt = String(readBytesLimited(32_000), Charsets.UTF_8)
                        metadataFiles.add(name to txt.take(3500))
                    }
                    lower == "meta-inf/mods.toml" -> {
                        hasForge = true
                        val txt = String(readBytesLimited(32_000), Charsets.UTF_8)
                        metadataFiles.add(name to txt.take(3500))
                    }
                    lower == "mcmod.info" || lower == "pack.mcmeta" -> {
                        val txt = String(readBytesLimited(24_000), Charsets.UTF_8)
                        metadataFiles.add(name to txt.take(2500))
                    }
                    lower == "plugin.yml" || lower == "paper-plugin.yml" -> {
                        hasPluginYml = true
                        val txt = String(readBytesLimited(24_000), Charsets.UTF_8)
                        metadataFiles.add(name to txt.take(2500))
                    }
                    lower.endsWith("manifest.json") && !lower.contains("meta-inf") -> {
                        hasBedrockManifest = true
                        val txt = String(readBytesLimited(24_000), Charsets.UTF_8)
                        metadataFiles.add(name to txt.take(2500))
                        runCatching {
                            val header = JSONObject(txt).optJSONObject("header")
                            val n = header?.optString("name", "").orEmpty()
                            if (n.isNotBlank()) modName = n
                        }
                    }
                    lower.endsWith(".class") -> {
                        classesCount++
                        if (classNames.size < 80) classNames.add(name.removeSuffix(".class").replace('/', '.'))
                    }
                    lower.contains("/recipes/") && lower.endsWith(".json") -> {
                        recipesCount++
                        if (recipeSamples.size < 10) {
                            val txt = String(readBytesLimited(12_000), Charsets.UTF_8)
                            recipeSamples.add(name to txt.take(1200))
                        }
                    }
                    lower.contains("/recipe/") && lower.endsWith(".json") -> {
                        recipesCount++
                        if (recipeSamples.size < 10) {
                            val txt = String(readBytesLimited(12_000), Charsets.UTF_8)
                            recipeSamples.add(name to txt.take(1200))
                        }
                    }
                    lower.contains("/lang/") && (lower.endsWith(".json") || lower.endsWith(".lang")) -> {
                        if (langSamples.size < 3) {
                            val txt = String(readBytesLimited(16_000), Charsets.UTF_8)
                            langSamples.add(name to txt.take(2500))
                        }
                    }
                    (lower.endsWith(".js") || lower.endsWith(".mcfunction") || lower.contains("/items/") || lower.contains("/blocks/") || lower.contains("/entities/")) &&
                        lower.substringAfterLast('.') in setOf("js", "mcfunction", "json") -> {
                        if (scriptSamples.size < 12) {
                            val txt = String(readBytesLimited(12_000), Charsets.UTF_8)
                            scriptSamples.add(name to txt.take(1600))
                        }
                    }
                    lower.endsWith(".png") && extractedTexturePaths.size < MAX_MOD_PNG_ASSETS -> {
                        val bytes = readBytesLimited(MAX_MOD_SINGLE_PNG_BYTES.toInt())
                        if (bytes.isNotEmpty() && bytes.size < MAX_MOD_SINGLE_PNG_BYTES) {
                            val targetRel = mapTexturePathForBedrock(name, isBedrockExt)
                            val dest = File(assetRoot, sanitizeRelativePath(targetRel))
                            dest.parentFile?.mkdirs()
                            dest.writeBytes(bytes)
                            extractedTexturePaths.add(targetRel)
                        }
                    }
                }
            }

            if (copyTemp != null) {
                try {
                    SevenZFile(copyTemp).use { sz ->
                        var e = sz.nextEntry
                        while (e != null) {
                            handleEntry(e.name, e.isDirectory) { maxBytes ->
                                readLimitedFrom { buf -> sz.read(buf) }(maxBytes)
                            }
                            e = sz.nextEntry
                        }
                    }
                } finally {
                    runCatching { copyTemp.delete() }
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { raw ->
                    ZipInputStream(BufferedInputStream(raw)).use { zis ->
                        var e = zis.nextEntry
                        while (e != null) {
                            handleEntry(e.name, e.isDirectory) { maxBytes ->
                                readLimitedFrom { buf -> zis.read(buf) }(maxBytes)
                            }
                            zis.closeEntry()
                            e = zis.nextEntry
                        }
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Gagal membuka arsip mod."))
            }

            val detectedKind = when {
                hasBedrockManifest || isBedrockExt -> "Minecraft Bedrock Add-on"
                hasFabric -> "Minecraft Java (Fabric Mod)"
                hasNeoForge -> "Minecraft Java (NeoForge Mod)"
                hasForge -> "Minecraft Java (Forge Mod)"
                hasPluginYml -> "Minecraft Java (Paper/Spigot Plugin)"
                metadataFiles.any { it.first.endsWith("pack.mcmeta") } -> "Minecraft Java (Datapack/Resource Pack)"
                classesCount > 0 -> "Arsip Java (.jar)"
                else -> "Arsip Umum"
            }

            val summary = buildString {
                append("## Ringkasan Analisis Paket: $displayName\n")
                append("- Jenis Terdeteksi: $detectedKind\n")
                append("- Nama: $modName | ID: $modId\n")
                append("- Total entri: $totalEntries | Kelas Java: $classesCount | Resep: $recipesCount | Tekstur PNG diekstrak: ${extractedTexturePaths.size}\n\n")
                if (metadataFiles.isNotEmpty()) {
                    append("### Metadata Mod\n")
                    metadataFiles.forEach { (p, content) -> append("**$p**\n```\n$content\n```\n") }
                }
                if (langSamples.isNotEmpty()) {
                    append("### File Bahasa / Nama Item\n")
                    langSamples.forEach { (p, content) -> append("**$p**\n```\n$content\n```\n") }
                }
                if (recipeSamples.isNotEmpty()) {
                    append("### Contoh Resep ($recipesCount total)\n")
                    recipeSamples.forEach { (p, content) -> append("**$p**\n```json\n$content\n```\n") }
                }
                if (scriptSamples.isNotEmpty()) {
                    append("### Definisi Item / Block / Entity / Script\n")
                    scriptSamples.forEach { (p, content) -> append("**$p**\n```\n$content\n```\n") }
                }
                if (extractedTexturePaths.isNotEmpty()) {
                    append("### Tekstur PNG Asli yang Akan Ikut Dibundel Otomatis\n")
                    extractedTexturePaths.take(40).forEach { append("- `$it`\n") }
                }
                if (classNames.isNotEmpty()) {
                    append("\n### Daftar Kelas Java (untuk referensi perilaku/logika)\n")
                    append(classNames.take(50).joinToString("\n"))
                }
            }

            Result.success(
                ModInspectionResult(
                    displayName = displayName,
                    sourceUri = uri.toString(),
                    sizeBytes = sizeBytes,
                    detectedKind = detectedKind,
                    modName = modName,
                    modId = modId,
                    totalEntries = totalEntries,
                    extractedTexturesCount = extractedTexturePaths.size,
                    recipesCount = recipesCount,
                    classesCount = classesCount,
                    assetsDirPath = if (extractedTexturePaths.isNotEmpty()) assetRoot.absolutePath else null,
                    aiContextSummary = summary
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Mod inspection failed", e)
            runCatching { assetRoot.deleteRecursively() }
            Result.failure(e)
        }
    }

    private fun mapTexturePathForBedrock(rawPath: String, alreadyBedrock: Boolean): String {
        val normalized = rawPath.replace('\\', '/').trimStart('/')
        if (alreadyBedrock) return normalized
        val lower = normalized.lowercase(Locale.ROOT)
        val fileName = normalized.substringAfterLast('/')
        return when {
            lower == "pack.png" || lower.endsWith("/icon.png") || lower.contains("logo.png") ->
                "resource_pack/pack_icon.png"
            lower.contains("/textures/item/") || lower.contains("/textures/items/") ->
                "resource_pack/textures/items/$fileName"
            lower.contains("/textures/block/") || lower.contains("/textures/blocks/") ->
                "resource_pack/textures/blocks/$fileName"
            lower.contains("/textures/entity/") ->
                "resource_pack/textures/entity/$fileName"
            else -> "resource_pack/textures/misc/$fileName"
        }
    }

    private fun writeEntriesToFile(
        outFile: File,
        format: ArchiveFormat,
        entries: List<VirtualFileEntry>
    ) {
        val prepared = if (format == ArchiveFormat.MCADDON) {
            normalizeBedrockAddonEntries(entries).first
        } else {
            entries
        }
        val deduped = LinkedHashMap<String, VirtualFileEntry>()
        for (entry in prepared) {
            val safe = sanitizeRelativePath(entry.path)
            if (safe.isNotBlank()) {
                deduped[safe] = entry.copy(path = safe)
            }
        }
        val finalEntries = deduped.values.toList()

        when (format) {
            ArchiveFormat.ZIP,
            ArchiveFormat.MCADDON,
            ArchiveFormat.MCPACK,
            ArchiveFormat.JAR -> {
                ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
                    for (entry in finalEntries) {
                        zos.putNextEntry(ZipEntry(entry.path))
                        zos.write(entry.bytes)
                        zos.closeEntry()
                    }
                }
            }

            ArchiveFormat.SEVEN_Z -> {
                SevenZOutputFile(outFile).use { sevenZ ->
                    for (entry in finalEntries) {
                        val szEntry = SevenZArchiveEntry().apply {
                            name = entry.path
                            size = entry.bytes.size.toLong()
                            setDirectory(false)
                        }
                        sevenZ.putArchiveEntry(szEntry)
                        sevenZ.write(entry.bytes)
                        sevenZ.closeArchiveEntry()
                    }
                    sevenZ.finish()
                }
            }

            ArchiveFormat.TAR -> {
                TarArchiveOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { tos ->
                    tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                    for (entry in finalEntries) {
                        val te = TarArchiveEntry(entry.path).apply { size = entry.bytes.size.toLong() }
                        tos.putArchiveEntry(te)
                        tos.write(entry.bytes)
                        tos.closeArchiveEntry()
                    }
                    tos.finish()
                }
            }

            ArchiveFormat.TAR_GZ -> {
                GzipCompressorOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { gz ->
                    TarArchiveOutputStream(gz).use { tos ->
                        tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                        for (entry in finalEntries) {
                            val te = TarArchiveEntry(entry.path).apply { size = entry.bytes.size.toLong() }
                            tos.putArchiveEntry(te)
                            tos.write(entry.bytes)
                            tos.closeArchiveEntry()
                        }
                        tos.finish()
                    }
                }
            }
        }
    }

    private fun streamConvertArchiveFiles(
        srcFile: File,
        srcExt: String,
        dstFile: File,
        dstFormat: ArchiveFormat
    ) {
        val tempExtractDir = File(srcFile.parentFile, "ext_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            // Step 1: Extract source safely to temp directory
            when {
                srcExt == "7z" -> {
                    SevenZFile(srcFile).use { sz ->
                        var e = sz.nextEntry
                        while (e != null) {
                            val safe = sanitizeRelativePath(e.name)
                            if (safe.isNotBlank()) {
                                val out = File(tempExtractDir, safe)
                                if (e.isDirectory) {
                                    out.mkdirs()
                                } else {
                                    out.parentFile?.mkdirs()
                                    FileOutputStream(out).use { fos ->
                                        val buf = ByteArray(16 * 1024)
                                        while (true) {
                                            val r = sz.read(buf)
                                            if (r <= 0) break
                                            fos.write(buf, 0, r)
                                        }
                                    }
                                }
                            }
                            e = sz.nextEntry
                        }
                    }
                }

                srcExt == "tar" || srcExt == "tar.gz" || srcExt == "tgz" -> {
                    val isGz = srcExt != "tar"
                    FileInputStream(srcFile).use { fis ->
                        val raw = if (isGz) GzipCompressorInputStream(BufferedInputStream(fis)) else BufferedInputStream(fis)
                        TarArchiveInputStream(raw).use { tis ->
                            var e = tis.nextTarEntry
                            while (e != null) {
                                val safe = sanitizeRelativePath(e.name)
                                if (safe.isNotBlank()) {
                                    val out = File(tempExtractDir, safe)
                                    if (e.isDirectory) {
                                        out.mkdirs()
                                    } else {
                                        out.parentFile?.mkdirs()
                                        FileOutputStream(out).use { fos -> tis.copyTo(fos) }
                                    }
                                }
                                e = tis.nextTarEntry
                            }
                        }
                    }
                }

                else -> {
                    FileInputStream(srcFile).use { fis ->
                        ZipInputStream(BufferedInputStream(fis)).use { zis ->
                            var e = zis.nextEntry
                            while (e != null) {
                                val safe = sanitizeRelativePath(e.name)
                                if (safe.isNotBlank()) {
                                    val out = File(tempExtractDir, safe)
                                    if (e.isDirectory) {
                                        out.mkdirs()
                                    } else {
                                        out.parentFile?.mkdirs()
                                        FileOutputStream(out).use { fos -> zis.copyTo(fos) }
                                    }
                                }
                                zis.closeEntry()
                                e = zis.nextEntry
                            }
                        }
                    }
                }
            }

            // Step 2: Re-pack temp directory into target format streaming from disk
            val files = tempExtractDir.walkTopDown().filter { it.isFile }.toList()
            when (dstFormat) {
                ArchiveFormat.ZIP,
                ArchiveFormat.MCADDON,
                ArchiveFormat.MCPACK,
                ArchiveFormat.JAR -> {
                    ZipOutputStream(BufferedOutputStream(FileOutputStream(dstFile))).use { zos ->
                        for (f in files) {
                            val rel = sanitizeRelativePath(f.relativeTo(tempExtractDir).path.replace('\\', '/'))
                            if (rel.isBlank()) continue
                            zos.putNextEntry(ZipEntry(rel))
                            FileInputStream(f).use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }

                ArchiveFormat.SEVEN_Z -> {
                    SevenZOutputFile(dstFile).use { sevenZ ->
                        for (f in files) {
                            val rel = sanitizeRelativePath(f.relativeTo(tempExtractDir).path.replace('\\', '/'))
                            if (rel.isBlank()) continue
                            val entry = sevenZ.createArchiveEntry(f, rel)
                            sevenZ.putArchiveEntry(entry)
                            FileInputStream(f).use { fis ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val r = fis.read(buf)
                                    if (r <= 0) break
                                    sevenZ.write(buf, 0, r)
                                }
                            }
                            sevenZ.closeArchiveEntry()
                        }
                        sevenZ.finish()
                    }
                }

                ArchiveFormat.TAR -> {
                    TarArchiveOutputStream(BufferedOutputStream(FileOutputStream(dstFile))).use { tos ->
                        tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                        for (f in files) {
                            val rel = sanitizeRelativePath(f.relativeTo(tempExtractDir).path.replace('\\', '/'))
                            if (rel.isBlank()) continue
                            val entry = TarArchiveEntry(f, rel)
                            tos.putArchiveEntry(entry)
                            FileInputStream(f).use { it.copyTo(tos) }
                            tos.closeArchiveEntry()
                        }
                        tos.finish()
                    }
                }

                ArchiveFormat.TAR_GZ -> {
                    GzipCompressorOutputStream(BufferedOutputStream(FileOutputStream(dstFile))).use { gz ->
                        TarArchiveOutputStream(gz).use { tos ->
                            tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                            for (f in files) {
                                val rel = sanitizeRelativePath(f.relativeTo(tempExtractDir).path.replace('\\', '/'))
                                if (rel.isBlank()) continue
                                val entry = TarArchiveEntry(f, rel)
                                tos.putArchiveEntry(entry)
                                FileInputStream(f).use { it.copyTo(tos) }
                                tos.closeArchiveEntry()
                            }
                            tos.finish()
                        }
                    }
                }
            }
        } finally {
            runCatching { tempExtractDir.deleteRecursively() }
        }
    }

    private fun persistTempFileToDownloads(
        context: Context,
        tempFile: File,
        fileName: String,
        mimeType: String
    ): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AstraOpus")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Gagal membuat file arsip di Downloads.")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(tempFile).use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("Gagal menulis arsip.")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Download/AstraOpus/$fileName"
        } else {
            val folder = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "AstraOpus")
                .apply { mkdirs() }
            val dest = File(folder, fileName)
            tempFile.copyTo(dest, overwrite = true)
            return dest.absolutePath
        }
    }

    private fun readLimitedFrom(readFn: (ByteArray) -> Int): (Int) -> ByteArray = { maxBytes ->
        val buf = ByteArray(4096)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buf.size, maxBytes - total)
            val slice = if (toRead == buf.size) buf else ByteArray(toRead)
            val r = readFn(slice)
            if (r <= 0) break
            out.write(slice, 0, r)
            total += r
        }
        out.toByteArray()
    }

    private fun detectArchiveExtension(fileName: String): String {
        val lower = fileName.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".tar.gz") -> "tar.gz"
            lower.endsWith(".tgz") -> "tgz"
            lower.endsWith(".7z") -> "7z"
            lower.endsWith(".tar") -> "tar"
            else -> lower.substringAfterLast('.', "zip")
        }
    }

    fun sanitizeRelativePath(raw: String): String {
        val parts = raw.replace('\\', '/')
            .split('/')
            .map { seg -> seg.trim().replace(Regex("[\\x00-\\x1F:*?\"<>|]"), "_") }
            .filter { it.isNotBlank() && it != "." && it != ".." }
        return parts.joinToString("/")
    }

    private fun sanitizeBaseName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
        return cleaned.ifBlank { "astraopus_pack" }.take(64)
    }
}
