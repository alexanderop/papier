package io.github.alexanderop.papier.feature.reading.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alexanderop.papier.app.elm.Model
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.Sheet
import io.github.alexanderop.papier.app.elm.book
import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.MAX_LENGTH
import io.github.alexanderop.papier.core.Outcome
import io.github.alexanderop.papier.core.author
import io.github.alexanderop.papier.core.counted
import io.github.alexanderop.papier.core.current
import io.github.alexanderop.papier.core.dayText
import io.github.alexanderop.papier.core.ui.AppSheet
import io.github.alexanderop.papier.core.ui.BookCover
import io.github.alexanderop.papier.core.ui.ChoiceGroup
import io.github.alexanderop.papier.core.ui.ConfirmButton
import io.github.alexanderop.papier.core.ui.DayPickerDialog
import io.github.alexanderop.papier.core.ui.HistoricalDay
import io.github.alexanderop.papier.core.ui.Icons
import io.github.alexanderop.papier.core.ui.IntStepper
import io.github.alexanderop.papier.core.ui.PapierColors
import io.github.alexanderop.papier.core.ui.PrimaryButton
import io.github.alexanderop.papier.core.ui.ProgressTrack
import io.github.alexanderop.papier.core.ui.SecondaryButton
import io.github.alexanderop.papier.core.ui.StarPicker
import io.github.alexanderop.papier.core.ui.TextInput
import io.github.alexanderop.papier.feature.reading.fraction
import io.github.alexanderop.papier.feature.reading.minutesText
import io.github.alexanderop.papier.feature.reading.percentOf
import io.github.alexanderop.papier.feature.reading.percentText
import io.github.alexanderop.papier.feature.reading.position
import io.github.alexanderop.papier.feature.reading.positionAt

private const val MAX_MINUTES = 24 * 60

@Composable
internal fun BookLine(book: Book) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        BookCover(book.title, book.author, book.edition.cover, Modifier.width(44.dp))
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (book.author.isNotEmpty()) Text(book.author, color = PapierColors.MutedForeground, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Where the reader got to. The page starts on the last one logged, the minutes on what the session measured. */
@Composable
internal fun LogSheet(model: Model, sheet: Sheet.Log, dispatch: (Msg) -> Unit) {
    val book = model.book(sheet.book) ?: return
    val old = sheet.entry?.let { id -> book.readings.firstNotNullOfOrNull { one -> one.entries.firstOrNull { it.id == id } } }
    val audio = book.edition.format == Format.AUDIO
    var at by rememberSaveable(sheet) { mutableIntStateOf(old?.position ?: book.current?.let(::position) ?: 0) }
    var minutes by rememberSaveable(sheet) { mutableIntStateOf(((old?.seconds ?: sheet.seconds) + 30) / 60) }
    var day by rememberSaveable(sheet) { mutableStateOf(old?.day ?: model.today) }
    var percent by rememberSaveable(sheet.book) { mutableStateOf(false) }
    val askTotal = old == null && !audio && (book.edition.length == null || book.edition.rough)
    var pages by rememberSaveable(sheet) { mutableStateOf("") }
    val total = pages.toIntOrNull().takeIf { askTotal }
    val error = when {
        !askTotal || pages.isEmpty() -> null
        total == null || total !in 1..MAX_LENGTH -> "Enter 1 to $MAX_LENGTH pages"
        total < at -> "Total pages must be at least $at"
        else -> null
    }
    val length = if (error == null) total ?: book.edition.length else null
    // Untouched minutes keep their seconds: the stepper only shows whole ones.
    val seconds = (old?.seconds ?: sheet.seconds).let { if ((it + 30) / 60 == minutes) it else minutes * 60 }

    AppSheet(if (old == null) "Log progress" else "Correct the entry", { dispatch(Msg.Nav.CloseSheet) }) {
        BookLine(book)
        if (askTotal) {
            TextInput(pages, { pages = it.filter(Char::isDigit); percent = false },
                "Total pages (optional)", number = true, error = error)
            if (book.edition.rough && pages.isEmpty() && length != null) {
                Text("Using an estimate of ${counted(length, "page")}", color = PapierColors.MutedForeground)
            }
        }
        if (length != null) ChoiceGroup(listOf(false, true), percent, { if (it) "Percent" else if (audio) "Time" else "Page" }, { percent = it })
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val share = fraction(at, length)
            if (percent && length != null) IntStepper(percentOf(share ?: 0f), { at = positionAt(it, length) }, "percent", max = 100, format = { "$it%" }, large = true)
            else IntStepper(at, { at = it }, if (audio) "minute reached" else "page reached", max = length ?: MAX_LENGTH, large = true, typedSuffix = if (audio) " min" else null, format = { if (audio) minutesText(it) else "$it" })
            if (share != null && length != null) {
                ProgressTrack(share, PapierColors.Primary, animate = false)
                Text(if (percent) (if (audio) "${minutesText(at)} of ${minutesText(length)}" else "Page $at of $length") else "${percentText(share)} of ${if (audio) minutesText(length) else counted(length, "page")}", color = PapierColors.MutedForeground)
            }
        }
        if (length != null && at < length) SecondaryButton("I finished it", { at = length }, Modifier.fillMaxWidth(), Icons.Finish)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Minutes read", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IntStepper(minutes, { minutes = it }, "minutes read", step = 5, snap = 1, max = MAX_MINUTES)
        }
        HistoricalDay(day, model.today, dayText(day, model.today)) { day = it }
        PrimaryButton(if (old == null) "Save progress" else "Save changes", { dispatch(Msg.Reading.Log(book.id, at, day, seconds, sheet.entry, total)) }, Modifier.fillMaxWidth(), enabled = error == null)
        if (old != null) ConfirmButton("Delete entry", "Tap again to delete", { dispatch(Msg.Reading.DeleteEntry(book.id, old.id)) }, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun FinishSheet(model: Model, sheet: Sheet.Finish, dispatch: (Msg) -> Unit) {
    val book = model.book(sheet.book) ?: return
    var day by rememberSaveable { mutableStateOf(book.current?.let { one -> one.entries.maxOfOrNull { it.day } }?.takeIf { book.current?.let(::position) == book.edition.length } ?: model.today) }
    var rating by rememberSaveable { mutableStateOf(book.current?.rating) }
    var review by rememberSaveable { mutableStateOf(book.current?.review.orEmpty()) }
    AppSheet("Finished it", { dispatch(Msg.Nav.CloseSheet) }) {
        BookLine(book)
        HistoricalDay(day, model.today, dayText(day, model.today)) { day = it }
        StarPicker(rating) { rating = it }
        TextInput(review, { review = it }, "What stays with you? (optional)", lines = 3)
        PrimaryButton("Finish book", { dispatch(Msg.Reading.Finish(book.id, day, rating, review)) }, Modifier.fillMaxWidth(), Icons.Finish)
    }
}

/** A reading that is over, or its start while it is not: dates can be unknown, for a book read long ago. */
@Composable
internal fun ReadingSheet(model: Model, sheet: Sheet.EditReading, dispatch: (Msg) -> Unit) {
    val book = model.book(sheet.book) ?: return
    val reading = book.readings.firstOrNull { it.id == sheet.reading } ?: return
    var started by rememberSaveable { mutableStateOf(reading.started) }
    var ended by rememberSaveable { mutableStateOf(reading.ended) }
    var rating by rememberSaveable { mutableStateOf(reading.rating) }
    var review by rememberSaveable { mutableStateOf(reading.review) }
    AppSheet(if (reading.outcome == null) "This reading" else "When did you read it?", { dispatch(Msg.Nav.CloseSheet) }) {
        BookLine(book)
        MaybeDay("Started", started, model.today, ended ?: model.today) { started = it }
        if (reading.outcome != null) {
            MaybeDay(if (reading.outcome == Outcome.FINISHED) "Finished" else "Stopped", ended, model.today, model.today) { ended = it }
            StarPicker(rating) { rating = it }
            TextInput(review, { review = it }, "Your review (optional)", lines = 3)
        }
        PrimaryButton("Save", { dispatch(Msg.Reading.Edit(book.id, reading.id, started, ended, rating, review)) }, Modifier.fillMaxWidth())
        ConfirmButton("Delete this reading", "Tap again to delete", { dispatch(Msg.Reading.Delete(book.id, reading.id)) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun MaybeDay(label: String, day: String?, today: String, last: String, choose: (String?) -> Unit) {
    var picking by rememberSaveable(label) { mutableStateOf(false) }
    Column {
        Text(label, color = PapierColors.MutedForeground, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(day != null, { picking = true }, { Text(day?.let { dayText(it, today) } ?: "Pick date") })
            FilterChip(day == null, { choose(null) }, { Text("Not sure") })
        }
    }
    if (picking) DayPickerDialog(day ?: last, "1900-01-01", last, { choose(it) }) { picking = false }
}
