package dev.omma.md3agent.tools.integrations

import android.util.Base64
import dev.omma.md3agent.data.integrations.GitHubClient
import dev.omma.md3agent.data.integrations.GmailClient
import dev.omma.md3agent.data.integrations.TelegramClient
import dev.omma.md3agent.data.integrations.objects
import dev.omma.md3agent.data.integrations.parseArray
import dev.omma.md3agent.data.integrations.parseObject
import dev.omma.md3agent.data.integrations.text
import dev.omma.md3agent.data.settings.IntegrationSettings
import dev.omma.md3agent.data.settings.ToolPermission
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolSpec
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolOutcome
import dev.omma.md3agent.tools.integerProperty
import dev.omma.md3agent.tools.objectSchema
import dev.omma.md3agent.tools.optionalInt
import dev.omma.md3agent.tools.optionalString
import dev.omma.md3agent.tools.requireString
import dev.omma.md3agent.tools.stringProperty
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

private fun IntegrationSettings.requireGmail(): IntegrationSettings {
    if (!gmailConnected) throw IllegalStateException("Gmail is not connected. Connect it in Settings > Integrations.")
    return this
}

private fun IntegrationSettings.requireGitHub(): String {
    if (!githubConnected) throw IllegalStateException("GitHub is not connected. Add a personal access token in Settings > Integrations.")
    return githubToken
}

private fun IntegrationSettings.requireTelegram(): String {
    if (!telegramConnected) throw IllegalStateException("Telegram bot is not connected. Add a @BotFather bot token in Settings > Integrations.")
    return telegramBotToken
}

private fun headerValue(message: JsonObject, name: String): String? {
    val headers = (message["payload"] as? JsonObject)?.objects("headers").orEmpty()
    return headers.firstOrNull { it.text("name")?.equals(name, ignoreCase = true) == true }?.text("value")
}

private fun decodeBody(part: JsonObject): String? {
    val mime = part.text("mimeType").orEmpty()
    val data = (part["body"] as? JsonObject)?.text("data")
    if (mime == "text/plain" && !data.isNullOrBlank()) {
        return runCatching {
            String(Base64.decode(data, Base64.URL_SAFE), Charsets.UTF_8)
        }.getOrNull()
    }
    return part.objects("parts").firstNotNullOfOrNull { decodeBody(it) }
}

class GmailSearchTool(private val gmail: GmailClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "gmail_search",
        description = "Searches the connected Gmail mailbox (Gmail query syntax, e.g. \"from:alice newer_than:7d\") " +
            "and returns sender, subject, date and snippet for each match. Read-only.",
        parameters = objectSchema(required = listOf("query")) {
            stringProperty("query", "Gmail search query")
            integerProperty("count", "How many messages, 1 to 20", 1, 20)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val config = settings.integrations.requireGmail()
        val count = (arguments.optionalInt("count") ?: 10).coerceIn(1, 20)
        val list = parseObject(
            gmail.get(
                "users/me/messages", config,
                mapOf("q" to arguments.requireString("query"), "maxResults" to count.toString()),
            ),
        )
        val ids = list.objects("messages").mapNotNull { it.text("id") }
        if (ids.isEmpty()) return ToolOutcome("No messages match.")
        val lines = ids.map { id ->
            val message = parseObject(gmail.get("users/me/messages/$id", config, mapOf("format" to "metadata")))
            listOfNotNull(
                "id: $id",
                headerValue(message, "From")?.let { "from: $it" },
                headerValue(message, "Subject")?.let { "subject: $it" },
                headerValue(message, "Date")?.let { "date: $it" },
                message.text("snippet")?.let { "snippet: $it" },
            ).joinToString("\n")
        }
        return ToolOutcome(lines.joinToString("\n---\n"))
    }
}

class GmailReadTool(private val gmail: GmailClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "gmail_read",
        description = "Reads one Gmail message by id (from gmail_search) and returns headers plus the plain-text body. Read-only.",
        parameters = objectSchema(required = listOf("id")) {
            stringProperty("id", "Message id from gmail_search")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val config = settings.integrations.requireGmail()
        val id = arguments.requireString("id")
        val message = parseObject(gmail.get("users/me/messages/$id", config, mapOf("format" to "full")))
        val payload = message["payload"] as? JsonObject ?: JsonObject(emptyMap())
        val body = decodeBody(payload) ?: message.text("snippet").orEmpty()
        return ToolOutcome(
            listOfNotNull(
                headerValue(message, "From")?.let { "From: $it" },
                headerValue(message, "To")?.let { "To: $it" },
                headerValue(message, "Subject")?.let { "Subject: $it" },
                headerValue(message, "Date")?.let { "Date: $it" },
                "",
                body.take(MAX_BODY_CHARS),
            ).joinToString("\n"),
        )
    }

    private companion object { const val MAX_BODY_CHARS = 20_000 }
}

class GmailSendTool(private val gmail: GmailClient) : Tool {
    override val defaultPermission = ToolPermission.ASK
    override val spec = ToolSpec(
        name = "gmail_send",
        description = "Sends an email from the connected Gmail account. Asks the user first.",
        parameters = objectSchema(required = listOf("to", "subject", "text")) {
            stringProperty("to", "Recipient email address")
            stringProperty("subject", "Subject line")
            stringProperty("text", "Plain-text body")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val config = settings.integrations.requireGmail()
        val sent = parseObject(
            gmail.send(
                arguments.requireString("to"),
                arguments.requireString("subject"),
                arguments.requireString("text"),
                config,
            ),
        )
        return ToolOutcome("Email sent, id: ${sent.text("id").orEmpty()}")
    }
}

class GmailLabelsTool(private val gmail: GmailClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "gmail_labels",
        description = "Lists Gmail labels with unread/total counts. Read-only.",
        parameters = objectSchema(required = emptyList()) {},
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val config = settings.integrations.requireGmail()
        val labels = parseObject(gmail.get("users/me/labels", config)).objects("labels")
        if (labels.isEmpty()) return ToolOutcome("No labels.")
        return ToolOutcome(labels.joinToString("\n") { "${it.text("name")} (${it.text("id")})" })
    }
}

class GitHubReposTool(private val github: GitHubClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "github_repos",
        description = "Lists repositories of the connected GitHub account, most recently updated first. Read-only.",
        parameters = objectSchema(required = emptyList()) {
            integerProperty("count", "How many repositories, 1 to 50", 1, 50)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val token = settings.integrations.requireGitHub()
        val count = (arguments.optionalInt("count") ?: 20).coerceIn(1, 50)
        val repos = parseArray(
            github.get("user/repos", token, mapOf("per_page" to count.toString(), "sort" to "updated")),
        )
        if (repos.isEmpty()) return ToolOutcome("No repositories.")
        return ToolOutcome(
            repos.joinToString("\n") { repo ->
                listOfNotNull(
                    repo.text("full_name"),
                    repo.text("description")?.takeIf { it.isNotBlank() }?.let { "— $it" },
                    if (repo.text("private") == "true") "(private)" else null,
                    repo.text("language")?.let { "[$it]" },
                ).joinToString(" ")
            },
        )
    }
}

class GitHubIssuesTool(private val github: GitHubClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "github_issues",
        description = "Lists open GitHub issues. With repo (owner/name) lists that repo's issues; " +
            "without it lists issues assigned to or created by the connected account. Read-only.",
        parameters = objectSchema(required = emptyList()) {
            stringProperty("repo", "Repository as owner/name; omit for the account's issues")
            integerProperty("count", "How many issues, 1 to 50", 1, 50)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val token = settings.integrations.requireGitHub()
        val count = (arguments.optionalInt("count") ?: 20).coerceIn(1, 50)
        val repo = arguments.optionalString("repo")
        val issues = if (repo != null) {
            parseArray(github.get("repos/$repo/issues", token, mapOf("state" to "open", "per_page" to count.toString())))
                .filter { it["pull_request"] == null }
        } else {
            parseArray(github.get("issues", token, mapOf("filter" to "all", "state" to "open", "per_page" to count.toString())))
        }
        if (issues.isEmpty()) return ToolOutcome("No open issues.")
        return ToolOutcome(
            issues.joinToString("\n") { issue ->
                "#${(issue["number"] as? JsonPrimitive)?.contentOrNull} ${issue.text("title")} — ${issue.text("html_url")}"
            },
        )
    }
}

class GitHubCreateIssueTool(private val github: GitHubClient) : Tool {
    override val defaultPermission = ToolPermission.ASK
    override val spec = ToolSpec(
        name = "github_create_issue",
        description = "Creates a GitHub issue in a repository (owner/name). Asks the user first.",
        parameters = objectSchema(required = listOf("repo", "title")) {
            stringProperty("repo", "Repository as owner/name")
            stringProperty("title", "Issue title")
            stringProperty("body", "Issue body in Markdown")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val token = settings.integrations.requireGitHub()
        val payload = buildJsonObject {
            put("title", arguments.requireString("title"))
            arguments.optionalString("body")?.let { put("body", it) }
        }.toString()
        val issue = parseObject(github.post("repos/${arguments.requireString("repo")}/issues", token, payload))
        return ToolOutcome("Issue created: ${issue.text("html_url").orEmpty()}")
    }
}

class GitHubPullRequestsTool(private val github: GitHubClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "github_pull_requests",
        description = "Lists open pull requests of a repository (owner/name), or the account's own when repo is omitted. Read-only.",
        parameters = objectSchema(required = emptyList()) {
            stringProperty("repo", "Repository as owner/name; omit for the account's pull requests")
            integerProperty("count", "How many pull requests, 1 to 50", 1, 50)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val token = settings.integrations.requireGitHub()
        val count = (arguments.optionalInt("count") ?: 20).coerceIn(1, 50)
        val repo = arguments.optionalString("repo")
        val pulls = if (repo != null) {
            parseArray(github.get("repos/$repo/pulls", token, mapOf("state" to "open", "per_page" to count.toString())))
        } else {
            val login = settings.integrations.githubLogin.ifBlank { github.login(token) }
            parseObject(
                github.get(
                    "search/issues", token,
                    mapOf("q" to "is:pr is:open author:$login", "per_page" to count.toString()),
                ),
            ).objects("items")
        }
        if (pulls.isEmpty()) return ToolOutcome("No open pull requests.")
        return ToolOutcome(
            pulls.joinToString("\n") { pull ->
                "#${(pull["number"] as? JsonPrimitive)?.contentOrNull} ${pull.text("title")} — ${pull.text("html_url")}"
            },
        )
    }
}

class GitHubSearchCodeTool(private val github: GitHubClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "github_search_code",
        description = "Searches code on GitHub (GitHub code-search syntax, e.g. \"repo:owner/name TODO\"). Read-only.",
        parameters = objectSchema(required = listOf("query")) {
            stringProperty("query", "Code search query")
            integerProperty("count", "How many results, 1 to 30", 1, 30)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val token = settings.integrations.requireGitHub()
        val count = (arguments.optionalInt("count") ?: 10).coerceIn(1, 30)
        val items = parseObject(
            github.get(
                "search/code", token,
                mapOf("q" to arguments.requireString("query"), "per_page" to count.toString()),
            ),
        ).objects("items")
        if (items.isEmpty()) return ToolOutcome("No code matches.")
        return ToolOutcome(
            items.joinToString("\n") { item ->
                val repo = (item["repository"] as? JsonObject)?.text("full_name").orEmpty()
                "$repo ${item.text("path")} — ${item.text("html_url")}"
            },
        )
    }
}

class GitHubNotificationsTool(private val github: GitHubClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "github_notifications",
        description = "Lists unread GitHub notifications of the connected account. Read-only.",
        parameters = objectSchema(required = emptyList()) {
            integerProperty("count", "How many notifications, 1 to 50", 1, 50)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val token = settings.integrations.requireGitHub()
        val count = (arguments.optionalInt("count") ?: 20).coerceIn(1, 50)
        val notes = parseArray(github.get("notifications", token, mapOf("per_page" to count.toString())))
        if (notes.isEmpty()) return ToolOutcome("No unread notifications.")
        return ToolOutcome(
            notes.joinToString("\n") { note ->
                val subject = note["subject"] as? JsonObject
                val repo = (note["repository"] as? JsonObject)?.text("full_name").orEmpty()
                "$repo: ${subject?.text("title").orEmpty()} (${note.text("reason").orEmpty()})"
            },
        )
    }
}

class TelegramSendTool(private val telegram: TelegramClient) : Tool {
    override val defaultPermission = ToolPermission.ASK
    override val spec = ToolSpec(
        name = "telegram_send_message",
        description = "Sends a Telegram message through the connected bot (@BotFather bot, not the personal account). " +
            "chat_id is a numeric chat id or @channel username the bot can post to. Asks the user first.",
        parameters = objectSchema(required = listOf("chat_id", "text")) {
            stringProperty("chat_id", "Numeric chat id or @channel username")
            stringProperty("text", "Message text")
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val token = settings.integrations.requireTelegram()
        val payload = buildJsonObject {
            put("chat_id", arguments.requireString("chat_id"))
            put("text", arguments.requireString("text"))
        }.toString()
        val result = telegram.call(token, "sendMessage", payload)["result"] as? JsonObject
        return ToolOutcome("Message sent, id: ${(result?.get("message_id") as? JsonPrimitive)?.contentOrNull.orEmpty()}")
    }
}

class TelegramUpdatesTool(private val telegram: TelegramClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "telegram_get_updates",
        description = "Reads recent messages sent to the connected Telegram bot (Bot API getUpdates). " +
            "Only chats that wrote to the bot appear; personal chats are not accessible. Read-only.",
        parameters = objectSchema(required = emptyList()) {
            integerProperty("count", "How many updates, 1 to 50", 1, 50)
        },
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val token = settings.integrations.requireTelegram()
        val count = (arguments.optionalInt("count") ?: 20).coerceIn(1, 50)
        val payload = buildJsonObject { put("limit", count); put("timeout", 0) }.toString()
        val updates = (telegram.call(token, "getUpdates", payload)["result"] as? JsonArray)
            ?.mapNotNull { it as? JsonObject }.orEmpty()
        if (updates.isEmpty()) return ToolOutcome("No updates. Write to the bot first, then ask again.")
        return ToolOutcome(
            updates.joinToString("\n---\n") { update ->
                val message = update["message"] as? JsonObject ?: update["channel_post"] as? JsonObject
                val from = (message?.get("from") as? JsonObject)?.text("username")
                    ?: (message?.get("from") as? JsonObject)?.text("first_name")
                val chat = message?.get("chat") as? JsonObject
                listOfNotNull(
                    from?.let { "from: $it" },
                    chat?.let { "chat: ${it.text("title") ?: it.text("username") ?: (it["id"] as? JsonPrimitive)?.contentOrNull}" },
                    message?.text("text")?.let { "text: $it" },
                ).joinToString("\n").ifBlank { "(non-text update)" }
            },
        )
    }
}

class TelegramBotInfoTool(private val telegram: TelegramClient) : Tool {
    override val parallelSafe = true
    override val spec = ToolSpec(
        name = "telegram_bot_info",
        description = "Shows the connected Telegram bot's name and username. Read-only.",
        parameters = objectSchema(required = emptyList()) {},
    )

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val token = settings.integrations.requireTelegram()
        val me = telegram.call(token, "getMe")["result"] as? JsonObject
        return ToolOutcome("Bot: ${me?.text("first_name").orEmpty()} (@${me?.text("username").orEmpty()})")
    }
}
