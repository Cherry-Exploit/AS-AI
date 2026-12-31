package com.example.data.ai

import com.example.data.model.ToolType
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.math.pow

/**
 * Real deterministic on-device utility engine used when the device is offline
 * or when the user enables Offline Local Mode.
 * Always transparently identifies itself as Mode Offline (Lokal) — never pretends
 * to be a cloud LLM.
 */
object OfflineUtilityEngine {

    private val STOP_WORDS = setOf(
        "yang", "dan", "di", "ke", "dari", "untuk", "pada", "dengan", "ini", "itu",
        "adalah", "akan", "bisa", "juga", "atau", "tidak", "ada", "dalam", "oleh",
        "sebagai", "karena", "lebih", "saat", "jika", "kami", "kita", "saya", "aku",
        "the", "and", "is", "are", "was", "were", "in", "on", "at", "to", "for", "of",
        "with", "a", "an", "that", "this", "it", "as", "be", "or", "by"
    )

    private const val OFFLINE_BANNER =
        "> **Mode Offline (Lokal)** — Berjalan 100% di perangkat tanpa internet. Untuk penalaran mendalam cloud AI, Gambar AI, atau Pencarian Web, aktifkan koneksi internet."

    fun handleOfflineChat(prompt: String, attachmentSummary: String = ""): String {
        val raw = prompt.trim()
        val lower = raw.lowercase(Locale.ROOT)

        return when {
            // JSON repair / validation request
            (raw.contains('{') || raw.contains('[')) &&
                (lower.contains("json") || lower.contains("fix") || lower.contains("perbaiki") ||
                    lower.contains("error") || lower.contains("format") || lower.contains("cek")) -> {
                buildJsonFixResponse(raw)
            }

            // UUID generator
            lower.contains("uuid") -> {
                val count = Regex("\\b(\\d{1,2})\\b").find(lower)?.groupValues?.get(1)?.toIntOrNull()
                    ?.coerceIn(1, 20) ?: 4
                generateUuidsMarkdown(count)
            }

            // Minecraft Bedrock starter addon (.mcaddon auto-bundle!)
            (lower.contains("bedrock") || lower.contains("mcaddon") || lower.contains("mcpack") ||
                lower.contains("behavior pack") || lower.contains("add-on") || lower.contains("addon")) &&
                (lower.contains("buat") || lower.contains("bikin") || lower.contains("create") || lower.contains("generate") || lower.contains("mod")) -> {
                buildBedrockAddonMarkdown(raw)
            }

            // Minecraft Java starter plugin / datapack
            (lower.contains("java") || lower.contains("paper") || lower.contains("spigot") ||
                lower.contains("datapack") || lower.contains("plugin.yml")) &&
                (lower.contains("buat") || lower.contains("bikin") || lower.contains("create") || lower.contains("generate") || lower.contains("mod") || lower.contains("plugin")) -> {
                buildJavaStarterMarkdown(raw, if (lower.contains("datapack")) "Datapack" else "Paper Plugin")
            }

            // Math expression calculation
            tryEvaluateMath(raw) != null -> {
                val mathResult = tryEvaluateMath(raw)!!
                buildString {
                    append("$OFFLINE_BANNER\n\n")
                    append("## Hasil Hitung Lokal\n")
                    append("```\n$mathResult\n```\n")
                    append("```salin\n$mathResult\n```")
                }
            }

            // Summarize attached document or long text
            lower.contains("ringkas") || lower.contains("summary") || lower.contains("rangkum") -> {
                val target = if (attachmentSummary.isNotBlank()) attachmentSummary else raw
                "$OFFLINE_BANNER\n\n${summarizeLocally(target, "Poin Penting")}"
            }

            // Attached file / archive inspection
            attachmentSummary.isNotBlank() -> {
                buildString {
                    append("$OFFLINE_BANNER\n\n")
                    append("## Analisis Cepat File (Offline)\n")
                    append(attachmentSummary.take(4000))
                    val issues = FileInspector.detectQuickSyntaxIssues(attachmentSummary)
                    if (issues.isNotEmpty()) {
                        append("\n\n### Deteksi Potensi Error Sintaks\n")
                        issues.forEach { append("- $it\n") }
                    }
                }
            }

            // General offline help
            else -> buildOfflineCapabilityGuide(raw)
        }
    }

    fun handleOfflineTool(tool: ToolType, option: String, input: String): String {
        val text = input.trim()
        return when (tool) {
            ToolType.MC_BEDROCK -> buildBedrockAddonMarkdown(text)
            ToolType.MC_JAVA -> buildJavaStarterMarkdown(text, option)
            ToolType.SUMMARIZE -> "$OFFLINE_BANNER\n\n${summarizeLocally(text, option)}"
            ToolType.CODE -> {
                if (text.contains('{') || text.contains('[')) {
                    buildJsonFixResponse(text)
                } else {
                    "$OFFLINE_BANNER\n\n${buildCodeStarterLocally(text, option)}"
                }
            }
            ToolType.WRITER -> buildString {
                append("$OFFLINE_BANNER\n\n")
                append("## Kerangka Cepat: $option\n\n")
                append("```salin\n")
                append("Topik: ${text.take(120)}\n\n")
                append("Pembuka:\nHalo, saya ingin menyampaikan poin utama terkait ${text.take(80)}.\n\n")
                append("Isi Utama:\n- Poin 1: [Latar belakang / tujuan singkat]\n- Poin 2: [Detail penting atau permintaan]\n- Poin 3: [Langkah berikutnya yang jelas]\n\n")
                append("Penutup:\nTerima kasih atas waktunya.\n")
                append("```")
            }
            ToolType.BRAINSTORM -> buildString {
                append("$OFFLINE_BANNER\n\n")
                append("## Kerangka Strategi Lokal ($option)\n\n")
                append("**Fokus:** ${text.take(140)}\n\n")
                append("1. **Validasi Masalah** — Tentukan target pengguna utama dan 1 masalah paling mendesak.\n")
                append("2. **Versi MVP (Hari 1–30)** — Rilis fitur inti paling sederhana untuk uji respon nyata.\n")
                append("3. **Iterasi & Metrik (Hari 31–60)** — Catat retensi, error utama, dan fitur yang paling dipakai.\n")
                append("4. **Skala & Diferensiasi (Hari 61–90)** — Perkuat keunggulan unik sebelum promosi besar.\n")
            }
            else -> buildOfflineCapabilityGuide(text)
        }
    }

    fun buildBedrockAddonMarkdown(requestText: String): String {
        val cleanName = requestText
            .replace(Regex("(?i)(buat|bikin|buatkan|add-on|addon|mod|minecraft|bedrock|mcaddon|lengkap|dengan|saya|aku|tolong)"), " ")
            .replace(Regex("[^a-zA-Z0-9 ]"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }
            .take(3)
            .joinToString(" ")
            .ifBlank { "Custom AstraPack" }
        val ns = cleanName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "custom_pack" }
        val itemId = "${ns}_item"

        val bpHeaderUuid = UUID.randomUUID().toString()
        val bpDataUuid = UUID.randomUUID().toString()
        val bpScriptUuid = UUID.randomUUID().toString()
        val rpHeaderUuid = UUID.randomUUID().toString()
        val rpResUuid = UUID.randomUUID().toString()

        val bpManifest = """
{
  "format_version": 2,
  "header": {
    "name": "$cleanName BP",
    "description": "Behavior Pack untuk $cleanName (dibuat offline di AstraOpus)",
    "uuid": "$bpHeaderUuid",
    "version": [1, 0, 0],
    "min_engine_version": [1, 21, 0]
  },
  "modules": [
    {
      "type": "data",
      "uuid": "$bpDataUuid",
      "version": [1, 0, 0]
    },
    {
      "type": "script",
      "language": "javascript",
      "entry": "scripts/main.js",
      "uuid": "$bpScriptUuid",
      "version": [1, 0, 0]
    }
  ],
  "dependencies": [
    {
      "uuid": "$rpHeaderUuid",
      "version": [1, 0, 0]
    },
    {
      "module_name": "@minecraft/server",
      "version": "1.14.0"
    }
  ]
}
        """.trimIndent()

        val rpManifest = """
{
  "format_version": 2,
  "header": {
    "name": "$cleanName RP",
    "description": "Resource Pack untuk $cleanName (dibuat offline di AstraOpus)",
    "uuid": "$rpHeaderUuid",
    "version": [1, 0, 0],
    "min_engine_version": [1, 21, 0]
  },
  "modules": [
    {
      "type": "resources",
      "uuid": "$rpResUuid",
      "version": [1, 0, 0]
    }
  ]
}
        """.trimIndent()

        val mainJs = """
import { world } from "@minecraft/server";

world.afterEvents.itemUse.subscribe((event) => {
  const { source, itemStack } = event;
  if (itemStack?.typeId === "astra:$itemId") {
    source.sendMessage("§b[$cleanName] §fItem berhasil diaktifkan!");
    source.runCommandAsync("effect @s speed 5 1 true");
  }
});
        """.trimIndent()

        val itemJson = """
{
  "format_version": "1.21.0",
  "minecraft:item": {
    "description": {
      "identifier": "astra:$itemId",
      "menu_category": {
        "category": "equipment"
      }
    },
    "components": {
      "minecraft:max_stack_size": 1,
      "minecraft:hand_equipped": true,
      "minecraft:icon": "$itemId",
      "minecraft:display_name": {
        "value": "$cleanName"
      }
    }
  }
}
        """.trimIndent()

        val recipeJson = """
{
  "format_version": "1.20.10",
  "minecraft:recipe_shaped": {
    "description": {
      "identifier": "astra:${itemId}_recipe"
    },
    "tags": ["crafting_table"],
    "pattern": [
      " D ",
      " D ",
      " S "
    ],
    "key": {
      "D": { "item": "minecraft:diamond" },
      "S": { "item": "minecraft:stick" }
    },
    "result": {
      "item": "astra:$itemId"
    }
  }
}
        """.trimIndent()

        val langText = "item.astra:$itemId.name=$cleanName\n"
        val itemTexture = """
{
  "resource_pack_name": "$ns",
  "texture_name": "atlas.items",
  "texture_data": {
    "$itemId": {
      "textures": "textures/items/$itemId"
    }
  }
}
        """.trimIndent()

        return buildString {
            append("$OFFLINE_BANNER\n\n")
            append("## Starter Add-on Bedrock: $cleanName\n")
            append("Seluruh file Behavior Pack & Resource Pack **sudah otomatis digabung menjadi 1 file `.mcaddon`** di kartu atas lengkap dengan UUID v4 valid dan saling terhubung. Tambahkan file tekstur PNG (`resource_pack/textures/items/$itemId.png`) bila ingin ikon kustom.\n\n")
            append("```file:behavior_pack/manifest.json\n$bpManifest\n```\n\n")
            append("```file:behavior_pack/scripts/main.js\n$mainJs\n```\n\n")
            append("```file:behavior_pack/items/$itemId.json\n$itemJson\n```\n\n")
            append("```file:behavior_pack/recipes/${itemId}_recipe.json\n$recipeJson\n```\n\n")
            append("```file:resource_pack/manifest.json\n$rpManifest\n```\n\n")
            append("```file:resource_pack/textures/item_texture.json\n$itemTexture\n```\n\n")
            append("```file:resource_pack/texts/en_US.lang\n$langText\n```")
        }
    }

    fun buildJavaStarterMarkdown(requestText: String, option: String): String {
        val ns = requestText
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(18)
            .ifBlank { "astra_pack" }

        return if (option.contains("Datapack", ignoreCase = true)) {
            val packMcmeta = """
{
  "pack": {
    "pack_format": 48,
    "description": "Datapack Java 1.21.1 dibuat offline di AstraOpus"
  }
}
            """.trimIndent()
            val loadTag = """{"values":["$ns:load"]}"""
            val tickTag = """{"values":["$ns:tick"]}"""
            val loadFn = "tellraw @a {\"text\":\"[$ns] Datapack aktif!\",\"color\":\"aqua\"}"
            val tickFn = "# Logika tiap tick (20x/detik)"

            buildString {
                append("$OFFLINE_BANNER\n\n")
                append("## Starter Datapack Java 1.21.1+: `$ns`\n")
                append("Folder otomatis menggunakan standar tunggal 1.21+ (`function/`). Simpan sebagai `.zip` langsung dari kartu di atas.\n\n")
                append("```file:pack.mcmeta\n$packMcmeta\n```\n\n")
                append("```file:data/minecraft/tags/function/load.json\n$loadTag\n```\n\n")
                append("```file:data/minecraft/tags/function/tick.json\n$tickTag\n```\n\n")
                append("```file:data/$ns/function/load.mcfunction\n$loadFn\n```\n\n")
                append("```file:data/$ns/function/tick.mcfunction\n$tickFn\n```")
            }
        } else {
            val pluginName = ns.split('_').joinToString("") { part ->
                part.replaceFirstChar { it.uppercase(Locale.ROOT) }
            }.ifBlank { "AstraPlugin" }
            val pluginYml = """
name: $pluginName
version: 1.0.0
main: com.astra.$ns.$pluginName
api-version: '1.21'
commands:
  info:
    description: Menampilkan info plugin
            """.trimIndent()
            val mainJava = """
package com.astra.$ns;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public class $pluginName extends JavaPlugin {
    @Override
    public void onEnable() {
        getLogger().info("$pluginName aktif!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("info")) {
            sender.sendMessage("§b[$pluginName] §fBerjalan normal di server Paper 1.21!");
            return true;
        }
        return false;
    }
}
            """.trimIndent()
            val pomXml = """
<project>
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.astra</groupId>
  <artifactId>$ns</artifactId>
  <version>1.0.0</version>
  <properties>
    <maven.compiler.source>21</maven.compiler.source>
    <maven.compiler.target>21</maven.compiler.target>
  </properties>
  <repositories>
    <repository>
      <id>papermc</id>
      <url>https://repo.papermc.io/repository/maven-public/</url>
    </repository>
  </repositories>
  <dependencies>
    <dependency>
      <groupId>io.papermc.paper</groupId>
      <artifactId>paper-api</artifactId>
      <version>1.21.1-R0.1-SNAPSHOT</version>
      <scope>provided</scope>
    </dependency>
  </dependencies>
</project>
            """.trimIndent()

            buildString {
                append("$OFFLINE_BANNER\n\n")
                append("## Starter Paper Plugin Java 21: `$pluginName`\n")
                append("```file:src/main/resources/plugin.yml\n$pluginYml\n```\n\n")
                append("```file:src/main/java/com/astra/$ns/$pluginName.java\n$mainJava\n```\n\n")
                append("```file:pom.xml\n$pomXml\n```")
            }
        }
    }

    fun summarizeLocally(text: String, style: String): String {
        val cleaned = text.replace(Regex("\\s+"), " ").trim()
        if (cleaned.length < 60) {
            return "### Ringkasan Cepat ($style)\n- $cleaned"
        }
        val sentences = cleaned.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 20 }
        if (sentences.size <= 3) {
            return "### Ringkasan Cepat ($style)\n" + sentences.joinToString("\n") { "- $it" }
        }

        val freq = HashMap<String, Int>()
        val words = cleaned.lowercase(Locale.ROOT).split(Regex("[^a-zA-Z0-9]+"))
        for (w in words) {
            if (w.length >= 4 && w !in STOP_WORDS) {
                freq[w] = (freq[w] ?: 0) + 1
            }
        }
        val scored = sentences.mapIndexed { idx, s ->
            val sWords = s.lowercase(Locale.ROOT).split(Regex("[^a-zA-Z0-9]+"))
                .filter { it.length >= 4 && it !in STOP_WORDS }
            val wordScore = if (sWords.isEmpty()) 0.0 else sWords.sumOf { freq[it] ?: 0 }.toDouble() / sWords.size
            val positionBonus = if (idx == 0) 2.5 else if (idx == sentences.lastIndex) 1.0 else 0.0
            Triple(idx, s, wordScore + positionBonus)
        }
        val pickCount = when {
            style.contains("Eksekutif", ignoreCase = true) -> 3
            else -> minOf(5, maxOf(3, sentences.size / 3))
        }
        val selected = scored.sortedByDescending { it.third }
            .take(pickCount)
            .sortedBy { it.first }
            .map { it.second }

        return buildString {
            append("### Ringkasan Ekstraktif Offline ($style)\n")
            selected.forEach { append("- $it\n") }
        }
    }

    fun buildJsonFixResponse(rawInput: String): String {
        val startIdx = listOf(rawInput.indexOf('{'), rawInput.indexOf('[')).filter { it >= 0 }.minOrNull() ?: -1
        val candidate = if (startIdx >= 0) rawInput.substring(startIdx) else rawInput

        // Deterministic cleanup: strip // comments, remove trailing commas, trim trailing junk after last brace/bracket
        var fixed = candidate
            .replace(Regex("(?m)^\\s*//.*$"), "")
            .replace(Regex(",\\s*([}\\]])"), "$1")
            .trim()

        val lastBrace = maxOf(fixed.lastIndexOf('}'), fixed.lastIndexOf(']'))
        if (lastBrace >= 0 && lastBrace < fixed.lastIndex) {
            fixed = fixed.substring(0, lastBrace + 1)
        }

        // Auto-close missing braces/brackets
        val openBraces = fixed.count { it == '{' } - fixed.count { it == '}' }
        val openBrackets = fixed.count { it == '[' } - fixed.count { it == ']' }
        if (openBrackets > 0) fixed += "]".repeat(openBrackets)
        if (openBraces > 0) fixed += "}".repeat(openBraces)

        val formatted = runCatching {
            if (fixed.startsWith("[")) JSONArray(fixed).toString(2)
            else JSONObject(fixed).toString(2)
        }

        return buildString {
            append("$OFFLINE_BANNER\n\n")
            formatted.onSuccess { pretty ->
                append("## JSON Berhasil Diperbaiki & Diformat (Valid!)\n")
                append("```file:fixed.json\n$pretty\n```")
            }.onFailure { err ->
                append("## Deteksi Error JSON (Lokal)\n")
                append("Pesan error: `${err.localizedMessage ?: "sintaks tidak valid"}`\n\n")
                append("Versi hasil pembersihan awal:\n```json\n$fixed\n```")
            }
        }
    }

    private fun buildCodeStarterLocally(input: String, mode: String): String {
        val lower = input.lowercase(Locale.ROOT)
        return when {
            "python" in lower || ".py" in lower -> """
## Template Python ($mode)
```file:main.py
def main():
    print("Halo dari AstraOpus Offline!")

if __name__ == "__main__":
    main()
```
            """.trimIndent()
            "kotlin" in lower || ".kt" in lower -> """
## Template Kotlin ($mode)
```file:Main.kt
fun main() {
    println("Halo dari AstraOpus Offline!")
}
```
            """.trimIndent()
            "html" in lower || "web" in lower -> """
## Template HTML ($mode)
```file:index.html
<!DOCTYPE html>
<html lang="id">
<head>
  <meta charset="UTF-8" />
  <title>AstraOpus Offline</title>
</head>
<body>
  <h1>Halo dari AstraOpus Offline!</h1>
</body>
</html>
```
            """.trimIndent()
            else -> """
## Template JavaScript ($mode)
```file:main.js
export function run() {
  console.log("Halo dari AstraOpus Offline!");
}

run();
```
            """.trimIndent()
        }
    }

    private fun generateUuidsMarkdown(count: Int): String {
        val uuids = (1..count).joinToString("\n") { UUID.randomUUID().toString() }
        return buildString {
            append("$OFFLINE_BANNER\n\n")
            append("## $count UUID v4 Valid (Siap Pakai untuk manifest.json)\n")
            append("```salin\n$uuids\n```")
        }
    }

    private fun buildOfflineCapabilityGuide(query: String): String = buildString {
        append("$OFFLINE_BANNER\n\n")
        append("Pesan diterima offline: _\"${query.take(100)}\"_\n\n")
        append("### Fitur yang 100% Berjalan Offline Sekarang\n")
        append("- **Gabung File / Pack** → Satukan BP + RP `.mcpack`/`.zip` jadi **1 file `.mcaddon`** dengan UUID otomatis terhubung.\n")
        append("- **Ubah Versi Mod (Instan)** → Update `manifest.json`, `min_engine_version`, `pack_format`, `mods.toml`, `plugin.yml`, dan folder datapack 1.21+.\n")
        append("- **Konversi Arsip Instan** → `.zip` ↔ `.7z` ↔ `.tar` ↔ `.tar.gz` ↔ `.jar` ↔ `.mcpack` ↔ `.mcaddon`.\n")
        append("- **Bongkar File & Inspeksi Arsip** (sampai 1 GB di perangkat).\n")
        append("- **Perintah Cepat Offline di Obrolan**:\n")
        append("  - Ketik `buat mod bedrock pedang petir` → langsung buat `.mcaddon` starter!\n")
        append("  - Ketik `buat datapack java` atau `buat plugin paper`\n")
        append("  - Ketik `buat 4 uuid`\n")
        append("  - Ketik `(125 * 4) / 2` untuk hitung cepat\n")
        append("  - Tempel JSON error + kata `fix json` untuk auto-repair lokal\n")
        append("- **Riwayat Chat, Plugin Kustom, dan Baca Suara (TTS lokal)** tetap aktif.\n")
    }

    /**
     * Safe recursive-descent math expression evaluator (supports +, -, *, /, ^, parentheses, decimals).
     * Never uses eval/reflection.
     */
    fun tryEvaluateMath(rawInput: String): String? {
        val cleaned = rawInput
            .replace(Regex("(?i)^(hitung|berapa|calc|math)\\s+"), "")
            .replace("×", "*")
            .replace("÷", "/")
            .replace(",", ".")
            .replace(" ", "")
        if (cleaned.length < 3 || !cleaned.any { it in "+-*/^" } ||
            !cleaned.all { it.isDigit() || it in "+-*/^()." }
        ) {
            return null
        }
        return runCatching {
            val parser = MathParser(cleaned)
            val result = parser.parseExpression()
            if (parser.pos != cleaned.length || result.isNaN() || result.isInfinite()) return null
            if (result == result.toLong().toDouble()) {
                result.toLong().toString()
            } else {
                String.format(Locale.US, "%.6f", result).trimEnd('0').trimEnd('.')
            }
        }.getOrNull()
    }

    private class MathParser(private val s: String) {
        var pos = 0

        fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; x *= parseFactor() }
                    '/' -> { pos++; x /= parseFactor() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos < s.length && s[pos] == '+') { pos++; return parseFactor() }
            if (pos < s.length && s[pos] == '-') { pos++; return -parseFactor() }
            var x = if (pos < s.length && s[pos] == '(') {
                pos++
                val inner = parseExpression()
                if (pos < s.length && s[pos] == ')') pos++
                inner
            } else {
                val start = pos
                while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
                if (pos == start) throw IllegalArgumentException("Unexpected token")
                s.substring(start, pos).toDouble()
            }
            if (pos < s.length && s[pos] == '^') {
                pos++
                x = x.pow(parseFactor())
            }
            return x
        }
    }
}
