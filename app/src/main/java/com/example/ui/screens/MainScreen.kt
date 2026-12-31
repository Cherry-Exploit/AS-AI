package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ai.ArchiveEngine
import com.example.data.ai.ArchiveFormat
import com.example.data.ai.FileInspector
import com.example.data.ai.ImageUtils
import com.example.data.ai.TtsManager
import com.example.data.ai.VirtualFileEntry
import com.example.data.model.AppTab
import com.example.data.model.ChatMessageUi
import com.example.data.model.EngineMode
import com.example.data.model.StarterPrompt
import com.example.ui.components.ChatComposer
import com.example.ui.components.EngineBadgeDot
import com.example.ui.components.HistoryDrawerContent
import com.example.ui.components.MessageItem
import com.example.ui.components.SettingsSheet
import com.example.ui.components.WelcomeHero
import com.example.ui.theme.LocalEngineColors
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    uiState: MainUiState,
    viewModel: ChatViewModel,
    studioViewModel: StudioViewModel,
    ttsManager: TtsManager
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val appName = stringResource(R.string.app_name)
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    val studioState by studioViewModel.studioState.collectAsStateWithLifecycle()
    val toolsState by studioViewModel.toolsState.collectAsStateWithLifecycle()
    val speakingId by ttsManager.speakingMessageId.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(AppTab.CHAT) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val copiedMsg = stringResource(R.string.action_copied)
    val codeCopiedMsg = stringResource(R.string.action_code_copied)
    val cameraDeniedMsg = stringResource(R.string.error_camera_permission)
    val speechUnavailableMsg = stringResource(R.string.error_speech_unavailable)
    val ttsUnavailableMsg = stringResource(R.string.error_tts_unavailable)

    val showToast: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    val onSaveFile: (String, String) -> Unit = { fileName, content ->
        scope.launch {
            val res = FileInspector.saveGeneratedFileToDownloads(context, fileName, content)
            res.onSuccess { path ->
                showToast(resources.getString(R.string.file_saved_toast, path))
            }.onFailure { err ->
                showToast(resources.getString(R.string.file_save_failed_toast, err.localizedMessage ?: "error"))
            }
        }
    }

    val onShareFile: (String, String) -> Unit = { fileName, content ->
        FileInspector.shareGeneratedFile(context, fileName, content)
    }

    val onFixFile: (String, String) -> Unit = { fileName, content ->
        activeTab = AppTab.CHAT
        viewModel.requestFixFile(fileName, content)
    }

    val onSaveArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit = { baseName, format, entries ->
        scope.launch {
            val res = ArchiveEngine.buildArchiveToDownloads(context, baseName, format, entries)
            res.onSuccess { path ->
                showToast(resources.getString(R.string.pack_saved_toast, path))
            }.onFailure { err ->
                showToast(resources.getString(R.string.pack_failed_toast, err.localizedMessage ?: "error"))
            }
        }
    }

    val onShareArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit = { baseName, format, entries ->
        scope.launch {
            val res = ArchiveEngine.buildArchiveForShare(context, baseName, format, entries)
            res.onSuccess { uri ->
                ArchiveEngine.launchShareArchive(context, uri, format, "$baseName${format.label}")
            }.onFailure { err ->
                showToast(resources.getString(R.string.pack_failed_toast, err.localizedMessage ?: "error"))
            }
        }
    }

    val onOpenArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit = { baseName, format, entries ->
        scope.launch {
            // Also persist a permanent copy to Download/AstraOpus so the user always keeps it
            val dlRes = ArchiveEngine.buildArchiveToDownloads(context, baseName, format, entries)
            dlRes.onSuccess { path ->
                showToast(resources.getString(R.string.pack_saved_toast, path))
            }
            val shareRes = ArchiveEngine.buildArchiveForShare(context, baseName, format, entries)
            shareRes.onSuccess { uri ->
                ArchiveEngine.launchOpenArchive(context, uri, format, "$baseName${format.label}")
            }.onFailure { err ->
                showToast(resources.getString(R.string.pack_failed_toast, err.localizedMessage ?: "error"))
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImage(uri)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachDocument(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            pendingCameraUri?.let { viewModel.attachImage(it) }
        }
    }

    val launchCamera: () -> Unit = {
        val captureUri = ImageUtils.createCameraCaptureUri(context)
        pendingCameraUri = captureUri
        takePictureLauncher.launch(captureUri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            viewModel.showErrorMessage(cameraDeniedMsg)
        }
    }

    val requestCameraCapture: () -> Unit = {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            launchCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.appendVoiceText(spoken)
            }
        }
    }

    val launchVoiceInput: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan perintah atau pertanyaan Anda…")
        }
        val launched = runCatching { speechLauncher.launch(intent) }.isSuccess
        if (!launched) {
            viewModel.showErrorMessage(speechUnavailableMsg)
        }
    }

    // Any format file picker up to 1 GB (checked in FileInspector)
    val launchDocumentPicker: () -> Unit = {
        documentPickerLauncher.launch(arrayOf("*/*"))
    }

    val shareText: (String) -> Unit = { text ->
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(sendIntent, appName))
    }

    val copyText: (String) -> Unit = { text ->
        clipboard.setText(AnnotatedString(text))
        showToast(copiedMsg)
    }

    val onCodeCopied: () -> Unit = {
        showToast(codeCopiedMsg)
    }

    val onToggleSpeak: (ChatMessageUi) -> Unit = { msg ->
        val ok = ttsManager.toggleSpeak(msg.id, msg.content)
        if (!ok) {
            showToast(ttsUnavailableMsg)
        }
    }

    if (drawerState.isOpen) {
        BackHandler { scope.launch { drawerState.close() } }
    } else if (activeTab != AppTab.CHAT && toolsState.activeTool == null) {
        BackHandler { activeTab = AppTab.CHAT }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        val engineColors = LocalEngineColors.current
        val activePluginsCount = remember(uiState.plugins) { uiState.plugins.count { it.isEnabled } }

        val activeWorkspace: @Composable (Modifier) -> Unit = { contentMod ->
            Scaffold(
                modifier = contentMod,
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopWorkspaceBar(
                        activeTab = activeTab,
                        selectedMode = uiState.selectedMode,
                        isOfflineMode = uiState.preferences.offlineModeOnly,
                        showMenuButton = !isExpanded && activeTab == AppTab.CHAT,
                        showNewChatButton = activeTab == AppTab.CHAT && uiState.messages.isNotEmpty(),
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenSettings = { viewModel.setSettingsOpen(true) },
                        onNewChat = { viewModel.startNewChat() }
                    )
                },
                bottomBar = {
                    // Hide bottom navigation bar when keyboard is open so composer sits flush above IME
                    if (!isExpanded && !isImeVisible) {
                        Column {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = engineColors.subtleBorder.copy(alpha = 0.65f)
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    val (labelRes, selectedIcon, unselectedIcon) = tabMeta(tab)
                                    val isOpusTab = tab == AppTab.IMAGE_STUDIO || tab == AppTab.PLUGINS
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) selectedIcon else unselectedIcon,
                                                contentDescription = stringResource(labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = if (isOpusTab) engineColors.opus else engineColors.astra,
                                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                            indicatorColor = if (isOpusTab) {
                                                engineColors.opusContainer
                                            } else {
                                                engineColors.astraContainer
                                            },
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .then(
                            if (isExpanded && !isImeVisible) Modifier.navigationBarsPadding()
                            else Modifier
                        )
                ) {
                    when (activeTab) {
                        AppTab.CHAT -> ChatTabContent(
                            uiState = uiState,
                            activePluginsCount = activePluginsCount,
                            isImeVisible = isImeVisible,
                            speakingId = speakingId,
                            onModeSelected = { viewModel.onModeSelected(it) },
                            onToggleWebSearch = { viewModel.updateWebSearchEnabled(!uiState.preferences.webSearchEnabled) },
                            onToggleAutoFix = { viewModel.updateAutoFixCodeEnabled(!uiState.preferences.autoFixCodeEnabled) },
                            onOpenPluginsTab = { activeTab = AppTab.PLUGINS },
                            onStarterClick = { starter ->
                                viewModel.sendStarterPrompt(starter.prompt, starter.suggestedMode)
                            },
                            onInputChanged = { viewModel.onInputChanged(it) },
                            onPickGallery = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onCaptureCamera = requestCameraCapture,
                            onPickDocument = launchDocumentPicker,
                            onOpenImageStudio = { activeTab = AppTab.IMAGE_STUDIO },
                            onVoiceInputClick = launchVoiceInput,
                            onRemoveImage = { viewModel.removeAttachedImage() },
                            onRemoveDocument = { viewModel.removeAttachedDocument() },
                            onSendClick = { viewModel.sendMessage() },
                            onStopClick = { viewModel.stopGeneration() },
                            onCopy = copyText,
                            onCodeCopied = onCodeCopied,
                            onShare = shareText,
                            onSaveFile = onSaveFile,
                            onShareFile = onShareFile,
                            onFixFile = onFixFile,
                            onSaveArchive = onSaveArchive,
                            onShareArchive = onShareArchive,
                            onOpenArchive = onOpenArchive,
                            onToggleSpeak = onToggleSpeak,
                            onEditUserMessage = { msg, text -> viewModel.editAndResendMessage(msg, text) },
                            onRegenerate = { msg, mode -> viewModel.regenerateMessage(msg, mode) },
                            onRetryError = { viewModel.retryLastRequest() },
                            onDismissError = { viewModel.dismissError() }
                        )

                        AppTab.IMAGE_STUDIO -> ImageStudioScreen(
                            uiState = studioState,
                            viewModel = studioViewModel,
                            onShowMessage = showToast,
                            modifier = Modifier.fillMaxSize()
                        )

                        AppTab.PLUGINS -> PluginsScreen(
                            plugins = uiState.plugins,
                            onTogglePlugin = { id, enabled -> viewModel.togglePlugin(id, enabled) },
                            onCreatePlugin = { n, d, c, i -> viewModel.createCustomPlugin(n, d, c, i) },
                            onUpdatePlugin = { p, n, d, c, i -> viewModel.updateCustomPlugin(p, n, d, c, i) },
                            onDeletePlugin = { id -> viewModel.deleteCustomPlugin(id) },
                            modifier = Modifier.fillMaxSize()
                        )

                        AppTab.TOOLS -> ToolsHubScreen(
                            uiState = toolsState,
                            viewModel = studioViewModel,
                            onCopy = copyText,
                            onCodeCopied = onCodeCopied,
                            onShare = shareText,
                            onSaveFile = onSaveFile,
                            onShareFile = onShareFile,
                            onFixFile = onFixFile,
                            onSaveArchive = onSaveArchive,
                            onShareArchive = onShareArchive,
                            onOpenArchive = onOpenArchive,
                            onShowMessage = showToast,
                            onLaunchDocChat = {
                                activeTab = AppTab.CHAT
                                launchDocumentPicker()
                            },
                            onOpenInChat = { prompt, reply ->
                                viewModel.openToolResultInChat(prompt, reply)
                                activeTab = AppTab.CHAT
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        if (isExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.statusBarsPadding().navigationBarsPadding()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    AppTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val (labelRes, selectedIcon, unselectedIcon) = tabMeta(tab)
                        val isOpusTab = tab == AppTab.IMAGE_STUDIO || tab == AppTab.PLUGINS
                        NavigationRailItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) selectedIcon else unselectedIcon,
                                    contentDescription = stringResource(labelRes)
                                )
                            },
                            label = { Text(stringResource(labelRes)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = if (isOpusTab) engineColors.opus else engineColors.astra,
                                indicatorColor = if (isOpusTab) {
                                    engineColors.opusContainer
                                } else {
                                    engineColors.astraContainer
                                }
                            )
                        )
                    }
                }
                VerticalDivider(color = engineColors.subtleBorder)
                if (activeTab == AppTab.CHAT) {
                    HistoryDrawerContent(
                        conversations = uiState.conversations,
                        activeConversationId = uiState.activeConversationId,
                        searchQuery = uiState.searchQuery,
                        onSearchChanged = { viewModel.onSearchQueryChanged(it) },
                        onNewChat = { viewModel.startNewChat() },
                        onSelectConversation = { viewModel.selectConversation(it) },
                        onDeleteConversation = { viewModel.deleteConversation(it) },
                        onOpenSettings = { viewModel.setSettingsOpen(true) },
                        modifier = Modifier.width(280.dp)
                    )
                    VerticalDivider(color = engineColors.subtleBorder)
                }
                activeWorkspace(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = activeTab == AppTab.CHAT,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.widthIn(max = 310.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        HistoryDrawerContent(
                            conversations = uiState.conversations,
                            activeConversationId = uiState.activeConversationId,
                            searchQuery = uiState.searchQuery,
                            onSearchChanged = { viewModel.onSearchQueryChanged(it) },
                            onNewChat = {
                                viewModel.startNewChat()
                                activeTab = AppTab.CHAT
                                scope.launch { drawerState.close() }
                            },
                            onSelectConversation = { id ->
                                viewModel.selectConversation(id)
                                activeTab = AppTab.CHAT
                                scope.launch { drawerState.close() }
                            },
                            onDeleteConversation = { viewModel.deleteConversation(it) },
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                viewModel.setSettingsOpen(true)
                            }
                        )
                    }
                }
            ) {
                activeWorkspace(Modifier.fillMaxSize())
            }
        }
    }

    if (uiState.isSettingsOpen) {
        SettingsSheet(
            preferences = uiState.preferences,
            onDismiss = { viewModel.setSettingsOpen(false) },
            onSelectDefaultMode = { viewModel.updateDefaultMode(it) },
            onSelectThinkingDepth = { viewModel.updateThinkingDepth(it) },
            onSelectTaskFocus = { viewModel.updateTaskFocus(it) },
            onSelectTheme = { viewModel.updateThemePreference(it) },
            onToggleShowReasoning = { viewModel.updateShowReasoningByDefault(it) },
            onToggleWebSearch = { viewModel.updateWebSearchEnabled(it) },
            onToggleAutoFix = { viewModel.updateAutoFixCodeEnabled(it) },
            onToggleOfflineMode = { viewModel.updateOfflineModeOnly(it) }
        )
    }
}

private fun tabMeta(tab: AppTab) = when (tab) {
    AppTab.CHAT -> Triple(R.string.nav_chat, Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline)
    AppTab.IMAGE_STUDIO -> Triple(R.string.nav_image, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)
    AppTab.PLUGINS -> Triple(R.string.nav_plugins, Icons.Filled.Extension, Icons.Outlined.Extension)
    AppTab.TOOLS -> Triple(R.string.nav_tools, Icons.Filled.GridView, Icons.Outlined.GridView)
}

@Composable
private fun TopWorkspaceBar(
    activeTab: AppTab,
    selectedMode: EngineMode,
    isOfflineMode: Boolean,
    showMenuButton: Boolean,
    showNewChatButton: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewChat: () -> Unit
) {
    val engineColors = LocalEngineColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showMenuButton) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier.testTag("open_drawer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Menu,
                            contentDescription = stringResource(R.string.cd_open_drawer),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EngineBadgeDot(mode = selectedMode)
                    Text(
                        text = stringResource(R.string.brand_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isOfflineMode) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = stringResource(R.string.badge_offline_local),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (activeTab == AppTab.CHAT) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selectedMode == EngineMode.OPUS) {
                                engineColors.opusContainer
                            } else {
                                engineColors.astraContainer
                            }
                        ) {
                            Text(
                                text = when (selectedMode) {
                                    EngineMode.FUSION -> stringResource(R.string.brand_badge)
                                    EngineMode.ASTRA -> "ASTRA"
                                    EngineMode.OPUS -> "OPUS"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selectedMode == EngineMode.OPUS) {
                                    engineColors.opus
                                } else {
                                    engineColors.astra
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("top_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showNewChatButton) {
                    IconButton(
                        onClick = onNewChat,
                        modifier = Modifier.testTag("top_new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddComment,
                            contentDescription = stringResource(R.string.cd_new_chat),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = engineColors.subtleBorder.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun ChatTabContent(
    uiState: MainUiState,
    activePluginsCount: Int,
    isImeVisible: Boolean,
    speakingId: Long?,
    onModeSelected: (EngineMode) -> Unit,
    onToggleWebSearch: () -> Unit,
    onToggleAutoFix: () -> Unit,
    onOpenPluginsTab: () -> Unit,
    onStarterClick: (StarterPrompt) -> Unit,
    onInputChanged: (String) -> Unit,
    onPickGallery: () -> Unit,
    onCaptureCamera: () -> Unit,
    onPickDocument: () -> Unit,
    onOpenImageStudio: () -> Unit,
    onVoiceInputClick: () -> Unit,
    onRemoveImage: () -> Unit,
    onRemoveDocument: () -> Unit,
    onSendClick: () -> Unit,
    onStopClick: () -> Unit,
    onCopy: (String) -> Unit,
    onCodeCopied: () -> Unit,
    onShare: (String) -> Unit,
    onSaveFile: (String, String) -> Unit,
    onShareFile: (String, String) -> Unit,
    onFixFile: (String, String) -> Unit,
    onSaveArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit,
    onShareArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit,
    onOpenArchive: (String, ArchiveFormat, List<VirtualFileEntry>) -> Unit,
    onToggleSpeak: (ChatMessageUi) -> Unit,
    onEditUserMessage: (ChatMessageUi, String) -> Unit,
    onRegenerate: (ChatMessageUi, EngineMode) -> Unit,
    onRetryError: () -> Unit,
    onDismissError: () -> Unit
) {
    val listState = rememberLazyListState()
    val lastMessageKey = uiState.messages.lastOrNull()?.let { "${it.id}_${it.content.length}" }
    LaunchedEffect(lastMessageKey, uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.scrollToItem(uiState.messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (uiState.messages.isEmpty()) {
                WelcomeHero(
                    selectedMode = uiState.selectedMode,
                    onModeSelected = onModeSelected,
                    onStarterClick = onStarterClick,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .widthIn(max = 780.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    items(
                        items = uiState.messages,
                        key = { if (it.isStreaming) "streaming_draft" else it.id }
                    ) { message ->
                        MessageItem(
                            message = message,
                            expandReasoningByDefault = uiState.preferences.showReasoningByDefault,
                            isBusy = uiState.isGenerating,
                            generationStartMs = uiState.generationStartMs,
                            isSpeaking = speakingId == message.id,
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
                            onEditUserMessage = onEditUserMessage,
                            onRegenerate = onRegenerate
                        )
                    }
                    item { Spacer(modifier = Modifier.height(6.dp)) }
                }
            }
        }

        AnimatedVisibility(visible = uiState.errorMessage != null) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 780.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = uiState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onRetryError,
                        modifier = Modifier.testTag("retry_error_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_retry),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    IconButton(onClick = onDismissError) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close_dialog),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Flush spacing when keyboard is visible so composer hugs the top edge of the IME
        Box(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = 6.dp,
                    bottom = if (isImeVisible) 4.dp else 10.dp
                )
        ) {
            ChatComposer(
                inputText = uiState.inputText,
                selectedMode = uiState.selectedMode,
                attachedImageUri = uiState.attachedImageUri,
                attachedDocument = uiState.attachedDocument,
                isGenerating = uiState.isGenerating,
                webSearchEnabled = uiState.preferences.webSearchEnabled,
                autoFixCodeEnabled = uiState.preferences.autoFixCodeEnabled,
                activePluginsCount = activePluginsCount,
                onInputChanged = onInputChanged,
                onModeSelected = onModeSelected,
                onToggleWebSearch = onToggleWebSearch,
                onToggleAutoFix = onToggleAutoFix,
                onOpenPluginsTab = onOpenPluginsTab,
                onPickGallery = onPickGallery,
                onCaptureCamera = onCaptureCamera,
                onPickDocument = onPickDocument,
                onOpenImageStudio = onOpenImageStudio,
                onVoiceInputClick = onVoiceInputClick,
                onRemoveImage = onRemoveImage,
                onRemoveDocument = onRemoveDocument,
                onSendClick = onSendClick,
                onStopClick = onStopClick
            )
        }
    }
}
