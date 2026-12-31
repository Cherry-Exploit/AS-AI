package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.FIREBASE_MISSING_CHAT_NOTICE
import com.example.FIREBASE_MISSING_CLOUD_MSG
import com.example.R
import com.example.isFirebaseConfigured
import com.example.isFirebaseNotInitializedError
import com.example.data.ai.ArchiveEngine
import com.example.data.ai.ArchiveFormat
import com.example.data.ai.AstraOpusAiEngine
import com.example.data.ai.ImageUtils
import com.example.data.ai.MAX_ATTACHMENT_BYTES
import com.example.data.ai.MC_BEDROCK_TARGET_VERSIONS
import com.example.data.ai.MC_JAVA_TARGET_VERSIONS
import com.example.data.ai.McTargetVersion
import com.example.data.ai.MergeArchiveReport
import com.example.data.ai.ModInspectionResult
import com.example.data.ai.NetworkMonitor
import com.example.data.ai.OfflineUtilityEngine
import com.example.data.ai.PickedMergeFile
import com.example.data.ai.VersionPatchReport
import com.example.data.ai.VirtualFileEntry
import com.example.data.local.ChatRepository
import com.example.data.model.GeneratedImageUi
import com.example.data.model.ImageAspectOption
import com.example.data.model.QuizSet
import com.example.data.model.ToolType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private const val TAG = "StudioViewModel"

sealed interface ImageGenStatus {
    data object Idle : ImageGenStatus
    data object Loading : ImageGenStatus
    data class Success(val image: GeneratedImageUi) : ImageGenStatus
    data class Error(val message: String) : ImageGenStatus
}

data class StudioUiState(
    val prompt: String = "",
    val aspectRatio: ImageAspectOption = ImageAspectOption.SQUARE,
    val referenceImageUri: String? = null,
    val status: ImageGenStatus = ImageGenStatus.Idle,
    val history: List<GeneratedImageUi> = emptyList(),
    val feedbackMessage: String? = null
)

data class ToolsUiState(
    val activeTool: ToolType? = null,
    val inputText: String = "",
    val secondaryOption: String = "",
    val isRunning: Boolean = false,
    val outputText: String = "",
    val quizSet: QuizSet? = null,
    val selectedAnswers: Map<Int, Int> = emptyMap(),
    val quizSubmitted: Boolean = false,
    val errorMessage: String? = null,
    // Mod & Archive Converter state
    val converterSubMode: String = "merge", // "merge" | "version" | "mod" | "archive"
    val converterTargetFormat: ArchiveFormat = ArchiveFormat.MCADDON,
    val converterPortDirection: String = "Java .jar → Bedrock .mcaddon",
    val selectedMcVersion: McTargetVersion = MC_BEDROCK_TARGET_VERSIONS.first(),
    val versionPatchReport: VersionPatchReport? = null,
    val modInspection: ModInspectionResult? = null,
    val isInspectingFile: Boolean = false,
    val converterSuccessMessage: String? = null,
    // Multi-file / BP+RP merger state
    val mergeFiles: List<PickedMergeFile> = emptyList(),
    val mergeOutputName: String = "mod_gabungan",
    val mergeReport: MergeArchiveReport? = null
)

class StudioViewModel(
    private val appContext: Context,
    private val chatRepository: ChatRepository,
    private val aiEngine: AstraOpusAiEngine
) : ViewModel() {

    private val _prompt = MutableStateFlow("")
    private val _aspectRatio = MutableStateFlow(ImageAspectOption.SQUARE)
    private val _referenceImageUri = MutableStateFlow<String?>(null)
    private val _status = MutableStateFlow<ImageGenStatus>(ImageGenStatus.Idle)
    private val _feedback = MutableStateFlow<String?>(null)

    private val _toolsState = MutableStateFlow(ToolsUiState())
    val toolsState: StateFlow<ToolsUiState> = _toolsState.asStateFlow()

    private var toolJob: Job? = null

    val studioState: StateFlow<StudioUiState> = combine(
        _prompt,
        _aspectRatio,
        _referenceImageUri,
        _status,
        chatRepository.observeGeneratedImages()
    ) { prompt, ratio, refUri, status, history ->
        StudioUiState(
            prompt = prompt,
            aspectRatio = ratio,
            referenceImageUri = refUri,
            status = status,
            history = history,
            feedbackMessage = _feedback.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StudioUiState()
    )

    fun onPromptChanged(text: String) {
        _prompt.value = text
    }

    fun onAspectSelected(option: ImageAspectOption) {
        _aspectRatio.value = option
    }

    fun attachReferenceImage(uri: Uri) {
        viewModelScope.launch {
            val saved = ImageUtils.persistAndScaleImage(appContext, uri)
            if (saved != null) {
                _referenceImageUri.value = saved
            } else {
                _status.value = ImageGenStatus.Error(appContext.getString(R.string.error_image_load))
            }
        }
    }

    fun clearReferenceImage() {
        _referenceImageUri.value = null
    }

    fun generateImage() {
        val text = _prompt.value.trim()
        if (text.isEmpty()) return
        if (_status.value is ImageGenStatus.Loading) return

        val refUri = _referenceImageUri.value
        val aspect = _aspectRatio.value

        viewModelScope.launch {
            _status.value = ImageGenStatus.Loading
            var inputBitmap: android.graphics.Bitmap? = null
            try {
                if (!isFirebaseConfigured(appContext)) {
                    _status.value = ImageGenStatus.Error(FIREBASE_MISSING_CLOUD_MSG)
                    return@launch
                }
                if (!NetworkMonitor.isOnline(appContext)) {
                    _status.value = ImageGenStatus.Error("Mode offline: Pembuatan Gambar AI memerlukan koneksi internet.")
                    return@launch
                }
                inputBitmap = ImageUtils.loadBitmapFromUri(appContext, refUri)
                val resultBitmap = aiEngine.generateOrEditImage(
                    prompt = text,
                    inputBitmap = inputBitmap,
                    aspectOption = aspect
                )
                val filePath = ImageUtils.saveGeneratedBitmap(appContext, resultBitmap)
                    ?: throw IllegalStateException("Gagal menyimpan hasil gambar ke perangkat.")
                val id = chatRepository.saveGeneratedImage(
                    prompt = text,
                    aspectRatio = aspect.id,
                    filePath = filePath
                )
                val savedUi = GeneratedImageUi(
                    id = id,
                    prompt = text,
                    aspectRatio = aspect.id,
                    filePath = filePath,
                    timestamp = System.currentTimeMillis()
                )
                resultBitmap.recycle()
                _status.value = ImageGenStatus.Success(savedUi)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _status.value = ImageGenStatus.Error("Pembuatan gambar melewati batas 60 detik. Silakan coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _status.value = ImageGenStatus.Error(
                    if (isFirebaseNotInitializedError(e)) {
                        FIREBASE_MISSING_CLOUD_MSG
                    } else {
                        e.localizedMessage ?: "Gagal membuat gambar. Pastikan fitur gambar AI aktif di proyek Firebase."
                    }
                )
            } finally {
                inputBitmap?.recycle()
            }
        }
    }

    fun saveImageToGallery(filePath: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val ok = ImageUtils.exportImageToGallery(appContext, filePath)
            onResult(
                if (ok) appContext.getString(R.string.studio_saved_gallery)
                else appContext.getString(R.string.studio_save_failed)
            )
        }
    }

    fun deleteImage(image: GeneratedImageUi) {
        viewModelScope.launch {
            chatRepository.deleteGeneratedImage(image.id)
            runCatching { File(image.filePath).delete() }
            val current = _status.value
            if (current is ImageGenStatus.Success && current.image.id == image.id) {
                _status.value = ImageGenStatus.Idle
            }
        }
    }

    // --- Tools Hub Actions ---

    fun openTool(tool: ToolType) {
        toolJob?.cancel()
        val defaultOption = when (tool) {
            ToolType.MOD_CONVERTER -> "Java .jar → Bedrock .mcaddon"
            ToolType.MC_BEDROCK -> "Script API + Item"
            ToolType.MC_JAVA -> "Paper Plugin (Java 21)"
            ToolType.SUMMARIZE -> "Poin Penting"
            ToolType.TRANSLATE -> "Bahasa Inggris"
            ToolType.CODE -> "Buat Kode"
            ToolType.COMPARE -> "Tabel & Rekomendasi"
            ToolType.WRITER -> "Email Profesional"
            ToolType.QUIZ -> "5 Soal"
            ToolType.BRAINSTORM -> "Rencana 30-60-90 Hari"
            ToolType.DOC_QA -> ""
        }
        _toolsState.value = ToolsUiState(
            activeTool = tool,
            secondaryOption = defaultOption
        )
    }

    fun closeTool() {
        toolJob?.cancel()
        _toolsState.value = ToolsUiState()
    }

    fun onToolInputChanged(text: String) {
        _toolsState.update { it.copy(inputText = text) }
    }

    fun onToolOptionSelected(option: String) {
        _toolsState.update { it.copy(secondaryOption = option) }
    }

    // --- Mod & Archive Converter Actions ---

    fun setConverterSubMode(subMode: String) {
        _toolsState.update {
            it.copy(
                converterSubMode = subMode,
                errorMessage = null,
                converterSuccessMessage = null,
                versionPatchReport = null,
                converterTargetFormat = when {
                    subMode == "archive" && it.converterTargetFormat == ArchiveFormat.MCADDON -> ArchiveFormat.SEVEN_Z
                    subMode == "merge" -> ArchiveFormat.MCADDON
                    else -> it.converterTargetFormat
                }
            )
        }
    }

    fun setMergeOutputName(name: String) {
        _toolsState.update { it.copy(mergeOutputName = name, mergeReport = null, converterSuccessMessage = null) }
    }

    fun addMergeFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _toolsState.update { it.copy(isInspectingFile = true, errorMessage = null, mergeReport = null) }
            val existing = _toolsState.value.mergeFiles.map { it.uriString }.toHashSet()
            val added = mutableListOf<PickedMergeFile>()
            for (uri in uris) {
                val uriStr = uri.toString()
                if (!existing.add(uriStr)) continue
                var displayName = "file"
                var fileSize = 0L
                appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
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
                val role = ArchiveEngine.detectPickedFileRole(appContext, uri, displayName)
                added.add(
                    PickedMergeFile(
                        uriString = uriStr,
                        displayName = displayName,
                        sizeBytes = fileSize,
                        detectedRole = role
                    )
                )
            }
            _toolsState.update { current ->
                val mergedList = current.mergeFiles + added
                val hasPack = mergedList.any {
                    it.detectedRole.contains("Pack", ignoreCase = true) ||
                        it.detectedRole.contains("Add-on", ignoreCase = true)
                }
                val suggestedName = if (current.mergeOutputName == "mod_gabungan" && mergedList.isNotEmpty()) {
                    mergedList.first().displayName
                        .substringBeforeLast('.')
                        .replace(Regex("(?i)[_-]?(bp|rp|behavior|resource|pack)"), "")
                        .trim('_', '-', ' ')
                        .ifBlank { "mod_gabungan" }
                } else {
                    current.mergeOutputName
                }
                current.copy(
                    isInspectingFile = false,
                    mergeFiles = mergedList,
                    mergeOutputName = suggestedName,
                    converterTargetFormat = if (hasPack) ArchiveFormat.MCADDON else current.converterTargetFormat
                )
            }
        }
    }

    fun removeMergeFile(uriString: String) {
        _toolsState.update {
            it.copy(
                mergeFiles = it.mergeFiles.filterNot { f -> f.uriString == uriString },
                mergeReport = null,
                converterSuccessMessage = null
            )
        }
    }

    fun clearMergeFiles() {
        _toolsState.update {
            it.copy(
                mergeFiles = emptyList(),
                mergeReport = null,
                converterSuccessMessage = null,
                mergeOutputName = "mod_gabungan"
            )
        }
    }

    fun runMergeFiles(onToast: (String) -> Unit) {
        val state = _toolsState.value
        if (state.mergeFiles.isEmpty() || state.isRunning) return
        toolJob?.cancel()
        toolJob = viewModelScope.launch {
            _toolsState.update {
                it.copy(
                    isRunning = true,
                    errorMessage = null,
                    converterSuccessMessage = null,
                    mergeReport = null
                )
            }
            val result = ArchiveEngine.mergeLocalFilesToArchive(
                context = appContext,
                files = state.mergeFiles,
                outputBaseName = state.mergeOutputName.ifBlank { "mod_gabungan" },
                targetFormat = state.converterTargetFormat
            )
            result.onSuccess { report ->
                val msg = appContext.getString(R.string.pack_saved_toast, report.savedPath)
                _toolsState.update {
                    it.copy(
                        isRunning = false,
                        mergeReport = report,
                        converterSuccessMessage = msg
                    )
                }
                onToast(msg)
            }.onFailure { err ->
                val msg = appContext.getString(R.string.pack_failed_toast, err.localizedMessage ?: "error")
                _toolsState.update { it.copy(isRunning = false, errorMessage = msg) }
                onToast(msg)
            }
        }
    }

    fun openMergedArchiveDirectly(report: MergeArchiveReport) {
        ArchiveEngine.launchOpenArchive(
            context = appContext,
            uri = Uri.parse(report.shareUri),
            format = report.format,
            title = report.savedPath.substringAfterLast('/')
        )
    }

    fun shareMergedArchive(report: MergeArchiveReport) {
        ArchiveEngine.launchShareArchive(
            context = appContext,
            uri = Uri.parse(report.shareUri),
            format = report.format,
            title = report.savedPath.substringAfterLast('/')
        )
    }

    fun setSelectedMcVersion(version: McTargetVersion) {
        _toolsState.update {
            it.copy(
                selectedMcVersion = version,
                versionPatchReport = null,
                converterSuccessMessage = null
            )
        }
    }

    fun setConverterTargetFormat(format: ArchiveFormat) {
        _toolsState.update { it.copy(converterTargetFormat = format, converterSuccessMessage = null) }
    }

    fun setConverterPortDirection(direction: String) {
        _toolsState.update {
            val target = if (direction.contains("Bedrock", ignoreCase = true)) {
                ArchiveFormat.MCADDON
            } else {
                ArchiveFormat.ZIP
            }
            it.copy(
                converterPortDirection = direction,
                converterTargetFormat = target,
                converterSuccessMessage = null
            )
        }
    }

    fun inspectPickedConverterFile(uri: Uri) {
        viewModelScope.launch {
            _toolsState.update {
                it.copy(
                    isInspectingFile = true,
                    errorMessage = null,
                    converterSuccessMessage = null,
                    outputText = ""
                )
            }
            try {
                var displayName = "file"
                var fileSize = 0L
                appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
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
                    _toolsState.update {
                        it.copy(
                            isInspectingFile = false,
                            errorMessage = "Ukuran file melebihi batas 1 GB."
                        )
                    }
                    return@launch
                }
                val result = ArchiveEngine.inspectModPackage(appContext, uri, displayName, fileSize)
                result.onSuccess { info ->
                    val autoDir = if (info.detectedKind.contains("Bedrock")) {
                        "Bedrock .mcaddon → Java Datapack/Paper"
                    } else {
                        "Java .jar → Bedrock .mcaddon"
                    }
                    val autoTargetVer = if (info.detectedKind.contains("Bedrock")) {
                        MC_BEDROCK_TARGET_VERSIONS.first()
                    } else {
                        MC_JAVA_TARGET_VERSIONS.first()
                    }
                    _toolsState.update {
                        it.copy(
                            isInspectingFile = false,
                            modInspection = info,
                            converterPortDirection = autoDir,
                            selectedMcVersion = autoTargetVer,
                            versionPatchReport = null
                        )
                    }
                }.onFailure { err ->
                    _toolsState.update {
                        it.copy(
                            isInspectingFile = false,
                            errorMessage = err.localizedMessage ?: "Gagal membongkar file arsip/mod."
                        )
                    }
                }
            } catch (e: Exception) {
                _toolsState.update {
                    it.copy(
                        isInspectingFile = false,
                        errorMessage = e.localizedMessage ?: "Gagal membaca file."
                    )
                }
            }
        }
    }

    fun runModPortConversion() {
        val state = _toolsState.value
        val inspection = state.modInspection ?: return
        if (state.isRunning) return
        if (!isFirebaseConfigured(appContext)) {
            _toolsState.update {
                it.copy(
                    errorMessage = "$FIREBASE_MISSING_CLOUD_MSG Sementara itu, tab Gabung File / Pack, Ubah Versi Mod (Patch Instan), dan Konversi Arsip Instan tetap bisa dipakai 100% offline."
                )
            }
            return
        }
        if (!NetworkMonitor.isOnline(appContext)) {
            _toolsState.update {
                it.copy(
                    errorMessage = "Mode offline: Porting AI butuh internet. Gunakan tab Gabung File / Pack, Ubah Versi Mod (Patch Instan), atau Konversi Arsip Instan yang 100% offline."
                )
            }
            return
        }

        val direction = state.converterPortDirection
        val extraNote = state.inputText.trim()
        val uuid1 = UUID.randomUUID().toString()
        val uuid2 = UUID.randomUUID().toString()
        val uuid3 = UUID.randomUUID().toString()
        val uuid4 = UUID.randomUUID().toString()
        val uuid5 = UUID.randomUUID().toString()

        val systemPrompt = if (direction.startsWith("Java")) {
            """
Kamu adalah engineer konversi mod Minecraft Java (.jar) ke Minecraft Bedrock (.mcaddon) kelas dunia.
Gunakan UUID v4 valid berikut (jangan mengarang UUID yang sama):
- BP Header UUID: $uuid1
- BP Data Module UUID: $uuid2
- BP Script Module UUID: $uuid3
- RP Header UUID: $uuid4
- RP Resources Module UUID: $uuid5

Aturan Wajib:
1. Hasilkan seluruh file lengkap dalam blok ```file:relative/path.ext agar aplikasi langsung membundelnya menjadi `.mcaddon` beserta tekstur PNG asli dari `.jar`!
2. Minimal sertakan:
   - `behavior_pack/manifest.json` (format_version 2, dependency ke RP UUID `$uuid4` & `@minecraft/server` 1.14.0 atau terbaru stabil)
   - `behavior_pack/scripts/main.js` (porting logika utama mod menggunakan `@minecraft/server`)
   - `behavior_pack/items/...` dan/atau `behavior_pack/recipes/...` (sesuai isi mod)
   - `resource_pack/manifest.json` (format_version 2)
   - `resource_pack/texts/en_US.lang` dan `resource_pack/textures/item_texture.json` (merujuk tekstur PNG asli yang ikut dibundel)
3. Pastikan seluruh JSON 100% valid tanpa koma trailing atau komentar.
4. Di akhir, tulis catatan jujur bagian mana yang terkonversi penuh dan bagian bytecode Java kompleks apa yang perlu penyesuaian manual.
""".trimIndent()
        } else {
            """
Kamu adalah engineer konversi add-on Minecraft Bedrock (.mcpack/.mcaddon) ke Minecraft Java Edition (Datapack / Paper Plugin Java 21) kelas dunia.
Aturan Wajib:
1. Hasilkan seluruh file lengkap dalam blok ```file:relative/path.ext agar aplikasi langsung membundelnya menjadi `.zip` / `.jar` / `.7z`!
2. Jika target Datapack, sertakan `pack.mcmeta`, `data/<namespace>/function/*.mcfunction`, `data/<namespace>/recipe/*.json`, dan `data/minecraft/tags/function/load.json` + `tick.json`.
3. Jika target Paper Plugin, sertakan `plugin.yml`, `pom.xml`, dan kelas Java 21 lengkap.
4. Pastikan seluruh JSON valid tanpa koma trailing.
""".trimIndent()
        }

        val userPrompt = buildString {
            append("Konversi paket mod ini ($direction):\n\n")
            append(inspection.aiContextSummary)
            if (extraNote.isNotBlank()) {
                append("\n\nCatatan tambahan pengguna:\n$extraNote")
            }
        }

        toolJob?.cancel()
        toolJob = viewModelScope.launch {
            _toolsState.update {
                it.copy(
                    isRunning = true,
                    outputText = "",
                    errorMessage = null,
                    converterSuccessMessage = null
                )
            }
            try {
                val finalResult = aiEngine.runToolStream(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt
                ) { partial ->
                    _toolsState.update { it.copy(outputText = partial) }
                }
                _toolsState.update { it.copy(isRunning = false, outputText = finalResult) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toolsState.update {
                    it.copy(
                        isRunning = false,
                        errorMessage = if (isFirebaseNotInitializedError(e)) {
                            "$FIREBASE_MISSING_CLOUD_MSG Gunakan fitur lokal yang tetap berjalan 100% offline."
                        } else {
                            e.localizedMessage ?: "Gagal mengonversi mod."
                        }
                    )
                }
            }
        }
    }

    fun runInstantVersionPatch(onToast: (String) -> Unit) {
        val state = _toolsState.value
        val inspection = state.modInspection ?: return
        if (state.isRunning) return

        toolJob?.cancel()
        toolJob = viewModelScope.launch {
            _toolsState.update {
                it.copy(
                    isRunning = true,
                    errorMessage = null,
                    converterSuccessMessage = null,
                    versionPatchReport = null
                )
            }
            val result = ArchiveEngine.patchModVersionLocally(
                context = appContext,
                sourceUri = Uri.parse(inspection.sourceUri),
                sourceDisplayName = inspection.displayName,
                targetVersion = state.selectedMcVersion
            )
            result.onSuccess { report ->
                val msg = appContext.getString(R.string.pack_saved_toast, report.savedPath)
                _toolsState.update {
                    it.copy(
                        isRunning = false,
                        versionPatchReport = report,
                        converterSuccessMessage = msg
                    )
                }
                onToast(msg)
            }.onFailure { err ->
                val msg = appContext.getString(R.string.pack_failed_toast, err.localizedMessage ?: "error")
                _toolsState.update { it.copy(isRunning = false, errorMessage = msg) }
                onToast(msg)
            }
        }
    }

    fun runAiVersionCompatibilityFix() {
        val state = _toolsState.value
        val inspection = state.modInspection ?: return
        if (state.isRunning) return
        if (!isFirebaseConfigured(appContext)) {
            _toolsState.update {
                it.copy(
                    errorMessage = "$FIREBASE_MISSING_CLOUD_MSG Tekan tombol \"Patch Versi Instan (Offline)\" di atas yang berjalan 100% lokal di perangkat."
                )
            }
            return
        }
        if (!NetworkMonitor.isOnline(appContext)) {
            _toolsState.update {
                it.copy(
                    errorMessage = "Mode offline: Analisis API AI butuh internet. Tekan tombol \"Patch Versi Instan (Offline)\" di atas yang berjalan 100% lokal di perangkat."
                )
            }
            return
        }

        val target = state.selectedMcVersion
        val extraNote = state.inputText.trim()

        val systemPrompt = """
Kamu adalah spesialis migrasi versi mod Minecraft (Java & Bedrock) tingkat ahli.
Target Versi: **${target.label}** (${if (target.platform == com.example.data.ai.McPlatform.JAVA) "pack_format=${target.javaPackFormat}, api-version='${target.javaApiVersion}'" else "min_engine_version=${target.bedrockEngine.joinToString(".")}, format_version='${target.bedrockFormatVersion}', @minecraft/server=${target.bedrockScriptVersion}"}).

Tugasmu:
1. Perbaiki seluruh perubahan API, format JSON, komponen item/block/entity, nama folder (mis. Java 1.21+ tunggal: function/, recipe/, loot_table/, advancement/, predicate/), manifest, dan syntax script/command agar berjalan mulus di **${target.label}**.
2. WAJIB keluarkan semua file yang diperbaiki dalam blok ```file:relative/path.ext agar aplikasi bisa langsung membungkusnya ke `.mcaddon` / `.zip` / `.jar` bersama tekstur PNG aslinya!
3. Pastikan JSON 100% valid tanpa koma trailing.
4. Sertakan ringkasan perubahan yang dilakukan dan catatan jujur bila ada bytecode Java kompleks (`.class`) yang perlu dikompilasi ulang dengan JDK/Gradle.
""".trimIndent()

        val userPrompt = buildString {
            append("Perbarui & perbaiki kompatibilitas mod ini agar work di **${target.label}**:\n\n")
            append(inspection.aiContextSummary)
            if (extraNote.isNotBlank()) {
                append("\n\nError / catatan tambahan pengguna:\n$extraNote")
            }
        }

        toolJob?.cancel()
        toolJob = viewModelScope.launch {
            _toolsState.update {
                it.copy(
                    isRunning = true,
                    outputText = "",
                    errorMessage = null,
                    converterSuccessMessage = null
                )
            }
            try {
                val finalResult = aiEngine.runToolStream(
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt
                ) { partial ->
                    _toolsState.update { it.copy(outputText = partial) }
                }
                _toolsState.update { it.copy(isRunning = false, outputText = finalResult) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toolsState.update {
                    it.copy(
                        isRunning = false,
                        errorMessage = if (isFirebaseNotInitializedError(e)) {
                            "$FIREBASE_MISSING_CLOUD_MSG Tekan \"Patch Versi Instan (Offline)\" untuk patch lokal."
                        } else {
                            e.localizedMessage ?: "Gagal menganalisis kompatibilitas versi mod."
                        }
                    )
                }
            }
        }
    }

    fun runInstantArchiveConversion(onToast: (String) -> Unit) {
        val state = _toolsState.value
        val inspection = state.modInspection ?: return
        if (state.isRunning) return

        toolJob?.cancel()
        toolJob = viewModelScope.launch {
            _toolsState.update { it.copy(isRunning = true, errorMessage = null, converterSuccessMessage = null) }
            val result = ArchiveEngine.convertLocalArchive(
                context = appContext,
                sourceUri = Uri.parse(inspection.sourceUri),
                sourceDisplayName = inspection.displayName,
                targetFormat = state.converterTargetFormat
            )
            result.onSuccess { path ->
                val msg = appContext.getString(R.string.pack_saved_toast, path)
                _toolsState.update { it.copy(isRunning = false, converterSuccessMessage = msg) }
                onToast(msg)
            }.onFailure { err ->
                val msg = appContext.getString(R.string.pack_failed_toast, err.localizedMessage ?: "error")
                _toolsState.update { it.copy(isRunning = false, errorMessage = msg) }
                onToast(msg)
            }
        }
    }

    fun exportToolArchiveWithAssets(
        baseName: String,
        format: ArchiveFormat,
        aiEntries: List<VirtualFileEntry>,
        onToast: (String) -> Unit
    ) {
        viewModelScope.launch {
            val assetsDir = _toolsState.value.modInspection?.assetsDirPath
            val merged = ArchiveEngine.mergeWithExtractedAssets(aiEntries, assetsDir)
            val result = ArchiveEngine.buildArchiveToDownloads(appContext, baseName, format, merged)
            result.onSuccess { path ->
                val msg = appContext.getString(R.string.pack_saved_toast, path)
                _toolsState.update { it.copy(converterSuccessMessage = msg) }
                onToast(msg)
            }.onFailure { err ->
                onToast(appContext.getString(R.string.pack_failed_toast, err.localizedMessage ?: "error"))
            }
        }
    }

    fun shareToolArchiveWithAssets(
        baseName: String,
        format: ArchiveFormat,
        aiEntries: List<VirtualFileEntry>,
        onToast: (String) -> Unit
    ) {
        viewModelScope.launch {
            val assetsDir = _toolsState.value.modInspection?.assetsDirPath
            val merged = ArchiveEngine.mergeWithExtractedAssets(aiEntries, assetsDir)
            val result = ArchiveEngine.buildArchiveForShare(appContext, baseName, format, merged)
            result.onSuccess { uri ->
                ArchiveEngine.launchShareArchive(appContext, uri, format, "$baseName${format.label}")
            }.onFailure { err ->
                onToast(appContext.getString(R.string.pack_failed_toast, err.localizedMessage ?: "error"))
            }
        }
    }

    fun openToolArchiveWithAssets(
        baseName: String,
        format: ArchiveFormat,
        aiEntries: List<VirtualFileEntry>,
        onToast: (String) -> Unit
    ) {
        viewModelScope.launch {
            val assetsDir = _toolsState.value.modInspection?.assetsDirPath
            val merged = ArchiveEngine.mergeWithExtractedAssets(aiEntries, assetsDir)
            ArchiveEngine.buildArchiveToDownloads(appContext, baseName, format, merged).onSuccess { path ->
                val msg = appContext.getString(R.string.pack_saved_toast, path)
                _toolsState.update { it.copy(converterSuccessMessage = msg) }
                onToast(msg)
            }
            val result = ArchiveEngine.buildArchiveForShare(appContext, baseName, format, merged)
            result.onSuccess { uri ->
                ArchiveEngine.launchOpenArchive(appContext, uri, format, "$baseName${format.label}")
            }.onFailure { err ->
                onToast(appContext.getString(R.string.pack_failed_toast, err.localizedMessage ?: "error"))
            }
        }
    }

    fun runActiveTool() {
        val state = _toolsState.value
        val tool = state.activeTool ?: return
        if (tool == ToolType.MOD_CONVERTER) {
            runModPortConversion()
            return
        }
        val input = state.inputText.trim()
        if (input.isEmpty() || state.isRunning) return

        toolJob?.cancel()
        toolJob = viewModelScope.launch {
            _toolsState.update {
                it.copy(
                    isRunning = true,
                    outputText = "",
                    quizSet = null,
                    selectedAnswers = emptyMap(),
                    quizSubmitted = false,
                    errorMessage = null
                )
            }

            try {
                val isOnline = NetworkMonitor.isOnline(appContext)
                val firebaseReady = isFirebaseConfigured(appContext)
                if (!isOnline || !firebaseReady) {
                    val offlineOut = OfflineUtilityEngine.handleOfflineTool(tool, state.secondaryOption, input)
                    val finalOut = if (!firebaseReady && isOnline) {
                        FIREBASE_MISSING_CHAT_NOTICE + offlineOut
                    } else {
                        offlineOut
                    }
                    _toolsState.update { it.copy(isRunning = false, outputText = finalOut) }
                    return@launch
                }

                if (tool == ToolType.QUIZ) {
                    val count = when {
                        "3" in state.secondaryOption -> 3
                        "10" in state.secondaryOption -> 10
                        else -> 5
                    }
                    val quiz = aiEngine.generateQuiz(topic = input, questionCount = count)
                    _toolsState.update { it.copy(isRunning = false, quizSet = quiz) }
                } else {
                    val (systemPrompt, userPrompt) = buildToolPrompts(tool, state.secondaryOption, input)
                    val finalResult = aiEngine.runToolStream(
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt
                    ) { partial ->
                        _toolsState.update { it.copy(outputText = partial) }
                    }
                    _toolsState.update { it.copy(isRunning = false, outputText = finalResult) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Tool execution timed out", e)
                _toolsState.update {
                    it.copy(isRunning = false, errorMessage = appContext.getString(R.string.error_timeout))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val firebaseMissing = isFirebaseNotInitializedError(e)
                if (NetworkMonitor.isNetworkFailure(e) || firebaseMissing) {
                    val offlineOut = OfflineUtilityEngine.handleOfflineTool(tool, state.secondaryOption, input)
                    val finalOut = if (firebaseMissing) {
                        FIREBASE_MISSING_CHAT_NOTICE + offlineOut
                    } else {
                        offlineOut
                    }
                    _toolsState.update { it.copy(isRunning = false, outputText = finalOut, errorMessage = null) }
                } else {
                    Log.e(TAG, "Tool execution failed", e)
                    _toolsState.update {
                        it.copy(
                            isRunning = false,
                            errorMessage = e.localizedMessage ?: "Gagal menjalankan alat."
                        )
                    }
                }
            }
        }
    }

    fun selectQuizAnswer(questionIndex: Int, optionIndex: Int) {
        if (_toolsState.value.quizSubmitted) return
        _toolsState.update {
            it.copy(selectedAnswers = it.selectedAnswers + (questionIndex to optionIndex))
        }
    }

    fun submitQuiz() {
        _toolsState.update { it.copy(quizSubmitted = true) }
    }

    fun resetQuizAnswers() {
        _toolsState.update { it.copy(selectedAnswers = emptyMap(), quizSubmitted = false) }
    }

    private fun buildToolPrompts(
        tool: ToolType,
        option: String,
        input: String
    ): Pair<String, String> = when (tool) {
        ToolType.MC_BEDROCK -> {
            "Kamu arsitek add-on Minecraft Bedrock Edition terbaik. SELALU buat satu paket lengkap gabungan behavior_pack/ dan resource_pack/ dengan manifest.json valid (UUID v4 berbeda di header & modules, dan dependencies di BP wajib mengarah ke UUID header RP), Script API @minecraft/server, entity/item/block JSON, animation controller, dan .mcfunction. Keluarkan setiap file menggunakan blok ```file:behavior_pack/... dan ```file:resource_pack/... agar aplikasi langsung menggabungkannya menjadi SATU file .mcaddon siap pasang—jangan suruh pengguna menggabungkan folder manual." to
                "Jenis proyek Bedrock: $option.\nKebutuhan add-on / perintah:\n\n$input"
        }

        ToolType.MC_JAVA -> {
            "Kamu principal developer Minecraft Java Edition (Paper/Spigot/Bukkit Java 21, Fabric, Datapack pack.mcmeta). Pastikan package lengkap, plugin.yml valid, command tab-complete, listener aman tanpa lag TPS. WAJIB keluarkan setiap file lengkap menggunakan blok ```file:path/nama.ext." to
                "Jenis proyek Java: $option.\nKebutuhan plugin / mod / datapack:\n\n$input"
        }

        ToolType.SUMMARIZE -> {
            "Kamu ahli peringkas informasi tajam dalam Bahasa Indonesia. Pertahankan fakta kunci tanpa distorsi." to
                "Gaya ringkasan: $option.\nRingkas teks/topik berikut secara jelas dan rapi dalam Markdown:\n\n$input"
        }

        ToolType.TRANSLATE -> {
            "Kamu penerjemah profesional akurat lintas bahasa. Hasilkan terjemahan alami sesuai nuansa budaya, lalu tambahkan catatan istilah penting bila relevan." to
                "Target bahasa & gaya: $option.\nTerjemahkan teks berikut:\n\n$input"
        }

        ToolType.CODE -> {
            "Kamu principal software engineer. Berikan kode lengkap, bersih, idiomatis, aman, dan jelaskan logika penting serta edge-case." to
                "Mode: $option.\nPermintaan / kode:\n\n$input"
        }

        ToolType.COMPARE -> {
            "Kamu analis riset independen dan pengambil keputusan tajam. Gunakan tabel Markdown, kriteria objektif, skor, dan rekomendasi tegas." to
                "Format: $option.\nBandingkan dan analisis opsi berikut:\n\n$input"
        }

        ToolType.WRITER -> {
            "Kamu penulis & editor kelas dunia. Hindari klise; gunakan kalimat hidup, jelas, persuasif, dan siap pakai." to
                "Jenis tulisan: $option.\nKebutuhan / konteks:\n\n$input"
        }

        ToolType.BRAINSTORM -> {
            "Kamu konsultan strategi produk dan bisnis senior. Fokus pada langkah konkret, risiko nyata, dan diferensiasi terukur." to
                "Kerangka kerja: $option.\nIde / bisnis:\n\n$input"
        }

        else -> {
            "Kamu asisten serba bisa yang tajam dan jujur dalam Bahasa Indonesia." to input
        }
    }

    class Factory(
        private val context: Context,
        private val chatRepository: ChatRepository,
        private val aiEngine: AstraOpusAiEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StudioViewModel(
                appContext = context.applicationContext,
                chatRepository = chatRepository,
                aiEngine = aiEngine
            ) as T
        }
    }
}
