package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ai.ArchiveEngine
import com.example.data.ai.ArchiveFormat
import com.example.data.ai.FileInspector
import com.example.data.ai.VirtualFileEntry
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalEngineColors
import com.example.ui.theme.SpaceGroteskFamily
import kotlinx.coroutines.delay

private sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CopyableTextBlock(val text: String) : MarkdownBlock
    data class FileBlock(val fileName: String, val content: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class BulletItem(val text: String, val indent: Int = 0) : MarkdownBlock
    data class NumberedItem(val index: String, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    baseStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    onCodeCopied: () -> Unit = {},
    onSaveFile: ((fileName: String, content: String) -> Unit)? = null,
    onShareFile: ((fileName: String, content: String) -> Unit)? = null,
    onFixFile: ((fileName: String, content: String) -> Unit)? = null,
    onSaveArchive: ((baseName: String, format: ArchiveFormat, entries: List<VirtualFileEntry>) -> Unit)? = null,
    onShareArchive: ((baseName: String, format: ArchiveFormat, entries: List<VirtualFileEntry>) -> Unit)? = null,
    onOpenArchive: ((baseName: String, format: ArchiveFormat, entries: List<VirtualFileEntry>) -> Unit)? = null
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val extractedFiles = remember(markdown) { ArchiveEngine.extractFencedFiles(markdown) }
    val shouldGroupFiles = extractedFiles.size >= 2 && (onSaveArchive != null || onShareArchive != null || onOpenArchive != null)
    var showIndividualFiles by remember(markdown) { mutableStateOf(false) }
    val engineColors = LocalEngineColors.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Put the combined mod / archive card RIGHT AT THE TOP when multiple files exist
        if (extractedFiles.isNotEmpty() && (onSaveArchive != null || onShareArchive != null || onOpenArchive != null)) {
            ArchivePackagerCard(
                entries = extractedFiles,
                onSaveArchive = onSaveArchive,
                onShareArchive = onShareArchive,
                onOpenArchive = onOpenArchive,
                showToggleIndividual = shouldGroupFiles,
                individualExpanded = showIndividualFiles,
                onToggleIndividual = { showIndividualFiles = !showIndividualFiles }
            )
        }

        blocks.forEach { block ->
            if (block is MarkdownBlock.FileBlock && shouldGroupFiles && !showIndividualFiles) {
                return@forEach
            }
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> baseStyle.copy(
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 20.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Bold
                        )
                        2 -> baseStyle.copy(
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        else -> baseStyle.copy(
                            fontFamily = SpaceGroteskFamily,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = buildInlineAnnotatedString(
                            text = block.text,
                            inlineCodeBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                            inlineCodeColor = engineColors.astra
                        ),
                        style = style,
                        color = textColor,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                is MarkdownBlock.CopyableTextBlock -> {
                    CopyableTextCard(
                        text = block.text,
                        onCopied = onCodeCopied
                    )
                }

                is MarkdownBlock.FileBlock -> {
                    GeneratedFileCard(
                        fileName = block.fileName,
                        content = block.content,
                        onCopied = onCodeCopied,
                        onSave = onSaveFile?.let { cb -> { cb(block.fileName, block.content) } },
                        onShare = onShareFile?.let { cb -> { cb(block.fileName, block.content) } },
                        onFix = onFixFile?.let { cb -> { cb(block.fileName, block.content) } }
                    )
                }

                is MarkdownBlock.CodeBlock -> {
                    CodeBlockCard(
                        language = block.language,
                        code = block.code,
                        onCopied = onCodeCopied
                    )
                }

                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (block.indent * 12).dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 9.dp, end = 10.dp)
                                .size(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(engineColors.astra.copy(alpha = 0.85f))
                        )
                        Text(
                            text = buildInlineAnnotatedString(
                                text = block.text,
                                inlineCodeBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                                inlineCodeColor = engineColors.astra
                            ),
                            style = baseStyle,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.NumberedItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${block.index}.",
                            style = baseStyle.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            ),
                            color = engineColors.opus,
                            modifier = Modifier.padding(top = 2.dp, end = 8.dp)
                        )
                        Text(
                            text = buildInlineAnnotatedString(
                                text = block.text,
                                inlineCodeBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                                inlineCodeColor = engineColors.astra
                            ),
                            style = baseStyle,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
                            .padding(vertical = 8.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(engineColors.opus)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = buildInlineAnnotatedString(
                                text = block.text,
                                inlineCodeBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                                inlineCodeColor = engineColors.astra
                            ),
                            style = baseStyle.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        thickness = 1.dp,
                        color = engineColors.subtleBorder.copy(alpha = 0.6f)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotatedString(
                            text = block.text,
                            inlineCodeBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                            inlineCodeColor = engineColors.astra
                        ),
                        style = baseStyle,
                        color = textColor
                    )
                }
            }
        }

    }
}

@Composable
private fun ArchivePackagerCard(
    entries: List<VirtualFileEntry>,
    onSaveArchive: ((String, ArchiveFormat, List<VirtualFileEntry>) -> Unit)?,
    onShareArchive: ((String, ArchiveFormat, List<VirtualFileEntry>) -> Unit)?,
    onOpenArchive: ((String, ArchiveFormat, List<VirtualFileEntry>) -> Unit)?,
    showToggleIndividual: Boolean,
    individualExpanded: Boolean,
    onToggleIndividual: () -> Unit
) {
    val engineColors = LocalEngineColors.current
    val isBedrock = remember(entries) { ArchiveEngine.isBedrockAddonProject(entries) }
    val isMinecraft = remember(entries) { ArchiveEngine.isMinecraftProject(entries) }
    val primaryFormat = remember(entries) { ArchiveEngine.suggestPrimaryFormat(entries) }
    val baseName = remember(entries) { ArchiveEngine.suggestBaseName(entries) }
    val formats = remember(isMinecraft, primaryFormat) {
        val all = if (isMinecraft) {
            listOf(
                ArchiveFormat.MCADDON,
                ArchiveFormat.MCPACK,
                ArchiveFormat.ZIP,
                ArchiveFormat.SEVEN_Z,
                ArchiveFormat.JAR,
                ArchiveFormat.TAR_GZ
            )
        } else {
            listOf(
                ArchiveFormat.ZIP,
                ArchiveFormat.SEVEN_Z,
                ArchiveFormat.TAR_GZ,
                ArchiveFormat.JAR
            )
        }
        (listOf(primaryFormat) + all).distinct()
    }
    val heroAccent = if (isBedrock) engineColors.opus else engineColors.astra
    val heroContainer = if (isBedrock) engineColors.opusContainer else engineColors.astraContainer

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        shape = RoundedCornerShape(16.dp),
        color = heroContainer.copy(alpha = 0.48f),
        border = BorderStroke(1.5.dp, heroAccent.copy(alpha = 0.8f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(heroAccent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderZip,
                        contentDescription = null,
                        tint = heroAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isBedrock) {
                            stringResource(R.string.pack_mcaddon_hero_title)
                        } else {
                            stringResource(R.string.pack_bundle_hero_title, primaryFormat.label)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isBedrock) {
                            stringResource(R.string.pack_mcaddon_hero_sub, entries.size)
                        } else {
                            stringResource(R.string.pack_bundle_hero_sub, entries.size)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Prominent 1-tap primary action row: Open/Install + Save + Share
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onOpenArchive != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = heroAccent,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenArchive(baseName, primaryFormat, entries) }
                            .testTag("pack_open_primary")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenInNew,
                                contentDescription = stringResource(R.string.pack_open_btn),
                                tint = MaterialTheme.colorScheme.background,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${stringResource(R.string.pack_open_btn)} ${primaryFormat.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.background,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                if (onSaveArchive != null) {
                    FileActionChip(
                        label = "${stringResource(R.string.pack_save_btn)} ${primaryFormat.label}",
                        icon = Icons.Outlined.Download,
                        tint = heroAccent,
                        tag = "pack_save_primary",
                        onClick = { onSaveArchive(baseName, primaryFormat, entries) }
                    )
                }
                if (onShareArchive != null) {
                    FileActionChip(
                        label = stringResource(R.string.pack_share_btn),
                        icon = Icons.Outlined.Share,
                        tint = engineColors.astra,
                        tag = "pack_share_primary",
                        onClick = { onShareArchive(baseName, primaryFormat, entries) }
                    )
                }
            }

            // Secondary format chips (.zip, .7z, .mcpack, .jar, .tar.gz)
            if (onSaveArchive != null && formats.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    formats.drop(1).forEach { fmt ->
                        FileActionChip(
                            label = fmt.label,
                            icon = Icons.Outlined.Download,
                            tint = engineColors.opus,
                            tag = "pack_save_${fmt.ext.replace('.', '_')}",
                            onClick = { onSaveArchive(baseName, fmt, entries) }
                        )
                    }
                }
            }

            if (showToggleIndividual) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleIndividual)
                        .testTag("pack_toggle_individual_files")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (individualExpanded) {
                                stringResource(R.string.pack_toggle_hide_files)
                            } else {
                                stringResource(R.string.pack_toggle_show_files, entries.size)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = if (individualExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyableTextCard(
    text: String,
    onCopied: () -> Unit
) {
    val engineColors = LocalEngineColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember(text) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = engineColors.opusContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.2.dp, engineColors.opus.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(engineColors.opusContainer.copy(alpha = 0.55f))
                    .padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.copy_card_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = engineColors.opus,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (copied) engineColors.astra else engineColors.opus,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(text))
                            copied = true
                            onCopied()
                        }
                        .testTag("copy_text_card_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.copy_card_btn),
                            tint = MaterialTheme.colorScheme.background,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (copied) {
                                stringResource(R.string.copy_card_done)
                            } else {
                                stringResource(R.string.copy_card_btn)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.background,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 23.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

@Composable
private fun GeneratedFileCard(
    fileName: String,
    content: String,
    onCopied: () -> Unit,
    onSave: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onFix: (() -> Unit)?
) {
    val engineColors = LocalEngineColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember(content) { mutableStateOf(false) }
    val sizeLabel = remember(content) {
        FileInspector.formatSize(content.toByteArray(Charsets.UTF_8).size.toLong())
    }
    val quickIssues = remember(fileName, content) {
        FileInspector.detectQuickSyntaxIssues("```file:$fileName\n$content\n```")
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = engineColors.codeBackground,
        border = BorderStroke(
            width = 1.2.dp,
            color = if (quickIssues.isNotEmpty()) MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
            else engineColors.astra.copy(alpha = 0.55f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // File header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(engineColors.codeHeader)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.InsertDriveFile,
                    contentDescription = null,
                    tint = engineColors.astra,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.5.sp
                        ),
                        color = engineColors.codeText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (quickIssues.isNotEmpty()) {
                            "$sizeLabel • Perlu cek sintaks (${quickIssues.size})"
                        } else {
                            "${stringResource(R.string.file_card_label)} • $sizeLabel"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (quickIssues.isNotEmpty()) MaterialTheme.colorScheme.error else engineColors.astra.copy(alpha = 0.85f)
                    )
                }
            }

            // Code preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = content,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    ),
                    color = engineColors.codeText
                )
            }

            // Actions bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(engineColors.codeHeader.copy(alpha = 0.7f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onSave != null) {
                    FileActionChip(
                        label = stringResource(R.string.file_card_save),
                        icon = Icons.Outlined.Download,
                        tint = engineColors.astra,
                        tag = "file_save_button",
                        onClick = onSave
                    )
                }
                if (onShare != null) {
                    FileActionChip(
                        label = stringResource(R.string.file_card_share),
                        icon = Icons.Outlined.Share,
                        tint = engineColors.opus,
                        tag = "file_share_button",
                        onClick = onShare
                    )
                }
                FileActionChip(
                    label = if (copied) stringResource(R.string.copy_card_done) else stringResource(R.string.action_copy),
                    icon = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    tint = Color(0xFFD7DFEE),
                    tag = "file_copy_button",
                    onClick = {
                        clipboard.setText(AnnotatedString(content))
                        copied = true
                        onCopied()
                    }
                )
                if (onFix != null) {
                    FileActionChip(
                        label = stringResource(R.string.file_card_fix),
                        icon = Icons.Outlined.AutoFixHigh,
                        tint = if (quickIssues.isNotEmpty()) MaterialTheme.colorScheme.error else engineColors.opus,
                        tag = "file_fix_button",
                        onClick = onFix
                    )
                }
            }
        }
    }
}

@Composable
private fun FileActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.14f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    onCopied: () -> Unit
) {
    val engineColors = LocalEngineColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember(code) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = engineColors.codeBackground,
        border = BorderStroke(1.dp, engineColors.subtleBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(engineColors.codeHeader)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.ifBlank { "code" }.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = engineColors.astra
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                        onCopied()
                    },
                    modifier = Modifier.testTag("copy_code_button")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_code),
                        tint = if (copied) engineColors.astra else Color(0xFF9EA6B8),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = code,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp
                    ),
                    color = engineColors.codeText
                )
            }
        }
    }
}

private fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphLines = mutableListOf<String>()
    var inCodeBlock = false
    var codeHeader = ""
    val codeLines = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphLines.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphLines.joinToString("\n")))
            paragraphLines.clear()
        }
    }

    fun emitFencedBlock(header: String, body: String) {
        val h = header.trim()
        val lower = h.lowercase()
        when {
            lower == "salin" || lower == "copy" || lower == "text" -> {
                blocks.add(MarkdownBlock.CopyableTextBlock(body))
            }
            lower.startsWith("file:") -> {
                val fileName = h.substringAfter(":").trim().ifBlank { "output.txt" }
                blocks.add(MarkdownBlock.FileBlock(fileName = fileName, content = body))
            }
            else -> {
                blocks.add(MarkdownBlock.CodeBlock(language = h, code = body))
            }
        }
    }

    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            if (!inCodeBlock) {
                flushParagraph()
                inCodeBlock = true
                codeHeader = trimmed.removePrefix("```").trim()
                codeLines.clear()
            } else {
                emitFencedBlock(codeHeader, codeLines.joinToString("\n"))
                inCodeBlock = false
                codeHeader = ""
                codeLines.clear()
            }
            continue
        }

        if (inCodeBlock) {
            codeLines.add(line)
            continue
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
            continue
        }

        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            flushParagraph()
            blocks.add(MarkdownBlock.Divider)
            continue
        }

        val headingMatch = Regex("^(#{1,3})\\s+(.+)$").find(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2].trim()
                )
            )
            continue
        }

        if (trimmed.startsWith("> ")) {
            flushParagraph()
            blocks.add(MarkdownBlock.Quote(trimmed.removePrefix("> ").trim()))
            continue
        }

        val bulletMatch = Regex("^(\\s*)[-*•]\\s+(.+)$").find(line)
        if (bulletMatch != null) {
            flushParagraph()
            val indentLevel = (bulletMatch.groupValues[1].length / 2).coerceAtMost(2)
            blocks.add(MarkdownBlock.BulletItem(bulletMatch.groupValues[2].trim(), indentLevel))
            continue
        }

        val numberedMatch = Regex("^(\\d+)\\.\\s+(.+)$").find(trimmed)
        if (numberedMatch != null) {
            flushParagraph()
            blocks.add(
                MarkdownBlock.NumberedItem(
                    index = numberedMatch.groupValues[1],
                    text = numberedMatch.groupValues[2].trim()
                )
            )
            continue
        }

        paragraphLines.add(line)
    }

    if (inCodeBlock && codeLines.isNotEmpty()) {
        emitFencedBlock(codeHeader, codeLines.joinToString("\n"))
    }
    flushParagraph()
    return blocks
}

private val INLINE_TOKEN_REGEX = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`|\\*[^*\\n]+\\*)")

private fun buildInlineAnnotatedString(
    text: String,
    inlineCodeBg: Color,
    inlineCodeColor: Color
): AnnotatedString = buildAnnotatedString {
    var lastIndex = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > lastIndex) {
            append(text.substring(lastIndex, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                val start = length
                append(token.substring(2, token.length - 2))
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
            }
            token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                val start = length
                append(" ${token.substring(1, token.length - 1)} ")
                addStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.5.sp,
                        background = inlineCodeBg,
                        color = inlineCodeColor
                    ),
                    start,
                    length
                )
            }
            token.startsWith("*") && token.endsWith("*") && token.length > 2 -> {
                val start = length
                append(token.substring(1, token.length - 1))
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            }
            else -> append(token)
        }
        lastIndex = match.range.last + 1
    }
    if (lastIndex < text.length) {
        append(text.substring(lastIndex))
    }
}
