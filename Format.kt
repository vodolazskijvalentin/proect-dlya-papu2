package ru.tutor.schedule

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val RU: Locale = Locale.forLanguageTag("ru")
val zone: ZoneId get() = ZoneId.systemDefault()

fun LocalDate.startMillis(): Long = atStartOfDay(zone).toInstant().toEpochMilli()

fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

fun fmtTime(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))

fun fmtMoney(v: Long): String = NumberFormat.getIntegerInstance(RU).format(v) + " ₽"

fun dayLabel(d: LocalDate, today: LocalDate): String {
    val base = d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", RU))
        .replaceFirstChar { it.uppercase() }
    return when (d) {
        today -> "Сегодня · $base"
        today.plusDays(1) -> "Завтра · $base"
        today.minusDays(1) -> "Вчера · $base"
        else -> base
    }
}

/** Запись в БД / планировщик в фоне, независимо от жизненного цикла экрана. */
fun runBg(block: suspend () -> Unit) {
    CoroutineScope(Dispatchers.IO).launch { block() }
}
