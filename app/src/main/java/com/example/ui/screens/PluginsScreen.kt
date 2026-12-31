package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PluginItem
import com.example.ui.theme.LocalEngineColors

@Composable
fun PluginsScreen(
    plugins: List<PluginItem>,
    onTogglePlugin: (Long, Boolean) -> Unit,
    onCreatePlugin: (name: String, description: String, category: String, instruction: String) -> Unit,
    onUpdatePlugin: (plugin: PluginItem, name: String, description: String, category: String, instruction: String) -> Unit,
    onDeletePlugin: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val engineColors = LocalEngineColors.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingPlugin by remember { mutableStateOf<PluginItem?>(null) }
    var pendingDeletePlugin by remember { mutableStateOf<PluginItem?>(null) }

    val activeCount = plugins.count { it.isEnabled }
    val customPlugins = plugins.filter { !it.isBuiltIn }
    val builtInPlugins = plugins.filter { it.isBuiltIn }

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
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.plugins_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = stringResource(R.string.plugins_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.size(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = engineColors.astraContainer,
                            border = BorderStroke(1.dp, engineColors.astra.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = stringResource(R.string.plugins_active_badge, activeCount),
                                style = MaterialTheme.typography.labelLarge,
                                color = engineColors.astra,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { showCreateDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = engineColors.opus,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("create_plugin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(stringResource(R.string.plugin_create))
                    }
                }
            }

            if (customPlugins.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.plugin_custom_tag),
                        style = MaterialTheme.typography.titleSmall,
                        color = engineColors.opus,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(customPlugins, key = { "custom_${it.id}" }) { plugin ->
                    PluginCard(
                        plugin = plugin,
                        onToggle = { onTogglePlugin(plugin.id, it) },
                        onEdit = { editingPlugin = plugin },
                        onDelete = { pendingDeletePlugin = plugin }
                    )
                }
            } else {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, engineColors.subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.plugin_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.plugin_built_in_tag),
                    style = MaterialTheme.typography.titleSmall,
                    color = engineColors.astra,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(builtInPlugins, key = { "builtin_${it.id}" }) { plugin ->
                PluginCard(
                    plugin = plugin,
                    onToggle = { onTogglePlugin(plugin.id, it) },
                    onEdit = null,
                    onDelete = null
                )
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }

    if (showCreateDialog) {
        PluginEditorDialog(
            title = stringResource(R.string.plugin_create_title),
            initialName = "",
            initialDescription = "",
            initialCategory = "Kustom",
            initialInstruction = "",
            onDismiss = { showCreateDialog = false },
            onSave = { name, desc, cat, inst ->
                onCreatePlugin(name, desc, cat, inst)
                showCreateDialog = false
            }
        )
    }

    editingPlugin?.let { plugin ->
        PluginEditorDialog(
            title = stringResource(R.string.plugin_edit_title),
            initialName = plugin.name,
            initialDescription = plugin.description,
            initialCategory = plugin.category,
            initialInstruction = plugin.instruction,
            onDismiss = { editingPlugin = null },
            onSave = { name, desc, cat, inst ->
                onUpdatePlugin(plugin, name, desc, cat, inst)
                editingPlugin = null
            }
        )
    }

    pendingDeletePlugin?.let { plugin ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlugin = null },
            title = { Text(stringResource(R.string.plugin_delete_title)) },
            text = { Text(stringResource(R.string.plugin_delete_body, plugin.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlugin(plugin.id)
                        pendingDeletePlugin = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlugin = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun PluginCard(
    plugin: PluginItem,
    onToggle: (Boolean) -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val engineColors = LocalEngineColors.current
    val accent = if (plugin.isBuiltIn) engineColors.astra else engineColors.opus

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (plugin.isEnabled) 1.3.dp else 1.dp,
            color = if (plugin.isEnabled) accent.copy(alpha = 0.6f) else engineColors.subtleBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plugin_card_${plugin.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plugin.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = plugin.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
                Switch(
                    checked = plugin.isEnabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.background,
                        checkedTrackColor = accent
                    ),
                    modifier = Modifier.testTag("plugin_switch_${plugin.id}")
                )
            }

            Text(
                text = plugin.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (onEdit != null && onDelete != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("plugin_edit_${plugin.id}")) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.cd_edit_plugin),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("plugin_delete_${plugin.id}")) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_plugin),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginEditorDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    initialCategory: String,
    initialInstruction: String,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String, category: String, instruction: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    var category by remember { mutableStateOf(initialCategory) }
    var instruction by remember { mutableStateOf(initialInstruction) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.plugin_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.plugin_desc_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(stringResource(R.string.plugin_category_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    label = { Text(stringResource(R.string.plugin_instruction_hint)) },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, description, category, instruction) },
                enabled = name.isNotBlank() && instruction.isNotBlank()
            ) {
                Text(stringResource(R.string.plugin_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
