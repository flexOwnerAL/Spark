package dev.omma.md3agent.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.omma.md3agent.App
import dev.omma.md3agent.feature.onboarding.OnboardingScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import dev.omma.md3agent.feature.chat.ChatScreen
import dev.omma.md3agent.feature.main.MainScreen
import dev.omma.md3agent.feature.mode.ModeScreen
import dev.omma.md3agent.feature.settings.AgentEditorScreen
import dev.omma.md3agent.feature.settings.AssistantInvokeSettingsScreen
import dev.omma.md3agent.feature.settings.AgentsScreen
import dev.omma.md3agent.data.files.LibraryLocation
import dev.omma.md3agent.data.files.LibraryRoot
import dev.omma.md3agent.feature.files.FolderScreen
import dev.omma.md3agent.feature.files.MediaScreen
import dev.omma.md3agent.feature.playground.PlaygroundScreen
import dev.omma.md3agent.feature.settings.AboutScreen
import dev.omma.md3agent.feature.settings.AppearanceScreen
import dev.omma.md3agent.feature.settings.JailbreakEditorScreen
import dev.omma.md3agent.feature.settings.JailbreaksScreen
import dev.omma.md3agent.feature.settings.ChatSettingsScreen
import dev.omma.md3agent.feature.settings.ExportSettingsScreen
import dev.omma.md3agent.feature.settings.GesturesSettingsScreen
import dev.omma.md3agent.feature.settings.ToolPresetsSettingsScreen
import dev.omma.md3agent.feature.settings.ModelsScreen
import dev.omma.md3agent.feature.settings.RemindersScreen
import dev.omma.md3agent.feature.settings.DeviceAccessScreen
import dev.omma.md3agent.feature.settings.PhoneUseSettingsScreen
import dev.omma.md3agent.feature.settings.MemorySettingsScreen
import dev.omma.md3agent.feature.settings.NetworkSettingsScreen
import dev.omma.md3agent.feature.settings.IpRotationSettingsScreen
import dev.omma.md3agent.feature.settings.NotificationSettingsScreen
import dev.omma.md3agent.feature.settings.ProviderEditorScreen
import dev.omma.md3agent.feature.settings.SettingsDestinations
import dev.omma.md3agent.feature.settings.ToolSettingsScreen
import dev.omma.md3agent.feature.settings.McpServerEditorScreen
import dev.omma.md3agent.feature.settings.McpServersScreen
import dev.omma.md3agent.feature.settings.PluginsSettingsScreen
import dev.omma.md3agent.feature.settings.IntegrationsSettingsScreen
import dev.omma.md3agent.feature.settings.VoiceProviderEditorScreen
import dev.omma.md3agent.feature.settings.VoiceSettingsScreen
import dev.omma.md3agent.ui.haptics.clickHaptics
import androidx.compose.ui.Modifier
import dev.omma.md3agent.feature.home.ChatFilter
import dev.omma.md3agent.feature.home.HomeScreen
import dev.omma.md3agent.feature.settings.ScheduledTasksScreen
import dev.omma.md3agent.system.share.SharedIntake
import androidx.compose.runtime.CompositionLocalProvider
import dev.omma.md3agent.feature.chat.SubagentScreen
import dev.omma.md3agent.feature.chat.lightbox.LocalShowInChat
import dev.omma.md3agent.feature.main.UpdateDownloadDialog
import dev.omma.md3agent.feature.phoneuse.OwnScreenPage
import dev.omma.md3agent.feature.phoneuse.OwnScreensPage
import dev.omma.md3agent.feature.settings.BackupScreen
import dev.omma.md3agent.feature.settings.LocalSpeechScreen
import dev.omma.md3agent.feature.settings.SkillsScreen
import dev.omma.md3agent.feature.settings.SubagentSettingsScreen
import dev.omma.md3agent.feature.settings.SubagentTypeScreen
import dev.omma.md3agent.feature.settings.UsageScreen

@Composable
fun AppNavHost(
    chatToOpen: String?,
    onChatOpened: () -> Unit,
    target: LaunchTarget?,
    onTargetHandled: () -> Unit,
    shared: SharedIntake? = null,
    onSharedHandled: () -> Unit = {},
) {
    val container = (LocalContext.current.applicationContext as App).container
    val onboarded by remember(container) { container.settings.settings.map { it.mode.onboarded }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = null)
    val start = remember(onboarded != null) { onboarded?.let { if (it) HomeRoute else OnboardingRoute() } }
    if (start == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
        return
    }
    // Shared content waits out onboarding: it lands in a new chat, which
    // only exists once the user has a provider set up.
    AppNavGraph(start, chatToOpen, onChatOpened, target, onTargetHandled, shared.takeIf { onboarded == true }, onSharedHandled)
}

@Composable
private fun AppNavGraph(
    start: Any,
    chatToOpen: String?,
    onChatOpened: () -> Unit,
    target: LaunchTarget?,
    onTargetHandled: () -> Unit,
    shared: SharedIntake?,
    onSharedHandled: () -> Unit,
) {
    val container = (LocalContext.current.applicationContext as App).container
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backMotion = rememberBackMotion(navController)
    var homeRequest by remember { mutableStateOf<LaunchTarget?>(null) }
    UpdateDownloadDialog(container.updateDownloader)
    LaunchedEffect(chatToOpen) {
        val chatId = chatToOpen ?: return@LaunchedEffect
        navController.navigate(ChatRoute(chatId)) { popUpTo(HomeRoute) }
        onChatOpened()
    }
    LaunchedEffect(target) {
        val requested = target ?: return@LaunchedEffect
        navController.popBackStack(HomeRoute, inclusive = false)
        homeRequest = requested
        onTargetHandled()
    }
    LaunchedEffect(shared) {
        val intake = shared ?: return@LaunchedEffect
        // Import first, then navigate: the new-chat screen reads its draft
        // once when its view model is created, so the shared text and
        // photos must already be in that draft.
        val imported = intake.imageUris.mapNotNull { uri ->
            runCatching { container.attachments.import(uri) }.getOrNull()
        }
        val draft = container.chats.draft(null)
        val text = listOf(draft.text.trim(), intake.text.trim())
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n\n")
        container.chats.saveDraft(null, text, draft.attachments + imported)
        navController.navigate(ChatRoute()) { popUpTo(HomeRoute) }
        onSharedHandled()
    }
    CompositionLocalProvider(LocalShowInChat provides { origin -> navController.navigate(ChatRoute(origin.chatId, focusMessageId = origin.messageId)) }) {
    NavHost(
        navController = navController,
        startDestination = start,
        modifier = Modifier.backStage(backMotion).clickHaptics(),
        enterTransition = NavTransitions.enter,
        exitTransition = NavTransitions.exit,
        popEnterTransition = NavTransitions.popEnter,
        popExitTransition = NavTransitions.popExit,
        predictivePopEnterTransition = NavTransitions.predictivePopEnter,
        predictivePopExitTransition = NavTransitions.predictivePopExit,
    ) {
        screen<HomeRoute>(backMotion) {
            MainScreen(
                request = homeRequest,
                onRequestHandled = { homeRequest = null },
                onOpenChat = { navController.navigate(ChatRoute(it)) },
                onOpenMessage = { chatId, messageId -> navController.navigate(ChatRoute(chatId, focusMessageId = messageId)) },
                onOpenFolder = { root -> navController.navigate(FolderRoute(root.name)) },
                onOpenLocation = { location -> navController.navigate(location.toRoute()) },
                onOpenMedia = { navController.navigate(MediaRoute) },
                onOpenCollection = { filter ->
                    when (filter) {
                        is ChatFilter.Folder -> navController.navigate(ChatCollectionRoute(CollectionKind.FOLDER, filter.id))
                        is ChatFilter.Project -> navController.navigate(ChatCollectionRoute(CollectionKind.PROJECT, filter.id))
                        ChatFilter.Archive -> navController.navigate(ChatCollectionRoute(CollectionKind.ARCHIVE))
                        ChatFilter.Trash -> navController.navigate(ChatCollectionRoute(CollectionKind.TRASH))
                        ChatFilter.All -> Unit
                    }
                },
                settingsDestinations = SettingsDestinations(
                    models = { navController.navigate(ModelsRoute) },
                    jailbreaks = { navController.navigate(JailbreaksRoute) },
                    appearance = { navController.navigate(AppearanceRoute) },
                    chat = { navController.navigate(ChatSettingsRoute) },
                    gestures = { navController.navigate(GesturesSettingsRoute) },
                    export = { navController.navigate(ExportSettingsRoute) },
                    toolPresets = { navController.navigate(ToolPresetsSettingsRoute) },
                    about = { navController.navigate(AboutRoute) },
                    agent = { navController.navigate(AgentsRoute) },
                    memory = { navController.navigate(MemorySettingsRoute) },
                    network = { navController.navigate(NetworkSettingsRoute) },
                    ipRotation = { navController.navigate(IpRotationSettingsRoute) },
                    tools = { navController.navigate(ToolSettingsRoute) },
                    reminders = { navController.navigate(RemindersRoute) },
                    scheduled = { navController.navigate(ScheduledTasksRoute) },
                    voice = { navController.navigate(VoiceSettingsRoute) },
                    access = { navController.navigate(DeviceAccessRoute) },
                    notifications = { navController.navigate(NotificationSettingsRoute) },
                    assistantInvoke = { navController.navigate(AssistantInvokeRoute) },
                    phoneUse = { navController.navigate(PhoneUseRoute) },
                    subagents = { navController.navigate(SubagentSettingsRoute) },
                    mcp = { navController.navigate(McpServersRoute) },
                    plugins = { navController.navigate(PluginsSettingsRoute) },
                    integrations = { navController.navigate(IntegrationsSettingsRoute) },
                    skills = { navController.navigate(SkillsRoute) },
                    usage = { navController.navigate(UsageRoute) },
                    backup = { navController.navigate(BackupRoute) },
                    mode = { navController.navigate(ModeRoute) },
                    editAgent = { navController.navigate(AgentEditorRoute(it)) },
                ),
            )
        }
        screen<ChatCollectionRoute>(backMotion) { entry ->
            val route = entry.toRoute<ChatCollectionRoute>()
            HomeScreen(
                onOpenChat = { navController.navigate(ChatRoute(it)) },
                onOpenMessage = { chatId, messageId -> navController.navigate(ChatRoute(chatId, focusMessageId = messageId)) },
                onOpenSettings = navController::popBackStack,
                collection = when (route.kind) {
                    CollectionKind.FOLDER -> ChatFilter.Folder(route.folderId.orEmpty())
                    CollectionKind.PROJECT -> ChatFilter.Project(route.folderId.orEmpty())
                    CollectionKind.ARCHIVE -> ChatFilter.Archive
                    CollectionKind.TRASH -> ChatFilter.Trash
                },
                onBack = navController::popBackStack,
            )
        }
        screen<ChatRoute>(backMotion) { entry ->
            val route = entry.toRoute<ChatRoute>()
            ChatScreen(
                chatId = route.chatId,
                focusMessageId = route.focusMessageId,
                onBack = navController::popBackStack,
                onOpenChat = { navController.navigate(ChatRoute(it)) },
                onOpenFolder = { navController.navigate(it.toRoute()) },
                onOpenSubagent = { id, incognito -> navController.navigate(SubagentRoute(id, incognito)) },
                onOpenScreens = { family, selected, incognito ->
                    navController.navigate(if (selected == null) OwnScreensRoute(family, incognito) else OwnScreenRoute(family, selected, incognito))
                },
            )
        }
        screen<OwnScreensRoute>(backMotion) { entry ->
            val route = entry.toRoute<OwnScreensRoute>()
            OwnScreensPage(
                chatId = route.chatId,
                incognito = route.incognito,
                onBack = navController::popBackStack,
                onOpen = { navController.navigate(OwnScreenRoute(route.chatId, it, route.incognito)) },
                onReport = { navController.navigate(SubagentRoute(it, route.incognito)) },
            )
        }
        screen<OwnScreenRoute>(backMotion) { entry ->
            val route = entry.toRoute<OwnScreenRoute>()
            OwnScreenPage(route.familyId, route.chatId, route.incognito, onBack = navController::popBackStack)
        }
        screen<SubagentRoute>(backMotion) { entry ->
            val route = entry.toRoute<SubagentRoute>()
            SubagentScreen(
                chatId = route.chatId,
                incognito = route.incognito,
                onBack = navController::popBackStack,
                onOpenChat = { navController.navigate(ChatRoute(it)) },
                onOpenFolder = { navController.navigate(it.toRoute()) },
                onOpenScreen = { family, id -> navController.navigate(OwnScreenRoute(family, id, route.incognito)) },
            )
        }
        screen<ProviderEditorRoute>(backMotion) { entry ->
            ProviderEditorScreen(providerId = entry.toRoute<ProviderEditorRoute>().providerId, onDone = navController::popBackStack)
        }
        screen<AgentsRoute>(backMotion) {
            AgentsScreen(onBack = navController::popBackStack, onEditAgent = { navController.navigate(AgentEditorRoute(it)) })
        }
        screen<JailbreaksRoute>(backMotion) {
            JailbreaksScreen(
                onBack = navController::popBackStack,
                onEditPreset = { navController.navigate(JailbreakEditorRoute(it)) },
            )
        }
        screen<JailbreakEditorRoute>(backMotion) { entry ->
            JailbreakEditorScreen(presetId = entry.toRoute<JailbreakEditorRoute>().presetId, onDone = navController::popBackStack)
        }
        screen<AgentEditorRoute>(backMotion) { entry ->
            AgentEditorScreen(agentId = entry.toRoute<AgentEditorRoute>().agentId, onDone = navController::popBackStack)
        }
        screen<ModeRoute>(backMotion) {
            ModeScreen(
                onBack = navController::popBackStack,
                onRetakeSurvey = { navController.navigate(OnboardingRoute(retake = true)) },
                onRetakeOnboarding = { navController.navigate(OnboardingRoute(replay = true)) },
            )
        }
        screen<OnboardingRoute>(backMotion) { entry ->
            val route = entry.toRoute<OnboardingRoute>()
            OnboardingScreen(
                retake = route.retake,
                onCustomProvider = { navController.navigate(ProviderEditorRoute()) },
                onFinished = { openChat ->
                    if (route.retake || route.replay) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(HomeRoute) { popUpTo<OnboardingRoute> { inclusive = true } }
                        if (openChat) scope.launch { if (container.settings.current().providers.isNotEmpty()) navController.navigate(ChatRoute()) }
                    }
                },
            )
        }
        // Our settings screens are single pages (no upstream page split),
        // so Memory/PhoneUse/Voice open directly without sub-page routes.
        screen<MemorySettingsRoute>(backMotion) { MemorySettingsScreen(onBack = navController::popBackStack) }
        screen<SkillsRoute>(backMotion) { SkillsScreen(onBack = navController::popBackStack) }
        screen<UsageRoute>(backMotion) { UsageScreen(onBack = navController::popBackStack) }
        screen<BackupRoute>(backMotion) { BackupScreen(onBack = navController::popBackStack) }
        screen<NetworkSettingsRoute>(backMotion) { NetworkSettingsScreen(onBack = navController::popBackStack) }
        screen<IpRotationSettingsRoute>(backMotion) { IpRotationSettingsScreen(onBack = navController::popBackStack) }
        screen<ToolSettingsRoute>(backMotion) { ToolSettingsScreen(onBack = navController::popBackStack) }
        screen<RemindersRoute>(backMotion) {
            RemindersScreen(
                onBack = navController::popBackStack,
                onOpenScheduled = { navController.navigate(ScheduledTasksRoute) },
            )
        }
        screen<ScheduledTasksRoute>(backMotion) { ScheduledTasksScreen(onBack = navController::popBackStack) }
        screen<DeviceAccessRoute>(backMotion) { DeviceAccessScreen(onBack = navController::popBackStack) }
        screen<NotificationSettingsRoute>(backMotion) { NotificationSettingsScreen(onBack = navController::popBackStack) }
        screen<AssistantInvokeRoute>(backMotion) { AssistantInvokeSettingsScreen(onBack = navController::popBackStack) }
        screen<SubagentSettingsRoute>(backMotion) {
            SubagentSettingsScreen(
                onBack = navController::popBackStack,
                onEditType = { navController.navigate(SubagentTypeRoute(it)) },
                onOpenPhoneUse = { navController.navigate(PhoneUseRoute) },
            )
        }
        screen<SubagentTypeRoute>(backMotion) { entry ->
            SubagentTypeScreen(typeId = entry.toRoute<SubagentTypeRoute>().typeId, onDone = navController::popBackStack)
        }
        screen<PhoneUseRoute>(backMotion) { PhoneUseSettingsScreen(onBack = navController::popBackStack) }
        screen<AppearanceRoute>(backMotion) { AppearanceScreen(onBack = navController::popBackStack) }
        screen<ChatSettingsRoute>(backMotion) { ChatSettingsScreen(onBack = navController::popBackStack) }
        screen<GesturesSettingsRoute>(backMotion) { GesturesSettingsScreen(onBack = navController::popBackStack) }
        screen<ExportSettingsRoute>(backMotion) { ExportSettingsScreen(onBack = navController::popBackStack) }
        screen<ToolPresetsSettingsRoute>(backMotion) { ToolPresetsSettingsScreen(onBack = navController::popBackStack) }
        screen<AboutRoute>(backMotion) {
            AboutScreen(
                onBack = navController::popBackStack,
                onSecret = { navController.navigate(PlaygroundRoute) },
            )
        }
        screen<PlaygroundRoute>(backMotion) { PlaygroundScreen() }
        screen<MediaRoute>(backMotion) { MediaScreen(onBack = navController::popBackStack) }
        screen<FolderRoute>(backMotion) { entry ->
            val route = entry.toRoute<FolderRoute>()
            FolderScreen(
                location = route.toLocation(),
                onOpen = { navController.navigate(it.toRoute()) },
                onBack = navController::popBackStack,
            )
        }
        screen<ModelsRoute>(backMotion) {
            ModelsScreen(
                onBack = navController::popBackStack,
                onEditProvider = { navController.navigate(ProviderEditorRoute(it)) },
            )
        }
        screen<VoiceSettingsRoute>(backMotion) {
            VoiceSettingsScreen(
                onBack = navController::popBackStack,
                onEditProvider = { navController.navigate(VoiceProviderEditorRoute(it)) },
                onOpenLocalSpeech = { navController.navigate(LocalSpeechRoute) },
            )
        }
        screen<LocalSpeechRoute>(backMotion) {
            LocalSpeechScreen(onBack = navController::popBackStack)
        }
        screen<PluginsSettingsRoute>(backMotion) { PluginsSettingsScreen(onBack = navController::popBackStack) }
        screen<IntegrationsSettingsRoute>(backMotion) { IntegrationsSettingsScreen(onBack = navController::popBackStack) }
        screen<McpServersRoute>(backMotion) {
            McpServersScreen(
                onBack = navController::popBackStack,
                onEditServer = { navController.navigate(McpServerEditorRoute(it)) },
            )
        }
        screen<McpServerEditorRoute>(backMotion) { entry ->
            McpServerEditorScreen(serverId = entry.toRoute<McpServerEditorRoute>().serverId, onDone = navController::popBackStack)
        }
        screen<VoiceProviderEditorRoute>(backMotion) { entry ->
            VoiceProviderEditorScreen(providerId = entry.toRoute<VoiceProviderEditorRoute>().providerId, onDone = navController::popBackStack)
        }
    }
    }
}

private fun FolderRoute.toLocation() = LibraryLocation(
    root = LibraryRoot.valueOf(root),
    segments = path.split(PATH_SEPARATOR).filter { it.isNotEmpty() },
    fromChats = fromChats,
)

private fun LibraryLocation.toRoute() = FolderRoute(root.name, segments.joinToString(PATH_SEPARATOR), fromChats)

private const val PATH_SEPARATOR = "/"

private inline fun <reified T : Any> NavGraphBuilder.screen(
    motion: BackMotion,
    crossinline content: @Composable (NavBackStackEntry) -> Unit,
) = composable<T> { entry -> BackScreen(entry, motion) { content(entry) } }
