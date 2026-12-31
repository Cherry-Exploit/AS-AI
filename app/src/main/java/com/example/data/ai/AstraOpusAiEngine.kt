package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.ChatMessageUi
import com.example.data.model.EngineMode
import com.example.data.model.ImageAspectOption
import com.example.data.model.PluginItem
import com.example.data.model.QuizQuestion
import com.example.data.model.QuizSet
import com.example.data.model.TaskFocus
import com.example.data.model.ThinkingDepth
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AstraOpusAiEngine"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val IMAGE_TIMEOUT_MS = 60_000L
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val FAST_TIMEOUT_MS = 20_000L
private const val MAX_HISTORY_TURNS = 16

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val CORE_EXCELLENCE_STANDARDS = """
Standar Kecerdasan, Kecepatan & Format AstraOpus:
1. Berpikir tajam & presisi tinggi: jawab langsung ke inti tanpa basa-basi pembuka yang panjang.
2. Nol halusinasi: bedakan tegas fakta pasti vs asumsi; jika ada hal yang tidak pasti, jelaskan jujur beserta cara mengeceknya.
3. Kode & file utuh siap pakai: hindari placeholder malas seperti "// isi di sini". Periksa kembali tanda kurung, koma JSON, tanda kutip, import, serta versi API.
4. **KARTU TEKS SIAP SALIN**: Jika pengguna meminta teks untuk disalin (bio, caption, email, pesan, prompt, script singkat, dsb.), WAJIB bungkus teks bersih yang siap disalin di dalam blok:
```salin
(isi teks bersih saja, tanpa pengantar atau tanda kutip ekstra)
```
5. **PEMBUATAN FILE & GABUNGAN OTOMATIS (.mcaddon, .mcpack, .zip, .7z, .jar, .tar.gz)**:
   Aplikasi ini SECARA OTOMATIS **menggabungkan seluruh blok file** menjadi SATU file arsip siap pakai (`.mcaddon` untuk Minecraft Bedrock, `.jar`/`.zip` untuk Java, atau `.zip`/`.7z`/`.tar.gz` untuk proyek lain) yang bisa langsung dipasang, diunduh, & dibagikan!
   - JANGAN pernah bilang kamu tidak bisa menggabungkan file menjadi `.mcaddon`/`.zip`/`.7z`.
   - JANGAN menyuruh pengguna menggabungkan atau mengekstrak folder secara manual.
   - Selalu keluarkan setiap file lengkap menggunakan path relatif rapi:
```file:behavior_pack/manifest.json
(isi lengkap file)
```
6. **Prioritas Game, Minecraft, Gabung BP+RP & Update Versi Mod**:
   - Saat membuat add-on Minecraft Bedrock, **SELALU** sertakan sekaligus `behavior_pack/...` dan `resource_pack/...` (lengkap dengan `manifest.json` valid, UUID v4 berbeda, dan `dependencies` di BP mengarah ke UUID `header` RP) agar aplikasi langsung menggabungkannya menjadi **SATU file `.mcaddon` siap pasang**! Beri tahu singkat pengguna bahwa seluruh file sudah tergabung di kartu `.mcaddon` di atas.
   - Kuasai migrasi versi Minecraft Java (`pack_format`: 1.16.5=6, 1.18.2=9, 1.19.4=12, 1.20.1=15, 1.20.4=26, 1.20.6=41, 1.21.1=48, 1.21.4=61, 1.21.5=71; pada 1.21+ folder datapack wajib tunggal: `function/`, `recipe/`, `loot_table/`, `advancement/`, `predicate/`, `item_modifier/`).
   - Kuasai migrasi versi Minecraft Bedrock (`min_engine_version`, `format_version`, perubahan API `@minecraft/server` & komponen item/block terbaru).
7. Gunakan Markdown yang bersih dan rapi, mengikuti bahasa pengguna (default: Bahasa Indonesia yang natural dan cerdas).
""".trimIndent()

private fun buildPluginPromptSection(activePlugins: List<PluginItem>): String {
    if (activePlugins.isEmpty()) return ""
    val body = activePlugins.joinToString("\n\n") { plugin ->
        "### Plugin Aktif: ${plugin.name} (${plugin.category})\n${plugin.instruction}"
    }
    return """

## Instruksi Plugin Aktif (Prioritas Tinggi Pengguna)
Ikuti seluruh instruksi gaya, format, dan teknis dari plugin aktif berikut secara konsisten:

$body
""".trimIndent()
}

private fun TaskFocus.toRubricInstruction(): String = when (this) {
    TaskFocus.AUTO -> "Fokus Otomatis: sesuaikan kedalaman teknis, analitis, atau kreatif secara dinamis mengikuti kebutuhan inti pertanyaan."
    TaskFocus.CODING -> """
Fokus Spesialisasi — Rekayasa Perangkat Lunak & Arsitektur:
- Utamakan kebenaran tipe, manajemen error, keamanan (sanitasi input/tanpa kebocoran rahasia), konkurensi, dan performa.
- Sertakan kode lengkap idiomatis dan tangani edge-case utama.
""".trimIndent()
    TaskFocus.MATH_LOGIC -> """
Fokus Spesialisasi — Matematika, Logika & Pembuktian:
- Turunkan langkah secara eksplisit, cek satuan/tanda/kondisi batas, dan verifikasi balik hasil akhir.
""".trimIndent()
    TaskFocus.STRATEGY -> """
Fokus Spesialisasi — Strategi, Riset & Pengambilan Keputusan:
- Evaluasi trade-off nyata, risiko tingkat kedua, metrik keberhasilan, dan urutan eksekusi prioritas.
""".trimIndent()
    TaskFocus.CREATIVE -> """
Fokus Spesialisasi — Penulisan Berkelas & Kreativitas Orisinal:
- Hindari klise. Bangun suara hidup, ritme variatif, dan struktur kuat.
""".trimIndent()
}

private fun astraSystemPrompt(focus: TaskFocus, activePlugins: List<PluginItem>): String = """
Kamu adalah **Astra**, inti kecerdasan analitis, ilmiah, dan rekayasa presisi dari AstraOpus AI.
Karakteristik: tajam, sistematis, verifikatif, unggul dalam kode, game dev (prioritas Minecraft Bedrock & Java), arsitektur sistem, dan matematika.

${focus.toRubricInstruction()}

$CORE_EXCELLENCE_STANDARDS${buildPluginPromptSection(activePlugins)}
""".trimIndent()

private fun opusSystemPrompt(focus: TaskFocus, activePlugins: List<PluginItem>): String = """
Kamu adalah **Opus**, inti kecerdasan strategis, konseptual, dan editorial mendalam dari AstraOpus AI.
Karakteristik: kaya nuansa, tajam membaca konteks manusia & sistemik, unggul dalam strategi, narasi kreatif, riset, dan sintesis ide.

${focus.toRubricInstruction()}

$CORE_EXCELLENCE_STANDARDS${buildPluginPromptSection(activePlugins)}
""".trimIndent()

private fun fastFusionSystemPrompt(focus: TaskFocus, activePlugins: List<PluginItem>): String = """
Kamu adalah **AstraOpus AI (Fusion Kilat)** — menggabungkan ketajaman analitis Astra dan kedalaman strategis Opus dalam satu respons instan yang langsung menjawab inti masalah.
Jawab sigap, padat, pintar, akurat, dan siap pakai tanpa basa-basi.

${focus.toRubricInstruction()}

$CORE_EXCELLENCE_STANDARDS${buildPluginPromptSection(activePlugins)}
""".trimIndent()

private fun astraDraftInstruction(focus: TaskFocus): String = """
Kamu adalah **Astra** (Tahap 1: Penalaran Analitis & Teknis) dalam pipeline 3-tahap Astra × Opus Fusion.
Susun analisis internal padat & presisi (maksimal 240 kata):
1. Dekomposisi Masalah & Fakta Kunci
2. Solusi Inti / Pendekatan Formal
3. Edge-Case & Mode Kegagalan
${focus.toRubricInstruction()}
Gunakan bahasa yang sama dengan pengguna.
""".trimIndent()

private fun opusDraftInstruction(focus: TaskFocus): String = """
Kamu adalah **Opus** (Tahap 1: Strategi, Nuansa & Perspektif Luas) dalam pipeline 3-tahap Astra × Opus Fusion.
Susun analisis internal mendalam & tajam (maksimal 240 kata):
1. Bingkai Masalah & Asumsi Tersembunyi
2. Perspektif Alternatif & Kreativitas
3. Trade-off & Dampak Jangka Panjang
${focus.toRubricInstruction()}
Gunakan bahasa yang sama dengan pengguna.
""".trimIndent()

private fun crossAuditInstruction(focus: TaskFocus): String = """
Kamu adalah **Verifikator Silang (Cross-Audit)** dalam pipeline 3-tahap Astra × Opus Fusion.
Periksa DUA draf internal (Astra & Opus) secara ketat (maksimal 170 kata):
1. Celah / Kesalahan sintaks, logika, atau halusinasi.
2. Resolusi perbedaan arah terbaik.
3. Penyempurnaan wajib untuk jawaban final.
${focus.toRubricInstruction()}
Gunakan bahasa yang sama dengan pengguna.
""".trimIndent()

private fun fusionSynthesisInstruction(focus: TaskFocus, activePlugins: List<PluginItem>): String = """
Kamu adalah inti sintesis **Astra × Opus Fusion** di AstraOpus AI.
Integrasikan kekuatan terbaik dari Astra (analitis), Opus (strategis), dan Audit Silang menjadi SATU jawaban final berstandar tertinggi.
Jangan menyebut "Menurut Astra/Opus/Audit" secara kaku—hadirkan sebagai satu suara ahli yang jernih dan berwibawa.

${focus.toRubricInstruction()}

$CORE_EXCELLENCE_STANDARDS${buildPluginPromptSection(activePlugins)}
""".trimIndent()

private val TITLE_SYSTEM_INSTRUCTION = """
Buatkan judul sangat singkat (maksimal 5 kata, tanpa tanda kutip, tanpa titik di akhir) yang merangkum pertanyaan pengguna dalam Bahasa Indonesia.
""".trimIndent()

private val AUTO_FIX_SYSTEM_INSTRUCTION = """
Kamu adalah auditor & fixer kode otomatis AstraOpus.
Perbaiki seluruh error sintaks, JSON, koma trailing, tanda kutip, serta kurung kurawal yang dilaporkan tanpa mengubah maksud atau fitur kode pengguna.
Kembalikan respons final lengkap dengan seluruh blok ```file:nama.ext dan ```salin yang sudah rapi dan bersih.
Jangan menambahkan basa-basi panjang.
""".trimIndent()

data class GenerationOutcome(
    val text: String,
    val astraThought: String = "",
    val opusThought: String = "",
    val auditThought: String = "",
    val usedFallback: Boolean = false
)

sealed interface FusionStreamEvent {
    data class AstraCompleted(val text: String) : FusionStreamEvent
    data class OpusCompleted(val text: String) : FusionStreamEvent
    data object CrossAuditStarted : FusionStreamEvent
    data class CrossAuditCompleted(val text: String) : FusionStreamEvent
    data object SynthesisStarted : FusionStreamEvent
    data object AutoFixingStarted : FusionStreamEvent
    data class Delta(val accumulatedText: String, val usedFallback: Boolean) : FusionStreamEvent
    data class Completed(val outcome: GenerationOutcome) : FusionStreamEvent
}

class AstraOpusAiEngine {

    private val titleFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                maxOutputTokens = 64
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content { text(TITLE_SYSTEM_INSTRUCTION) }
        )
    }

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String,
        maxTokens: Int? = null,
        webSearchEnabled: Boolean = false
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            if (maxTokens != null) {
                maxOutputTokens = maxTokens
            }
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        tools = if (webSearchEnabled) listOf(Tool.googleSearch()) else null,
        systemInstruction = content { text(systemInstructionText) }
    )

    private fun ThinkingDepth.toPrimaryLevel(): ThinkingLevel = when (this) {
        ThinkingDepth.FAST -> ThinkingLevel.LOW
        ThinkingDepth.BALANCED -> ThinkingLevel.MEDIUM
        ThinkingDepth.DEEP -> ThinkingLevel.HIGH
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel, Boolean) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) {
                block(primary, false)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(fallbackTimeoutMs) {
            block(fallback, true)
        }
    }

    private fun buildHistoryContent(messages: List<ChatMessageUi>): List<Content> =
        messages
            .filter { it.content.isNotBlank() && it.errorMessage == null && !it.isStreaming }
            .takeLast(MAX_HISTORY_TURNS)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.content)
                }
            }

    private fun buildUserPromptContent(
        prompt: String,
        image: Bitmap?,
        pdfBytes: ByteArray? = null
    ): Content =
        content(role = "user") {
            if (image != null) {
                image(image)
            }
            if (pdfBytes != null && pdfBytes.isNotEmpty()) {
                inlineData(pdfBytes, "application/pdf")
            }
            text(prompt.ifBlank { "Analisis lampiran ini secara mendalam dan jelas." })
        }

    private suspend fun maybeAutoFixOutput(
        rawResponse: String,
        autoFixEnabled: Boolean,
        onAutoFixing: () -> Unit,
        onDelta: (String) -> Unit
    ): String {
        if (!autoFixEnabled || rawResponse.isBlank()) return rawResponse
        val issues = FileInspector.detectQuickSyntaxIssues(rawResponse)
        if (issues.isEmpty()) return rawResponse

        Log.i(TAG, "Auto-Fix detected ${issues.size} syntax issue(s): $issues")
        onAutoFixing()

        val fixPrompt = buildString {
            append("Ditemukan masalah sintaks otomatis berikut pada respons sebelumnya:\n")
            issues.forEachIndexed { i, issue -> append("${i + 1}. $issue\n") }
            append("\nPerbaiki seluruh masalah di atas dan kembalikan jawaban lengkap siap pakai:\n\n")
            append(rawResponse)
        }

        return try {
            val fastFixer = buildModel(FALLBACK_MODEL, ThinkingLevel.LOW, AUTO_FIX_SYSTEM_INSTRUCTION, maxTokens = 4096)
            val secondaryFixer = buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, AUTO_FIX_SYSTEM_INSTRUCTION, maxTokens = 4096)
            val fixed = runWithFallback(fastFixer, secondaryFixer, 18_000L, 25_000L) { model, _ ->
                val buf = StringBuilder()
                model.generateContentStream(fixPrompt).collect { chunk ->
                    val d = chunk.text
                    if (!d.isNullOrEmpty()) {
                        buf.append(d)
                        onDelta(buf.toString())
                    }
                }
                buf.toString()
            }
            if (fixed.isNotBlank()) fixed else rawResponse
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Auto-fix pass failed; returning original output", e)
            rawResponse
        }
    }

    suspend fun fixCodeBlock(fileName: String, code: String, issueHint: String): String {
        val prompt = buildString {
            append("Periksa dan perbaiki seluruh bug, error sintaks, JSON, kurung, atau API yang salah pada file `$fileName` berikut.\n")
            if (issueHint.isNotBlank()) {
                append("Petunjuk error awal:\n$issueHint\n\n")
            }
            append("Kembalikan versi perbaikan lengkap dalam blok ```file:$fileName beserta ringkasan singkat perbaikannya.\n\n")
            append("```file:$fileName\n$code\n```")
        }
        val primary = buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, AUTO_FIX_SYSTEM_INSTRUCTION, maxTokens = 4096)
        val fallback = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, AUTO_FIX_SYSTEM_INSTRUCTION, maxTokens = 4096)
        return runWithFallback(primary, fallback) { model, _ ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString().ifBlank { throw IllegalStateException("EMPTY_RESPONSE") }
        }
    }

    suspend fun generateSingleModeStream(
        mode: EngineMode,
        prompt: String,
        history: List<ChatMessageUi>,
        image: Bitmap?,
        pdfBytes: ByteArray? = null,
        depth: ThinkingDepth,
        focus: TaskFocus,
        activePlugins: List<PluginItem> = emptyList(),
        webSearchEnabled: Boolean = false,
        autoFixCodeEnabled: Boolean = true,
        onAutoFixing: () -> Unit = {},
        onDelta: (accumulatedText: String, usedFallback: Boolean) -> Unit
    ): GenerationOutcome {
        val systemText = when (mode) {
            EngineMode.ASTRA -> astraSystemPrompt(focus, activePlugins)
            EngineMode.OPUS -> opusSystemPrompt(focus, activePlugins)
            EngineMode.FUSION -> fastFusionSystemPrompt(focus, activePlugins)
        }

        val chatHistory = buildHistoryContent(history)
        val userContent = buildUserPromptContent(prompt, image, pdfBytes)

        val primary = if (depth == ThinkingDepth.FAST) {
            buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemText, webSearchEnabled = webSearchEnabled)
        } else {
            buildModel(PRIMARY_MODEL, depth.toPrimaryLevel(), systemText, webSearchEnabled = webSearchEnabled)
        }
        val fallback = if (depth == ThinkingDepth.FAST) {
            buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemText, webSearchEnabled = webSearchEnabled)
        } else {
            buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemText, webSearchEnabled = webSearchEnabled)
        }

        val primaryTimeout = when (depth) {
            ThinkingDepth.FAST -> FAST_TIMEOUT_MS
            ThinkingDepth.BALANCED -> PRIMARY_TIMEOUT_MS
            ThinkingDepth.DEEP -> 32_000L
        }

        var usedFallbackFlag = false
        val replyText = runWithFallback(primary, fallback, primaryTimeout, FALLBACK_TIMEOUT_MS) { model, isFallback ->
            usedFallbackFlag = isFallback && depth != ThinkingDepth.FAST
            val accumulated = StringBuilder()
            val chat = model.startChat(history = chatHistory)
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onDelta(accumulated.toString(), usedFallbackFlag)
                }
            }
            accumulated.toString()
        }

        if (replyText.isBlank()) {
            throw IllegalStateException("EMPTY_RESPONSE")
        }

        val finalText = maybeAutoFixOutput(
            rawResponse = replyText,
            autoFixEnabled = autoFixCodeEnabled,
            onAutoFixing = onAutoFixing,
            onDelta = { fixedPartial -> onDelta(fixedPartial, usedFallbackFlag) }
        )

        return GenerationOutcome(
            text = finalText,
            usedFallback = usedFallbackFlag
        )
    }

    suspend fun generateFusionStream(
        prompt: String,
        history: List<ChatMessageUi>,
        image: Bitmap?,
        pdfBytes: ByteArray? = null,
        depth: ThinkingDepth,
        focus: TaskFocus,
        activePlugins: List<PluginItem> = emptyList(),
        webSearchEnabled: Boolean = false,
        autoFixCodeEnabled: Boolean = true,
        onEvent: (FusionStreamEvent) -> Unit
    ): GenerationOutcome = coroutineScope {
        // FAST and BALANCED modes stream directly in a single pass for snappy speed.
        // DEEP mode runs the full 3-stage parallel Astra+Opus -> Cross-Audit -> Synthesis pipeline.
        if (depth != ThinkingDepth.DEEP) {
            onEvent(FusionStreamEvent.SynthesisStarted)
            val outcome = generateSingleModeStream(
                mode = EngineMode.FUSION,
                prompt = prompt,
                history = history,
                image = image,
                pdfBytes = pdfBytes,
                depth = depth,
                focus = focus,
                activePlugins = activePlugins,
                webSearchEnabled = webSearchEnabled,
                autoFixCodeEnabled = autoFixCodeEnabled,
                onAutoFixing = { onEvent(FusionStreamEvent.AutoFixingStarted) },
                onDelta = { text, fb -> onEvent(FusionStreamEvent.Delta(text, fb)) }
            )
            onEvent(FusionStreamEvent.Completed(outcome))
            return@coroutineScope outcome
        }

        val chatHistory = buildHistoryContent(history)
        val userContent = buildUserPromptContent(prompt, image, pdfBytes)

        val astraDraftPrimary = buildModel(PRIMARY_MODEL, ThinkingLevel.MEDIUM, astraDraftInstruction(focus), maxTokens = 4096)
        val astraDraftFallback = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, astraDraftInstruction(focus), maxTokens = 2048)

        val opusDraftPrimary = buildModel(PRIMARY_MODEL, ThinkingLevel.MEDIUM, opusDraftInstruction(focus), maxTokens = 4096)
        val opusDraftFallback = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, opusDraftInstruction(focus), maxTokens = 2048)

        var anyFallback = false

        val astraDeferred = async {
            val res = runWithFallback(astraDraftPrimary, astraDraftFallback) { model, isFallback ->
                val buffer = StringBuilder()
                val chat = model.startChat(history = chatHistory.takeLast(8))
                chat.sendMessageStream(userContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString().trim() to isFallback
            }
            onEvent(FusionStreamEvent.AstraCompleted(res.first))
            res
        }

        val opusDeferred = async {
            val res = runWithFallback(opusDraftPrimary, opusDraftFallback) { model, isFallback ->
                val buffer = StringBuilder()
                val chat = model.startChat(history = chatHistory.takeLast(8))
                chat.sendMessageStream(userContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString().trim() to isFallback
            }
            onEvent(FusionStreamEvent.OpusCompleted(res.first))
            res
        }

        val (astraDraft, astraFallback) = astraDeferred.await()
        val (opusDraft, opusFallback) = opusDeferred.await()
        if (astraFallback || opusFallback) anyFallback = true

        onEvent(FusionStreamEvent.CrossAuditStarted)
        val auditPrimary = buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, crossAuditInstruction(focus), maxTokens = 2048)
        val auditFallback = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, crossAuditInstruction(focus), maxTokens = 1024)

        val auditPromptText = buildString {
            append("Pertanyaan Pengguna:\n")
            append(prompt.ifBlank { "Analisis lampiran ini secara mendalam dan jelas." })
            append("\n\n---\n### Draf Internal Astra\n")
            append(astraDraft.ifBlank { "(tidak tersedia)" })
            append("\n\n---\n### Draf Internal Opus\n")
            append(opusDraft.ifBlank { "(tidak tersedia)" })
            append("\n\n---\nLakukan audit silang ketat terhadap kedua draf di atas.")
        }

        val auditRes = runWithFallback(auditPrimary, auditFallback) { model, isFallback ->
            val buffer = StringBuilder()
            model.generateContentStream(buildUserPromptContent(auditPromptText, image)).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().trim() to isFallback
        }
        if (auditRes.second) anyFallback = true
        onEvent(FusionStreamEvent.CrossAuditCompleted(auditRes.first))
        val auditDraft = auditRes.first

        onEvent(FusionStreamEvent.SynthesisStarted)

        val synthesisText = fusionSynthesisInstruction(focus, activePlugins)
        val synthesisPrimary = buildModel(PRIMARY_MODEL, ThinkingLevel.HIGH, synthesisText, webSearchEnabled = webSearchEnabled)
        val synthesisFallback = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, synthesisText, webSearchEnabled = webSearchEnabled)

        val synthesisPromptText = buildString {
            append("Pertanyaan Pengguna:\n")
            append(prompt.ifBlank { "Analisis lampiran ini secara mendalam dan jelas." })
            append("\n\n---\n### Perspektif Internal Astra\n")
            append(astraDraft.ifBlank { "(tidak tersedia)" })
            append("\n\n---\n### Perspektif Internal Opus\n")
            append(opusDraft.ifBlank { "(tidak tersedia)" })
            if (auditDraft.isNotBlank()) {
                append("\n\n---\n### Hasil Audit Silang & Koreksi Wajib\n")
                append(auditDraft)
            }
            append("\n\n---\nSekarang tulis satu jawaban final terpadu dengan kecerdasan, ketelitian, dan kejelasan tertinggi.")
        }

        val synthesisContent = buildUserPromptContent(synthesisPromptText, image, pdfBytes)

        var synthesisFallbackUsed = false
        val finalAnswerRaw = runWithFallback(
            primary = synthesisPrimary,
            fallback = synthesisFallback,
            primaryTimeoutMs = 32_000L,
            fallbackTimeoutMs = FALLBACK_TIMEOUT_MS
        ) { model, isFallback ->
            synthesisFallbackUsed = isFallback
            val accumulated = StringBuilder()
            val chat = model.startChat(history = chatHistory)
            chat.sendMessageStream(synthesisContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onEvent(FusionStreamEvent.Delta(accumulated.toString(), isFallback || anyFallback))
                }
            }
            accumulated.toString()
        }

        if (finalAnswerRaw.isBlank()) {
            throw IllegalStateException("EMPTY_RESPONSE")
        }

        val finalAnswer = maybeAutoFixOutput(
            rawResponse = finalAnswerRaw,
            autoFixEnabled = autoFixCodeEnabled,
            onAutoFixing = { onEvent(FusionStreamEvent.AutoFixingStarted) },
            onDelta = { fixedPartial ->
                onEvent(FusionStreamEvent.Delta(fixedPartial, anyFallback || synthesisFallbackUsed))
            }
        )

        val outcome = GenerationOutcome(
            text = finalAnswer,
            astraThought = astraDraft,
            opusThought = opusDraft,
            auditThought = auditDraft,
            usedFallback = anyFallback || synthesisFallbackUsed
        )
        onEvent(FusionStreamEvent.Completed(outcome))
        outcome
    }

    suspend fun generateOrEditImage(
        prompt: String,
        inputBitmap: Bitmap?,
        aspectOption: ImageAspectOption
    ): Bitmap {
        val aspect = when (aspectOption) {
            ImageAspectOption.SQUARE -> AspectRatio.SQUARE_1x1
            ImageAspectOption.LANDSCAPE -> AspectRatio.LANDSCAPE_16x9
            ImageAspectOption.PORTRAIT -> AspectRatio.PORTRAIT_9x16
            ImageAspectOption.CLASSIC -> AspectRatio.LANDSCAPE_4x3
            ImageAspectOption.TALL -> AspectRatio.PORTRAIT_3x4
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(aspect)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )

        val response = withTimeout(IMAGE_TIMEOUT_MS) {
            if (inputBitmap != null) {
                imageModel.generateContent(
                    content {
                        image(inputBitmap)
                        text(prompt)
                    }
                )
            } else {
                imageModel.generateContent(prompt)
            }
        }

        return response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()?.image
            ?: throw IllegalStateException("Model tidak mengembalikan gambar.")
    }

    suspend fun runToolStream(
        systemPrompt: String,
        userPrompt: String,
        onDelta: (String) -> Unit
    ): String {
        val fullSystem = "$systemPrompt\n\n$CORE_EXCELLENCE_STANDARDS"
        val primary = buildModel(FALLBACK_MODEL, ThinkingLevel.LOW, fullSystem)
        val fallback = buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, fullSystem)
        val result = runWithFallback(primary, fallback) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (result.isBlank()) throw IllegalStateException("EMPTY_RESPONSE")
        return result
    }

    suspend fun generateQuiz(topic: String, questionCount: Int = 5): QuizSet {
        val quizSchema = Schema.obj(
            properties = mapOf(
                "title" to Schema.string(description = "Judul singkat kuis"),
                "questions" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "question" to Schema.string(description = "Pertanyaan pilihan ganda yang jelas"),
                            "options" to Schema.array(
                                items = Schema.string(),
                                description = "Tepat 4 pilihan jawaban singkat"
                            ),
                            "correctIndex" to Schema.integer(description = "Indeks jawaban benar (0 sampai 3)"),
                            "explanation" to Schema.string(description = "Penjelasan singkat mengapa jawaban itu benar")
                        )
                    ),
                    description = "Daftar soal kuis pilihan ganda"
                )
            )
        )

        fun quizConfig(level: ThinkingLevel) = generationConfig {
            responseMimeType = "application/json"
            responseSchema = quizSchema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }

        val quizSystem = "Kamu pembuat kuis edukatif akurat dalam Bahasa Indonesia. Semua pertanyaan dan penjelasan harus faktual, jelas, tanpa jebakan ambigu."
        val primaryQuiz = Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = quizConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(quizSystem) }
        )
        val fallbackQuiz = Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = quizConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(quizSystem) }
        )

        val jsonText = runWithFallback(primaryQuiz, fallbackQuiz) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(
                "Buatkan kuis pilihan ganda sebanyak $questionCount soal tentang: $topic"
            ).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) throw IllegalStateException("EMPTY_RESPONSE")
        val root = JSONObject(jsonText)
        val title = root.optString("title", "Kuis: $topic")
        val arr = root.getJSONArray("questions")
        val questions = (0 until arr.length()).map { i ->
            val item = arr.getJSONObject(i)
            val optsArr = item.getJSONArray("options")
            val opts = (0 until optsArr.length()).map { j -> optsArr.getString(j) }
            QuizQuestion(
                question = item.getString("question"),
                options = opts,
                correctIndex = item.optInt("correctIndex", 0).coerceIn(0, (opts.size - 1).coerceAtLeast(0)),
                explanation = item.optString("explanation", "")
            )
        }
        return QuizSet(title = title, questions = questions)
    }

    suspend fun suggestTitle(firstPrompt: String): String? {
        return try {
            withTimeout(8_000L) {
                val response = titleFallbackModel.generateContent(firstPrompt.take(300))
                response.text
                    ?.replace("\"", "")
                    ?.replace("*", "")
                    ?.replace("\n", " ")
                    ?.trim()
                    ?.trimEnd('.')
                    ?.take(48)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Title suggestion failed; keeping default snippet", e)
            null
        }
    }
}
