package dev.omma.md3agent.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import dev.omma.md3agent.feature.home.ChatFilter
import dev.omma.md3agent.feature.home.FolderEditorSheet
import dev.omma.md3agent.feature.home.ProjectEditorSheet
import dev.omma.md3agent.feature.home.HomeViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.omma.md3agent.data.files.LibraryRoot
import dev.omma.md3agent.feature.dashboard.DashboardScreen
import dev.omma.md3agent.feature.files.FilesScreen
import dev.omma.md3agent.App
import dev.omma.md3agent.feature.home.HomeScreen
import dev.omma.md3agent.feature.settings.SettingsDestinations
import dev.omma.md3agent.feature.settings.SettingsScreen
import dev.omma.md3agent.ui.components.appViewModel
import dev.omma.md3agent.ui.components.bottomEdgeFade
import dev.omma.md3agent.ui.navigation.LaunchTarget
import dev.omma.md3agent.data.updates.UpdateStatus
import dev.omma.md3agent.ui.haptics.rememberHaptics
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

@Composable
fun MainScreen(
    request: LaunchTarget?,
    onRequestHandled: () -> Unit,
    onOpenChat: (chatId: String?) -> Unit,
    onOpenMessage: (chatId: String, messageId: String) -> Unit,
    onOpenFolder: (LibraryRoot) -> Unit,
    onOpenMedia: () -> Unit,
    onOpenLocation: (dev.omma.md3agent.data.files.LibraryLocation) -> Unit = { onOpenFolder(it.root) },
    onOpenCollection: (ChatFilter) -> Unit,
    settingsDestinations: SettingsDestinations,
) {
    val container = (LocalContext.current.applicationContext as App).container
    val hasProvider by remember(container) { container.settings.settings.map { it.providers.isNotEmpty() } }
        .collectAsStateWithLifecycle(initialValue = true)
    val uiSettings by remember(container) { container.settings.settings.map { it.ui } }
        .collectAsStateWithLifecycle(initialValue = dev.omma.md3agent.data.settings.InterfaceSettings())
    val pager = rememberPagerState { MainTab.entries.size }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val tab = MainTab.entries[pager.targetPage]
    val open = { target: MainTab -> scope.launch { pager.animateScrollToPage(target.ordinal) } }
    val home = appViewModel { HomeViewModel(it.chats, it.settings, it.conversations) }
    val homeState by home.state.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    var creatingFolder by remember { mutableStateOf(false) }
    var creatingProject by remember { mutableStateOf(false) }
    val reselects = remember { MutableSharedFlow<MainTab>(extraBufferCapacity = 1) }
    val openFromDrawer = { filter: ChatFilter ->
        scope.launch { drawerState.close() }
        onOpenCollection(filter)
    }
    val updatePrompt = appViewModel { UpdatePromptViewModel(it.updates, it.settings, it.updateInstaller) }
    val updateOffer by updatePrompt.offer.collectAsStateWithLifecycle()
    val updateDialogOpen by updatePrompt.dialogOpen.collectAsStateWithLifecycle()
    // Kept for the banner's exit animation after the offer is dismissed.
    var lastUpdateOffer by remember { mutableStateOf<UpdateStatus.Available?>(null) }
    LaunchedEffect(updateOffer) { if (updateOffer != null) lastUpdateOffer = updateOffer }
    var expanded by rememberSaveable { mutableStateOf(true) }
    val thresholdPx = with(LocalDensity.current) { COLLAPSE_DISTANCE.toPx() }
    val collapseOnScroll = remember(thresholdPx) { CollapseOnScroll(thresholdPx) { expanded = it } }

    var searchRequests by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(request) {
        when (request ?: return@LaunchedEffect) {
            LaunchTarget.NEW_CHAT -> if (hasProvider) onOpenChat(null) else open(MainTab.SETTINGS)
            LaunchTarget.SEARCH -> {
                open(MainTab.CHATS)
                searchRequests++
            }
            LaunchTarget.FILES -> open(MainTab.FILES)
            LaunchTarget.SETTINGS -> open(MainTab.SETTINGS)
        }
        onRequestHandled()
    }

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect {
            haptics.tick()
            expanded = true
        }
    }

    BackHandler(enabled = tab != MainTab.CHATS) { open(MainTab.CHATS) }

    if (updateDialogOpen) updateOffer?.let { UpdatePromptDialog(it, updatePrompt) }

    CompositionLocalProvider(LocalTabReselects provides reselects) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = drawerState.isOpen,
            drawerContent = {
                ChatsDrawer(
                    drawerState = drawerState,
                    folders = homeState.folders,
                    onFolder = { openFromDrawer(ChatFilter.Folder(it.id)) },
                    onNewFolder = {
                        scope.launch { drawerState.close() }
                        creatingFolder = true
                    },
                    projects = homeState.projects,
                    onProject = { openFromDrawer(ChatFilter.Project(it.id)) },
                    onNewProject = {
                        scope.launch { drawerState.close() }
                        creatingProject = true
                    },
                    onArchive = { openFromDrawer(ChatFilter.Archive) },
                    onTrash = { openFromDrawer(ChatFilter.Trash) },
                )
            },
        ) {
            Box(Modifier.fillMaxSize().nestedScroll(collapseOnScroll)) {
                HorizontalPager(state = pager, key = { MainTab.entries[it] }, modifier = Modifier.fillMaxSize().bottomEdgeFade()) { page ->
                    when (MainTab.entries[page]) {
                        MainTab.CHATS -> HomeScreen(
                            onOpenChat = onOpenChat,
                            onOpenMessage = onOpenMessage,
                            onOpenSettings = { open(MainTab.SETTINGS) },
                            onOpenLibrary = { open(MainTab.FILES) },
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            searchRequests = searchRequests,
                        )
                        MainTab.FILES -> FilesScreen(onOpenFolder = onOpenFolder, onOpenMedia = onOpenMedia, onOpenLocation = onOpenLocation)
                        MainTab.DASHBOARD -> DashboardScreen()
                        MainTab.SETTINGS -> SettingsScreen(destinations = settingsDestinations)
                    }
                }
                MainNavBar(
                    selected = tab,
                    expanded = expanded,
                    navLabels = uiSettings.navLabels,
                    showNewChat = uiSettings.navShowNewChat,
                    iconScale = uiSettings.navIconScale,
                    onSelect = { target -> if (target == tab) reselects.tryEmit(target) else open(target) },
                    onNewChat = {
                        haptics.tap()
                        // "+" inside a project/folder creates the chat there,
                        // not in the general list.
                        if (tab == MainTab.CHATS) home.expectNewChatInCurrent() else home.expectNewChatInProject(null)
                        if (hasProvider) onOpenChat(null) else open(MainTab.SETTINGS)
                    },
                    modifier = Modifier
                        .align(
                            when (uiSettings.navPosition) {
                                dev.omma.md3agent.data.settings.NavPosition.END -> Alignment.BottomEnd
                                dev.omma.md3agent.data.settings.NavPosition.CENTER -> Alignment.BottomCenter
                                dev.omma.md3agent.data.settings.NavPosition.START -> Alignment.BottomStart
                            },
                        )
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
                // Quiet update banner above the navigation; tapping it
                // opens the install dialog. Bottom padding clears the
                // navigation pill (64.dp) plus its 16.dp margin and a gap.
                AnimatedVisibility(
                    visible = updateOffer != null && !updateDialogOpen,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
                        .fillMaxWidth(),
                ) {
                    lastUpdateOffer?.let { offer ->
                        UpdatePromptBanner(
                            offer = offer,
                            onOpen = updatePrompt::openDialog,
                            onDismiss = updatePrompt::dismiss,
                        )
                    }
                }
            }
        }
    }

    if (creatingProject) {
        ProjectEditorSheet(
            project = null,
            existingFiles = emptyList(),
            onSave = { name, instructions, look, files ->
                home.createProject(name, instructions, look, files)
                creatingProject = false
            },
            onAddFile = { _, _ -> },
            onDeleteFile = {},
            onDismiss = { creatingProject = false },
        )
    }

    if (creatingFolder) {
        FolderEditorSheet(
            folder = null,
            onSave = { name, look -> home.createFolder(name, look); creatingFolder = false },
            onDismiss = { creatingFolder = false },
        )
    }
}

private class CollapseOnScroll(
    private val thresholdPx: Float,
    private val onExpandedChange: (Boolean) -> Unit,
) : NestedScrollConnection {
    private var travelled = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val delta = consumed.y
        if (delta == 0f) return Offset.Zero
        if (delta.sign != travelled.sign) travelled = 0f
        travelled += delta
        if (abs(travelled) >= thresholdPx) {
            onExpandedChange(travelled > 0f)
            travelled = 0f
        }
        return Offset.Zero
    }
}

private val COLLAPSE_DISTANCE = 48.dp
