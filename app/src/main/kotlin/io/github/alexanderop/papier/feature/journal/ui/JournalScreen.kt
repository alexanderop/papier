package io.github.alexanderop.papier.feature.journal.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.core.ui.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import io.github.alexanderop.papier.feature.journal.Event
import io.github.alexanderop.papier.feature.journal.notes
import io.github.alexanderop.papier.feature.journal.timeline
import io.github.alexanderop.papier.feature.library.ui.NoteCard
import io.github.alexanderop.papier.feature.reading.minutesText
import io.github.alexanderop.papier.feature.reading.ui.BookLine

/** What was kept from the books, and day by day what was read. */
@Composable
internal fun JournalScreen(model: Model, dispatch: (Msg) -> Unit) {
    val lens = model.lenses
    val days = remember(model.state.books) { timeline(model.state.books) }
    val kept = notes(model.state.books, lens.journalQuery, lens.journalKind)
    val any = model.state.books.any { it.notes.isNotEmpty() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = ScreenInset, end = ScreenInset, bottom = ScreenBottom), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "header") {
            Column(Modifier.padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScreenTitle("Journal", Modifier.weight(1f))
                    if (model.state.books.isNotEmpty()) TextButton({ dispatch(Msg.Nav.Show(Sheet.WriteNote(null))) }) { LeadingIcon(Icons.Plus); Text("Add quote") }
                }
                SectionTabs(listOf(true to "Quotes and notes", false to "Reading log"), lens.journalNotes) { dispatch(Msg.Nav.ShowJournal(it)) }
            }
        }
        if (lens.journalNotes) {
            item(key = "daily-review") {
                SecondaryButton("Daily Review", { dispatch(Msg.Nav.Open(Page.DailyReview)) }, Modifier.fillMaxWidth(), Icons.Quote)
            }
            if (any) {
                item(key = "search") {
                    Column {
                        TextInput(lens.journalQuery, { dispatch(Msg.Nav.ShowJournal(true, it, lens.journalKind)) }, "Search quotes and notes", leading = Icons.Search, action = ImeAction.Search)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (kind in listOf<NoteKind?>(null) + NoteKind.entries) FilterChip(lens.journalKind == kind, { dispatch(Msg.Nav.ShowJournal(true, lens.journalQuery, kind)) }, { Text(kind?.let { "${it.label}s" } ?: "All") })
                        }
                    }
                }
                if (kept.isEmpty()) item(key = "none") { EmptyPanel("Nothing found", "No quote or note matches.") }
            } else item(key = "empty") {
                EmptyPanel("Lines worth keeping", "Photograph a passage and Papier types it out for you, or write down a thought.") {
                    if (model.state.books.isNotEmpty()) PrimaryButton("Add quote", { dispatch(Msg.Nav.Show(Sheet.WriteNote(null))) }, icon = Icons.Quote)
                    else PrimaryButton("Add a book first", { dispatch(Msg.Nav.Open(Page.Add)) }, icon = Icons.Plus)
                }
            }
            items(kept, key = { it.note.id }) { one -> NoteCard(one.note, one.book, one.book.edition.format) { dispatch(Msg.Nav.Show(Sheet.WriteNote(one.book.id, one.note.id, one.note.kind))) } }
        } else {
            if (days.isEmpty()) item(key = "quiet") { EmptyPanel("No reading logged yet", "Log a page or run a session, and the days fill up here.") }
            for ((day, events) in days) {
                item(key = day) { Text(dayText(day, model.today), Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium) }
                items(events, key = { event -> when (event) { is Event.Read -> event.entry.id; is Event.Ended -> "end-${event.reading.id}" } }) { EventRow(it) { dispatch(Msg.Nav.Open(Page.BookPage(it.book.id))) } }
            }
        }
    }
}

@Composable
private fun EventRow(event: Event, onClick: () -> Unit) {
    val book = event.book
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open the book", onClick = onClick).heightIn(min = 56.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        BookCover(book.title, book.author, book.edition.cover, Modifier.width(36.dp))
        Column(Modifier.weight(1f)) {
            Text(book.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TileNote(when (event) {
                is Event.Ended -> if (event.finished) "Finished" else "Stopped reading"
                is Event.Read -> {
                    val audio = book.edition.format == Format.AUDIO
                    val where = if (audio) "${minutesText(event.from)} to ${minutesText(event.entry.position)}" else if (event.entry.position > event.from) "Pages ${event.from} to ${event.entry.position}" else "Page ${event.entry.position}"
                    listOfNotNull(where, event.entry.seconds.takeIf { it > 0 }?.let { durationText(it.toLong()) }).joinToString(" · ")
                }
            })
        }
        if (event is Event.Ended && event.finished) event.reading.rating?.let { Stars(it) } ?: Icon(Icons.Finish, null, tint = PapierColors.Achievement)
    }
}

/** A quote or a note. The photo of a page is read on the phone and typed out below what is there already. */
@Composable
internal fun NoteSheet(model: Model, sheet: Sheet.WriteNote, dispatch: (Msg) -> Unit) {
    val old = model.book(sheet.book)?.notes?.firstOrNull { it.id == sheet.note }
    // Keyed by what is edited, not by the sheet: the text of a photo changes the sheet and must not wipe the draft.
    var picked by rememberSaveable(sheet.note) { mutableStateOf(sheet.book ?: model.readingNow.firstOrNull()?.id ?: model.state.books.maxByOrNull { it.added }?.id) }
    var kind by rememberSaveable(sheet.note) { mutableStateOf(old?.kind ?: sheet.kind) }
    var text by rememberSaveable(sheet.note) { mutableStateOf(old?.text.orEmpty()) }
    var page by rememberSaveable(sheet.note) { mutableStateOf(old?.position?.toString().orEmpty()) }
    var taken by rememberSaveable(sheet.note) { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sheet.captured) {
        val captured = sheet.captured
        if (captured != null && captured != taken) { text = listOf(text.trim(), captured).filter { it.isNotEmpty() }.joinToString("\n"); taken = captured }
    }
    val book = model.book(picked) ?: return
    AppSheet(if (old == null) "New ${kind.label.lowercase()}" else "Edit ${kind.label.lowercase()}", { dispatch(Msg.Nav.CloseSheet) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BookLine(book) }
            if (sheet.book == null && model.state.books.size > 1) Box {
                TextButton({ choosing = true }) { Text("Change") }
                DropdownMenu(choosing, { choosing = false }) {
                    for (one in (model.readingNow + model.state.books.sortedBy { it.title.lowercase() }).distinctBy { it.id }) DropdownMenuItem({ Text(one.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, { picked = one.id; choosing = false })
                }
            }
        }
        ChoiceGroup(NoteKind.entries, kind, { it.label }, { kind = it })
        TextInput(text, { text = it.take(MAX_TEXT) }, if (kind == NoteKind.QUOTE) "The passage" else "Your note", lines = 5)
        if (kind == NoteKind.QUOTE) SecondaryButton("Photograph the page", { dispatch(Msg.Find.Capture(CaptureFor.Quote)) }, Modifier.fillMaxWidth(), Icons.Camera)
        TextInput(page, { page = it.filter(Char::isDigit).take(5) }, if (book.edition.format == Format.AUDIO) "Minute (optional)" else "Page (optional)", number = true)
        PrimaryButton("Save ${kind.label.lowercase()}", { dispatch(Msg.Notes.Save(book.id, old?.id, kind, text, page.toIntOrNull())) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
        if (old != null) {
            val clipboard = androidx.compose.ui.platform.LocalContext.current
            SecondaryButton("Share", { share(clipboard, if (kind == NoteKind.QUOTE) "“$text”\n${book.title}${if (book.author.isEmpty()) "" else ", ${book.author}"}" else text) }, Modifier.fillMaxWidth(), Icons.Share)
            ConfirmButton("Delete", "Tap again to delete", { dispatch(Msg.Notes.Delete(book.id, old.id)) }, Modifier.fillMaxWidth())
        }
    }
}

private fun share(context: android.content.Context, text: String) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text) }
    runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
}
