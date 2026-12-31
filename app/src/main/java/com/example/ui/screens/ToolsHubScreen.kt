package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.ArchiveFormat
import com.example.data.ai.FileInspector
import com.example.data.ai.MC_BEDROCK_TARGET_VERSIONS
import com.example.data.ai.MC_JAVA_TARGET_VERSIONS
import com.example.data.ai.McPlatform
import com.example.data.ai.VirtualFileEntry
import com.example.data.model.QuizQuestion
import com.example.data.model.QuizSet
import com.example.data.model.ToolType
import com.example.ui.components.MarkdownText
import com.example.ui.theme.LocalEngineColors
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.ToolsUiState

private data class ToolCardMeta(
    val type: ToolType,
    val titleRes: Int,
    val descRes: Int,
    val icon: ImageVector,
    val isOpusAccent: Boolean,
    val options: List<String> = emptyList()
)

private val ALL_TOOLS = listOf(
    ToolCardMeta(
        type = ToolType.MOD_CONVERTER,
        titleRes = R.string.tool_mod_converter,
        descRes = R.string.tool_mod_converter_desc,
        icon = Icons.Outlined.SwapHoriz,
        isOpusAccent = false
    ),
    ToolCardMeta(
        type = ToolType.MC_BEDROCK,
        titleRes = R.string.tool_mc_bedrock,
        descRes = R.string.tool_mc_bedrock_desc,
        icon = Icons.Outlined.SportsEsports,
        isOpusAccent = true,
        options = listOf("Script API + Item", "Entity Custom", "Behavior + Resource", "Command .mcfunction")
    ),
    ToolCardMeta(
        type = ToolType.MC_JAVA,
        titleRes = R.string.tool_mc_java,
        descRes = R.string.tool_mc_java_desc,
        icon = Icons.Outlined.Terminal,
        isOpusAccent = false,
        options = listOf("Paper Plugin (Java 21)", "Datapack + pack.mcmeta", "Command + Listener", "GUI Inventory")
    ),
    ToolCardMeta(
        type = ToolType.SUMMARIZE,
        titleRes = R.string.tool_summarize,
        descRes = R.string.tool_summarize_desc,
        icon = Icons.Outlined.ShortText,
        isOpusAccent = true,
        options = listOf("Poin Penting", "Ringkasan Eksekutif", "Penjelasan Sederhana (ELI5)")
    ),
    ToolCardMeta(
        type = ToolType.TRANSLATE,
        titleRes = R.string.tool_translate,
        descRes = R.string.tool_translate_desc,
        icon = Icons.Outlined.Translate,
        isOpusAccent = false,
        options = listOf("Bahasa Inggris", "Bahasa Indonesia (Formal)", "Bahasa Jepang", "Bahasa Arab", "Bahasa Mandarin", "Bahasa Korea")
    ),
    ToolCardMeta(
        type = ToolType.CODE,
        titleRes = R.string.tool_code,
        descRes = R.string.tool_code_desc,
        icon = Icons.Outlined.Code,
        isOpusAccent = true,
        options = listOf("Buat Kode", "Debug Error", "Review & Optimasi", "Refactor Bersih", "Jelaskan Kode")
    ),
    ToolCardMeta(
        type = ToolType.QUIZ,
        titleRes = R.string.tool_quiz,
        descRes = R.string.tool_quiz_desc,
        icon = Icons.Outlined.Quiz,
        isOpusAccent = false,
        options = listOf("3 Soal", "5 Soal", "10 Soal")
    ),
    ToolCardMeta(
        type = ToolType.COMPARE,
        titleRes = R.string.tool_compare,
        descRes = R.string.tool_compare_desc,
        icon = Icons.AutoMirrored.Outlined.CompareArrows,
        isOpusAccent = true,
        options = listOf("Tabel & Rekomendasi", "Analisis Risiko", "Perbandingan Biaya")
    ),
    ToolCardMeta(
        type = ToolType.WRITER,
        titleRes = R.string.tool_writer,
        descRes = R.string.tool_writer_desc,
        icon = Icons.Outlined.EditNote,
        isOpusAccent = false,
        options = listOf("Email Profesional", "Artikel / Esai", "Caption Sosial Media", "Surat Lamaran", "Naskah Video")
    ),
    ToolCardMeta(
        type = ToolType.BRAINSTORM,
        titleRes = R.string.tool_brainstorm,
        descRes = R.string.tool_brainstorm_desc,
        icon = Icons.Outlined.Lightbulb,
        isOpusAccent = true,
        options = listOf("Rencana 30-60-90 Hari", "Analisis SWOT", "Validasi Ide", "10 Ide Konten")
    ),
    ToolCardMeta(
        type = ToolType.DOC_QA,
        titleRes = R.string.tool_doc_qa,
        descRes = R.string.tool_doc_qa_desc,
        icon = Icons.Outlined.Description,
        isOpusAccent = false
    )
)

@Composable
fun ToolsHubScreen(
    uiState: ToolsUiState,
    viewModel: StudioViewModel,
    onCopy: (String) -> Unit,
    onCodeCopied: () -> Unit,
    onShare: (String) -> Unit,
    onSaveFile: (String, String) -> Unit,
    onShareFile: (String, String) -> Unit,
    onFixFile: (String, String) -> Unit,
    onSaveArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit,
    onShareArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit,
    onOpenArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit,
    onShowMessage: (String) -> Unit,
    onLaunchDocChat: () -> Unit,
    onOpenInChat: (prompt: String, reply: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTool = uiState.activeTool
    when (activeTool) {
        null -> ToolsGridView(
            onToolClick = { type ->
                if (type == ToolType.DOC_QA) {
                    onLaunchDocChat()
                } else {
                    viewModel.openTool(type)
                }
            },
            modifier = modifier
        )

        ToolType.MOD_CONVERTER -> {
            BackHandler { viewModel.closeTool() }
            ModConverterView(
                uiState = uiState,
                viewModel = viewModel,
                onBack = { viewModel.closeTool() },
                onCopy = onCopy,
                onCodeCopied = onCodeCopied,
                onShare = onShare,
                onSaveFile = onSaveFile,
                onShareFile = onShareFile,
                onFixFile = onFixFile,
                onShowMessage = onShowMessage,
                onOpenInChat = {
                    val promptLabel = "Konversi mod: ${uiState.modInspection?.displayName ?: "paket"}"
                    onOpenInChat(promptLabel, uiState.outputText)
                },
                modifier = modifier
            )
        }

        else -> {
            BackHandler { viewModel.closeTool() }
            ActiveToolView(
                meta = ALL_TOOLS.first { it.type == activeTool },
                uiState = uiState,
                onBack = { viewModel.closeTool() },
                onInputChanged = { viewModel.onToolInputChanged(it) },
                onOptionSelected = { viewModel.onToolOptionSelected(it) },
                onRun = { viewModel.runActiveTool() },
                onCopy = onCopy,
                onCodeCopied = onCodeCopied,
                onShare = onShare,
                onSaveFile = onSaveFile,
                onShareFile = onShareFile,
                onFixFile = onFixFile,
                onSaveArchive = onSaveArchive,
                onShareArchive = onShareArchive,
                onOpenArchive = onOpenArchive,
                onOpenInChat = { onOpenInChat(uiState.inputText, uiState.outputText) },
                onSelectQuizAnswer = { q, o -> viewModel.selectQuizAnswer(q, o) },
                onSubmitQuiz = { viewModel.submitQuiz() },
                onResetQuiz = { viewModel.resetQuizAnswers() },
                modifier = modifier
            )
        }
    }
}

@Composable
private fun ModConverterView(
    uiState: ToolsUiState,
    viewModel: StudioViewModel,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onCodeCopied: () -> Unit,
    onShare: (String) -> Unit,
    onSaveFile: (String, String) -> Unit,
    onShareFile: (String, String) -> Unit,
    onFixFile: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenInChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectPickedConverterFile(uri)
        }
    }
    val multiFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addMergeFiles(uris)
        }
    }

    val directions = listOf(
        "Java .jar → Bedrock .mcaddon",
        "Bedrock .mcaddon → Java Datapack/Paper"
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("converter_back_button")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                    }
                    Text(
                        text = stringResource(R.string.tool_mod_converter),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Sub-mode switcher (4 compact scrollable tabs: Gabung | Ubah Versi | Port Mod | Arsip)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf(
                        Triple("merge", R.string.converter_mode_merge, engineColors.opus),
                        Triple("version", R.string.converter_mode_version, engineColors.astra),
                        Triple("mod", R.string.converter_mode_mod, engineColors.opus),
                        Triple("archive", R.string.converter_mode_archive, engineColors.astra)
                    )
                    modes.forEach { (id, labelRes, accent) ->
                        val active = uiState.converterSubMode == id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                if (active) 1.5.dp else 1.dp,
                                if (active) accent else engineColors.subtleBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.setConverterSubMode(id) }
                                .testTag("converter_tab_$id")
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) accent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.converterSubMode != "merge") {
                // Single pick file button (used for version / mod / archive modes)
                item {
                    OutlinedButton(
                        onClick = { filePicker.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("converter_pick_file_button")
                    ) {
                        if (uiState.isInspectingFile) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = uiState.modInspection?.displayName ?: stringResource(R.string.converter_pick_mod)
                        )
                    }
                }

                // Inspected file summary card
                uiState.modInspection?.let { info ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, engineColors.astra.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = engineColors.astra)
                                    Text(
                                        text = info.detectedKind,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = engineColors.astra,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = "${info.modName} (${FileInspector.formatSize(info.sizeBytes)})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${info.totalEntries} file • ${info.extractedTexturesCount} tekstur PNG • ${info.recipesCount} resep • ${info.classesCount} kelas Java",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.converterSubMode == "merge") {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = engineColors.opusContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, engineColors.opus.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.merge_note_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { multiFilePicker.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("merge_pick_files_button")
                        ) {
                            if (uiState.isInspectingFile) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Outlined.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = if (uiState.mergeFiles.isEmpty()) {
                                    stringResource(R.string.merge_pick_btn)
                                } else {
                                    stringResource(R.string.merge_add_more_btn)
                                }
                            )
                        }
                        if (uiState.mergeFiles.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { viewModel.clearMergeFiles() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(50.dp)
                            ) {
                                Text("Reset")
                            }
                        }
                    }
                }

                if (uiState.mergeFiles.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            uiState.mergeFiles.forEach { file ->
                                val isPack = file.detectedRole.contains("Pack") || file.detectedRole.contains("Add-on")
                                val roleColor = when {
                                    file.detectedRole.contains("Behavior") -> engineColors.astra
                                    file.detectedRole.contains("Resource") -> engineColors.opus
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPack) roleColor.copy(alpha = 0.6f) else engineColors.subtleBorder
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.FolderZip,
                                            contentDescription = null,
                                            tint = roleColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = file.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${file.detectedRole} • ${FileInspector.formatSize(file.sizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = roleColor
                                            )
                                        }
                                        IconButton(onClick = { viewModel.removeMergeFile(file.uriString) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Hapus file",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = uiState.mergeOutputName,
                        onValueChange = { viewModel.setMergeOutputName(it) },
                        label = { Text(stringResource(R.string.merge_output_name_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.converter_target_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val mergeFormats = listOf(
                            ArchiveFormat.MCADDON,
                            ArchiveFormat.MCPACK,
                            ArchiveFormat.ZIP,
                            ArchiveFormat.SEVEN_Z,
                            ArchiveFormat.JAR,
                            ArchiveFormat.TAR_GZ
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            mergeFormats.forEach { fmt ->
                                val selected = uiState.converterTargetFormat == fmt
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) engineColors.opusContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) engineColors.opus else engineColors.subtleBorder
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.setConverterTargetFormat(fmt) }
                                ) {
                                    Text(
                                        text = fmt.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) engineColors.opus else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    val canMerge = uiState.mergeFiles.isNotEmpty() && !uiState.isRunning && !uiState.isInspectingFile
                    Button(
                        onClick = { viewModel.runMergeFiles(onShowMessage) },
                        enabled = canMerge,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = engineColors.opus,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("merge_run_button")
                    ) {
                        if (uiState.isRunning) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.background,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("${stringResource(R.string.merge_run_btn)} (${uiState.converterTargetFormat.label})")
                        }
                    }
                }

                uiState.mergeReport?.let { report ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = engineColors.astraContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.2.dp, engineColors.astra),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Berhasil Digabung: ${report.totalMergedFiles} file → ${report.format.label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = engineColors.astra,
                                    fontWeight = FontWeight.Bold
                                )
                                report.summaryLines.forEach { line ->
                                    Text(
                                        text = "• $line",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.openMergedArchiveDirectly(report) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = engineColors.astra,
                                            contentColor = MaterialTheme.colorScheme.background
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text(stringResource(R.string.merge_open_minecraft))
                                    }
                                    OutlinedButton(onClick = { viewModel.shareMergedArchive(report) }) {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (uiState.converterSubMode == "version") {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.version_patch_target_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Bedrock Edition",
                            style = MaterialTheme.typography.labelSmall,
                            color = engineColors.opus
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MC_BEDROCK_TARGET_VERSIONS.forEach { ver ->
                                val selected = uiState.selectedMcVersion.id == ver.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) engineColors.opusContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) engineColors.opus else engineColors.subtleBorder
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.setSelectedMcVersion(ver) }
                                ) {
                                    Text(
                                        text = ver.label.removePrefix("Bedrock "),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) engineColors.opus else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Java Edition",
                            style = MaterialTheme.typography.labelSmall,
                            color = engineColors.astra
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MC_JAVA_TARGET_VERSIONS.forEach { ver ->
                                val selected = uiState.selectedMcVersion.id == ver.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) engineColors.astraContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) engineColors.astra else engineColors.subtleBorder
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.setSelectedMcVersion(ver) }
                                ) {
                                    Text(
                                        text = ver.label.removePrefix("Java "),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) engineColors.astra else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = uiState.inputText,
                        onValueChange = { viewModel.onToolInputChanged(it) },
                        placeholder = { Text("Tempel log error / crash Minecraft (opsional untuk perbaikan AI)…") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, engineColors.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.version_patch_note_honest),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                item {
                    val canRun = uiState.modInspection != null && !uiState.isRunning && !uiState.isInspectingFile
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.runInstantVersionPatch(onShowMessage) },
                            enabled = canRun,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.selectedMcVersion.platform == McPlatform.BEDROCK) engineColors.opus else engineColors.astra,
                                contentColor = MaterialTheme.colorScheme.background
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("version_patch_instant_button")
                        ) {
                            if (uiState.isRunning) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.background,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("${stringResource(R.string.version_patch_btn_instant)} → ${uiState.selectedMcVersion.label}")
                            }
                        }

                        OutlinedButton(
                            onClick = { viewModel.runAiVersionCompatibilityFix() },
                            enabled = canRun,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("version_patch_ai_button")
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(stringResource(R.string.version_patch_btn_ai))
                        }
                    }
                }

                uiState.versionPatchReport?.let { report ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = engineColors.astraContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, engineColors.astra),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "Hasil Patch: ${report.modifiedFilesCount} file diubah • ${report.renamedFoldersCount} folder disesuaikan",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = engineColors.astra,
                                    fontWeight = FontWeight.SemiBold
                                )
                                report.summaryLines.forEach { line ->
                                    Text(
                                        text = "• $line",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (report.hasCompiledJavaClasses) {
                                    Text(
                                        text = "⚠ Mod ini berisi kode Java terkompilasi (.class). Jika masih crash di game karena perubahan API internal, tekan \"Perbaiki API & Error dengan AI\" sambil tempel crash log-nya.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (uiState.converterSubMode == "mod") {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        directions.forEach { dir ->
                            val selected = uiState.converterPortDirection == dir
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) engineColors.astraContainer else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) engineColors.astra else engineColors.subtleBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewModel.setConverterPortDirection(dir) }
                            ) {
                                Text(
                                    text = dir,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) engineColors.astra else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = uiState.inputText,
                        onValueChange = { viewModel.onToolInputChanged(it) },
                        placeholder = { Text("Catatan tambahan (opsional, misal: pertahankan efek pedang & resep crafting)…") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, engineColors.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.converter_note_honest),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                item {
                    val canRun = uiState.modInspection != null && !uiState.isRunning && !uiState.isInspectingFile
                    Button(
                        onClick = { viewModel.runModPortConversion() },
                        enabled = canRun,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = engineColors.astra,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("converter_run_port_button")
                    ) {
                        if (uiState.isRunning) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.background,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(stringResource(R.string.converter_run_port))
                        }
                    }
                }
            } else {
                // Instant Offline Archive Format Conversion
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.converter_target_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ArchiveFormat.entries.forEach { fmt ->
                                val selected = uiState.converterTargetFormat == fmt
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) engineColors.opusContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) engineColors.opus else engineColors.subtleBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { viewModel.setConverterTargetFormat(fmt) }
                                ) {
                                    Text(
                                        text = fmt.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) engineColors.opus else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    val canRun = uiState.modInspection != null && !uiState.isRunning && !uiState.isInspectingFile
                    Button(
                        onClick = { viewModel.runInstantArchiveConversion(onShowMessage) },
                        enabled = canRun,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = engineColors.opus,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("converter_run_archive_button")
                    ) {
                        if (uiState.isRunning) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.background,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(stringResource(R.string.converter_run_archive))
                        }
                    }
                }
            }

            uiState.converterSuccessMessage?.let { ok ->
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = engineColors.astraContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, engineColors.astra),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = engineColors.astra)
                            Text(text = ok, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            uiState.errorMessage?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(text = err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            if (uiState.outputText.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, engineColors.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MarkdownText(
                                markdown = uiState.outputText,
                                onCodeCopied = onCodeCopied,
                                onSaveFile = onSaveFile,
                                onShareFile = onShareFile,
                                onFixFile = onFixFile,
                                onSaveArchive = { baseName, fmt, entries ->
                                    viewModel.exportToolArchiveWithAssets(baseName, fmt, entries, onShowMessage)
                                },
                                onShareArchive = { baseName, fmt, entries ->
                                    viewModel.shareToolArchiveWithAssets(baseName, fmt, entries, onShowMessage)
                                },
                                onOpenArchive = { baseName, fmt, entries ->
                                    viewModel.openToolArchiveWithAssets(baseName, fmt, entries, onShowMessage)
                                }
                            )
                            if (!uiState.isRunning) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    IconButton(onClick = { onCopy(uiState.outputText) }) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.cd_copy_message), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onShare(uiState.outputText) }) {
                                        Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.cd_share_message), modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    OutlinedButton(onClick = onOpenInChat) {
                                        Text(stringResource(R.string.tool_open_in_chat))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun ToolsGridView(
    onToolClick: (ToolType) -> Unit,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.tools_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.tools_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(ALL_TOOLS, key = { it.type.id }) { meta ->
                val accent = if (meta.isOpusAccent) engineColors.opus else engineColors.astra
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, engineColors.subtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onToolClick(meta.type) }
                        .testTag("tool_card_${meta.type.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = meta.icon,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = stringResource(meta.titleRes),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(meta.descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun ActiveToolView(
    meta: ToolCardMeta,
    uiState: ToolsUiState,
    onBack: () -> Unit,
    onInputChanged: (String) -> Unit,
    onOptionSelected: (String) -> Unit,
    onRun: () -> Unit,
    onCopy: (String) -> Unit,
    onCodeCopied: () -> Unit,
    onShare: (String) -> Unit,
    onSaveFile: (String, String) -> Unit,
    onShareFile: (String, String) -> Unit,
    onFixFile: (String, String) -> Unit,
    onSaveArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit,
    onShareArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit,
    onOpenArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit,
    onOpenInChat: () -> Unit,
    onSelectQuizAnswer: (Int, Int) -> Unit,
    onSubmitQuiz: () -> Unit,
    onResetQuiz: () -> Unit,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    val accent = if (meta.isOpusAccent) engineColors.opus else engineColors.astra

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("tool_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                    Text(
                        text = stringResource(meta.titleRes),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            if (meta.options.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        meta.options.forEach { opt ->
                            val selected = uiState.secondaryOption == opt
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) accent else engineColors.subtleBorder
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOptionSelected(opt) }
                            ) {
                                Text(
                                    text = opt,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.inputText,
                    onValueChange = onInputChanged,
                    placeholder = {
                        Text(
                            text = if (meta.type == ToolType.QUIZ) {
                                stringResource(R.string.quiz_topic_hint)
                            } else {
                                stringResource(R.string.tool_input_hint)
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    minLines = 3,
                    maxLines = 8,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = engineColors.subtleBorder,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tool_input_field")
                )
            }

            item {
                val canRun = uiState.inputText.isNotBlank() && !uiState.isRunning
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (canRun) {
                                Brush.horizontalGradient(listOf(engineColors.astra, engineColors.opus))
                            } else {
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surfaceContainerHighest,
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    )
                                )
                            }
                        )
                        .then(if (canRun) Modifier.clickable { onRun() } else Modifier)
                        .padding(vertical = 14.dp)
                        .testTag("tool_run_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.isRunning) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onSurface,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = if (canRun) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (meta.type == ToolType.QUIZ) {
                                    stringResource(R.string.quiz_generate_btn)
                                } else {
                                    stringResource(R.string.tool_run)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (canRun) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            uiState.errorMessage?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            uiState.quizSet?.let { quiz ->
                item {
                    InteractiveQuizCard(
                        quiz = quiz,
                        selectedAnswers = uiState.selectedAnswers,
                        submitted = uiState.quizSubmitted,
                        onSelect = onSelectQuizAnswer,
                        onSubmit = onSubmitQuiz,
                        onReset = onResetQuiz
                    )
                }
            }

            if (uiState.outputText.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, engineColors.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MarkdownText(
                                markdown = uiState.outputText,
                                onCodeCopied = onCodeCopied,
                                onSaveFile = onSaveFile,
                                onShareFile = onShareFile,
                                onFixFile = onFixFile,
                                onSaveArchive = onSaveArchive,
                                onShareArchive = onShareArchive,
                                onOpenArchive = onOpenArchive
                            )
                            if (!uiState.isRunning) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    IconButton(onClick = { onCopy(uiState.outputText) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = stringResource(R.string.cd_copy_message),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onShare(uiState.outputText) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = stringResource(R.string.cd_share_message),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    OutlinedButton(onClick = onOpenInChat) {
                                        Text(stringResource(R.string.tool_open_in_chat))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun InteractiveQuizCard(
    quiz: QuizSet,
    selectedAnswers: Map<Int, Int>,
    submitted: Boolean,
    onSelect: (Int, Int) -> Unit,
    onSubmit: () -> Unit,
    onReset: () -> Unit
) {
    val engineColors = LocalEngineColors.current
    val score = quiz.questions.indices.count { idx ->
        selectedAnswers[idx] == quiz.questions[idx].correctIndex
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = quiz.title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )

        if (submitted) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = engineColors.astraContainer,
                border = BorderStroke(1.dp, engineColors.astra),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.quiz_score_label, score, quiz.questions.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = engineColors.astra,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        quiz.questions.forEachIndexed { qIdx, q: QuizQuestion ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, engineColors.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${qIdx + 1}. ${q.question}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    q.options.forEachIndexed { oIdx, optionText ->
                        val isChosen = selectedAnswers[qIdx] == oIdx
                        val isCorrect = oIdx == q.correctIndex
                        val borderColor = when {
                            submitted && isCorrect -> MaterialTheme.colorScheme.tertiary
                            submitted && isChosen && !isCorrect -> MaterialTheme.colorScheme.error
                            isChosen -> engineColors.astra
                            else -> engineColors.subtleBorder
                        }
                        val bgColor: Color = when {
                            submitted && isCorrect -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f)
                            submitted && isChosen && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                            isChosen -> engineColors.astraContainer.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.surface
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bgColor,
                            border = BorderStroke(if (isChosen || (submitted && isCorrect)) 1.5.dp else 1.dp, borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !submitted) { onSelect(qIdx, oIdx) }
                        ) {
                            Text(
                                text = optionText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }

                    if (submitted && q.explanation.isNotBlank()) {
                        val right = selectedAnswers[qIdx] == q.correctIndex
                        Text(
                            text = "${if (right) stringResource(R.string.quiz_correct) else stringResource(R.string.quiz_wrong)} ${q.explanation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (right) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }

        if (!submitted) {
            Button(
                onClick = onSubmit,
                enabled = selectedAnswers.size == quiz.questions.size,
                colors = ButtonDefaults.buttonColors(
                    containerColor = engineColors.astra,
                    contentColor = MaterialTheme.colorScheme.background
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(stringResource(R.string.quiz_check_answer))
            }
        } else {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(stringResource(R.string.quiz_reset))
            }
        }
    }
}
