@file:OptIn(ExperimentalMaterial3Api::class)

package ru.tutor.schedule

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

fun setDone(ctx: Context, l: Lesson, done: Boolean) {
    val app = ctx.applicationContext
    runBg {
        AppDb.get(app).dao().setDone(l.id, done)
        Scheduler.schedule(app, l.copy(done = done))
    }
}

@Composable
fun DayScreen() {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    var epochDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    val day = LocalDate.ofEpochDay(epochDay)
    val today = LocalDate.now()
    val lessons by remember(epochDay) {
        dao.observeRange(day.startMillis(), day.plusDays(1).startMillis())
    }.collectAsState(initial = emptyList())
    val doneList = lessons.filter { it.done }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { epochDay -= 1 }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Предыдущий день")
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(dayLabel(day, today), style = MaterialTheme.typography.titleMedium)
                if (day != today) {
                    TextButton(onClick = { epochDay = today.toEpochDay() }) { Text("К сегодняшнему дню") }
                }
            }
            IconButton(onClick = { epochDay += 1 }) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Следующий день")
            }
        }

        if (lessons.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("В этот день уроков нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(lessons, key = { it.id }) { l ->
                    Card(onClick = { setDone(ctx, l, !l.done) }, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = l.done, onCheckedChange = { setDone(ctx, l, it) })
                            Column(Modifier.weight(1f)) {
                                Text(l.student, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${fmtTime(l.start)}–${fmtTime(l.start + l.durationMin * 60_000L)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                fmtMoney(l.price.toLong()),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Проведено ${doneList.size} из ${lessons.size}")
                    Text(
                        "Заработано: ${fmtMoney(doneList.sumOf { it.price.toLong() })}",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (lessons.any { !it.done }) {
                    TextButton(onClick = {
                        lessons.filter { !it.done }.forEach { setDone(ctx, it, true) }
                    }) { Text("Отметить все") }
                }
            }
        }
    }
}
