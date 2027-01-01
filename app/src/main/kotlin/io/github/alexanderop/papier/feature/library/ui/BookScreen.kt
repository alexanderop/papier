package io.github.alexanderop.papier.feature.library.ui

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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import io.github.alexanderop.papier.feature.reading.ReadStep
import io.github.alexanderop.papier.feature.reading.daysLeft
import io.github.alexanderop.papier.feature.reading.fraction
import io.github.alexanderop.papier.feature.reading.lengthText
import io.github.alexanderop.papier.feature.reading.minutesText
import io.github.alexanderop.papier.feature.reading.position
import io.github.alexanderop.papier.feature.reading.progressText
import io.github.alexanderop.papier.feature.reading.steps

/** One book: what to do with it now, then what happened so far, what was kept from it, and what it is. */
@Composable
internal fun BookScreen(model: Model, book: Book, dispatch: (Msg) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ScreenBottom)) {
            item(key = "hero") { Hero(book, model, dispatch) }
            item(key = "now") { Column(Modifier.padding(horizontal = ScreenInset), verticalArrangement = Arrangement.spacedBy(10.dp)) { Actions(book, model, dispatch) } }
            item(key = "series") {
                val volume = book.volume
                ActionRow(Icons.Layers, volume?.name ?: "Track entire series", {
                    dispatch(if (volume == null) Msg.Nav.Show(Sheet.Track(book)) else Msg.Nav.Open(Page.Series(volume.group)))
                }, volume?.let { "Volume ${it.number} · View series" }, inset = ScreenInset)
            }
            if (book.readings.isNotEmpty()) {
                item(key = "readings") { SectionTitle(if (book.readings.size == 1) "Your reading" else "Your readings", Modifier.padding(horizontal = ScreenInset).padding(top = 12.dp)) }
                items(book.readings.reversed(), key = { it.id }) { ReadingBlock(book, it, model.today, dispatch) }
            }
            item(key = "notes") {
                SectionTitle("Quotes and notes", Modifier.padding(horizontal = ScreenInset).padding(top = 12.dp)) {
                    TextButton({ dispatch(Msg.Nav.Show(Sheet.WriteNote(book.id))) }) { LeadingIcon(Icons.Plus); Text("Add") }
                }
                if (book.notes.isEmpty()) Text("Keep a line you like, or a thought about it.", Modifier.padding(horizontal = ScreenInset), color = PapierColors.MutedForeground)
            }
            items(book.notes.sortedWith(compareBy({ it.position ?: Int.MAX_VALUE }, { it.at })), key = { it.id }) { note ->
                Box(Modifier.padding(horizontal = ScreenInset, vertical = 5.dp)) { NoteCard(note, null, book.edition.format) { dispatch(Msg.Nav.Show(Sheet.WriteNote(book.id, note.id, note.kind))) } }
            }
            item(key = "about") { About(book, model, dispatch) }
        }
        ConfettiBurst(if (model.celebrating == book.id) 1 else 0, Modifier.fillMaxSize())
    }
}

@Composable
private fun Hero(book: Book, model: Model, dispatch: (Msg) -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        // The cover's own colours behind it, faded into the page.
        coverBitmap(book.edition.cover, 200)?.let { Image(it, null, Modifier.matchParentSize().blur(44.dp), contentScale = ContentScale.Crop, alpha = 0.5f) }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to PapierColors.Background.copy(alpha = 0.35f), 1f to PapierColors.Background)))
        Column(Modifier.fillMaxWidth().padding(horizontal = ScreenInset).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ dispatch(Msg.Nav.Back) }) { Icon(Icons.Back, contentDescription = "Back") }
                Spacer(Modifier.weight(1f))
                BookMenu(book, dispatch)
            }
            Box(Modifier.width(148.dp).semantics { contentDescription = "Cover of ${book.title}" }.clickable(role = Role.Button, onClickLabel = "Change the cover") { dispatch(Msg.Nav.Show(Sheet.Cover(book.id))) }) { BookCover(book.title, book.author, book.edition.cover) }
            Text(book.title, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (book.author.isNotEmpty()) Text(book.author, color = PapierColors.MutedForeground, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                PillBadge(book.shelf.label)
                if (book.readingKind != BookKind.BOOK) PillBadge(book.readingKind.label)
                book.rating?.let { Stars(it) }
                for (id in book.collections) model.state.collections.firstOrNull { it.id == id }?.let { Text(it.name, color = PapierColors.MutedForeground, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun BookMenu(book: Book, dispatch: (Msg) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(Icons.More, contentDescription = "More options") }
        DropdownMenu(open, { open = false }) {
            @Composable fun entry(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, msg: Msg) =
                DropdownMenuItem({ Text(label) }, { open = false; dispatch(msg) }, leadingIcon = { Icon(icon, null) })
            entry("Edit book", Icons.Pencil, Msg.Nav.Open(Page.Edit(book.id)))
            entry("Change cover", Icons.Picture, Msg.Nav.Show(Sheet.Cover(book.id)))
            entry("Collections", Icons.Layers, Msg.Nav.Show(Sheet.Collections(book.id)))
            if (book.current != null) {
                if (book.shelf == Shelf.READING) entry("Pause this book", Icons.Pause, Msg.Reading.Pause(book.id, true))
                entry("Stop reading it", Icons.Close, Msg.Reading.Abandon(book.id))
            }
            entry("Delete book", Icons.Trash, Msg.Books.Delete(book.id))
        }
    }
}

/** One filled button for the next step, whatever shelf the book is on. */
@Composable
private fun Actions(book: Book, model: Model, dispatch: (Msg) -> Unit) {
    val wide = Modifier.fillMaxWidth()
    val session = model.state.session?.takeIf { it.bookId == book.id }
    when (book.shelf) {
        Shelf.READING -> {
            val share = book.current?.let { fraction(position(it), book.edition.length) }
            if (share != null) ProgressTrack(share, PapierColors.Primary)
            Text(listOfNotNull(progressText(book), daysLeft(book, model.today)?.let { "about ${counted(it, "day")} left" }).joinToString(" · "), color = PapierColors.MutedForeground)
            if (session != null) PrimaryButton("${clockText(model.sessionSeconds())} · Open session", { dispatch(Msg.Nav.Open(Page.SessionPage)) }, wide, Icons.Clock)
            else {
                PrimaryButton("Log progress", { dispatch(Msg.Nav.Show(Sheet.Log(book.id))) }, wide, Icons.Bookmark)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Start session", { dispatch(Msg.Session.Start(book.id)) }, Modifier.weight(1f), Icons.Play)
                    SecondaryButton("Finish", { dispatch(Msg.Nav.Show(Sheet.Finish(book.id))) }, Modifier.weight(1f), Icons.Finish)
                }
            }
        }
        Shelf.WANT -> PrimaryButton("Start reading", { dispatch(Msg.Reading.Start(book.id)) }, wide, Icons.Book)
        Shelf.PAUSED -> {
            Text(progressText(book).orEmpty(), color = PapierColors.MutedForeground)
            PrimaryButton("Continue reading", { dispatch(Msg.Reading.Pause(book.id, false)) }, wide, Icons.Resume)
        }
        Shelf.FINISHED, Shelf.ABANDONED -> SecondaryButton("Read it again", { dispatch(Msg.Reading.Start(book.id)) }, wide, Icons.Repeat)
    }
}

@Composable
private fun ReadingBlock(book: Book, reading: Reading, today: String, dispatch: (Msg) -> Unit) {
    var all by rememberSaveable(reading.id) { mutableStateOf(false) }
    val steps = steps(reading).reversed()
    PapierCard(Modifier.fillMaxWidth().padding(horizontal = ScreenInset, vertical = 5.dp)) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(when (reading.outcome) { null -> if (reading.paused) "Paused" else "Reading now"; Outcome.FINISHED -> "Finished"; Outcome.ABANDONED -> "Did not finish" }, style = MaterialTheme.typography.titleMedium)
                    TileNote(datesText(reading, today))
                }
                reading.rating?.let { Stars(it) }
                IconButton({ dispatch(Msg.Nav.Show(Sheet.EditReading(book.id, reading.id))) }) { Icon(Icons.Pencil, contentDescription = "Edit this reading", tint = PapierColors.MutedForeground) }
            }
            if (reading.review.isNotEmpty()) Text(reading.review, Modifier.padding(end = 8.dp, bottom = 6.dp))
            for (step in if (all) steps else steps.take(SHOWN_ENTRIES)) StepRow(step, book.edition.format, today) { dispatch(Msg.Nav.Show(Sheet.Log(book.id, step.entry.id))) }
            if (steps.size > SHOWN_ENTRIES) TextButton({ all = !all }) { Text(if (all) "Show less" else "Show all (${steps.size})") }
        }
    }
}

private const val SHOWN_ENTRIES = 3

private fun datesText(reading: Reading, today: String): String {
    val from = reading.started?.let { dayText(it, today) }
    val to = reading.ended?.let { dayText(it, today) }
    return when {
        from != null && to != null -> if (from == to) from else "$from to $to"
        from != null -> "Since $from"
        to != null -> to
        else -> "Some time ago"
    }
}

@Composable
private fun StepRow(step: ReadStep, format: Format, today: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Correct the entry", onClick = onClick).heightIn(min = 48.dp).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (format == Format.AUDIO) "At ${minutesText(step.entry.position)}" else "Page ${step.entry.position}", fontWeight = FontWeight.SemiBold)
            TileNote(dayText(step.entry.day, today))
        }
        Text(listOfNotNull(if (step.read > 0) (if (format == Format.AUDIO) "+${minutesText(step.read)}" else "+${counted(step.read, "page")}") else null, if (step.entry.seconds > 0) durationText(step.entry.seconds.toLong()) else null).joinToString(" · "),
            color = PapierColors.MutedForeground, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A quote in the serif of a book, a note in the app's own letters. */
@Composable
internal fun NoteCard(note: Note, book: Book?, format: Format, onClick: () -> Unit) {
    PapierCard(Modifier.fillMaxWidth(), onClick) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (note.kind == NoteKind.QUOTE) "“${note.text}”" else note.text, fontFamily = if (note.kind == NoteKind.QUOTE) FontFamily.Serif else null, style = MaterialTheme.typography.bodyLarge, maxLines = 12, overflow = TextOverflow.Ellipsis)
            val place = note.position?.let { if (format == Format.AUDIO) minutesText(it) else "Page $it" }
            val line = listOfNotNull(book?.title, place).joinToString(" · ").ifEmpty { note.kind.label }
            TileNote(line)
        }
    }
}

@Composable
private fun About(book: Book, model: Model, dispatch: (Msg) -> Unit) {
    var whole by rememberSaveable(book.id) { mutableStateOf(false) }
    val edition = book.edition
    Column(Modifier.padding(horizontal = ScreenInset).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("About the book") { TextButton({ dispatch(Msg.Nav.Open(Page.Edit(book.id))) }) { Text("Edit") } }
        book.description?.let { text ->
            Text(text, maxLines = if (whole) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable(onClickLabel = if (whole) "Show less" else "Show all") { whole = !whole })
        }
        if (book.subjects.isNotEmpty()) Text(book.subjects.joinToString(" · "), color = PapierColors.MutedForeground)
        val facts = listOfNotNull(
            "Format" to edition.format.label,
            edition.length?.let { "Length" to (if (edition.rough) "about " else "") + lengthText(it, edition.format) },
            edition.publisher?.let { "Publisher" to it },
            edition.published?.let { "Published" to it },
            book.firstPublished?.let { "First published" to "$it" },
            edition.isbn?.let { "ISBN" to it },
            "Added" to dayText(dayOf(book.added, model.zone), model.today).takeIf { book.added > 0 }.orEmpty().ifEmpty { "Some time ago" },
        )
        for ((name, value) in facts) Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
            Text(name, Modifier.weight(0.4f), color = PapierColors.MutedForeground)
            Text(value, Modifier.weight(0.6f))
        }
    }
}
