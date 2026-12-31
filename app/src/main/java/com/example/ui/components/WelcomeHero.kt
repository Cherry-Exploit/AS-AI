package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.DEFAULT_STARTER_PROMPTS
import com.example.data.model.EngineMode
import com.example.data.model.StarterPrompt
import com.example.ui.theme.LocalEngineColors

@Composable
fun WelcomeHero(
    selectedMode: EngineMode,
    onModeSelected: (EngineMode) -> Unit,
    onStarterClick: (StarterPrompt) -> Unit,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_fusion_hero)
    } else {
        null
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(168.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                engineColors.astra.copy(alpha = if (engineColors.isDark) 0.16f else 0.10f),
                                engineColors.opus.copy(alpha = if (engineColors.isDark) 0.10f else 0.06f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            ) {
                AsyncImage(
                    model = R.drawable.img_fusion_hero,
                    contentDescription = stringResource(R.string.cd_hero_artwork),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(136.dp)
                        .clip(CircleShape)
                )
            }
        }

        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(max = 500.dp)
            ) {
                Text(
                    text = stringResource(R.string.welcome_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.welcome_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Interactive 3-Engine Selector Cards
        item {
            Column(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeSelectCard(
                        title = stringResource(R.string.mode_fusion),
                        caption = "Analitis + Strategis",
                        mode = EngineMode.FUSION,
                        selected = selectedMode == EngineMode.FUSION,
                        icon = Icons.Outlined.AutoAwesome,
                        onClick = { onModeSelected(EngineMode.FUSION) },
                        modifier = Modifier.weight(1f).testTag("welcome_mode_fusion")
                    )
                    ModeSelectCard(
                        title = stringResource(R.string.mode_astra),
                        caption = "Kode & Logika",
                        mode = EngineMode.ASTRA,
                        selected = selectedMode == EngineMode.ASTRA,
                        icon = Icons.Outlined.Terminal,
                        onClick = { onModeSelected(EngineMode.ASTRA) },
                        modifier = Modifier.weight(1f).testTag("welcome_mode_astra")
                    )
                    ModeSelectCard(
                        title = stringResource(R.string.mode_opus),
                        caption = "Kreatif & Ide",
                        mode = EngineMode.OPUS,
                        selected = selectedMode == EngineMode.OPUS,
                        icon = Icons.Outlined.Psychology,
                        onClick = { onModeSelected(EngineMode.OPUS) },
                        modifier = Modifier.weight(1f).testTag("welcome_mode_opus")
                    )
                }

                // Active Mode Micro-Description
                Text(
                    text = when (selectedMode) {
                        EngineMode.FUSION -> stringResource(R.string.mode_fusion_desc)
                        EngineMode.ASTRA -> stringResource(R.string.mode_astra_desc)
                        EngineMode.OPUS -> stringResource(R.string.mode_opus_desc)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        // Starter Prompt Grid
        item {
            Column(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.starter_section_title).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )

                DEFAULT_STARTER_PROMPTS.forEach { starter ->
                    StarterPromptCard(
                        starter = starter,
                        onClick = { onStarterClick(starter) }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun ModeSelectCard(
    title: String,
    caption: String,
    mode: EngineMode,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    val accent = when (mode) {
        EngineMode.FUSION -> engineColors.astra
        EngineMode.ASTRA -> engineColors.astra
        EngineMode.OPUS -> engineColors.opus
    }
    val borderBrush = if (selected && mode == EngineMode.FUSION) {
        Brush.linearGradient(listOf(engineColors.astra, engineColors.opus))
    } else if (selected) {
        Brush.linearGradient(listOf(accent, accent))
    } else {
        Brush.linearGradient(listOf(engineColors.subtleBorder, engineColors.subtleBorder))
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.7f)
        },
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderBrush)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StarterPromptCard(
    starter: StarterPrompt,
    onClick: () -> Unit
) {
    val engineColors = LocalEngineColors.current
    val (icon, tint) = when (starter.id) {
        "arch_code" -> Icons.Outlined.Code to engineColors.astra
        "biz_strategy" -> Icons.Outlined.Lightbulb to engineColors.opus
        "deep_problem" -> Icons.Outlined.Hub to engineColors.astra
        else -> Icons.Outlined.EditNote to engineColors.opus
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag("starter_card_${starter.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, engineColors.subtleBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = starter.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = starter.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            EngineBadgeDot(mode = starter.suggestedMode)
        }
    }
}
