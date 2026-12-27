package dev.omma.md3agent.feature.settings

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Code
import com.composables.icons.materialsymbols.rounded.Mail
import com.composables.icons.materialsymbols.rounded.Send
import dev.omma.md3agent.App
import dev.omma.md3agent.R
import dev.omma.md3agent.data.integrations.GmailSignInStatus
import dev.omma.md3agent.data.settings.IntegrationSettings
import dev.omma.md3agent.ui.components.FormField
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.SettingsScaffold
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Settings > Capabilities > Integrations: Gmail (OAuth2 + PKCE with the
 * user's own Google Cloud client, or a pasted token), GitHub (personal
 * access token) and Telegram (Bot API bot from @BotFather). Tokens live in
 * the encrypted tool settings and never enter backups.
 */
@Composable
fun IntegrationsSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as App).container }
    val scope = rememberCoroutineScope()
    val ru = Locale.getDefault().language == "ru"
    fun t(ruText: String, enText: String) = if (ru) ruText else enText

    val saved by remember(container) { container.settings.settings.map { it.tools.integrations } }
        .collectAsStateWithLifecycle(initialValue = IntegrationSettings())
    var draft by remember { mutableStateOf<IntegrationSettings?>(null) }
    LaunchedEffect(saved) { if (draft == null) draft = saved }
    val current = draft ?: saved
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val gmailStatus by container.gmailSignIn.status.collectAsStateWithLifecycle()

    LaunchedEffect(gmailStatus) {
        when (val state = gmailStatus) {
            is GmailSignInStatus.Failed -> { status = state.message; isError = true; busy = false }
            is GmailSignInStatus.Connected -> {
                status = t("Gmail подключён: ${state.email}", "Gmail connected: ${state.email}")
                isError = false; busy = false; draft = null
            }
            else -> Unit
        }
    }

    fun report(message: String, error: Boolean) { status = message; isError = error }
    fun save(next: IntegrationSettings, done: String) {
        busy = true
        scope.launch {
            runCatching { container.settings.updateTools { it.copy(integrations = next) } }
                .onSuccess { draft = next; report(done, false) }
                .onFailure { report(it.message ?: it.javaClass.simpleName, true) }
            busy = false
        }
    }

    SettingsScaffold(stringResource(R.string.settings_integrations), onBack) { padding ->
        Column(Modifier.settingsPage(padding)) {
            status?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            // Gmail
            SectionHeader("Gmail", topPadding = 8.dp)
            SectionCaption(
                t(
                    "Чтение, поиск и отправка почты. Вход через браузер (OAuth + PKCE) со своим OAuth client id из Google Cloud Console: создай проект, включи Gmail API, создай OAuth client и вставь client id сюда. Если Google отклонит redirect spark://oauth/gmail для твоего типа клиента — вставь готовый access/refresh token вручную.",
                    "Read, search and send mail. Browser sign-in (OAuth + PKCE) with your own OAuth client id from Google Cloud Console: create a project, enable the Gmail API, create an OAuth client and paste its client id here. If Google rejects the spark://oauth/gmail redirect for your client type, paste an access/refresh token manually.",
                ),
            )
            CardGroup {
                card("gmail") { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Mail,
                        title = "Gmail",
                        summary = when {
                            current.gmailConnected && current.gmailEmail.isNotBlank() -> current.gmailEmail
                            current.gmailConnected -> t("Подключён", "Connected")
                            else -> t("Не подключён", "Not connected")
                        },
                        shape = shape,
                        below = {
                            FormField(
                                value = current.gmailClientId,
                                onValueChange = { draft = current.copy(gmailClientId = it) },
                                label = "OAuth client id",
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            FormField(
                                value = current.gmailClientSecret,
                                onValueChange = { draft = current.copy(gmailClientSecret = it) },
                                label = t("Client secret (если есть)", "Client secret (if any)"),
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(8.dp))
                            FormField(
                                value = current.gmailRefreshToken,
                                onValueChange = { draft = current.copy(gmailRefreshToken = it) },
                                label = t("Refresh token (вручную, необязательно)", "Refresh token (manual, optional)"),
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(12.dp))
                            Row {
                                Button(
                                    enabled = !busy && current.gmailClientId.isNotBlank(),
                                    onClick = {
                                        runCatching {
                                            val url = container.gmailSignIn.begin(current.gmailClientId, current.gmailClientSecret)
                                            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                                            busy = true
                                        }.onFailure { report(it.message ?: it.javaClass.simpleName, true) }
                                    },
                                ) { Text(t("Войти через Google", "Sign in with Google")) }
                                Spacer(Modifier.width(8.dp))
                                OutlinedButton(enabled = !busy, onClick = { save(current, t("Gmail сохранён", "Gmail saved")) }) {
                                    Text(t("Сохранить", "Save"))
                                }
                            }
                            if (current.gmailConnected) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    enabled = !busy,
                                    onClick = {
                                        save(
                                            current.copy(gmailAccessToken = "", gmailRefreshToken = "", gmailEmail = "", gmailExpiresAt = 0),
                                            t("Gmail отключён", "Gmail disconnected"),
                                        )
                                    },
                                ) { Text(t("Отключить", "Disconnect")) }
                            }
                        },
                    )
                }
            }

            // GitHub
            SectionHeader("GitHub")
            SectionCaption(
                t(
                    "Репозитории, issues, pull requests, поиск кода и уведомления. Нужен personal access token: GitHub > Settings > Developer settings > Personal access tokens. Права токена определяют, что сможет агент.",
                    "Repositories, issues, pull requests, code search and notifications. Needs a personal access token: GitHub > Settings > Developer settings > Personal access tokens. The token's scopes decide what the agent can do.",
                ),
            )
            CardGroup {
                card("github") { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Code,
                        title = "GitHub",
                        summary = when {
                            current.githubConnected && current.githubLogin.isNotBlank() -> "@${current.githubLogin}"
                            current.githubConnected -> t("Подключён", "Connected")
                            else -> t("Не подключён", "Not connected")
                        },
                        shape = shape,
                        below = {
                            FormField(
                                value = current.githubToken,
                                onValueChange = { draft = current.copy(githubToken = it) },
                                label = "Personal access token",
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(12.dp))
                            Row {
                                Button(
                                    enabled = !busy && current.githubToken.isNotBlank(),
                                    onClick = {
                                        busy = true
                                        scope.launch {
                                            runCatching { container.githubClient.login(current.githubToken.trim()) }
                                                .onSuccess { login ->
                                                    val next = current.copy(githubToken = current.githubToken.trim(), githubLogin = login)
                                                    container.settings.updateTools { it.copy(integrations = next) }
                                                    draft = next
                                                    report(t("GitHub подключён: @$login", "GitHub connected: @$login"), false)
                                                }
                                                .onFailure { report(it.message ?: it.javaClass.simpleName, true) }
                                            busy = false
                                        }
                                    },
                                ) { Text(t("Проверить и сохранить", "Check and save")) }
                                if (current.githubConnected) {
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(
                                        enabled = !busy,
                                        onClick = { save(current.copy(githubToken = "", githubLogin = ""), t("GitHub отключён", "GitHub disconnected")) },
                                    ) { Text(t("Отключить", "Disconnect")) }
                                }
                            }
                        },
                    )
                }
            }

            // Telegram
            SectionHeader("Telegram")
            SectionCaption(
                t(
                    "Бот через Bot API: создай бота у @BotFather и вставь его токен. Агент сможет писать от имени бота и читать сообщения, которые пишут боту. Личные чаты недоступны: Bot API их не отдаёт, а личный аккаунт потребовал бы MTProto с api_id/api_hash и сессией.",
                    "A bot via the Bot API: create one with @BotFather and paste its token. The agent can post as the bot and read messages sent to the bot. Personal chats are not available: the Bot API cannot read them, and a personal account would need MTProto with api_id/api_hash and a session.",
                ),
            )
            CardGroup {
                card("telegram") { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Send,
                        title = "Telegram",
                        summary = when {
                            current.telegramConnected && current.telegramBotUsername.isNotBlank() -> "@${current.telegramBotUsername}"
                            current.telegramConnected -> t("Подключён", "Connected")
                            else -> t("Не подключён", "Not connected")
                        },
                        shape = shape,
                        below = {
                            FormField(
                                value = current.telegramBotToken,
                                onValueChange = { draft = current.copy(telegramBotToken = it) },
                                label = t("Токен бота от @BotFather", "Bot token from @BotFather"),
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(12.dp))
                            Row {
                                Button(
                                    enabled = !busy && current.telegramBotToken.isNotBlank(),
                                    onClick = {
                                        busy = true
                                        scope.launch {
                                            runCatching { container.telegramClient.botUsername(current.telegramBotToken.trim()) }
                                                .onSuccess { username ->
                                                    val next = current.copy(
                                                        telegramBotToken = current.telegramBotToken.trim(),
                                                        telegramBotUsername = username,
                                                    )
                                                    container.settings.updateTools { it.copy(integrations = next) }
                                                    draft = next
                                                    report(t("Telegram-бот подключён: @$username", "Telegram bot connected: @$username"), false)
                                                }
                                                .onFailure { report(it.message ?: it.javaClass.simpleName, true) }
                                            busy = false
                                        }
                                    },
                                ) { Text(t("Проверить и сохранить", "Check and save")) }
                                if (current.telegramConnected) {
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(
                                        enabled = !busy,
                                        onClick = {
                                            save(
                                                current.copy(telegramBotToken = "", telegramBotUsername = ""),
                                                t("Telegram отключён", "Telegram disconnected"),
                                            )
                                        },
                                    ) { Text(t("Отключить", "Disconnect")) }
                                }
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
