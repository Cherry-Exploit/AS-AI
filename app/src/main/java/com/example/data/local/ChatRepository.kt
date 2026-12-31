package com.example.data.local

import com.example.data.model.ChatMessageUi
import com.example.data.model.ConversationSummary
import com.example.data.model.EngineMode
import com.example.data.model.FusionStage
import com.example.data.model.GeneratedImageUi
import com.example.data.model.PluginItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ChatRepository(private val chatDao: ChatDao) {

    fun observeConversations(searchQuery: String): Flow<List<ConversationSummary>> {
        val source = if (searchQuery.isBlank()) {
            chatDao.observeConversations()
        } else {
            chatDao.searchConversations(searchQuery.trim())
        }
        return source.map { entities ->
            entities.map { entity ->
                ConversationSummary(
                    id = entity.id,
                    title = entity.title,
                    lastMode = EngineMode.fromId(entity.lastMode),
                    updatedAt = entity.updatedAt,
                    preview = entity.preview
                )
            }
        }
    }

    fun observeMessages(conversationId: Long): Flow<List<ChatMessageUi>> =
        chatDao.observeMessages(conversationId).map { entities ->
            entities.map { it.toUi() }
        }

    fun observeGeneratedImages(): Flow<List<GeneratedImageUi>> =
        chatDao.observeGeneratedImages().map { list ->
            list.map {
                GeneratedImageUi(
                    id = it.id,
                    prompt = it.prompt,
                    aspectRatio = it.aspectRatio,
                    filePath = it.filePath,
                    timestamp = it.timestamp
                )
            }
        }

    fun observePlugins(): Flow<List<PluginItem>> =
        chatDao.observePlugins().map { list -> list.map { it.toUi() } }

    suspend fun getEnabledPluginsOnce(): List<PluginItem> =
        chatDao.getEnabledPluginsOnce().map { it.toUi() }

    suspend fun ensureBuiltInPluginsSeeded() {
        if (chatDao.getPluginCount() > 0) return
        val builtIns = listOf(
            PluginEntity(
                name = "Minecraft Bedrock Dev",
                description = "Add-on, manifest.json UUID v4, Script API @minecraft/server, entity, item, block & .mcfunction.",
                category = "Game • Minecraft",
                instruction = "Kamu spesialis ahli Minecraft Bedrock Edition terbaru. Kuasai format manifest.json (UUID v4 valid dan unik di header & modules), Behavior Pack, Resource Pack, Script API @minecraft/server (JavaScript/TypeScript), JSON UI, Animation Controller, Render Controller, dan command .mcfunction. Selalu pastikan format_version sesuai, bebas error JSON, dan sajikan setiap file menggunakan blok ```file:path/nama.ext.",
                isEnabled = true,
                isBuiltIn = true
            ),
            PluginEntity(
                name = "Minecraft Java Dev",
                description = "Plugin Paper/Spigot/Fabric/Forge (Java 21), plugin.yml, Datapack pack.mcmeta & optimasi server.",
                category = "Game • Minecraft",
                instruction = "Kamu spesialis ahli Minecraft Java Edition. Kuasai Paper/Spigot/Bukkit API (Java 21), Fabric/Forge modding, Datapack (pack.mcmeta, functions, loot tables, recipes, advancements), command modern, dan optimasi TPS/RAM server. Selalu berikan struktur package lengkap, plugin.yml valid, dan bungkus tiap file dengan ```file:path/nama.ext.",
                isEnabled = true,
                isBuiltIn = true
            ),
            PluginEntity(
                name = "Pembuat File & Salin Pro",
                description = "Selalu bungkus file siap unduh & teks siap salin ke dalam kartu tombol khusus.",
                category = "Produktivitas",
                instruction = "Saat pengguna meminta file atau kode siap pakai, WAJIB bungkus setiap file lengkap dengan format ```file:nama_file.ekstensi diikuti isinya. Saat pengguna meminta teks untuk disalin (bio, caption, email, pesan, prompt, dll.), WAJIB bungkus teks bersih yang siap disalin di dalam blok ```salin agar aplikasi menampilkan kartu tombol salin khusus tanpa teks tambahan di dalamnya.",
                isEnabled = true,
                isBuiltIn = true
            ),
            PluginEntity(
                name = "Auto-Fix & Audit Kode",
                description = "Otomatis cek sintaks, kurung, koma JSON, import & bug sebelum mengirim kode final.",
                category = "Rekayasa Kode",
                instruction = "Sebelum menampilkan kode atau file JSON/XML/YAML/MCFUNCTION apa pun, periksa sendiri seluruh kurung kurawal, koma trailing JSON, tanda kutip, tipe data, null-safety, import, serta versi API. Jika menemukan potensi error, langsung perbaiki sendiri hingga kode benar-benar siap jalan tanpa error.",
                isEnabled = true,
                isBuiltIn = true
            ),
            PluginEntity(
                name = "Bongkar File & Arsip",
                description = "Bedah struktur .zip, .mcpack, .mcaddon, .jar, .apk, JSON, script, dan konfigurasi.",
                category = "Analisis File",
                instruction = "Saat pengguna mengunggah arsip (.zip, .mcpack, .mcaddon, .mcworld, .jar, .apk, dll.) atau file kode/config, bongkar strukturnya secara sistematis: jelaskan fungsi setiap folder/file utama, temukan bug/konflik/error, dan berikan versi perbaikan siap pakai bila diperlukan.",
                isEnabled = false,
                isBuiltIn = true
            ),
            PluginEntity(
                name = "Game Dev Universal",
                description = "Unity C#, Godot GDScript, Roblox Luau, Unreal C++, shader, AI NPC & optimasi FPS.",
                category = "Game • Dev",
                instruction = "Kamu senior game developer multi-engine (Unity C#, Godot GDScript, Roblox Luau, Unreal Engine). Berikan arsitektur bersih, optimasi FPS/memori, fisika game akurat, dan contoh skrip lengkap siap pasang.",
                isEnabled = false,
                isBuiltIn = true
            ),
            PluginEntity(
                name = "Penelusur & Riset Web",
                description = "Utamakan verifikasi fakta terkini, perbandingan sumber, dan jawaban akurat berbasis bukti.",
                category = "Riset • Web",
                instruction = "Saat menjawab pertanyaan berita, harga, rilis versi terbaru, atau fakta yang cepat berubah, selalu lakukan penalaran berbasis informasi terbaru yang tersedia dan cantumkan secara jujur bila ada hal yang perlu diverifikasi langsung.",
                isEnabled = false,
                isBuiltIn = true
            )
        )
        chatDao.insertPlugins(builtIns)
    }

    suspend fun togglePlugin(pluginId: Long, enabled: Boolean) {
        chatDao.setPluginEnabled(pluginId, enabled)
    }

    suspend fun createCustomPlugin(
        name: String,
        description: String,
        category: String,
        instruction: String
    ): Long {
        return chatDao.insertPlugin(
            PluginEntity(
                name = name.trim(),
                description = description.trim().ifBlank { "Plugin kustom pengguna" },
                category = category.trim().ifBlank { "Kustom" },
                instruction = instruction.trim(),
                isEnabled = true,
                isBuiltIn = false
            )
        )
    }

    suspend fun updateCustomPlugin(
        pluginId: Long,
        name: String,
        description: String,
        category: String,
        instruction: String,
        isEnabled: Boolean
    ) {
        chatDao.updatePlugin(
            PluginEntity(
                id = pluginId,
                name = name.trim(),
                description = description.trim(),
                category = category.trim().ifBlank { "Kustom" },
                instruction = instruction.trim(),
                isEnabled = isEnabled,
                isBuiltIn = false
            )
        )
    }

    suspend fun deleteCustomPlugin(pluginId: Long) {
        chatDao.deleteCustomPlugin(pluginId)
    }

    suspend fun getMessagesOnce(conversationId: Long): List<ChatMessageUi> =
        chatDao.getMessagesOnce(conversationId).map { it.toUi() }

    suspend fun createConversation(title: String, mode: EngineMode, preview: String): Long {
        val now = System.currentTimeMillis()
        return chatDao.insertConversation(
            ConversationEntity(
                title = title.ifBlank { "Obrolan Baru" },
                lastMode = mode.id,
                preview = preview.take(120),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateTitle(conversationId: Long, title: String) {
        val cleaned = title.trim().replace("\n", " ").take(60)
        if (cleaned.isNotEmpty()) {
            chatDao.updateConversationTitle(conversationId, cleaned)
        }
    }

    suspend fun updateMeta(conversationId: Long, mode: EngineMode, preview: String) {
        chatDao.updateConversationMeta(
            conversationId = conversationId,
            preview = preview.replace("\n", " ").trim().take(120),
            lastMode = mode.id,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun saveMessage(
        conversationId: Long,
        isUser: Boolean,
        content: String,
        mode: EngineMode,
        astraThought: String = "",
        opusThought: String = "",
        auditThought: String = "",
        imageUri: String? = null,
        attachmentName: String? = null,
        durationMs: Long = 0L,
        usedFallbackModel: Boolean = false
    ): Long {
        return chatDao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                isUser = isUser,
                content = content,
                mode = mode.id,
                astraThought = astraThought,
                opusThought = opusThought,
                auditThought = auditThought,
                imageUri = imageUri,
                attachmentName = attachmentName,
                durationMs = durationMs,
                usedFallbackModel = usedFallbackModel,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteMessagesFrom(conversationId: Long, fromMessageId: Long) {
        chatDao.deleteMessagesFrom(conversationId, fromMessageId)
    }

    suspend fun deleteConversation(conversationId: Long) {
        chatDao.deleteConversation(conversationId)
    }

    suspend fun saveGeneratedImage(prompt: String, aspectRatio: String, filePath: String): Long {
        return chatDao.insertGeneratedImage(
            GeneratedImageEntity(
                prompt = prompt,
                aspectRatio = aspectRatio,
                filePath = filePath
            )
        )
    }

    suspend fun deleteGeneratedImage(imageId: Long) {
        chatDao.deleteGeneratedImage(imageId)
    }

    private fun MessageEntity.toUi() = ChatMessageUi(
        id = id,
        conversationId = conversationId,
        isUser = isUser,
        content = content,
        mode = EngineMode.fromId(mode),
        astraThought = astraThought,
        opusThought = opusThought,
        auditThought = auditThought,
        imageUri = imageUri,
        attachmentName = attachmentName,
        durationMs = durationMs,
        timestamp = timestamp,
        isStreaming = false,
        activeStage = FusionStage.DONE,
        usedFallbackModel = usedFallbackModel
    )

    private fun PluginEntity.toUi() = PluginItem(
        id = id,
        name = name,
        description = description,
        category = category,
        instruction = instruction,
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn
    )
}
