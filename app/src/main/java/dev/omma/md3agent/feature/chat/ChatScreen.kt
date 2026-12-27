package dev.omma.md3agent.feature.chat

import android.Manifest
import dev.omma.md3agent.feature.phoneuse.OwnScreenPill
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import dev.omma.md3agent.feature.models.ModelPickerSheet
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement as RowArrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Add
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.assistant.AttachMenuLayer
import dev.omma.md3agent.assistant.AttachMenuState
import dev.omma.md3agent.assistant.AttachPage
import dev.omma.md3agent.data.files.LibraryLocation
import dev.omma.md3agent.data.settings.AttachMenuStyle
import dev.omma.md3agent.data.settings.ChatAppearance
import dev.omma.md3agent.data.settings.ChatHeaderStyle
import dev.omma.md3agent.data.settings.TypingStyle
import dev.omma.md3agent.conversation.ApprovalDecision
import dev.omma.md3agent.feature.chat.lightbox.LightboxHost
import dev.omma.md3agent.ui.components.AgentAvatar
import dev.omma.md3agent.ui.components.appViewModel
import dev.omma.md3agent.ui.navigation.SlideBackHandler
import dev.omma.md3agent.ui.text.UiText
import dev.omma.md3agent.ui.text.asString
import dev.omma.md3agent.ui.text.resolve
import dev.omma.md3agent.voice.DictationState
import dev.omma.md3agent.voice.DictationViewModel
import dev.omma.md3agent.ui.avatar.AvatarHandoff
import dev.omma.md3agent.ui.avatar.KnockoutStage
import dev.omma.md3agent.ui.avatar.ProvideAgentLook
import dev.omma.md3agent.ui.avatar.TypingAttention
import dev.omma.md3agent.ui.avatar.knockoutArea
import dev.omma.md3agent.ui.avatar.knockoutObstacle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    chatId: String?,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenFolder: (LibraryLocation) -> Unit = {},
    onOpenSubagent: (chatId: String, incognito: Boolean) -> Unit = { _, _ -> },
    onOpenScreens: (familyId: String, selected: String?, incognito: Boolean) -> Unit = { _, _, _ -> },
    focusMessageId: String? = null,
) {
    var incognito by rememberSaveable { mutableStateOf(false) }
    val viewModel = appViewModel(key = "chat-$chatId-$incognito") { container ->
        val space = container.chatSpace(incognito)
        ChatViewModel(
            chatId, focusMessageId, space.chats, space.runner, space.attachments, container.approvals, container.prompts, container.settings,
            container.modelCatalog, container.applicationScope, container::newSpeechSynthesizer, incognito = incognito,
            history = container.fileHistory, rollback = container.changeRollback,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (chatId != null && state.parentChatId != null) {
        SubagentScreen(chatId, incognito, onBack, onOpenChat, onOpenFolder, onOpenScreen = { family, id -> onOpenScreens(family, id, incognito) })
        return
    }
    val subagents by viewModel.subagents.collectAsStateWithLifecycle()
    val screenContext = LocalContext.current
    val phoneScreens = remember(screenContext) { (screenContext.applicationContext as App).container.phoneControl.screens }
    val openScreens by phoneScreens.open.collectAsStateWithLifecycle()
    val lastFrames by phoneScreens.lastFrames.collectAsStateWithLifecycle()
    val mainScreen = if (state.chatId in openScreens) 1 else 0
    val showScreen: (String?) -> Unit = { selected -> state.chatId?.let { onOpenScreens(it, selected, state.incognito) } }
    var openedSubagents by rememberSaveable { mutableStateOf<String?>(null) }
    val error by viewModel.errors.collectAsStateWithLifecycle()
    val speechError by viewModel.speechError.collectAsStateWithLifecycle()
    val speakingId by viewModel.speakingId.collectAsStateWithLifecycle()
    val prompt by viewModel.pendingPrompt.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
    val context = LocalContext.current
    var input by rememberSaveable { mutableStateOf(viewModel.draft()) }
    val updateInput = { text: String ->
        input = text
        viewModel.saveDraft(text)
    }
    var pickingModel by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchIndex by rememberSaveable { mutableStateOf(0) }
    var searchNonce by rememberSaveable { mutableStateOf(0) }
    var showingChanges by rememberSaveable { mutableStateOf(false) }
    val searchMatches = remember(state.messages, searchQuery, searching) {
        if (searching) InChatSearch.matches(state.messages, searchQuery) else emptyList()
    }
    val searchCurrent = if (searchMatches.isEmpty()) -1 else searchIndex.coerceIn(0, searchMatches.lastIndex)
    val deletedMessage by viewModel.deletedMessages.collectAsStateWithLifecycle()
    val undoLabel = stringResource(R.string.home_undo)
    val deletedLabel = stringResource(R.string.chat_message_deleted)
    LaunchedEffect(deletedMessage) {
        if (deletedMessage == null) return@LaunchedEffect
        val result = snackbarHost.showSnackbar(deletedLabel, actionLabel = undoLabel, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDeleteMessage() else viewModel.consumeDeletedMessage()
    }
    var jailbreaking by rememberSaveable { mutableStateOf(false) }
    var showingContext by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var stashedDraft by rememberSaveable { mutableStateOf("") }
    val attachMenu = remember { AttachMenuState() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val library = (context.applicationContext as App).container.library
    val jailbreakSettings by remember(context) {
        (context.applicationContext as App).container.settings.settings.map { it.jailbreaks }
    }.collectAsStateWithLifecycle(initialValue = null)
    val forkTitle = stringResource(R.string.chat_fork_title, state.title.asString())
    val typingAttention = remember { TypingAttention() }
    val knockout = remember { KnockoutStage() }
    val handoff = remember { AvatarHandoff() }
    val sendEntrance = remember { SendEntrance() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { knockout.abort() }
    val hasMessages = state.messages.isNotEmpty()
    val density = LocalDensity.current
    var composerHeight by remember { mutableStateOf(ComposerClearance) }
    // The handoff flies the empty-state avatar into the first reply. With
    // the agent avatar turned off (appearance.showAvatar) it must not play
    // at all: previously the big avatar jumped across the screen on send
    // and then vanished, because only the message-side avatar honoured
    // the setting. Settings arrive atomically with the messages, so the
    // value read here when hasMessages flips is the loaded one.
    val showAgentAvatar = state.appearance.showAvatar
    LaunchedEffect(hasMessages) {
        if (chatId == null && hasMessages && showAgentAvatar && !knockout.isPlaying) handoff.play()
    }
    val subagentGroups = remember(state.messages, subagents) { SubagentList.groups(state.messages, subagents) }
    val currentSubagents = remember(state.messages, subagents) { SubagentList.current(state.messages, subagents) }
    val dockedSubagents = when (val group = openedSubagents) {
        null, CURRENT_SUBAGENTS -> currentSubagents
        ALL_SUBAGENTS -> subagents.asReversed()
        else -> subagentGroups[group].orEmpty()
    }
    if (dockedSubagents.isEmpty()) openedSubagents = null
    val openSubagent = { id: String -> onOpenSubagent(id, state.incognito) }
    val subagentLinks = remember(subagentGroups, subagents) {
        SubagentLinks(
            groups = subagentGroups,
            onOpenGroup = { replyId -> subagentGroups[replyId].orEmpty().let { group -> if (group.size == 1) openSubagent(group.single().id) else openedSubagents = replyId } },
        )
    }
    BackHandler(enabled = openedSubagents != null) { openedSubagents = null }
    val pickAttachment = rememberAttachPicker(viewModel::attach)
    val composerFocus = remember { FocusRequester() }
    LaunchedEffect(editingId) {
        if (editingId != null) runCatching { composerFocus.requestFocus() }
    }
    val startEdit = { message: ChatItem.User ->
        if (editingId == null) stashedDraft = input
        editingId = message.id
        updateInput(message.content)
    }
    val finishEdit = {
        editingId = null
        updateInput(stashedDraft)
        stashedDraft = ""
    }
    val selectVersion = { messageId: String ->
        if (editingId != null) finishEdit()
        viewModel.selectVersion(messageId)
    }
    val openPanel = {
        keyboard?.hide()
        focusManager.clearFocus()
        attachMenu.open()
    }
    val compactAttachMenu: @Composable ColumnScope.(() -> Unit) -> Unit = { close ->
        CompactAttachItems(
            onSource = { source ->
                close()
                pickAttachment(source)
            },
            onAppFiles = {
                close()
                attachMenu.open(AttachPage.APP_FILES)
            },
        )
    }
    SlideBackHandler(enabled = attachMenu.isOpen, back = attachMenu.slide) {
        attachMenu.back()
        if (attachMenu.isOpen) attachMenu.slide.release()
    }
    BackHandler(enabled = editingId != null && !attachMenu.isOpen) { finishEdit() }
    var confirmingLeave by rememberSaveable { mutableStateOf(false) }
    val needsLeaveConfirmation = state.incognito && hasMessages
    val leave = { if (needsLeaveConfirmation) confirmingLeave = true else onBack() }
    BackHandler(enabled = needsLeaveConfirmation && editingId == null && !attachMenu.isOpen) { confirmingLeave = true }
    if (confirmingLeave) {
        IncognitoLeaveDialogNoHaptics(onConfirm = { confirmingLeave = false; onBack() }, onDismiss = { confirmingLeave = false })
    }
    val activity = LocalActivity.current
    val screenProtected = state.incognito && state.blockScreenshots
    DisposableEffect(screenProtected) {
        if (screenProtected) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (screenProtected) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val dictationModel = appViewModel(key = "dictation-$chatId") { DictationViewModel(it.newVoiceRecorder(), it.transcriptions, it.settings, it.localSpeech) }
    val askMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) dictationModel.start() else dictationModel.fail(UiText.Resource(R.string.dictation_error_microphone_denied))
    }
    val dictation = rememberDictationControls(
        model = dictationModel,
        onTranscript = {
            updateInput(appendDictated(input, it))
            viewModel.noteDictation()
        },
        onPermissionMissing = { askMicrophone.launch(Manifest.permission.RECORD_AUDIO) },
    )

    LaunchedEffect(error) {
        error?.let {
            snackbarHost.showSnackbar(it.resolve(context))
            viewModel.consumeError()
        }
    }

    speechError?.let { SpeechErrorDialog(it, onDismiss = viewModel::consumeSpeechError) }

    if (pickingModel) {
        ModelPickerSheet(
            model = state.selection,
            agentId = state.agentId,
            onSelectModel = viewModel::selectModel,
            onSelectAgent = viewModel::selectAgent,
            onDismiss = { pickingModel = false },
            jailbreakId = state.jailbreakId,
            onSelectJailbreak = viewModel::setJailbreak,
        )
    }

    if (jailbreaking) {
        JailbreakPickerSheet(
            presets = jailbreakSettings?.available().orEmpty(),
            selectedId = state.jailbreakId,
            onPick = viewModel::setJailbreak,
            onDismiss = { jailbreaking = false },
        )
    }

    if (showingChanges) {
        state.chatId?.let { FileChangesSheet(chatId = it, onDismiss = { showingChanges = false }) }
    }

    val contextMeter = state.context
    if (showingContext && contextMeter != null) {
        ContextSheet(contextMeter, load = viewModel::contextBreakdown, onChangeLimit = viewModel::setContextWindow, onDismiss = { showingContext = false })
    }

    ProvideAgentLook(state.agentId) {
        LightboxHost {
            Box(Modifier.fillMaxSize()) {
                val overlayHeader = state.header != ChatHeaderStyle.CLASSIC
                val headerClearance = chatHeaderClearance(state)
                val topBar: @Composable (Modifier) -> Unit = { barModifier ->
                    // Until settings load the state is factory defaults
                    // (default alignment, avatar on): rendering it flashes
                    // a default header + avatar over the user's own setup.
                    if (state.isSettingsLoaded) ChatTopBar(
                        title = state.title.asString(),
                        state = state,
                        onBack = leave,
                        onPickModel = { pickingModel = true },
                        onOpenContext = { showingContext = true },
                        onJailbreak = { jailbreaking = true },
                        onRename = viewModel::rename,
                        onDelete = { if (state.incognito) onBack() else { viewModel.delete(); onBack() } },
                        onLookChange = viewModel::setLook,
                        onSearch = { searching = true },
                        onTogglePin = viewModel::togglePin,
                        onFileChanges = { showingChanges = true },
                        onToggleIncognito = { incognito = !incognito }.takeIf { chatId == null && !state.isStarted },
                        subagents = subagents,
                        onOpenSubagents = { openedSubagents = ALL_SUBAGENTS },
                        modifier = barModifier.graphicsLayer {
                            scaleX = state.layout.headerScale; scaleY = state.layout.headerScale
                            translationX = state.layout.headerOffsetXDp.dp.toPx()
                        },
                    )
                }
                Scaffold(
                    // The chat background (gradient included) paints the whole
                    // screen behind the header and composer; the scaffold
                    // itself must not add an opaque surface band.
                    containerColor = Color.Transparent,
                    topBar = { if (!overlayHeader) topBar(Modifier) },
                    snackbarHost = { SnackbarHost(snackbarHost) },
                    contentWindowInsets = if (overlayHeader) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
                ) { padding ->
                    Box(Modifier.fillMaxSize().chatBackground(state.appearance).padding(top = padding.calculateTopPadding()).imePadding().knockoutArea(knockout)) {
                        val isEmpty = state.messages.isEmpty()
                        if (!isEmpty && state.isSettingsLoaded) {
                          CompositionLocalProvider(LocalChatGestures provides state.gestures) {
                            MessageList(
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    scaleX = state.layout.messagesScale; scaleY = state.layout.messagesScale
                                    translationX = state.layout.messagesOffsetXDp.dp.toPx()
                                },
                                messages = state.messages,
                                showUsage = state.showTokenUsage,
                                typing = state.typing,
                                appearance = state.appearance,
                                speakingId = speakingId,
                                onRegenerate = viewModel::regenerate,
                                onContinue = viewModel::continueReply,
                                onToggleSpeech = viewModel::toggleSpeech,
                                onSend = viewModel::send,
                                onApproval = viewModel::respondToApproval,
                                bottomPadding = composerHeight + COMPOSER_GAP + if (currentSubagents.isEmpty() && mainScreen == 0) 0.dp else PILL_HEIGHT + DOCK_GAP,
                                topPadding = headerClearance,
                                scrollButtonPadding = composerHeight,
                                focusItemId = state.focusItemId,
                                onFocusShown = viewModel::focusShown,
                                avatarHandoff = handoff,
                                sendEntrance = sendEntrance,
                                onEdit = startEdit.takeUnless { state.isStreaming },
                                onSelectVersion = selectVersion.takeUnless { state.isStreaming },
                                onFork = { reply: ChatItem.Reply -> viewModel.fork(reply, forkTitle, onOpenChat) }.takeUnless { state.incognito },
                                canSpeak = state.canSpeak,
                                subagents = subagentLinks,
                                onDeleteMessage = viewModel::deleteMessage.takeUnless { state.isStreaming },
                                highlightItemId = searchMatches.getOrNull(searchCurrent),
                                scrollRequest = searchMatches.getOrNull(searchCurrent)?.let { it to searchNonce },
                                windowKey = state.chatId,
                            )
                          }
                        }
                        if (state.isSettingsLoaded && (isEmpty || (handoff.isActive && showAgentAvatar))) {
                            EmptyConversation(
                                Modifier.align(Alignment.Center).padding(top = headerClearance),
                                interactive = isEmpty,
                                typing = typingAttention,
                                listeningLevel = dictation.listeningLevel(),
                                knockout = knockout,
                                handoff = handoff,
                                showAvatar = showAgentAvatar,
                                showGreeting = state.appearance.showGreeting,
                                greetingScale = state.appearance.clampedGreetingScale,
                            )
                        }
                        val composerModifier = Modifier
                            .align(Alignment.BottomCenter)
                            .graphicsLayer {
                                scaleX = state.layout.composerScale; scaleY = state.layout.composerScale
                                translationX = state.layout.composerOffsetXDp.dp.toPx()
                                translationY = state.layout.composerOffsetYDp.dp.toPx()
                            }
                            .onSizeChanged { composerHeight = with(density) { it.height.toDp() } }
                            .knockoutObstacle(knockout, COMPOSER_OBSTACLE)
                            .composerScrim()
                            .navigationBarsPadding()
                            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)
                        if (searching) {
                            ChatSearchBar(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it; searchIndex = 0; searchNonce++ },
                                current = searchCurrent,
                                count = searchMatches.size,
                                onPrevious = {
                                    searchIndex = InChatSearch.previous(searchCurrent, searchMatches.size).coerceAtLeast(0)
                                    searchNonce++
                                },
                                onNext = {
                                    searchIndex = InChatSearch.next(searchCurrent, searchMatches.size).coerceAtLeast(0)
                                    searchNonce++
                                },
                                onClose = { searching = false; searchQuery = "" },
                                modifier = Modifier.align(Alignment.BottomCenter)
                                    .padding(start = 12.dp, end = 12.dp, bottom = composerHeight + COMPOSER_GAP + 8.dp),
                            )
                        }
                        val asked = prompt
                        if (asked != null) {
                            PromptPanel(asked, onAnswer = { viewModel.answerPrompt(asked, it) }, modifier = composerModifier)
                        } else {
                            Column(composerModifier) {
                                subagents.firstOrNull { it.approval != null }?.let { asking ->
                                    ApprovalCard(asking.approval!!, onDecision = { viewModel.respondToSubagent(asking, it) }, Modifier.padding(bottom = 8.dp), askedBy = asking.title)
                                }
                                if (editingId != null) EditBanner(onCancel = finishEdit)
                                ChatInput(
                                    text = input,
                                    onTextChange = updateInput,
                                    isStreaming = state.isStreaming,
                                    canSend = state.canSend(input),
                                    onSend = {
                                        val editing = editingId
                                        if (editing != null) {
                                            viewModel.edit(editing, input)
                                            finishEdit()
                                        } else {
                                            sendEntrance.arm()
                                            viewModel.send(input)
                                            updateInput("")
                                        }
                                    },
                                    onStop = viewModel::stop,
                                    attachments = state.pendingAttachments,
                                    isImporting = state.isImporting,
                                    onAttach = openPanel.takeIf { state.attachMenu == AttachMenuStyle.PANEL },
                                    attachIcon = MaterialSymbols.Rounded.Add,
                                    attachMenu = compactAttachMenu.takeIf { state.attachMenu == AttachMenuStyle.COMPACT },
                                    onRemoveAttachment = viewModel::removeAttachment,
                                    onPasteImages = viewModel::attach,
                                    dictation = dictation,
                                    composer = state.composer,
                                    focusRequester = composerFocus,
                                    onLetterTyped = typingAttention::onLetter,
                                )
                            }
                            if (openedSubagents != null) {
                                Box(Modifier.fillMaxSize().padding(bottom = composerHeight).pointerInput(Unit) { detectTapGestures { openedSubagents = null } })
                            }
                            FloatingSubagents(
                                subagents = dockedSubagents,
                                expanded = openedSubagents != null,
                                onExpand = { openedSubagents = CURRENT_SUBAGENTS },
                                actions = SubagentActions(onOpen = openSubagent, onStop = viewModel::stopSubagent, onStopAll = viewModel::stopSubagents, screens = openScreens, lastFrames = lastFrames, onShowScreen = showScreen),
                                modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 12.dp, bottom = composerHeight + DOCK_GAP),
                            )
                            if (dockedSubagents.isEmpty()) {
                                OwnScreenPill(
                                    count = mainScreen,
                                    onClick = { showScreen(state.chatId) },
                                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = composerHeight + DOCK_GAP),
                                )
                            }
                        }
                        if (overlayHeader) topBar(Modifier.align(Alignment.TopCenter))
                    }
                }
                AttachMenuLayer(
                    menu = attachMenu,
                    library = library,
                    onSource = { source ->
                        attachMenu.close()
                        pickAttachment(source)
                    },
                    onPickFiles = { files ->
                        attachMenu.close()
                        viewModel.attachFiles(files)
                    },
                )
            }
        }
    }
}

@Composable
fun MessageList(
    messages: List<ChatItem>,
    showUsage: Boolean,
    typing: TypingStyle,
    speakingId: String?,
    appearance: ChatAppearance = ChatAppearance(),
    onRegenerate: ((ChatItem.Reply) -> Unit)?,
    onContinue: (() -> Unit)?,
    onToggleSpeech: (ChatItem.Reply) -> Unit,
    onSend: (String) -> Unit,
    onApproval: (ToolCallUi, ApprovalDecision) -> Unit,
    modifier: Modifier = Modifier.fillMaxSize(),
    bottomPadding: Dp = ComposerClearance,
    topPadding: Dp = 0.dp,
    scrollButtonPadding: Dp = bottomPadding,
    focusItemId: String? = null,
    onFocusShown: () -> Unit = {},
    avatarHandoff: AvatarHandoff? = null,
    sendEntrance: SendEntrance? = null,
    onEdit: ((ChatItem.User) -> Unit)? = null,
    onSelectVersion: ((String) -> Unit)? = null,
    onFork: ((ChatItem.Reply) -> Unit)? = null,
    onDeleteMessage: ((ChatItem) -> Unit)? = null,
    /** Item to keep highlighted (current in-chat search match). */
    highlightItemId: String? = null,
    /** (itemId, nonce): scroll to the item whenever the nonce changes. */
    scrollRequest: Pair<String, Int>? = null,
    /** Resets the pagination window when the chat changes. */
    windowKey: String? = null,
    onLoadEarlier: (() -> Unit)? = null,
    canSpeak: Boolean = true,
    sendSignal: Int = 0,
    subagents: SubagentLinks? = null,
    userHeader: (@Composable () -> Unit)? = null,
) {
    val handoffTargetId = if (avatarHandoff?.isActive == true) messages.firstOrNull { it is ChatItem.Reply }?.id else null
    val newestId = messages.lastOrNull()?.id
    val newestUserId = messages.lastOrNull { it is ChatItem.User }?.id
    val listState = rememberLazyListState()
    val anchor = rememberScrollAnchor(listState)
    val atBottom by remember(anchor) { derivedStateOf { anchor.isAtBottom } }
    val scope = rememberCoroutineScope()
    val flash = remember { Animatable(0f) }
    var flashing by remember { mutableStateOf<String?>(null) }
    var versionJump by remember { mutableStateOf<VersionJump?>(null) }
    val flashColor = MaterialTheme.colorScheme.primaryContainer
    // Pagination window: only the newest WINDOW_PAGE items are handed to the
    // LazyColumn; scrolling towards the top (the end of the reversed list)
    // grows the window. Long chats no longer compose/measure their whole
    // history, and streaming updates touch a bounded list.
    var visibleCount by rememberSaveable(windowKey) { mutableStateOf(WINDOW_PAGE) }
    val shown = remember(messages, visibleCount) { messages.asReversed().take(visibleCount) }
    val currentMessages by rememberUpdatedState(messages)
    LaunchedEffect(listState, shown.size, messages.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible ->
                if (lastVisible >= shown.size - WINDOW_PREFETCH && shown.size < currentMessages.size) {
                    visibleCount += WINDOW_PAGE
                }
            }
    }
    fun ensureVisible(itemId: String): Int {
        val index = currentMessages.asReversed().indexOfFirst { it.id == itemId }
        if (index >= visibleCount) visibleCount = index + WINDOW_PAGE
        return index
    }
    LaunchedEffect(messages, versionJump) {
        val jump = versionJump ?: return@LaunchedEffect
        val index = messages.asReversed().indexOfFirst { it.id == jump.targetId }
        if (index >= 0) {
            listState.scrollToItem(index, -jump.offset)
            versionJump = null
        }
    }
    LaunchedEffect(scrollRequest) {
        val target = scrollRequest?.first ?: return@LaunchedEffect
        val index = ensureVisible(target)
        if (index >= 0) {
            // The pagination window may need a frame to grow first.
            kotlinx.coroutines.withTimeoutOrNull(SCROLL_WAIT_MS) {
                snapshotFlow { listState.layoutInfo.totalItemsCount }
                    .first { it > index }
            }
            listState.animateScrollToItem(index)
        }
    }
    LaunchedEffect(focusItemId) {
        val target = focusItemId ?: return@LaunchedEffect
        val index = ensureVisible(target)
        if (index >= 0) {
            kotlinx.coroutines.withTimeoutOrNull(SCROLL_WAIT_MS) {
                snapshotFlow { listState.layoutInfo.totalItemsCount }
                    .first { it > index }
            }
            listState.animateScrollToItem(index)
            flashing = target
            flash.snapTo(1f)
            flash.animateTo(0f, tween(FOCUS_FLASH_MS))
            flashing = null
        }
        onFocusShown()
    }
    CompositionLocalProvider(LocalChatAppearance provides appearance) {
    Box(modifier) {
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp + topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(appearance.scaledMessageGap, Alignment.Bottom),
        ) {
            items(shown, key = { it.id }, contentType = { if (it is ChatItem.User) 0 else 1 }) { item ->
                val keepingPlace = remember(anchor, item.id) { anchor.keepingPlace(item.id) }
                val placed = Modifier
                    .animateItem(
                        fadeInSpec = if (appearance.animations) {
                            tween(appearance.animationMillis(MESSAGE_ENTER_MS))
                        } else {
                            null
                        },
                        fadeOutSpec = null,
                        placementSpec = null,
                    )
                    .then(anchor.shifted)
                    .then(if (item.id == newestId) keepingPlace else Modifier)
                    .then(
                        when {
                            item.id == flashing -> Modifier.drawBehind {
                                drawRoundRect(flashColor.copy(alpha = flash.value), cornerRadius = CornerRadius(FOCUS_CORNER.toPx()))
                            }
                            item.id == highlightItemId -> Modifier.drawBehind {
                                drawRoundRect(flashColor.copy(alpha = SEARCH_HIGHLIGHT_ALPHA), cornerRadius = CornerRadius(FOCUS_CORNER.toPx()))
                            }
                            else -> Modifier
                        },
                    )
                Box(placed.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .then(appearance.columnWidth.maxWidth?.let { Modifier.widthIn(max = it) } ?: Modifier)
                        .fillMaxWidth(),
                ) {
                // Lambdas are remembered per item id (reading the latest item
                // and callbacks through updated state), so a streaming token
                // does not hand every visible message a fresh lambda and
                // force it to recompose.
                val currentItem by rememberUpdatedState(item)
                val currentCallbacks by rememberUpdatedState(
                    ItemCallbacks(onRegenerate, onToggleSpeech, onFork, onDeleteMessage, onSelectVersion),
                )
                val regenerate = remember(item.id, onRegenerate == null) {
                    if (onRegenerate == null) null
                    else ({ (currentItem as? ChatItem.Reply)?.let { currentCallbacks.onRegenerate?.invoke(it) }; Unit })
                }
                val toggleSpeech = remember(item.id) { { (currentItem as? ChatItem.Reply)?.let(currentCallbacks.onToggleSpeech); Unit } }
                val fork = remember(item.id) {
                    if (onFork == null) null else ({ (currentItem as? ChatItem.Reply)?.let { currentCallbacks.onFork?.invoke(it) }; Unit })
                }
                val deleteItem = remember(item.id) {
                    if (onDeleteMessage == null) null else ({ currentCallbacks.onDeleteMessage?.invoke(currentItem); Unit })
                }
                val selectVersion = remember(item.id, listState) {
                    if (onSelectVersion == null) {
                        null
                    } else {
                        { target: String ->
                            versionJump = listState.versionJump(from = item.id, target = target)
                            currentCallbacks.onSelectVersion?.invoke(target)
                            Unit
                        }
                    }
                }
                when (item) {
                    is ChatItem.User -> if (userHeader != null) {
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            userHeader()
                            UserMessage(item)
                        }
                    } else UserMessage(
                        item,
                        Modifier.sentEntrance(sendEntrance, item.id == newestUserId, item.id),
                        onEdit = onEdit,
                        onSelectVersion = selectVersion,
                        onDelete = deleteItem,
                    )
                    is ChatItem.SubagentNotice -> SubagentNoticeRow(item, subagents, Modifier)
                    is ChatItem.LoadEarlier -> LoadEarlierRow(onClick = { onLoadEarlier?.invoke() }, modifier = Modifier)
                    is ChatItem.Reply -> AssistantReply(
                        item,
                        showUsage = showUsage,
                        typing = typing,
                        isSpeaking = item.id == speakingId,
                        canSpeak = canSpeak,
                        onRegenerate = regenerate,
                        onContinue = onContinue,
                        onToggleSpeech = toggleSpeech,
                        onSend = onSend,
                        onApproval = onApproval,
                        modifier = Modifier,
                        avatarHandoff = avatarHandoff.takeIf { item.id == handoffTargetId },
                        onFork = fork,
                        onDelete = deleteItem,
                        subagents = subagents?.groups?.get(item.id).orEmpty(),
                        onOpenSubagents = { subagents?.onOpenGroup?.invoke(item.id) },
                    )
                }
                }
                }
            }
        }
        ScrollToBottomButton(
            visible = !atBottom,
            onClick = { scope.launch { listState.animateScrollToItem(0) } },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = scrollButtonPadding + SCROLL_BUTTON_MARGIN),
        )
    }
    }
}

@Composable
fun EmptyConversation(
    modifier: Modifier = Modifier,
    avatarSize: Dp = 96.dp,
    style: TextStyle = MaterialTheme.typography.displaySmallEmphasized,
    interactive: Boolean = false,
    typing: TypingAttention? = null,
    listeningLevel: Float? = null,
    knockout: KnockoutStage? = null,
    handoff: AvatarHandoff? = null,
    /** appearance.showAvatar: off means no agent avatar here either. */
    showAvatar: Boolean = true,
    /** appearance.showGreeting / greetingScale from the visual editor. */
    showGreeting: Boolean = true,
    greetingScale: Float = 1f,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (showAvatar) {
            AgentAvatar(
                isWorking = false,
                size = avatarSize,
                modifier = handoff?.avatarModifier() ?: Modifier,
                interactive = interactive,
                typing = typing,
                listeningLevel = listeningLevel,
                knockout = knockout,
            )
        }
        if (showGreeting) Text(
            rememberGreeting(),
            style = style.scaledBy(greetingScale),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = GREETING_MARGIN)
                .knockoutObstacle(knockout, GREETING_OBSTACLE)
                .graphicsLayer { alpha = handoff?.greetingAlpha ?: 1f },
        )
    }
}

private const val CURRENT_SUBAGENTS = "current"
private const val ALL_SUBAGENTS = "all"
private val DOCK_GAP = 4.dp

private class VersionJump(val targetId: String, val offset: Int)

private fun LazyListState.versionJump(from: String, target: String): VersionJump? =
    layoutInfo.visibleItemsInfo.firstOrNull { it.key == from }?.let { VersionJump(target, it.offset) }

private fun DictationControls.listeningLevel(): Float? =
    if (state is DictationState.Recording) levels.value.lastOrNull() ?: 0f else null

@Composable
private fun ListeningConversation(
    dictation: DictationControls,
    modifier: Modifier = Modifier,
    interactive: Boolean,
    typing: TypingAttention? = null,
    knockout: KnockoutStage? = null,
    handoff: AvatarHandoff? = null,
) {
    val listeningLevel = if (dictation.state is DictationState.Recording) {
        dictation.levels.value.lastOrNull() ?: 0f
    } else {
        null
    }
    EmptyConversation(
        modifier = modifier,
        interactive = interactive,
        typing = typing,
        listeningLevel = listeningLevel,
        knockout = knockout,
        handoff = handoff,
    )
}

/**
 * Backdrop for the composer: instead of an opaque surface rectangle (which
 * cut the chat gradient off in a hard horizontal stripe), a soft scrim that
 * starts fully transparent above the composer and only gradually tints
 * toward the surface colour at the very bottom, so the gradient runs
 * smoothly underneath the input field.
 */
@Composable
private fun Modifier.composerScrim(): Modifier {
    val surface = MaterialTheme.colorScheme.surface
    return drawBehind {
        val fade = COMPOSER_SCRIM_FADE.toPx()
        val total = size.height + fade
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to surface.copy(alpha = 0f),
                    fade / total to surface.copy(alpha = COMPOSER_SCRIM_MID_ALPHA),
                    1f to surface.copy(alpha = COMPOSER_SCRIM_BOTTOM_ALPHA),
                ),
                startY = -fade,
                endY = size.height,
            ),
            topLeft = Offset(0f, -fade),
            size = Size(size.width, total),
        )
    }
}

private val COMPOSER_SCRIM_FADE = 40.dp
private const val COMPOSER_SCRIM_MID_ALPHA = 0.32f
private const val COMPOSER_SCRIM_BOTTOM_ALPHA = 0.66f
private const val FOCUS_FLASH_MS = 1_600
private const val WINDOW_PAGE = 80
private const val SCROLL_WAIT_MS = 1_000L
private const val WINDOW_PREFETCH = 12
private const val SEARCH_HIGHLIGHT_ALPHA = 0.55f

private class ItemCallbacks(
    val onRegenerate: ((ChatItem.Reply) -> Unit)?,
    val onToggleSpeech: (ChatItem.Reply) -> Unit,
    val onFork: ((ChatItem.Reply) -> Unit)?,
    val onDeleteMessage: ((ChatItem) -> Unit)?,
    val onSelectVersion: ((String) -> Unit)?,
)
private const val MESSAGE_ENTER_MS = 260
private val FOCUS_CORNER = 20.dp
private val SCROLL_BUTTON_MARGIN = 12.dp
private val COMPOSER_GAP = 8.dp

private const val GREETING_OBSTACLE = "greeting"
private val GREETING_MARGIN = 32.dp
private const val COMPOSER_OBSTACLE = "composer"

private val ComposerClearance = 104.dp

/** Upstream incognito leave confirmation, without click haptics (Эми: no vibration). */
@Composable
private fun IncognitoLeaveDialogNoHaptics(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.incognito_leave_title)) },
        text = { Text(stringResource(R.string.incognito_leave_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.incognito_leave_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.home_delete_chat_cancel)) } },
    )
}

@Composable
private fun LoadEarlierRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = RowArrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(onClick = onClick),
    ) {
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        Text(stringResource(R.string.chat_load_earlier), style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}
