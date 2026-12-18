@file:OptIn(ExperimentalMaterial3Api::class)

package ru.tutor.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun MonthScreen() {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    var idx by rememberSaveable {
        mutableStateOf(LocalDate.now().let { it.year * 12 + it.monthValue - 1 })
    }
    val ym = YearMonth.of(idx / 12, idx % 12 + 1)
    val lessons by remember(idx) {
        dao.observeRange(ym.atDay(1).startMillis(), ym.plusMonths(1).atDay(1).startMillis())
    }.collectAsState(initial = emptyList())

    val now = System.currentTimeMillis()
    val done = lessons.filter { it.done }
    val total = done.sumOf { it.price.toLong() }
    val hours = done.sumOf { it.durationMin } / 60.0
    val unmarked = lessons.count { !it.done && it.start < now }
    val upcoming = lessons.filter { !it.done && it.start >= now }
    val byStudent = done.groupBy { it.student }
        .map { (name, list) -> Triple(name, list.size, list.sumOf { it.price.toLong() }) }
        .sortedByDescending { it.third }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { idx -= 1 }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Предыдущий месяц")
                }
                Text(
                    ym.format(DateTimeFormatter.ofPattern("LLLL yyyy", RU)).replaceFirstChar { it.uppercase() },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                IconButton(onClick = { idx += 1 }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Следующий месяц")
                }
            }
        }

        item {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Заработано", style = MaterialTheme.typography.labelLarge)
                    Text(
                        fmtMoney(total),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Проведено уроков: ${done.size} · ${String.format(RU, "%.1f", hours)} ч",
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    if (done.isNotEmpty()) {
                        Text("Средняя цена урока: ${fmtMoney(total / done.size)}")
                    }
                }
            }
        }

        if (unmarked > 0) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        "Прошедших уроков без отметки: $unmarked. Они не учтены в сумме — " +
                            "отметьте их на вкладке «Итоги дня».",
                        Modifier.padding(16.dp)
                    )
                }
            }
        }

        if (upcoming.isNotEmpty()) {
            item {
                Text(
                    "Ещё впереди в этом месяце: ${upcoming.size} ур. на ${fmtMoney(upcoming.sumOf { it.price.toLong() })}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (byStudent.isNotEmpty()) {
            item { Text("По ученикам", style = MaterialTheme.typography.titleMedium) }
            items(byStudent) { (name, count, sum) ->
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "$count ур.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(fmtMoney(sum), style = MaterialTheme.typography.titleSmall)
                    }
                    HorizontalDivider(Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}
