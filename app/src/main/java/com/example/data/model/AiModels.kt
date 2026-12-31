package com.example.data.model

import androidx.compose.runtime.Immutable

enum class EngineMode(val id: String) {
    FUSION("fusion"),
    ASTRA("astra"),
    OPUS("opus");

    companion object {
        fun fromId(id: String?): EngineMode =
            entries.firstOrNull { it.id == id } ?: FUSION
    }
}

enum class ThinkingDepth(val id: String) {
    FAST("fast"),
    BALANCED("balanced"),
    DEEP("deep");

    companion object {
        fun fromId(id: String?): ThinkingDepth =
            entries.firstOrNull { it.id == id } ?: FAST
    }
}

enum class TaskFocus(val id: String) {
    AUTO("auto"),
    CODING("coding"),
    MATH_LOGIC("math_logic"),
    STRATEGY("strategy"),
    CREATIVE("creative");

    companion object {
        fun fromId(id: String?): TaskFocus =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class ThemePreference(val id: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromId(id: String?): ThemePreference =
            entries.firstOrNull { it.id == id } ?: DARK
    }
}

@Immutable
data class AppPreferences(
    val defaultMode: EngineMode = EngineMode.FUSION,
    val thinkingDepth: ThinkingDepth = ThinkingDepth.FAST,
    val taskFocus: TaskFocus = TaskFocus.AUTO,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val showReasoningByDefault: Boolean = false,
    val webSearchEnabled: Boolean = false,
    val autoFixCodeEnabled: Boolean = true,
    val offlineModeOnly: Boolean = false
)

@Immutable
data class StarterPrompt(
    val id: String,
    val title: String,
    val subtitle: String,
    val prompt: String,
    val suggestedMode: EngineMode
)

@Immutable
data class ChatMessageUi(
    val id: Long,
    val conversationId: Long,
    val isUser: Boolean,
    val content: String,
    val mode: EngineMode,
    val astraThought: String = "",
    val opusThought: String = "",
    val auditThought: String = "",
    val imageUri: String? = null,
    val attachmentName: String? = null,
    val durationMs: Long = 0L,
    val timestamp: Long,
    val isStreaming: Boolean = false,
    val activeStage: FusionStage = FusionStage.IDLE,
    val usedFallbackModel: Boolean = false,
    val errorMessage: String? = null
)

enum class FusionStage {
    IDLE,
    THINKING_SINGLE,
    PARALLEL_ANALYSIS,
    CROSS_AUDIT,
    AUTO_FIXING,
    SYNTHESIZING,
    DONE
}

@Immutable
data class ConversationSummary(
    val id: Long,
    val title: String,
    val lastMode: EngineMode,
    val updatedAt: Long,
    val preview: String
)

val DEFAULT_STARTER_PROMPTS = listOf(
    StarterPrompt(
        id = "mc_bedrock",
        title = "Add-on Minecraft Bedrock",
        subtitle = "Buat manifest.json, Script API & .mcfunction siap pakai",
        prompt = "Buatkan add-on Minecraft Bedrock lengkap dengan manifest.json (UUID v4 valid), Behavior Pack, dan contoh Script API @minecraft/server untuk pedang petir otomatis. Berikan setiap file dalam format siap unduh dan cek semua error sintaksnya.",
        suggestedMode = EngineMode.ASTRA
    ),
    StarterPrompt(
        id = "mc_java",
        title = "Plugin Minecraft Java (Paper)",
        subtitle = "Java 21, plugin.yml, command & listener lengkap",
        prompt = "Buatkan plugin Minecraft Java untuk Paper/Spigot lengkap dengan Main class Java, command /heal dengan cooldown, dan plugin.yml. Berikan setiap file siap unduh dan bebas error.",
        suggestedMode = EngineMode.ASTRA
    ),
    StarterPrompt(
        id = "copy_text",
        title = "Teks Siap Salin Instan",
        subtitle = "Bio, caption, email, atau prompt dalam kartu salin khusus",
        prompt = "Buatkan saya 1 bio Instagram yang keren dan elegan untuk developer game & AI, taruh di kotak teks siap salin.",
        suggestedMode = EngineMode.OPUS
    ),
    StarterPrompt(
        id = "biz_strategy",
        title = "Strategi Produk & Ide Game",
        subtitle = "Analisis tajam, mekanik inti & rencana eksekusi",
        prompt = "Rancang konsep server Minecraft survival RPG modern yang ramai pemain Indonesia, termasuk sistem ekonomi, fitur unik, monetisasi adil, dan roadmap peluncuran 30 hari.",
        suggestedMode = EngineMode.FUSION
    )
)

enum class AppTab {
    CHAT,
    IMAGE_STUDIO,
    PLUGINS,
    TOOLS
}

enum class ImageAspectOption(val id: String, val label: String) {
    SQUARE("1:1", "1:1"),
    LANDSCAPE("16:9", "16:9"),
    PORTRAIT("9:16", "9:16"),
    CLASSIC("4:3", "4:3"),
    TALL("3:4", "3:4")
}

@Immutable
data class GeneratedImageUi(
    val id: Long,
    val prompt: String,
    val aspectRatio: String,
    val filePath: String,
    val timestamp: Long
)

@Immutable
data class DocumentAttachment(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long = 0L,
    val isPdf: Boolean = false,
    val isImage: Boolean = false,
    val isArchive: Boolean = false,
    val textContent: String = "",
    val archiveEntriesCount: Int = 0
)

@Immutable
data class PluginItem(
    val id: Long,
    val name: String,
    val description: String,
    val category: String,
    val instruction: String,
    val isEnabled: Boolean,
    val isBuiltIn: Boolean
)

enum class ToolType(val id: String) {
    MOD_CONVERTER("mod_converter"),
    MC_BEDROCK("mc_bedrock"),
    MC_JAVA("mc_java"),
    SUMMARIZE("summarize"),
    TRANSLATE("translate"),
    CODE("code"),
    COMPARE("compare"),
    WRITER("writer"),
    QUIZ("quiz"),
    BRAINSTORM("brainstorm"),
    DOC_QA("doc_qa")
}

@Immutable
data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

@Immutable
data class QuizSet(
    val title: String,
    val questions: List<QuizQuestion>
)
