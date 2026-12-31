package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import android.os.SystemClock
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ai.ArchiveFormat
import com.example.data.ai.VirtualFileEntry
import com.example.data.model.ChatMessageUi
import com.example.data.model.EngineMode
import com.example.data.model.FusionStage
import com.example.ui.theme.LocalEngineColors

@Composable
fun MessageItem(
    message: ChatMessageUi,
    expandReasoningByDefault: Boolean,
    isBusy: Boolean,
    generationStartMs: Long = 0L,
    isSpeaking: Boolean,
    onCopy: (String) -> Unit,
    onCodeCopied: () -> Unit,
    onShare: (String) -> Unit,
    onSaveFile: ((String, String) -> Unit)? = null,
    onShareFile: ((String, String) -> Unit)? = null,
    onFixFile: ((String, String) -> Unit)? = null,
    onSaveArchive: ((String, ArchiveFormat, List<VirtualFileEntry>) -> Unit)? = null,
    onShareArchive: ((String, ArchiveFormat, List<VirtualFileEntry>) -> Unit)? = null,
    onOpenArchive: ((String, ArchiveFormat, List<VirtualFileEntry>) -> Unit)? = null,
    onToggleSpeak: (ChatMessageUi) -> Unit,
    onEditUserMessage: (ChatMessageUi, String) -> Unit,
    onRegenerate: (ChatMessageUi, EngineMode) -> Unit,
    modifier: Modifier = Modifier
) {
    if (message.isUser) {
        UserMessageBubble(
            message = message,
            isBusy = isBusy,
            onEdit = { newText -> onEditUserMessage(message, newText) },
            modifier = modifier
        )
    } else {
        AssistantMessageBlock(
            message = message,
            expandReasoningByDefault = expandReasoningByDefault,
            isBusy = isBusy,
            generationStartMs = generationStartMs,
            isSpeaking = isSpeaking,
            onCopy = onCopy,
            onCodeCopied = onCodeCopied,
            onShare = onShare,
            onSaveFile = onSaveFile,
            onShareFile = onShareFile,
            onFixFile = onFixFile,
            onSaveArchive = onSaveArchive,
            onShareArchive = onShareArchive,
            onOpenArchive = onOpenArchive,
            onToggleSpeak = onToggleSpeak,
            onRegenerate = onRegenerate,
            modifier = modifier
        )
    }
}

@Composable
private fun UserMessageBubble(
    message: ChatMessageUi,
    isBusy: Boolean,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    var showEditDialog by remember { mutableStateOf(false) }
    var editedText by remember(message.id, message.content) { mutableStateOf(message.content) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End
    ) {
        if (!message.imageUri.isNullOrBlank()) {
            AsyncImage(
                model = message.imageUri,
                contentDescription = stringResource(R.string.cd_attached_preview),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .widthIn(max = 220.dp)
                    .height(150.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .padding(bottom = 6.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
        if (!message.attachmentName.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, engineColors.opus.copy(alpha = 0.5f)),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = engineColors.opus,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = message.attachmentName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            if (!isBusy) {
                IconButton(
                    onClick = {
                        editedText = message.content
                        showEditDialog = true
                    },
                    modifier = Modifier.testTag("edit_user_prompt_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.cd_edit_prompt),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Surface(
                modifier = Modifier.widthIn(max = 310.dp),
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 6.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 20.dp
                ),
                color = engineColors.userBubble,
                border = BorderStroke(1.dp, engineColors.subtleBorder)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(stringResource(R.string.edit_prompt_title)) },
            text = {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEditDialog = false
                        onEdit(editedText)
                    },
                    enabled = editedText.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_save_resend))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun AssistantMessageBlock(
    message: ChatMessageUi,
    expandReasoningByDefault: Boolean,
    isBusy: Boolean,
    generationStartMs: Long,
    isSpeaking: Boolean,
    onCopy: (String) -> Unit,
    onCodeCopied: () -> Unit,
    onShare: (String) -> Unit,
    onSaveFile: ((String, String) -> Unit)?,
    onShareFile: ((String, String) -> Unit)?,
    onFixFile: ((String, String) -> Unit)?,
    onSaveArchive: ((String, ArchiveFormat, List<VirtualFileEntry>) -> Unit)?,
    onShareArchive: ((String, ArchiveFormat, List<VirtualFileEntry>) -> Unit)?,
    onOpenArchive: ((String, ArchiveFormat, List<VirtualFileEntry>) -> Unit)?,
    onToggleSpeak: (ChatMessageUi) -> Unit,
    onRegenerate: (ChatMessageUi, EngineMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    var reasoningExpanded by rememberSaveable(message.id) {
        mutableStateOf(expandReasoningByDefault)
    }
    var showModeMenu by remember { mutableStateOf(false) }

    var liveElapsedMs by remember(message.isStreaming, generationStartMs) { mutableLongStateOf(0L) }
    LaunchedEffect(message.isStreaming, generationStartMs) {
        if (message.isStreaming && generationStartMs > 0L) {
            while (true) {
                liveElapsedMs = (SystemClock.elapsedRealtime() - generationStartMs).coerceAtLeast(0L)
                delay(100L)
            }
        }
    }

    val hasReasoning = message.astraThought.isNotBlank() ||
        message.opusThought.isNotBlank() ||
        message.auditThought.isNotBlank()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Engine Identity Header + Live / Saved Elapsed Timer Badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EngineBadgeDot(mode = message.mode)
            Text(
                text = when (message.mode) {
                    EngineMode.FUSION -> stringResource(R.string.mode_fusion_full)
                    EngineMode.ASTRA -> stringResource(R.string.mode_astra_full)
                    EngineMode.OPUS -> stringResource(R.string.mode_opus_full)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (message.isStreaming) {
                val secs = liveElapsedMs / 1000.0
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = engineColors.astraContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, engineColors.astra.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = stringResource(R.string.timer_seconds_format, secs),
                        style = MaterialTheme.typography.labelSmall,
                        color = engineColors.astra,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                val stageText = when (message.activeStage) {
                    FusionStage.PARALLEL_ANALYSIS -> stringResource(R.string.reasoning_stage_analyzing)
                    FusionStage.CROSS_AUDIT -> stringResource(R.string.reasoning_stage_auditing)
                    FusionStage.AUTO_FIXING -> stringResource(R.string.stage_auto_fixing)
                    FusionStage.SYNTHESIZING -> stringResource(R.string.reasoning_stage_synthesizing)
                    else -> stringResource(R.string.reasoning_stage_thinking)
                }
                PulsingStatusPill(text = stageText)
            } else if (message.durationMs > 0L) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, engineColors.subtleBorder)
                ) {
                    Text(
                        text = stringResource(R.string.timer_seconds_format, message.durationMs / 1000.0),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Live Dual-Engine Parallel Progress Cards while Fusion is active
        if (message.mode == EngineMode.FUSION && message.isStreaming &&
            (message.activeStage == FusionStage.PARALLEL_ANALYSIS || message.activeStage == FusionStage.CROSS_AUDIT)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ParallelEngineCard(
                        title = stringResource(R.string.reasoning_astra_title),
                        subtitle = stringResource(R.string.reasoning_stage_analyzing),
                        accentColor = engineColors.astra,
                        isDone = message.astraThought.isNotBlank(),
                        icon = Icons.Outlined.Terminal,
                        modifier = Modifier.weight(1f)
                    )
                    ParallelEngineCard(
                        title = stringResource(R.string.reasoning_opus_title),
                        subtitle = stringResource(R.string.reasoning_stage_strategizing),
                        accentColor = engineColors.opus,
                        isDone = message.opusThought.isNotBlank(),
                        icon = Icons.Outlined.Psychology,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (message.activeStage == FusionStage.CROSS_AUDIT) {
                    ParallelEngineCard(
                        title = stringResource(R.string.reasoning_audit_title),
                        subtitle = stringResource(R.string.reasoning_stage_auditing),
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        isDone = message.auditThought.isNotBlank(),
                        icon = Icons.Outlined.VerifiedUser,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Collapsible Astra x Opus + Audit Reasoning Drawer for Fusion Messages
        if (message.mode == EngineMode.FUSION && hasReasoning &&
            !(message.isStreaming && (message.activeStage == FusionStage.PARALLEL_ANALYSIS || message.activeStage == FusionStage.CROSS_AUDIT))
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, engineColors.subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { reasoningExpanded = !reasoningExpanded }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("toggle_reasoning_accordion"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = stringResource(R.string.cd_toggle_reasoning),
                                tint = engineColors.opus,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.reasoning_header),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (reasoningExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = stringResource(R.string.cd_toggle_reasoning),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = reasoningExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (message.astraThought.isNotBlank()) {
                                ThoughtTrackCard(
                                    title = stringResource(R.string.reasoning_astra_title),
                                    content = message.astraThought,
                                    accent = engineColors.astra,
                                    container = engineColors.astraContainer.copy(alpha = 0.55f)
                                )
                            }
                            if (message.opusThought.isNotBlank()) {
                                ThoughtTrackCard(
                                    title = stringResource(R.string.reasoning_opus_title),
                                    content = message.opusThought,
                                    accent = engineColors.opus,
                                    container = engineColors.opusContainer.copy(alpha = 0.55f)
                                )
                            }
                            if (message.auditThought.isNotBlank()) {
                                ThoughtTrackCard(
                                    title = stringResource(R.string.reasoning_audit_title),
                                    content = message.auditThought,
                                    accent = MaterialTheme.colorScheme.tertiary,
                                    container = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Main Response Body
        if (message.content.isNotBlank()) {
            MarkdownText(
                markdown = message.content,
                onCodeCopied = onCodeCopied,
                onSaveFile = onSaveFile,
                onShareFile = onShareFile,
                onFixFile = onFixFile,
                onSaveArchive = onSaveArchive,
                onShareArchive = onShareArchive,
                onOpenArchive = onOpenArchive,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (message.isStreaming &&
            message.activeStage != FusionStage.PARALLEL_ANALYSIS &&
            message.activeStage != FusionStage.CROSS_AUDIT
        ) {
            TypingShimmerBars(mode = message.mode)
        }

        // Action Bar (only after completion)
        if (!message.isStreaming && message.content.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = { onCopy(message.content) },
                    modifier = Modifier.testTag("copy_message_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_message),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onToggleSpeak(message) },
                    modifier = Modifier.testTag("speak_message_button")
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = if (isSpeaking) {
                            stringResource(R.string.cd_stop_reading)
                        } else {
                            stringResource(R.string.cd_read_aloud)
                        },
                        tint = if (isSpeaking) engineColors.astra else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onShare(message.content) },
                    modifier = Modifier.testTag("share_message_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.cd_share_message),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { showModeMenu = true },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("regenerate_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.cd_regenerate_message),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showModeMenu,
                        onDismissRequest = { showModeMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.mode_fusion_full)) },
                            leadingIcon = { EngineBadgeDot(EngineMode.FUSION) },
                            onClick = {
                                showModeMenu = false
                                onRegenerate(message, EngineMode.FUSION)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.mode_astra_full)) },
                            leadingIcon = { EngineBadgeDot(EngineMode.ASTRA) },
                            onClick = {
                                showModeMenu = false
                                onRegenerate(message, EngineMode.ASTRA)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.mode_opus_full)) },
                            leadingIcon = { EngineBadgeDot(EngineMode.OPUS) },
                            onClick = {
                                showModeMenu = false
                                onRegenerate(message, EngineMode.OPUS)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EngineBadgeDot(
    mode: EngineMode,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    val brush = when (mode) {
        EngineMode.FUSION -> Brush.linearGradient(listOf(engineColors.astra, engineColors.opus))
        EngineMode.ASTRA -> Brush.linearGradient(listOf(engineColors.astra, engineColors.astra))
        EngineMode.OPUS -> Brush.linearGradient(listOf(engineColors.opus, engineColors.opus))
    }
    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(brush)
    )
}

@Composable
private fun ParallelEngineCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    isDone: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (isDone) accentColor.copy(alpha = 0.7f) else LocalEngineColors.current.subtleBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (isDone) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = if (isDone) "Selesai" else subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun ThoughtTrackCard(
    title: String,
    content: String,
    accent: Color,
    container: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = container,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = accent
            )
            MarkdownText(
                markdown = content,
                baseStyle = MaterialTheme.typography.bodySmall,
                textColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun PulsingStatusPill(text: String) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.alpha(alpha)
    )
}

@Composable
private fun TypingShimmerBars(mode: EngineMode) {
    val engineColors = LocalEngineColors.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "barAlpha"
    )
    val accent = when (mode) {
        EngineMode.FUSION -> Brush.horizontalGradient(listOf(engineColors.astra, engineColors.opus))
        EngineMode.ASTRA -> Brush.horizontalGradient(listOf(engineColors.astra, engineColors.astra.copy(alpha = 0.4f)))
        EngineMode.OPUS -> Brush.horizontalGradient(listOf(engineColors.opus, engineColors.opus.copy(alpha = 0.4f)))
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .alpha(alpha)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(accent)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.62f)
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        )
    }
}
