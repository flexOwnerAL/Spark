package dev.omma.md3agent.subagents

import dev.omma.md3agent.data.settings.ToolFilter
import dev.omma.md3agent.data.settings.ToolPermission
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.mcp.McpTool
import dev.omma.md3agent.tools.AskUserTool
import dev.omma.md3agent.tools.ReadScreenTool
import dev.omma.md3agent.tools.ShowChartTool
import dev.omma.md3agent.tools.ShowDiagramTool
import dev.omma.md3agent.tools.ShowUiTool
import dev.omma.md3agent.tools.TodoWriteTool
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolRegistry
import dev.omma.md3agent.tools.UseSkillTool
import dev.omma.md3agent.tools.agents.CheckSubagentsTool
import dev.omma.md3agent.tools.agents.RunSubagentTool
import dev.omma.md3agent.tools.agents.RunSwarmTool
import dev.omma.md3agent.tools.agents.StopSubagentTool
import dev.omma.md3agent.tools.chats.ListChatsTool
import dev.omma.md3agent.tools.chats.ReadChatTool
import dev.omma.md3agent.tools.chats.SearchMessagesTool
import dev.omma.md3agent.tools.files.ListFilesTool
import dev.omma.md3agent.tools.files.ReadFileTool
import dev.omma.md3agent.tools.files.SendFilesTool
import dev.omma.md3agent.tools.memory.MemoryDeleteTool
import dev.omma.md3agent.tools.memory.MemorySaveTool
import dev.omma.md3agent.tools.memory.MemorySearchTool
import dev.omma.md3agent.tools.memory.MemoryUpdateTool
import dev.omma.md3agent.tools.phone.PhoneHandoffTool
import dev.omma.md3agent.tools.reminders.CancelReminderTool
import dev.omma.md3agent.tools.reminders.ListRemindersTool
import dev.omma.md3agent.tools.reminders.SetAlarmTool
import dev.omma.md3agent.tools.reminders.SetReminderTool
import dev.omma.md3agent.tools.reminders.SetTimerTool
import dev.omma.md3agent.tools.weather.WeatherTool
import dev.omma.md3agent.tools.web.ReadWebpageTool
import dev.omma.md3agent.tools.web.WebSearchTool

object SubagentPermissions {
    private val WITHHELD = setOf(
        RunSubagentTool.NAME, RunSwarmTool.NAME, StopSubagentTool.NAME, CheckSubagentsTool.NAME,
        AskUserTool.NAME, PhoneHandoffTool.NAME, ShowUiTool.NAME, ShowChartTool.NAME, ShowDiagramTool.NAME, SendFilesTool.NAME,
        MemorySaveTool.NAME, MemoryUpdateTool.NAME, MemoryDeleteTool.NAME,
        SetReminderTool.NAME, CancelReminderTool.NAME, SetAlarmTool.NAME, SetTimerTool.NAME,
    )

    private val READING = setOf(
        WebSearchTool.NAME, ReadWebpageTool.NAME, WeatherTool.NAME, ReadScreenTool.NAME,
        ListFilesTool.NAME, ReadFileTool.NAME, ListChatsTool.NAME, ReadChatTool.NAME, SearchMessagesTool.NAME,
        MemorySearchTool.NAME, ListRemindersTool.NAME, UseSkillTool.NAME, TodoWriteTool.NAME,
    )

    fun settle(registry: ToolRegistry, caller: ToolSettings, own: ToolSettings, readOnly: Boolean, filters: List<ToolFilter> = emptyList()): ToolSettings {
        val permissions = registry.all.associate { tool ->
            val name = tool.spec.name
            val given = name !in WITHHELD || (name == PhoneHandoffTool.NAME && caller.phoneUse.hasBackground)
            val allowed = given && (!readOnly || reads(tool)) && filters.all { it.allows(name) }
            tool.spec.name to if (allowed) minOf(registry.permission(tool, caller), registry.permission(tool, own)) else ToolPermission.OFF
        }
        return caller.copy(permissions = permissions, phoneUse = caller.phoneUse.copy(backgroundOnly = caller.phoneUse.hasBackground))
    }

    fun canGive(toolName: String): Boolean = toolName !in WITHHELD

    private fun reads(tool: Tool): Boolean = tool.spec.name in READING || (tool is McpTool && tool.remote.readOnly)
}
