package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ai.FileInspector
import com.example.data.model.DocumentAttachment
import com.example.data.model.EngineMode
import com.example.ui.theme.LocalEngineColors

@Composable
fun ChatComposer(
    inputText: String,
    selectedMode: EngineMode,
    attachedImageUri: String?,
    attachedDocument: DocumentAttachment?,
    isGenerating: Boolean,
    webSearchEnabled: Boolean,
    autoFixCodeEnabled: Boolean,
    activePluginsCount: Int,
    onInputChanged: (String) -> Unit,
    onModeSelected: (EngineMode) -> Unit,
    onToggleWebSearch: () -> Unit,
    onToggleAutoFix: () -> Unit,
    onOpenPluginsTab: () -> Unit,
    onPickGallery: () -> Unit,
    onCaptureCamera: () -> Unit,
    onPickDocument: () -> Unit,
    onOpenImageStudio: () -> Unit,
    onVoiceInputClick: () -> Unit,
    onRemoveImage: () -> Unit,
    onRemoveDocument: () -> Unit,
    onSendClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    var showModePicker by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }

    val canSend = (inputText.isNotBlank() || attachedImageUri != null || attachedDocument != null) && !isGenerating
    val placeholderText = when (selectedMode) {
        EngineMode.FUSION -> stringResource(R.string.composer_placeholder)
        EngineMode.ASTRA -> stringResource(R.string.composer_placeholder_astra)
        EngineMode.OPUS -> stringResource(R.string.composer_placeholder_opus)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, engineColors.subtleBorder),
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Attachment preview row
            AnimatedVisibility(visible = attachedImageUri != null || attachedDocument != null) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (attachedImageUri != null) {
                        Box {
                            AsyncImage(
                                model = attachedImageUri,
                                contentDescription = stringResource(R.string.cd_attached_preview),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .minimumInteractiveComponentSize()
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                                    .clickable { onRemoveImage() }
                                    .testTag("remove_image_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_remove_image),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }

                    if (attachedDocument != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, engineColors.opus.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (attachedDocument.isArchive) Icons.Outlined.FolderZip else Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = engineColors.opus,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.padding(end = 2.dp)) {
                                    Text(
                                        text = attachedDocument.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaText = buildString {
                                        if (attachedDocument.sizeBytes > 0L) {
                                            append(FileInspector.formatSize(attachedDocument.sizeBytes))
                                        }
                                        if (attachedDocument.isArchive && attachedDocument.archiveEntriesCount > 0) {
                                            if (isNotEmpty()) append(" • ")
                                            append("${attachedDocument.archiveEntriesCount} file")
                                        }
                                    }
                                    if (metaText.isNotEmpty()) {
                                        Text(
                                            text = metaText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = engineColors.opus
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onRemoveDocument,
                                    modifier = Modifier.testTag("remove_document_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_remove_image),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Text input area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp, max = 132.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = placeholderText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChanged,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(
                        if (selectedMode == EngineMode.OPUS) engineColors.opus else engineColors.astra
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences
                    ),
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_prompt_input")
                )
            }

            // Quick capability chips row: Web Search, Auto-Fix, Active Plugins count
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToggleCapabilityChip(
                    label = stringResource(R.string.chip_web_search),
                    icon = Icons.Outlined.Public,
                    active = webSearchEnabled,
                    activeColor = engineColors.astra,
                    tag = "chip_web_search",
                    onClick = onToggleWebSearch
                )
                ToggleCapabilityChip(
                    label = stringResource(R.string.chip_auto_fix),
                    icon = Icons.Outlined.AutoFixHigh,
                    active = autoFixCodeEnabled,
                    activeColor = engineColors.opus,
                    tag = "chip_auto_fix",
                    onClick = onToggleAutoFix
                )
                ToggleCapabilityChip(
                    label = stringResource(R.string.chip_plugins_count, activePluginsCount),
                    icon = Icons.Outlined.Extension,
                    active = activePluginsCount > 0,
                    activeColor = engineColors.astra,
                    tag = "chip_plugins_shortcut",
                    onClick = onOpenPluginsTab
                )
            }

            // Bottom composer toolbar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box {
                        IconButton(
                            onClick = { showAttachMenu = true },
                            enabled = !isGenerating,
                            modifier = Modifier.testTag("attach_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = stringResource(R.string.cd_attach_menu),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showAttachMenu,
                            onDismissRequest = { showAttachMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.attach_gallery)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = engineColors.astra)
                                },
                                onClick = {
                                    showAttachMenu = false
                                    onPickGallery()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.attach_camera)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = engineColors.astra)
                                },
                                onClick = {
                                    showAttachMenu = false
                                    onCaptureCamera()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.attach_any_file)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.FolderZip, contentDescription = null, tint = engineColors.opus)
                                },
                                onClick = {
                                    showAttachMenu = false
                                    onPickDocument()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.attach_generate_image)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = engineColors.opus)
                                },
                                onClick = {
                                    showAttachMenu = false
                                    onOpenImageStudio()
                                }
                            )
                        }
                    }

                    Box {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, engineColors.subtleBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { showModePicker = true }
                                .testTag("composer_mode_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                EngineBadgeDot(mode = selectedMode)
                                Text(
                                    text = when (selectedMode) {
                                        EngineMode.FUSION -> stringResource(R.string.mode_fusion)
                                        EngineMode.ASTRA -> stringResource(R.string.mode_astra)
                                        EngineMode.OPUS -> stringResource(R.string.mode_opus)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showModePicker,
                            onDismissRequest = { showModePicker = false }
                        ) {
                            EngineMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = when (mode) {
                                                    EngineMode.FUSION -> stringResource(R.string.mode_fusion_full)
                                                    EngineMode.ASTRA -> stringResource(R.string.mode_astra_full)
                                                    EngineMode.OPUS -> stringResource(R.string.mode_opus_full)
                                                },
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = when (mode) {
                                                    EngineMode.FUSION -> stringResource(R.string.mode_fusion_desc)
                                                    EngineMode.ASTRA -> stringResource(R.string.mode_astra_desc)
                                                    EngineMode.OPUS -> stringResource(R.string.mode_opus_desc)
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    leadingIcon = { EngineBadgeDot(mode) },
                                    onClick = {
                                        showModePicker = false
                                        onModeSelected(mode)
                                    }
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!isGenerating) {
                        IconButton(
                            onClick = onVoiceInputClick,
                            modifier = Modifier.testTag("voice_input_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mic,
                                contentDescription = stringResource(R.string.cd_voice_input),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    if (isGenerating) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .clickable { onStopClick() }
                                .testTag("stop_generation_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = stringResource(R.string.cd_stop_generation),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        val activeBrush = when (selectedMode) {
                            EngineMode.FUSION -> Brush.linearGradient(listOf(engineColors.astra, engineColors.opus))
                            EngineMode.ASTRA -> Brush.linearGradient(listOf(engineColors.astra, engineColors.astra))
                            EngineMode.OPUS -> Brush.linearGradient(listOf(engineColors.opus, engineColors.opus))
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .clip(CircleShape)
                                .then(
                                    if (canSend) {
                                        Modifier
                                            .background(activeBrush)
                                            .clickable { onSendClick() }
                                    } else {
                                        Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    }
                                )
                                .testTag("send_message_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.cd_send_message),
                                tint = if (canSend) {
                                    MaterialTheme.colorScheme.background
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleCapabilityChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    tag: String,
    onClick: () -> Unit
) {
    val engineColors = LocalEngineColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) activeColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (active) activeColor.copy(alpha = 0.65f) else engineColors.subtleBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
