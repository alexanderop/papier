package io.github.alexanderop.papier.core.ui

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A day (`2027-03-16`) as the date picker counts it: midnight UTC, in milliseconds. */
private fun pickerMillis(day: String): Long? = runCatching { LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()

private fun pickerDay(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

/**
 * The system's date picker over a sheet, for a day of a goal: it opens on [day] and offers the days from [first] to
 * [last] (all three as `2027-03-16`). "OK" gives the day chosen to [onPick]; "Cancel", Back and a tap outside only
 * [onDismiss].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPickerDialog(day: String, first: String, last: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val from = pickerMillis(first) ?: 0L
    val to = pickerMillis(last) ?: Long.MAX_VALUE
    val years = (first.take(4).toIntOrNull() ?: 1900)..(last.take(4).toIntOrNull() ?: 2100)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = pickerMillis(day),
        yearRange = years,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis in from..to
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(pickerDay(it)) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(state)
    }
}

@Composable
internal fun HistoricalDay(day: String, today: String, label: String, choose: (String) -> Unit) {
    val yesterday = LocalDate.parse(today).minusDays(1).toString()
    var picking by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(day == today, { choose(today) }, { Text("Today") })
        FilterChip(day == yesterday, { choose(yesterday) }, { Text("Yesterday") })
        val other = day != today && day != yesterday
        FilterChip(other, { picking = true }, { Text(if (other) label else "Pick date") })
    }
    if (picking) DayPickerDialog(day, "1900-01-01", today, choose) { picking = false }
}
