package dev.omma.md3agent.ui.components

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Manage_search
import com.composables.icons.materialsymbols.rounded.Stop_circle
import com.composables.icons.materialsymbols.rounded.Workspaces
import com.composables.icons.materialsymbols.rounded.Smart_toy
import com.composables.icons.materialsymbols.rounded.Checklist
import com.composables.icons.materialsymbols.rounded.Bookmark_remove
import com.composables.icons.materialsymbols.rounded.Edit_note
import com.composables.icons.materialsymbols.rounded.Bookmark_add
import com.composables.icons.materialsymbols.rounded.Bar_chart
import com.composables.icons.materialsymbols.rounded.Build
import com.composables.icons.materialsymbols.rounded.Code
import com.composables.icons.materialsymbols.rounded.Description
import com.composables.icons.materialsymbols.rounded.Edit_document
import com.composables.icons.materialsymbols.rounded.Folder_open
import com.composables.icons.materialsymbols.rounded.Hub
import com.composables.icons.materialsymbols.rounded.Perm_media
import com.composables.icons.materialsymbols.rounded.Language
import com.composables.icons.materialsymbols.rounded.Partly_cloudy_day
import com.composables.icons.materialsymbols.rounded.Quiz
import com.composables.icons.materialsymbols.rounded.Screenshot_monitor
import com.composables.icons.materialsymbols.rounded.Smart_button
import com.composables.icons.materialsymbols.rounded.Terminal
import com.composables.icons.materialsymbols.rounded.Travel_explore
import com.composables.icons.materialsymbols.rounded.Alarm_add
import com.composables.icons.materialsymbols.rounded.Event_upcoming
import com.composables.icons.materialsymbols.rounded.Notification_add
import com.composables.icons.materialsymbols.rounded.Notifications_off
import com.composables.icons.materialsymbols.rounded.Timer
import com.composables.icons.materialsymbols.rounded.Account_tree
import com.composables.icons.materialsymbols.rounded.Forum
import com.composables.icons.materialsymbols.rounded.Article
import com.composables.icons.materialsymbols.rounded.File_save
import com.composables.icons.materialsymbols.rounded.Phone_android
import com.composables.icons.materialsymbols.rounded.Front_hand
import com.composables.icons.materialsymbols.rounded.Touch_app
import com.composables.icons.materialsymbols.rounded.Calculate
import com.composables.icons.materialsymbols.rounded.Translate
import com.composables.icons.materialsymbols.rounded.Summarize
import com.composables.icons.materialsymbols.rounded.Payments
import com.composables.icons.materialsymbols.rounded.Speed
import com.composables.icons.materialsymbols.rounded.Key
import com.composables.icons.materialsymbols.rounded.Data_object
import com.composables.icons.materialsymbols.rounded.Shield_lock
import com.composables.icons.materialsymbols.rounded.Text_fields
import com.composables.icons.materialsymbols.rounded.Schedule
import com.composables.icons.materialsymbols.rounded.Image
import com.composables.icons.materialsymbols.rounded.Menu_book
import com.composables.icons.materialsymbols.rounded.Public
import com.composables.icons.materialsymbols.rounded.Extension
import com.composables.icons.materialsymbols.rounded.Celebration
import com.composables.icons.materialsymbols.rounded.Dns
import com.composables.icons.materialsymbols.rounded.Rocket_launch
import com.composables.icons.materialsymbols.rounded.Package_2
import com.composables.icons.materialsymbols.rounded.Library_books
import com.composables.icons.materialsymbols.rounded.Eco
import dev.omma.md3agent.R
import dev.omma.md3agent.mcp.McpTool
import dev.omma.md3agent.tools.AskUserTool
import dev.omma.md3agent.tools.ReadScreenTool
import dev.omma.md3agent.tools.ShowChartTool
import dev.omma.md3agent.tools.ShowDiagramTool
import dev.omma.md3agent.tools.ShowUiTool
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.chats.ExportChatTool
import dev.omma.md3agent.tools.chats.ListChatsTool
import dev.omma.md3agent.tools.chats.ReadChatTool
import dev.omma.md3agent.tools.chats.SearchMessagesTool
import dev.omma.md3agent.tools.files.ListFilesTool
import dev.omma.md3agent.tools.files.ReadFileTool
import dev.omma.md3agent.tools.files.SendFilesTool
import dev.omma.md3agent.tools.files.WriteFileTool
import dev.omma.md3agent.tools.memory.MemoryDeleteTool
import dev.omma.md3agent.tools.memory.MemorySaveTool
import dev.omma.md3agent.tools.memory.MemorySearchTool
import dev.omma.md3agent.tools.memory.MemoryUpdateTool
import dev.omma.md3agent.tools.reminders.CancelReminderTool
import dev.omma.md3agent.tools.reminders.ListRemindersTool
import dev.omma.md3agent.tools.reminders.SetAlarmTool
import dev.omma.md3agent.tools.reminders.SetReminderTool
import dev.omma.md3agent.tools.image.GenerateImageTool
import dev.omma.md3agent.tools.schedule.CancelScheduledTaskTool
import dev.omma.md3agent.tools.schedule.ListScheduledTasksTool
import dev.omma.md3agent.tools.schedule.ScheduleTaskTool
import dev.omma.md3agent.tools.reminders.SetTimerTool
import dev.omma.md3agent.tools.phone.PhoneActionTool
import dev.omma.md3agent.tools.phone.PhoneScreenTool
import dev.omma.md3agent.tools.phone.PhoneHandoffTool
import dev.omma.md3agent.tools.phone.PhoneScreenshotTool
import dev.omma.md3agent.tools.system.RunCommandTool
import dev.omma.md3agent.tools.system.RunPythonTool
import dev.omma.md3agent.tools.weather.WeatherTool
import dev.omma.md3agent.tools.web.ReadWebpageTool
import dev.omma.md3agent.tools.web.WebSearchTool
import dev.omma.md3agent.tools.notes.DeleteNoteTool
import dev.omma.md3agent.tools.notes.ReadNotesTool
import dev.omma.md3agent.tools.notes.SaveNoteTool
import dev.omma.md3agent.tools.utility.CalculateTool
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
import dev.omma.md3agent.tools.utility.CryptoPriceTool
import dev.omma.md3agent.tools.utility.DictionaryTool
import dev.omma.md3agent.tools.utility.GeocodeTool
import dev.omma.md3agent.tools.utility.NewsHeadlinesTool
import dev.omma.md3agent.tools.utility.PublicHolidaysTool
import dev.omma.md3agent.tools.utility.WikipediaTool
import dev.omma.md3agent.tools.utility.IpLookupTool
import dev.omma.md3agent.tools.utility.IssPositionTool
import dev.omma.md3agent.tools.utility.SunriseSunsetTool
import dev.omma.md3agent.tools.utility.AirQualityTool
import dev.omma.md3agent.tools.utility.BookSearchTool
import dev.omma.md3agent.tools.utility.PackageLookupTool
import dev.omma.md3agent.plugins.PluginTool
import dev.omma.md3agent.tools.TodoWriteTool
import dev.omma.md3agent.tools.files.EditFileTool
import dev.omma.md3agent.tools.system.StopCommandTool
import dev.omma.md3agent.tools.UseSkillTool
import dev.omma.md3agent.tools.agents.CheckSubagentsTool
import dev.omma.md3agent.tools.agents.RunSubagentTool
import dev.omma.md3agent.tools.agents.RunSwarmTool
import dev.omma.md3agent.tools.agents.StopSubagentTool
import dev.omma.md3agent.ui.text.UiText

enum class ToolCategory(@StringRes val title: Int) {
    ASSISTANT(R.string.tools_category_assistant),
    SUBAGENTS(R.string.subagents_title),
    MEMORY(R.string.tools_category_memory),
    CHATS(R.string.tools_category_chats),
    WEB(R.string.tools_category_web),
    SCREEN(R.string.tools_category_screen),
    PHONE(R.string.tools_category_phone),
    FILES(R.string.tools_category_files),
    TIME(R.string.tools_category_time),
    UTILITY(R.string.tools_category_utility),
    SYSTEM(R.string.tools_category_system),
    OTHER(R.string.tools_category_other),
    MCP(R.string.tools_category_mcp),
}

enum class ToolGroup(@StringRes val title: Int) {
    BUILT_IN(R.string.tools_group_builtin),
    MCP(R.string.tools_group_mcp),
}

val ToolCategory.group: ToolGroup
    get() = if (this == ToolCategory.MCP) ToolGroup.MCP else ToolGroup.BUILT_IN

data class ToolInfo(val icon: ImageVector, val title: UiText, val summary: UiText, val category: ToolCategory)

object ToolCatalog {
    private val known = mapOf(
        UseSkillTool.NAME to known(ToolCategory.ASSISTANT, MaterialSymbols.Rounded.Menu_book, R.string.tools_use_skill_title, R.string.tools_use_skill_summary),
        TodoWriteTool.NAME to known(ToolCategory.ASSISTANT, MaterialSymbols.Rounded.Checklist, R.string.tools_todo_title, R.string.tools_todo_summary),
        AskUserTool.NAME to known(ToolCategory.ASSISTANT, MaterialSymbols.Rounded.Quiz, R.string.tools_ask_user_title, R.string.tools_ask_user_summary),
        RunSubagentTool.NAME to known(ToolCategory.SUBAGENTS, MaterialSymbols.Rounded.Smart_toy, R.string.tools_run_subagent_title, R.string.tools_run_subagent_summary),
        RunSwarmTool.NAME to known(ToolCategory.SUBAGENTS, MaterialSymbols.Rounded.Workspaces, R.string.tools_run_swarm_title, R.string.tools_run_swarm_summary),
        CheckSubagentsTool.NAME to known(ToolCategory.SUBAGENTS, MaterialSymbols.Rounded.Checklist, R.string.tools_check_subagents_title, R.string.tools_check_subagents_summary),
        StopSubagentTool.NAME to known(ToolCategory.SUBAGENTS, MaterialSymbols.Rounded.Stop_circle, R.string.tools_stop_subagent_title, R.string.tools_stop_subagent_summary),
        MemorySaveTool.NAME to known(ToolCategory.MEMORY, MaterialSymbols.Rounded.Bookmark_add, R.string.tools_memory_save_title, R.string.tools_memory_save_summary),
        MemoryUpdateTool.NAME to known(ToolCategory.MEMORY, MaterialSymbols.Rounded.Edit_note, R.string.tools_memory_update_title, R.string.tools_memory_update_summary),
        MemoryDeleteTool.NAME to known(ToolCategory.MEMORY, MaterialSymbols.Rounded.Bookmark_remove, R.string.tools_memory_delete_title, R.string.tools_memory_delete_summary),
        MemorySearchTool.NAME to known(ToolCategory.MEMORY, MaterialSymbols.Rounded.Manage_search, R.string.tools_memory_search_title, R.string.tools_memory_search_summary),
        ListChatsTool.NAME to known(ToolCategory.CHATS, MaterialSymbols.Rounded.Forum, R.string.tools_list_chats_title, R.string.tools_list_chats_summary),
        ReadChatTool.NAME to known(ToolCategory.CHATS, MaterialSymbols.Rounded.Article, R.string.tools_read_chat_title, R.string.tools_read_chat_summary),
        SearchMessagesTool.NAME to known(ToolCategory.CHATS, MaterialSymbols.Rounded.Manage_search, R.string.tools_search_messages_title, R.string.tools_search_messages_summary),
        ExportChatTool.NAME to known(ToolCategory.CHATS, MaterialSymbols.Rounded.File_save, R.string.tools_export_chat_title, R.string.tools_export_chat_summary),
        WebSearchTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Travel_explore, R.string.tools_web_search_title, R.string.tools_web_search_summary),
        ReadWebpageTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Language, R.string.tools_read_webpage_title, R.string.tools_read_webpage_summary),
        WeatherTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Partly_cloudy_day, R.string.tools_weather_title, R.string.tools_weather_summary),
        ReadScreenTool.NAME to known(ToolCategory.SCREEN, MaterialSymbols.Rounded.Screenshot_monitor, R.string.tools_read_screen_title, R.string.tools_read_screen_summary),
        ShowUiTool.NAME to known(ToolCategory.SCREEN, MaterialSymbols.Rounded.Smart_button, R.string.tools_show_ui_title, R.string.tools_show_ui_summary),
        ShowDiagramTool.NAME to known(ToolCategory.SCREEN, MaterialSymbols.Rounded.Account_tree, R.string.tools_show_diagram_title, R.string.tools_show_diagram_summary),
        ShowChartTool.NAME to known(ToolCategory.SCREEN, MaterialSymbols.Rounded.Bar_chart, R.string.tools_show_chart_title, R.string.tools_show_chart_summary),
        PhoneScreenTool.NAME to known(ToolCategory.PHONE, MaterialSymbols.Rounded.Phone_android, R.string.tools_phone_screen_title, R.string.tools_phone_screen_summary),
        PhoneScreenshotTool.NAME to known(ToolCategory.PHONE, MaterialSymbols.Rounded.Screenshot_monitor, R.string.tools_phone_screenshot_title, R.string.tools_phone_screenshot_summary),
        PhoneActionTool.NAME to known(ToolCategory.PHONE, MaterialSymbols.Rounded.Touch_app, R.string.tools_phone_action_title, R.string.tools_phone_action_summary),
        PhoneHandoffTool.NAME to known(ToolCategory.PHONE, MaterialSymbols.Rounded.Front_hand, R.string.tools_phone_handoff_title, R.string.tools_phone_handoff_summary),
        RunCommandTool.NAME to known(ToolCategory.SYSTEM, MaterialSymbols.Rounded.Terminal, R.string.tools_run_command_title, R.string.tools_run_command_summary),
        StopCommandTool.NAME to known(ToolCategory.SYSTEM, MaterialSymbols.Rounded.Stop_circle, R.string.tools_stop_command_title, R.string.tools_stop_command_summary),
        RunPythonTool.NAME to known(ToolCategory.SYSTEM, MaterialSymbols.Rounded.Code, R.string.tools_run_python_title, R.string.tools_run_python_summary),
        ListFilesTool.NAME to known(ToolCategory.FILES, MaterialSymbols.Rounded.Folder_open, R.string.tools_list_files_title, R.string.tools_list_files_summary),
        ReadFileTool.NAME to known(ToolCategory.FILES, MaterialSymbols.Rounded.Description, R.string.tools_read_file_title, R.string.tools_read_file_summary),
        WriteFileTool.NAME to known(ToolCategory.FILES, MaterialSymbols.Rounded.Edit_document, R.string.tools_write_file_title, R.string.tools_write_file_summary),
        EditFileTool.NAME to known(ToolCategory.FILES, MaterialSymbols.Rounded.Edit_note, R.string.tools_edit_file_title, R.string.tools_edit_file_summary),
        SendFilesTool.NAME to known(ToolCategory.FILES, MaterialSymbols.Rounded.Perm_media, R.string.tools_send_files_title, R.string.tools_send_files_summary),
        SetReminderTool.NAME to known(ToolCategory.TIME, MaterialSymbols.Rounded.Notification_add, R.string.tools_set_reminder_title, R.string.tools_set_reminder_summary),
        ListRemindersTool.NAME to known(ToolCategory.TIME, MaterialSymbols.Rounded.Event_upcoming, R.string.tools_list_reminders_title, R.string.tools_list_reminders_summary),
        CancelReminderTool.NAME to known(ToolCategory.TIME, MaterialSymbols.Rounded.Notifications_off, R.string.tools_cancel_reminder_title, R.string.tools_cancel_reminder_summary),
        SetAlarmTool.NAME to known(ToolCategory.TIME, MaterialSymbols.Rounded.Alarm_add, R.string.tools_set_alarm_title, R.string.tools_set_alarm_summary),
        SetTimerTool.NAME to known(ToolCategory.TIME, MaterialSymbols.Rounded.Timer, R.string.tools_set_timer_title, R.string.tools_set_timer_summary),
        CalculateTool.NAME to known(ToolCategory.UTILITY, MaterialSymbols.Rounded.Calculate, R.string.tools_calculate_title, R.string.tools_calculate_summary),
        ConvertUnitsTool.NAME to known(ToolCategory.UTILITY, MaterialSymbols.Rounded.Speed, R.string.tools_convert_units_title, R.string.tools_convert_units_summary),
        ConvertCurrencyTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Payments, R.string.tools_convert_currency_title, R.string.tools_convert_currency_summary),
        TranslateTextTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Translate, R.string.tools_translate_title, R.string.tools_translate_summary),
        SummarizeTool.NAME to known(ToolCategory.UTILITY, MaterialSymbols.Rounded.Summarize, R.string.tools_summarize_title, R.string.tools_summarize_summary),
        TextStatsTool.NAME to known(ToolCategory.UTILITY, MaterialSymbols.Rounded.Text_fields, R.string.tools_text_stats_title, R.string.tools_text_stats_summary),
        EncodeDecodeTool.NAME to known(ToolCategory.UTILITY, MaterialSymbols.Rounded.Data_object, R.string.tools_encode_title, R.string.tools_encode_summary),
        HashTextTool.NAME to known(ToolCategory.UTILITY, MaterialSymbols.Rounded.Shield_lock, R.string.tools_hash_title, R.string.tools_hash_summary),
        GeneratePasswordTool.NAME to known(ToolCategory.UTILITY, MaterialSymbols.Rounded.Key, R.string.tools_password_title, R.string.tools_password_summary),
        DateTimeTool.NAME to known(ToolCategory.TIME, MaterialSymbols.Rounded.Schedule, R.string.tools_datetime_title, R.string.tools_datetime_summary),
        MakeQrCodeTool.NAME to known(ToolCategory.UTILITY, MaterialSymbols.Rounded.Image, R.string.tools_qr_title, R.string.tools_qr_summary),
        GenerateImageTool.NAME to ToolInfo(MaterialSymbols.Rounded.Image, UiText.Raw("Генерация картинок"), UiText.Raw("Рисует картинку через image-модель провайдера"), ToolCategory.UTILITY),
        ScheduleTaskTool.NAME to ToolInfo(MaterialSymbols.Rounded.Schedule, UiText.Raw("Задача по расписанию"), UiText.Raw("Агент выполняет промпт по расписанию"), ToolCategory.TIME),
        ListScheduledTasksTool.NAME to ToolInfo(MaterialSymbols.Rounded.Schedule, UiText.Raw("Список задач"), UiText.Raw("Задачи агента по расписанию"), ToolCategory.TIME),
        CancelScheduledTaskTool.NAME to ToolInfo(MaterialSymbols.Rounded.Schedule, UiText.Raw("Отменить задачу"), UiText.Raw("Удаляет задачу по расписанию"), ToolCategory.TIME),
        WikipediaTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Menu_book, R.string.tools_wikipedia_title, R.string.tools_wikipedia_summary),
        DictionaryTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Translate, R.string.tools_dictionary_title, R.string.tools_dictionary_summary),
        GeocodeTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Public, R.string.tools_geocode_title, R.string.tools_geocode_summary),
        NewsHeadlinesTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Article, R.string.tools_news_title, R.string.tools_news_summary),
        CryptoPriceTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Payments, R.string.tools_crypto_title, R.string.tools_crypto_summary),
        PublicHolidaysTool.NAME to known(ToolCategory.TIME, MaterialSymbols.Rounded.Celebration, R.string.tools_holidays_title, R.string.tools_holidays_summary),
        IpLookupTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Dns, R.string.tools_ip_title, R.string.tools_ip_summary),
        SunriseSunsetTool.NAME to known(ToolCategory.TIME, MaterialSymbols.Rounded.Partly_cloudy_day, R.string.tools_sunrise_title, R.string.tools_sunrise_summary),
        IssPositionTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Rocket_launch, R.string.tools_iss_title, R.string.tools_iss_summary),
        AirQualityTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Eco, R.string.tools_air_title, R.string.tools_air_summary),
        BookSearchTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Library_books, R.string.tools_book_title, R.string.tools_book_summary),
        PackageLookupTool.NAME to known(ToolCategory.WEB, MaterialSymbols.Rounded.Package_2, R.string.tools_package_title, R.string.tools_package_summary),
        SaveNoteTool.NAME to known(ToolCategory.MEMORY, MaterialSymbols.Rounded.Edit_note, R.string.tools_save_note_title, R.string.tools_save_note_summary),
        ReadNotesTool.NAME to known(ToolCategory.MEMORY, MaterialSymbols.Rounded.Article, R.string.tools_read_notes_title, R.string.tools_read_notes_summary),
        DeleteNoteTool.NAME to known(ToolCategory.MEMORY, MaterialSymbols.Rounded.Bookmark_remove, R.string.tools_delete_note_title, R.string.tools_delete_note_summary),
    )

    fun of(toolName: String): ToolInfo = known[toolName] ?: when {
        McpTool.isMcpName(toolName) -> ToolInfo(MaterialSymbols.Rounded.Hub, UiText.Raw(McpTool.shortName(toolName)), UiText.Raw(""), ToolCategory.MCP)
        else -> ToolInfo(MaterialSymbols.Rounded.Build, UiText.Raw(toolName), UiText.Raw(""), ToolCategory.OTHER)
    }

    fun of(tool: Tool): ToolInfo = when (tool) {
        is PluginTool -> ToolInfo(
            MaterialSymbols.Rounded.Extension,
            UiText.Raw(tool.spec.name),
            UiText.Raw(tool.spec.description.take(MAX_SUMMARY_CHARS)),
            ToolCategory.OTHER,
        )
        is McpTool -> ToolInfo(
            MaterialSymbols.Rounded.Hub,
            UiText.Raw("${tool.serverName} · ${tool.displayName}"),
            UiText.Raw(tool.remote.description.lineSequence().firstOrNull().orEmpty().take(MAX_SUMMARY_CHARS)),
            ToolCategory.MCP,
        )
        else -> of(tool.spec.name)
    }

    private fun known(category: ToolCategory, icon: ImageVector, @StringRes title: Int, @StringRes summary: Int): ToolInfo =
        ToolInfo(icon, UiText.Resource(title), UiText.Resource(summary), category)

    private const val MAX_SUMMARY_CHARS = 160
}
