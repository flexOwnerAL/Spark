package dev.omma.md3agent.feature.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.materialsymbols.MaterialSymbols
import com.composables.icons.materialsymbols.rounded.Add
import com.composables.icons.materialsymbols.rounded.Delete
import com.composables.icons.materialsymbols.rounded.Play_arrow
import com.composables.icons.materialsymbols.rounded.Schedule
import dev.omma.md3agent.App
import dev.omma.md3agent.data.scheduled.ScheduleKind
import dev.omma.md3agent.data.scheduled.ScheduledTask
import dev.omma.md3agent.ui.components.FormField
import dev.omma.md3agent.ui.components.SectionHeader
import dev.omma.md3agent.ui.components.SettingsScaffold
import dev.omma.md3agent.ui.components.morphPress
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Settings › Reminders › Scheduled tasks: recurring prompts the agent runs
 * by itself («каждое утро пришли погоду»). Each run is a fresh chat; the
 * reply arrives as a notification. Tasks can also be created from chat
 * through the schedule_task tool.
 */
@Composable
fun ScheduledTasksScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as App).container }
    val tasks by container.scheduled.tasks.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<ScheduledTask?>(null) }
    var creating by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    SettingsScaffold("Задачи по расписанию", onBack) { padding ->
        Column(Modifier.settingsPage(padding)) {
            SectionHeader("Задачи агента", topPadding = 8.dp)
            SectionCaption(
                "Агент сам выполняет промпт по расписанию в новом чате и присылает уведомление с ответом. " +
                    "Можно попросить и в чате: «каждое утро в 8 присылай погоду».",
            )
            if (!container.scheduled.canNotify) {
                SectionCaption("Уведомления для приложения выключены — результат задач не будет виден.")
            }
            status?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                )
            }
            if (tasks.isEmpty()) {
                SectionCaption("Пока нет ни одной задачи.")
            } else {
                CardGroup {
                    tasks.forEach { task ->
                        card(task.id) { shape ->
                            SwitchCard(
                                icon = MaterialSymbols.Rounded.Schedule,
                                title = task.title.ifBlank { task.prompt.take(48) },
                                summary = buildString {
                                    append(task.describe())
                                    task.nextRunAt?.let { append(" · следующий запуск: ${formatAt(it)}") }
                                    append("\n")
                                    append(task.prompt)
                                },
                                checked = task.enabled,
                                onCheckedChange = { enabled ->
                                    container.scheduled.setEnabled(task.id, enabled)
                                },
                                shape = shape,
                            )
                        }
                        card("actions-${task.id}") { shape ->
                            SettingCard(
                                icon = MaterialSymbols.Rounded.Play_arrow,
                                title = "Изменить / запустить сейчас",
                                summary = task.lastRunAt?.let { "Последний запуск: ${formatAt(it)}" },
                                shape = shape,
                                onClick = { editing = task },
                                trailing = {
                                    Row {
                                        IconButton(
                                            onClick = {
                                                status = "Запускаю «${task.title}»…"
                                                scope.launch {
                                                    container.scheduledExecutor.runNow(task.id)
                                                    status = "Задача «${task.title}» выполнена, ответ — в новом чате"
                                                }
                                            },
                                            shapes = IconButtonDefaults.shapes(),
                                            modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.90f),
                                        ) {
                                            Icon(MaterialSymbols.Rounded.Play_arrow, contentDescription = "Запустить сейчас")
                                        }
                                        IconButton(
                                            onClick = { container.scheduled.delete(task.id) },
                                            shapes = IconButtonDefaults.shapes(),
                                            modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.90f),
                                        ) {
                                            Icon(MaterialSymbols.Rounded.Delete, contentDescription = "Удалить задачу")
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            SectionHeader("Новая задача")
            CardGroup {
                card("create") { shape ->
                    SettingCard(
                        icon = MaterialSymbols.Rounded.Add,
                        title = "Добавить задачу",
                        summary = "Каждый день, по дням недели, каждые N часов или один раз",
                        shape = shape,
                        onClick = { creating = true },
                    )
                }
            }
        }
    }

    val draft = when {
        creating -> ScheduledTask(id = "", title = "", prompt = "")
        else -> editing
    }
    if (draft != null) {
        ScheduledTaskEditor(
            initial = draft,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { task ->
                runCatching { container.scheduled.upsert(task) }
                    .onSuccess { status = "Задача сохранена: ${it.describe()}, следующий запуск ${formatAt(it.nextRunAt)}" }
                    .onFailure { status = it.message }
                creating = false
                editing = null
            },
        )
    }
}

@Composable
private fun ScheduledTaskEditor(
    initial: ScheduledTask,
    onDismiss: () -> Unit,
    onSave: (ScheduledTask) -> Unit,
) {
    var title by remember(initial.id) { mutableStateOf(initial.title) }
    var prompt by remember(initial.id) { mutableStateOf(initial.prompt) }
    var kind by remember(initial.id) { mutableStateOf(initial.kind) }
    var time by remember(initial.id) { mutableStateOf(initial.timeText()) }
    var interval by remember(initial.id) { mutableStateOf(initial.intervalHours.toString()) }
    var days by remember(initial.id) {
        mutableStateOf(initial.daysOfWeek.ifEmpty { setOf(1, 2, 3, 4, 5) })
    }
    var onceDate by remember(initial.id) {
        mutableStateOf(
            initial.onceAt?.let {
                Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString()
            } ?: LocalDate.now().plusDays(1).toString(),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Новая задача" else "Задача по расписанию") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FormField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Название",
                    placeholder = "Утренняя сводка",
                    modifier = Modifier.fillMaxWidth(),
                )
                FormField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = "Промпт для агента",
                    placeholder = "Пришли погоду на сегодня и план дня",
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    KindChip("Каждый день", kind == ScheduleKind.DAILY) { kind = ScheduleKind.DAILY }
                    KindChip("По дням", kind == ScheduleKind.WEEKLY) { kind = ScheduleKind.WEEKLY }
                    KindChip("Каждые N часов", kind == ScheduleKind.EVERY_HOURS) { kind = ScheduleKind.EVERY_HOURS }
                    KindChip("Один раз", kind == ScheduleKind.ONCE) { kind = ScheduleKind.ONCE }
                }
                when (kind) {
                    ScheduleKind.DAILY, ScheduleKind.WEEKLY -> {
                        FormField(
                            value = time,
                            onValueChange = { time = it },
                            label = "Время (ЧЧ:ММ)",
                            placeholder = "08:00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (kind == ScheduleKind.WEEKLY) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ScheduledTask.DAY_NAMES.forEachIndexed { index, name ->
                                    val day = index + 1
                                    FilterChip(
                                        selected = day in days,
                                        onClick = { days = if (day in days) days - day else days + day },
                                        label = { Text(name) },
                                    )
                                }
                            }
                        }
                    }
                    ScheduleKind.EVERY_HOURS -> FormField(
                        value = interval,
                        onValueChange = { interval = it.filter(Char::isDigit) },
                        label = "Интервал, часов",
                        placeholder = "24",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ScheduleKind.ONCE -> {
                        FormField(
                            value = onceDate,
                            onValueChange = { onceDate = it },
                            label = "Дата (ГГГГ-ММ-ДД)",
                            placeholder = "2026-12-28",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FormField(
                            value = time,
                            onValueChange = { time = it },
                            label = "Время (ЧЧ:ММ)",
                            placeholder = "09:00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsedTime = parseTime(time) ?: LocalTime.of(8, 0)
                    val onceAt = if (kind == ScheduleKind.ONCE) {
                        runCatching {
                            LocalDate.parse(onceDate.trim()).atTime(parsedTime)
                                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        }.getOrNull()
                    } else {
                        null
                    }
                    onSave(
                        initial.copy(
                            title = title,
                            prompt = prompt,
                            kind = kind,
                            hour = parsedTime.hour,
                            minute = parsedTime.minute,
                            daysOfWeek = days,
                            intervalHours = interval.toIntOrNull() ?: 24,
                            onceAt = onceAt,
                            enabled = true,
                        ),
                    )
                },
                enabled = prompt.isNotBlank(),
                modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.morphPress(restRadius = 20.dp, pressedRadius = 4.dp, pressedScale = 0.92f),
            ) { Text("Отмена") }
        },
    )
}

@Composable
private fun KindChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

private fun parseTime(raw: String): LocalTime? {
    val parts = raw.trim().split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return LocalTime.of(hour, minute)
}

private val AT_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private fun formatAt(epochMillis: Long?): String =
    epochMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(AT_FORMAT) } ?: "—"
