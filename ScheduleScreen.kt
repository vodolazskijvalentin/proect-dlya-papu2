@file:OptIn(ExperimentalMaterial3Api::class)

package ru.tutor.schedule

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
fun ScheduleScreen() {
    val ctx = LocalContext.current
    val app = ctx.applicationContext
    val dao = remember { AppDb.get(ctx).dao() }
    val today = LocalDate.now()
    val from = remember { today.startMillis() }
    val lessons by dao.observeFrom(from).collectAsState(initial = emptyList())
    val students by dao.observeStudents().collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<Lesson?>(null) }
    var adding by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        if (lessons.isEmpty()) {
            Text(
                "Уроков пока нет.\nНажмите «+», чтобы добавить.",
                Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        } else {
            val grouped = lessons.groupBy { it.start.toLocalDate() }
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                grouped.forEach { (day, list) ->
                    item(key = "h$day") {
                        Text(
                            dayLabel(day, today),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(list, key = { it.id }) { l ->
                        LessonCard(l) { editing = l }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { adding = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Icon(Icons.Default.Add, contentDescription = "Добавить урок") }
    }

    if (adding || editing != null) {
        val current = editing
        LessonDialog(
            initial = current,
            students = students,
            onDismiss = { adding = false; editing = null },
            onSave = { lesson, weeks ->
                runBg {
                    if (lesson.id == 0L) {
                        val base = java.time.Instant.ofEpochMilli(lesson.start).atZone(zone)
                        val list = (0 until weeks).map { i ->
                            lesson.copy(start = base.plusWeeks(i.toLong()).toInstant().toEpochMilli())
                        }
                        val ids = dao.insertAll(list)
                        list.zip(ids).forEach { (l, id) -> Scheduler.schedule(app, l.copy(id = id)) }
                    } else {
                        dao.update(lesson)
                        Scheduler.schedule(app, lesson)
                    }
                }
                adding = false; editing = null
            },
            onDelete = if (current != null) {
                {
                    runBg {
                        dao.delete(current)
                        Scheduler.cancel(app, current.id)
                    }
                    adding = false; editing = null
                }
            } else null
        )
    }
}

@Composable
fun LessonCard(l: Lesson, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(l.student, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${fmtTime(l.start)}–${fmtTime(l.start + l.durationMin * 60_000L)} · ${l.durationMin} мин",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(fmtMoney(l.price.toLong()), style = MaterialTheme.typography.titleSmall)
                if (l.done) {
                    Icon(
                        Icons.Default.Check, contentDescription = "Проведён",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun LessonDialog(
    initial: Lesson?,
    students: List<String>,
    onDismiss: () -> Unit,
    onSave: (Lesson, Int) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()

    val startDt = remember {
        if (initial != null) {
            java.time.Instant.ofEpochMilli(initial.start).atZone(zone).toLocalDateTime()
        } else {
            LocalDateTime.now().plusHours(1).truncatedTo(ChronoUnit.HOURS)
        }
    }
    var date by remember { mutableStateOf(startDt.toLocalDate()) }
    var time by remember { mutableStateOf(startDt.toLocalTime()) }
    var student by remember { mutableStateOf(initial?.student ?: "") }
    var price by remember { mutableStateOf((initial?.price ?: Prefs.lastPrice(ctx)).toString()) }
    var duration by remember { mutableStateOf((initial?.durationMin ?: Prefs.lastDuration(ctx)).toString()) }
    var weeks by remember { mutableStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новый урок" else "Урок") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = student,
                    onValueChange = { student = it },
                    label = { Text("Ученик") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (initial == null && students.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(students) { s ->
                            AssistChip(
                                onClick = {
                                    student = s
                                    scope.launch { dao.lastPrice(s)?.let { price = it.toString() } }
                                },
                                label = { Text(s) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(
                                ctx,
                                { _, y, m, d -> date = LocalDate.of(y, m + 1, d) },
                                date.year, date.monthValue - 1, date.dayOfMonth
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(date.format(DateTimeFormatter.ofPattern("d MMM yyyy", RU))) }
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                ctx,
                                { _, h, m -> time = LocalTime.of(h, m) },
                                time.hour, time.minute, true
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(time.format(DateTimeFormatter.ofPattern("HH:mm"))) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it.filter(Char::isDigit).take(7) },
                        label = { Text("Цена, ₽") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it.filter(Char::isDigit).take(3) },
                        label = { Text("Минут") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (initial == null) {
                    Text("Повторять каждую неделю", style = MaterialTheme.typography.labelLarge)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1 to "Разово", 4 to "4 нед.", 8 to "8 нед.", 12 to "12 нед.").forEach { (n, label) ->
                            FilterChip(
                                selected = weeks == n,
                                onClick = { weeks = n },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = student.isNotBlank(),
                onClick = {
                    val p = price.toIntOrNull() ?: 0
                    val dur = (duration.toIntOrNull() ?: 60).coerceAtLeast(5)
                    val startMs = LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
                    Prefs.saveLast(ctx, p, dur)
                    val base = initial ?: Lesson(student = "", start = 0, durationMin = 0, price = 0)
                    onSave(
                        base.copy(student = student.trim(), start = startMs, durationMin = dur, price = p),
                        weeks
                    )
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        }
    )
}
