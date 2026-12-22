package io.github.alexanderop.papier.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "1 page", "2 pages". Every count in a text goes through here (see `RulesTest`). */
fun counted(count: Int, noun: String): String = "${grouped(count)} $noun${if (count == 1) "" else "s"}"

/** "12,480": thousands kept apart. */
fun grouped(count: Int): String = String.format(Locale.US, "%,d", count)

/** At most two decimals, none when there are none: "12", "12.5". */
fun formatNumber(value: Double): String =
    BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** "45 min", "2 h", "2 h 5 min". Under a minute is "under 1 min", nothing is "0 min". */
fun durationText(seconds: Long): String {
    if (seconds in 1..59) return "under 1 min"
    val minutes = seconds / 60
    val hours = minutes / 60
    return when {
        hours == 0L -> "$minutes min"
        minutes % 60 == 0L -> "$hours h"
        else -> "$hours h ${minutes % 60} min"
    }
}

/** "4:05" or "1:04:05", a running clock. */
fun clockText(seconds: Long): String {
    fun two(value: Long) = value.toString().padStart(2, '0')
    val hours = seconds / 3600
    return if (hours > 0) "$hours:${two(seconds / 60 % 60)}:${two(seconds % 60)}" else "${seconds / 60}:${two(seconds % 60)}"
}

/** The local day of a moment as `2026-12-22`, the form every day is saved in: it sorts as text. */
fun dayOf(at: Long, zone: ZoneId): String = Instant.ofEpochMilli(at).atZone(zone).toLocalDate().toString()

fun parseDay(day: String): LocalDate? = runCatching { LocalDate.parse(day) }.getOrNull()

fun plusDays(day: String, days: Long): String = parseDay(day)?.plusDays(days)?.toString() ?: day

/** The Monday of the week [day] is in. */
fun mondayOf(day: String): String = parseDay(day)?.let { it.minusDays(it.dayOfWeek.value - 1L).toString() } ?: day

/** "Today", "Yesterday", "Tue, Dec 22", and with the year once it is another one. */
fun dayText(day: String, today: String): String {
    val date = parseDay(day) ?: return day
    return when {
        day == today -> "Today"
        day == plusDays(today, -1) -> "Yesterday"
        day.take(4) == today.take(4) -> date.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH))
        else -> date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH))
    }
}

/** The text cut to what is saved: trimmed, at most [max] characters. */
fun clean(text: String, max: Int): String = text.trim().take(max).trim()

/** Half stars as a number of stars: 9 is "4.5". */
fun starsText(rating: Int): String = if (rating % 2 == 0) "${rating / 2}" else "${rating / 2}.5"
