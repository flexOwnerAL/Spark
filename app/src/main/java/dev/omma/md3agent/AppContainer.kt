package dev.omma.md3agent

import android.content.Context
import dev.omma.md3agent.data.backup.BackupManager
import dev.omma.md3agent.data.files.ChatSentFiles
import dev.omma.md3agent.data.files.FileLibrary
import dev.omma.md3agent.data.files.RemovalFallback
import dev.omma.md3agent.data.chat.SearchHistory
import dev.omma.md3agent.ui.haptics.HapticEngine
import dev.omma.md3agent.assistant.AssistantPresence
import dev.omma.md3agent.assistant.ScreenContextStore
import dev.omma.md3agent.conversation.BackgroundWorkService
import dev.omma.md3agent.conversation.ChatSpace
import dev.omma.md3agent.conversation.ConversationRunner
import dev.omma.md3agent.system.lifecycle.AppVisibility
import dev.omma.md3agent.system.ip.IpRotationManager
import dev.omma.md3agent.conversation.GeneratedImages
import dev.omma.md3agent.conversation.UserPrompts
import dev.omma.md3agent.data.media.InlineMedia
import dev.omma.md3agent.data.settings.ImageQuality
import dev.omma.md3agent.llm.auth.ChatGptAuthClient
import dev.omma.md3agent.llm.auth.ChatGptTokenAuthorizer
import dev.omma.md3agent.tools.AskUserTool
import dev.omma.md3agent.tools.TodoWriteTool
import dev.omma.md3agent.tools.files.EditFileTool
import dev.omma.md3agent.tools.system.StopCommandTool
import dev.omma.md3agent.data.models.ModelCatalog
import dev.omma.md3agent.conversation.ToolApprovals
import dev.omma.md3agent.data.attachments.AttachmentStore
import dev.omma.md3agent.data.chat.ChatDrafts
import dev.omma.md3agent.tools.chats.ExportChatTool
import dev.omma.md3agent.tools.chats.ListChatsTool
import dev.omma.md3agent.tools.chats.ReadChatTool
import dev.omma.md3agent.tools.chats.SearchMessagesTool
import dev.omma.md3agent.data.updates.UpdateChecker
import dev.omma.md3agent.data.updates.UpdateInstallController
import dev.omma.md3agent.data.changes.ChangeRollback
import dev.omma.md3agent.data.changes.FileHistory
import dev.omma.md3agent.data.changes.FileSnapshots
import dev.omma.md3agent.data.changes.RevisionBlobs
import dev.omma.md3agent.data.updates.UpdateDownloader
import dev.omma.md3agent.data.chat.ChatRepository
import dev.omma.md3agent.data.db.AppDatabase
import dev.omma.md3agent.data.memory.MemoryStore
import dev.omma.md3agent.llm.EmbeddingClient
import dev.omma.md3agent.tools.memory.MemoryDeleteTool
import dev.omma.md3agent.tools.memory.MemorySaveTool
import dev.omma.md3agent.tools.memory.MemorySearchTool
import dev.omma.md3agent.tools.memory.MemoryUpdateTool
import dev.omma.md3agent.data.settings.AssistantSettings
import dev.omma.md3agent.data.settings.ModelSelection
import dev.omma.md3agent.data.settings.PresetProviders
import dev.omma.md3agent.feature.mode.ModeController
import dev.omma.md3agent.data.settings.LockGuard
import dev.omma.md3agent.data.settings.ShellMode
import dev.omma.md3agent.data.settings.SecretCipher
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.llm.ChatCompletionClient
import dev.omma.md3agent.llm.ProviderUsageClient
import dev.omma.md3agent.llm.ToolCall
import dev.omma.md3agent.mcp.McpToolbox
import dev.omma.md3agent.mcp.auth.McpOAuth
import dev.omma.md3agent.mcp.auth.McpSignIn
import dev.omma.md3agent.data.settings.McpOAuthSession
import dev.omma.md3agent.llm.ModelCatalogClient
import dev.omma.md3agent.llm.TranscriptionClient
import dev.omma.md3agent.llm.VoiceListClient
import dev.omma.md3agent.net.HttpClientProvider
import dev.omma.md3agent.prompt.DeviceInfoProvider
import dev.omma.md3agent.prompt.SystemPromptRenderer
import dev.omma.md3agent.tools.ReadScreenTool
import android.graphics.Bitmap
import dev.omma.md3agent.data.attachments.Attachment
import dev.omma.md3agent.subagents.ScreenKeeper
import dev.omma.md3agent.subagents.SubagentPermissions
import java.io.ByteArrayOutputStream
import dev.omma.md3agent.system.control.PhoneControl
import dev.omma.md3agent.system.server.PhoneServerLink
import dev.omma.md3agent.system.control.PhoneUseSounds
import dev.omma.md3agent.tools.phone.PhoneActionTool
import dev.omma.md3agent.tools.phone.PhoneScreenTool
import dev.omma.md3agent.system.lock.DeviceLock
import dev.omma.md3agent.tools.phone.PhoneHandoffTool
import dev.omma.md3agent.tools.phone.PhoneScreenshotTool
import dev.omma.md3agent.tools.ShowChartTool
import dev.omma.md3agent.tools.ShowDiagramTool
import dev.omma.md3agent.tools.ShowUiTool
import dev.omma.md3agent.tools.UseSkillTool
import dev.omma.md3agent.data.settings.AgentSettings
import dev.omma.md3agent.skills.BuiltInSkills
import dev.omma.md3agent.tools.agents.CheckSubagentsTool
import dev.omma.md3agent.tools.agents.RunSubagentTool
import dev.omma.md3agent.tools.agents.RunSwarmTool
import dev.omma.md3agent.tools.agents.StopSubagentTool
import dev.omma.md3agent.tools.phone.drivesPhone
import dev.omma.md3agent.skills.SkillInstaller
import dev.omma.md3agent.skills.SkillSearchClient
import dev.omma.md3agent.skills.SkillStore
import dev.omma.md3agent.tools.system.RunCommandTool
import dev.omma.md3agent.tools.system.RunPythonTool
import dev.omma.md3agent.system.health.DeviceHealth
import dev.omma.md3agent.system.health.NetworkWatch
import dev.omma.md3agent.system.health.WorkKeepAlive
import dev.omma.md3agent.system.shell.AccessStatus
import dev.omma.md3agent.system.shell.ShellAccess
import dev.omma.md3agent.tools.ToolRegistry
import dev.omma.md3agent.plugins.PluginManager
import dev.omma.md3agent.data.integrations.GitHubClient
import dev.omma.md3agent.data.integrations.GmailClient
import dev.omma.md3agent.data.integrations.GmailSignIn
import dev.omma.md3agent.data.integrations.TelegramClient
import dev.omma.md3agent.tools.integrations.GitHubCreateIssueTool
import dev.omma.md3agent.tools.integrations.GitHubIssuesTool
import dev.omma.md3agent.tools.integrations.GitHubNotificationsTool
import dev.omma.md3agent.tools.integrations.GitHubPullRequestsTool
import dev.omma.md3agent.tools.integrations.GitHubReposTool
import dev.omma.md3agent.tools.integrations.GitHubSearchCodeTool
import dev.omma.md3agent.tools.integrations.GmailLabelsTool
import dev.omma.md3agent.tools.integrations.GmailReadTool
import dev.omma.md3agent.tools.integrations.GmailSearchTool
import dev.omma.md3agent.tools.integrations.GmailSendTool
import dev.omma.md3agent.tools.integrations.TelegramBotInfoTool
import dev.omma.md3agent.tools.integrations.TelegramSendTool
import dev.omma.md3agent.tools.integrations.TelegramUpdatesTool
import dev.omma.md3agent.data.reminders.ReminderRepository
import dev.omma.md3agent.system.reminders.ClockApp
import dev.omma.md3agent.system.reminders.ReminderAlarms
import dev.omma.md3agent.tools.reminders.CancelReminderTool
import dev.omma.md3agent.tools.reminders.ListRemindersTool
import dev.omma.md3agent.tools.reminders.SetAlarmTool
import dev.omma.md3agent.tools.reminders.SetReminderTool
import dev.omma.md3agent.data.images.ImageGenerationClient
import dev.omma.md3agent.data.scheduled.ScheduledTaskRepository
import dev.omma.md3agent.system.scheduled.ScheduledAlarms
import dev.omma.md3agent.system.scheduled.ScheduledTaskExecutor
import dev.omma.md3agent.tools.image.GenerateImageTool
import dev.omma.md3agent.tools.schedule.CancelScheduledTaskTool
import dev.omma.md3agent.tools.schedule.ListScheduledTasksTool
import dev.omma.md3agent.tools.schedule.ScheduleTaskTool
import dev.omma.md3agent.tools.reminders.SetTimerTool
import dev.omma.md3agent.system.files.DeviceFiles
import dev.omma.md3agent.system.files.ShellRemoval
import dev.omma.md3agent.system.python.PythonRuntime
import dev.omma.md3agent.tools.files.ListFilesTool
import dev.omma.md3agent.tools.files.ReadFileTool
import dev.omma.md3agent.tools.files.SendFilesTool
import dev.omma.md3agent.tools.files.WriteFileTool
import dev.omma.md3agent.tools.weather.WeatherTool
import dev.omma.md3agent.tools.notes.DeleteNoteTool
import dev.omma.md3agent.tools.notes.ReadNotesTool
import dev.omma.md3agent.tools.notes.SaveNoteTool
import dev.omma.md3agent.tools.utility.CalculateTool
import dev.omma.md3agent.tools.utility.CryptoPriceTool
import dev.omma.md3agent.tools.utility.DictionaryTool
import dev.omma.md3agent.tools.utility.GeocodeTool
import dev.omma.md3agent.tools.utility.IpLookupTool
import dev.omma.md3agent.tools.utility.IssPositionTool
import dev.omma.md3agent.tools.utility.NewsHeadlinesTool
import dev.omma.md3agent.tools.utility.PublicHolidaysTool
import dev.omma.md3agent.tools.utility.SunriseSunsetTool
import dev.omma.md3agent.tools.utility.WikipediaTool
import dev.omma.md3agent.tools.utility.AirQualityTool
import dev.omma.md3agent.tools.utility.BookSearchTool
import dev.omma.md3agent.tools.utility.PackageLookupTool
import dev.omma.md3agent.tools.utility.ConvertCurrencyTool
import dev.omma.md3agent.tools.utility.ConvertUnitsTool
import dev.omma.md3agent.tools.utility.DateTimeTool
import dev.omma.md3agent.tools.utility.EncodeDecodeTool
import dev.omma.md3agent.tools.utility.GeneratePasswordTool
import dev.omma.md3agent.tools.utility.HashTextTool
import dev.omma.md3agent.tools.utility.MakeQrCodeTool
import dev.omma.md3agent.tools.utility.SummarizeTool
import dev.omma.md3agent.tools.utility.TextStatsTool
import dev.omma.md3agent.tools.utility.TranslateTextTool
import dev.omma.md3agent.tools.web.PageFetcher
import dev.omma.md3agent.tools.web.ReadWebpageTool
import dev.omma.md3agent.tools.web.WebSearchTool
import dev.omma.md3agent.tools.web.WebSearcher
import dev.omma.md3agent.data.settings.AgentProfile
import dev.omma.md3agent.data.settings.VoiceSettings
import dev.omma.md3agent.voice.ProviderSpeechSynthesizer
import dev.omma.md3agent.voice.SpeechSynthesizer
import dev.omma.md3agent.voice.SystemSpeechRecognizer
import dev.omma.md3agent.voice.SystemSpeechSynthesizer
import dev.omma.md3agent.voice.VoicePreviewPlayer
import dev.omma.md3agent.voice.VoiceRecorder
import dev.omma.md3agent.voice.local.LocalSpeech
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val visibility = AppVisibility()
    val assistant = AssistantPresence()

    val settings = SettingsRepository(context, SecretCipher(), applicationScope)
    val mode = ModeController(settings)
    val assistantSettings: StateFlow<AssistantSettings?> = settings.settings.map { it.assistant }.distinctUntilChanged()
        .stateIn(applicationScope, SharingStarted.Eagerly, null)
    val hapticEngine = HapticEngine(appContext)
    val httpClients = HttpClientProvider(settings.networkSettings, applicationScope)
    val ipRotation = IpRotationManager(appContext, settings, httpClients)

    private val database = AppDatabase.build(context)
    private val imageQuality: suspend () -> ImageQuality = { settings.settings.first().chat.imageQuality }
    val attachments = AttachmentStore(context, imageQuality = imageQuality)
    val chats = ChatRepository(
        database.chatDao(), database.messageDao(), database.folderDao(), database.projectDao(),
        attachments, ChatDrafts(appContext), forgetChanges = { fileHistory.forget(it) },
    )
    private val incognitoDirectory = File(appContext.cacheDir, INCOGNITO_DIR)
    private val incognitoDatabase = AppDatabase.buildInMemory(context)
    private val incognitoAttachments = AttachmentStore(appContext, incognitoDirectory, imageQuality)
    private val incognitoChats = ChatRepository(
        incognitoDatabase.chatDao(), incognitoDatabase.messageDao(), incognitoDatabase.folderDao(),
        incognitoDatabase.projectDao(), incognitoAttachments, ChatDrafts(appContext, persisted = false),
    )
    val searchHistory = SearchHistory(appContext)
    val reminders = ReminderRepository(database.reminderDao(), ReminderAlarms(appContext))
    private val scheduledAlarms = ScheduledAlarms(appContext)
    val scheduled = ScheduledTaskRepository(appContext, scheduledAlarms)
    val memories = MemoryStore(database.memoryDao(), EmbeddingClient(httpClients), settings.settings.map { it.tools.memory })

    private val agentSettings = settings.settings.map { it.agents }.distinctUntilChanged().stateIn(applicationScope, SharingStarted.Eagerly, AgentSettings())
    private val networkWatch = NetworkWatch(appContext)
    val health = DeviceHealth(appContext, networkWatch, { visibility.isVisible.value }, { BackgroundWorkService.running })
    val keepAlive = WorkKeepAlive(appContext, networkWatch, health)

    val chatGptAuth = ChatGptAuthClient(httpClients)
    private val chatGptAuthorizer = ChatGptTokenAuthorizer(settings, chatGptAuth)
    val skills = SkillStore(File(appContext.filesDir, SKILLS_DIR)) { BuiltInSkills.load(appContext.assets) }
    val skillInstaller = SkillInstaller(httpClients, skills)
    val skillSearch = SkillSearchClient(httpClients)
    val completions = ChatCompletionClient(httpClients, health.streamDiagnostics(), chatGptAuthorizer)
    val providerUsage = ProviderUsageClient(httpClients, File(appContext.filesDir, "provider-usage.json"))
    val modelCatalogClient = ModelCatalogClient(httpClients, chatGptAuthorizer)
    val voiceList = VoiceListClient(httpClients)
    val modelCatalog = ModelCatalog(modelCatalogClient, File(appContext.filesDir, MODEL_CATALOG_DIR))
    val transcriptions = TranscriptionClient(httpClients)
    val localSpeech = LocalSpeech(appContext, httpClients, applicationScope)
    val inlineMedia = InlineMedia(appContext, visibility, applicationScope)
    val voicePreviews = VoicePreviewPlayer(httpClients, appContext.cacheDir, applicationScope)
    val systemPrompt = SystemPromptRenderer(DeviceInfoProvider(context))

    val screenContext = ScreenContextStore()
    val shellAccess = ShellAccess(appContext)
    private val uploads = File(appContext.filesDir, UPLOADS_DIR)
    val deviceFiles = DeviceFiles(shellAccess.workspace, attachments.directory, File(appContext.cacheDir, FILE_STAGING_DIR), uploads)
    // File-change history (data/changes): WriteFileTool records every write,
    // the chat menu shows the list and can roll a file back.
    private val revisionBlobs = RevisionBlobs(File(appContext.filesDir, REVISIONS_DIR))
    private val fileSnapshots = FileSnapshots(deviceFiles)
    val fileHistory = FileHistory(database.revisionDao(), revisionBlobs, fileSnapshots)
    val changeRollback = ChangeRollback(database.revisionDao(), revisionBlobs, deviceFiles, fileSnapshots)
    val library = FileLibrary(
        appContext.contentResolver,
        uploads,
        shellAccess.workspace,
        ChatSentFiles(database.messageDao(), attachments),
        trashDir = File(appContext.filesDir, LIBRARY_TRASH_DIR),
        removalFallback = RemovalFallback.firstOf(
            ShellRemoval(appContext.filesDir) { shellAccess.shell(ShellMode.SANDBOX) },
            ShellRemoval(appContext.filesDir) { shellAccess.privilegedShell(settings.current().tools.access) },
        ),
    )

    val python = PythonRuntime(appContext)
    val phoneServer = PhoneServerLink(appContext, shellAccess.shizuku)
    val phoneControl = PhoneControl(appContext, assistant, phoneServer, applicationScope) {
        when {
            shellAccess.shizuku.status() == AccessStatus.READY -> shellAccess.shizuku
            shellAccess.root.status() == AccessStatus.READY -> shellAccess.root
            else -> null
        }
    }
    val phoneSounds = PhoneUseSounds(appContext)

    val prompts = UserPrompts()
    private val clockApp = ClockApp(appContext) { visibility.isVisible.value }
    private val mcpOAuth = McpOAuth(httpClients::current)
    val mcpSignIn = McpSignIn(mcpOAuth, settings)
    val mcp = McpToolbox(httpClients, attachments, prompts, mcpOAuth, ::saveMcpSession, applicationScope)
    val plugins = PluginManager(appContext, httpClients, applicationScope)
    val gmailClient = GmailClient(httpClients, settings)
    val gmailSignIn = GmailSignIn(httpClients, settings, gmailClient)
    val githubClient = GitHubClient(httpClients)
    val telegramClient = TelegramClient(httpClients)

    val tools = ToolRegistry(
        listOf(
            WebSearchTool(WebSearcher(httpClients)),
            ReadWebpageTool(PageFetcher(httpClients)),
            WeatherTool(httpClients),
            ReadScreenTool(screenContext),
            PhoneScreenTool(phoneControl, attachments),
            PhoneScreenshotTool(phoneControl, attachments),
            PhoneActionTool(phoneControl, attachments, prompts, appContext),
            PhoneHandoffTool(phoneControl, prompts, phoneSounds, appContext),
            ShowUiTool(),
            ShowChartTool(),
            ShowDiagramTool(),
            AskUserTool(prompts),
            UseSkillTool(skills),
            TodoWriteTool(),
            RunSubagentTool({ agentSettings.value }, ::givableTools),
            RunSwarmTool(::givableTools),
            CheckSubagentsTool(),
            StopSubagentTool(),
            MemorySaveTool(memories),
            MemoryUpdateTool(memories),
            MemoryDeleteTool(memories),
            MemorySearchTool(memories),
            RunCommandTool(shellAccess),
            StopCommandTool(),
            RunPythonTool(python, shellAccess.workspace, phoneControl::scripted),
            ListFilesTool(deviceFiles),
            ReadFileTool(deviceFiles, attachments),
            WriteFileTool(deviceFiles, fileHistory),
            EditFileTool(deviceFiles, fileHistory),
            SendFilesTool(deviceFiles, attachments),
            SetReminderTool(reminders),
            ListRemindersTool(reminders),
            CancelReminderTool(reminders),
            ScheduleTaskTool(scheduled),
            ListScheduledTasksTool(scheduled),
            CancelScheduledTaskTool(scheduled),
            GenerateImageTool(settings, modelCatalog, ImageGenerationClient(httpClients), attachments),
            SetAlarmTool(clockApp),
            SetTimerTool(clockApp),
            ListChatsTool(chats),
            ReadChatTool(chats),
            SearchMessagesTool(chats),
            ExportChatTool(chats, deviceFiles),
            CalculateTool(),
            ConvertUnitsTool(),
            ConvertCurrencyTool(httpClients),
            TranslateTextTool(httpClients),
            SummarizeTool(chats),
            TextStatsTool(),
            EncodeDecodeTool(),
            HashTextTool(),
            GeneratePasswordTool(),
            DateTimeTool(),
            MakeQrCodeTool(httpClients, attachments),
            WikipediaTool(httpClients),
            DictionaryTool(httpClients),
            GeocodeTool(httpClients),
            NewsHeadlinesTool(httpClients),
            CryptoPriceTool(httpClients),
            PublicHolidaysTool(httpClients),
            IpLookupTool(httpClients),
            SunriseSunsetTool(httpClients),
            IssPositionTool(httpClients),
            AirQualityTool(httpClients),
            BookSearchTool(httpClients),
            PackageLookupTool(httpClients),
            SaveNoteTool(deviceFiles),
            ReadNotesTool(deviceFiles),
            DeleteNoteTool(deviceFiles),
            GmailSearchTool(gmailClient),
            GmailReadTool(gmailClient),
            GmailSendTool(gmailClient),
            GmailLabelsTool(gmailClient),
            GitHubReposTool(githubClient),
            GitHubIssuesTool(githubClient),
            GitHubCreateIssueTool(githubClient),
            GitHubPullRequestsTool(githubClient),
            GitHubSearchCodeTool(githubClient),
            GitHubNotificationsTool(githubClient),
            TelegramSendTool(telegramClient),
            TelegramUpdatesTool(telegramClient),
            TelegramBotInfoTool(telegramClient),
        ),
        sources = listOf(mcp, plugins),
    )

    private fun givableTools(): List<String> = tools.all.map { it.spec.name }.filter(SubagentPermissions::canGive)

    private suspend fun saveMcpSession(serverId: String, session: McpOAuthSession) = settings.updateTools { tools ->
        tools.copy(mcpServers = tools.mcpServers.map { if (it.id == serverId) it.copy(oauth = session) else it })
    }

    fun newVoiceRecorder() = VoiceRecorder(appContext)

    fun newSystemSpeechRecognizer() = SystemSpeechRecognizer(appContext)

    fun newSpeechSynthesizer(voice: VoiceSettings, agent: AgentProfile): SpeechSynthesizer {
        val provider = voice.speechProviderFor(agent.voice)
        return if (provider != null) {
            ProviderSpeechSynthesizer(httpClients, provider, appContext.cacheDir)
        } else {
            SystemSpeechSynthesizer(appContext, voice.language)
        }
    }

    val updates = UpdateChecker(httpClients, BuildConfig.VERSION_NAME)
    val updateDownloader = UpdateDownloader(appContext, applicationScope, BuildConfig.VERSION_NAME)

    /** Shared hot-update download/install state for the About screen and the update prompt. */
    val updateInstaller = UpdateInstallController(appContext, httpClients, updates, applicationScope)

    val approvals = ToolApprovals()

    val deviceLock = DeviceLock(appContext, { assistantSettings.value?.lockGuard ?: LockGuard.BIOMETRIC })

    val conversations = ConversationRunner(
        chats, settings, completions, systemPrompt, tools, attachments, approvals, prompts,
        modelCatalog, GeneratedImages(attachments, httpClients), memories, skills, applicationScope,
        gate = deviceLock,
    )

    private val incognitoConversations = ConversationRunner(
        incognitoChats, settings, completions, systemPrompt, tools, incognitoAttachments, approvals, prompts,
        modelCatalog, GeneratedImages(incognitoAttachments, httpClients), memories, skills, applicationScope,
        gate = deviceLock, incognito = true,
    )

    fun chatSpace(incognito: Boolean): ChatSpace =
        if (incognito) ChatSpace(incognitoChats, incognitoConversations, incognitoAttachments) else ChatSpace(chats, conversations, attachments)

    val scheduledExecutor = ScheduledTaskExecutor(scheduled, scheduledAlarms, conversations, chats)

    val backup = BackupManager(
        settings = settings,
        chatDao = database.chatDao(),
        messageDao = database.messageDao(),
        folderDao = database.folderDao(),
        projectDao = database.projectDao(),
        memoryDao = database.memoryDao(),
        reminderDao = database.reminderDao(),
        reminders = reminders,
        attachments = attachments,
        plugins = plugins,
        scheduled = scheduled,
    )

    init {
        runBlocking { settings.ensurePresetProviders() }
        // Re-arm scheduled-task alarms; a missed one-off task runs now.
        applicationScope.launch {
            scheduled.restore().forEach { overdue -> scheduledExecutor.run(overdue.id) }
        }
        applicationScope.launch { preparePresetProviders() }
        applicationScope.launch {
            settings.ipRotation.distinctUntilChanged().collect { ipRotation.sync(it) }
        }
        applicationScope.launch {
            settings.settings.map { it.tools.mcpServers }.distinctUntilChanged().collect(mcp::sync)
        }
        applicationScope.launch {
            settings.settings.map { it.tools.subagents.atOnce }.distinctUntilChanged().collect { phoneControl.screens.limit = it + 1 }
        }
        applicationScope.launch {
            settings.settings.map { it.tools.phoneUse }.distinctUntilChanged().collect { phoneUse ->
                phoneControl.session.settings.value = phoneUse
                if (!phoneUse.hasBackground || phoneUse.power != phoneServer.power) phoneControl.screens.closeAll()
                phoneServer.use(phoneUse.power)
            }
        }
        applicationScope.launch {
            conversations.drafts.collect { drafts ->
                drafts.forEach { (chatId, draft) ->
                    val awaiting = draft.toolCalls.firstOrNull { it.id == draft.awaitingCallId }
                    if (awaiting != null && !phoneControl.isSentToBackground(chatId) && awaiting.drivesPhone(phoneControl.session.settings.value)) phoneControl.session.begin(chatId)
                }
                val active = phoneControl.session.chatId.value
                if (active != null && active !in drafts) phoneControl.session.end()
                phoneControl.forgetSentToBackground(keep = drafts.keys + incognitoConversations.drafts.value.keys)
            }
        }
        listOf(chatSpace(incognito = false), chatSpace(incognito = true)).forEach { space ->
            space.runner.subagents.lastPicture = { chatId -> lastPicture(chatId, space.attachments) }
            applicationScope.launch { ScreenKeeper(phoneControl.screens, space.runner, space.chats).run() }
        }
        listOf(conversations, incognitoConversations).forEach { runner ->
            applicationScope.launch {
                runner.activity.map { it.isNotEmpty() }.distinctUntilChanged().collect { busy ->
                    if (busy) withContext(Dispatchers.Main) { BackgroundWorkService.start(appContext) }
                }
            }
        }
        applicationScope.launch(Dispatchers.IO) { incognitoDirectory.deleteRecursively() }
    }

    /**
     * After seeding: if nothing is selected yet (first launch, or the old
     * provider was deleted), pick the default model from the live /models
     * list of the preset providers in priority order (Agnes first — checked
     * working and fast; Bynara's paid balance is nearly empty, so its free
     * models lead there). An existing selection, Zen included, is never
     * overridden. Preset catalogues are prefetched so the model picker has
     * real lists from the API right away.
     */
    private suspend fun preparePresetProviders() {
        val current = settings.current()
        val candidates = PresetProviders.candidates(current.providers)
        if (current.activeSelection == null) {
            for (provider in candidates) {
                val models = try {
                    modelCatalog.refresh(provider)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Offline first launch: fall back to the cached list, if any;
                    // with no cache the next launch retries while nothing is selected.
                    modelCatalog.cachedModels(provider.id)
                }
                val modelId = PresetProviders.pickDefaultModel(provider, models.map { it.id }) ?: continue
                val latest = settings.current()
                if (latest.activeSelection == null && latest.provider(provider.id) != null) {
                    settings.setActiveSelection(ModelSelection(provider.id, modelId))
                }
                break
            }
        }
        candidates.forEach { modelCatalog.refreshIfStale(it) }
    }

    private suspend fun lastPicture(chatId: String, store: AttachmentStore): Attachment? {
        val screens = phoneControl.screens
        val frame = screens.open.value[chatId]?.preview() ?: screens.lastFrames.value[chatId] ?: return null
        val jpeg = ByteArrayOutputStream().also { frame.compress(Bitmap.CompressFormat.JPEG, PICTURE_QUALITY, it) }.toByteArray()
        return store.importBytes("screen.jpg", jpeg, forModel = true)
    }

    private companion object {
        const val PICTURE_QUALITY = 85
        const val FILE_STAGING_DIR = "file-staging"
        const val UPLOADS_DIR = "uploads"
        const val MODEL_CATALOG_DIR = "model-catalog"
        const val REVISIONS_DIR = "file-revisions"
        const val LIBRARY_TRASH_DIR = "library-trash"
        const val SKILLS_DIR = "skills"
        const val INCOGNITO_DIR = "incognito"
    }
}
