package io.github.alexanderop.papier.feature.library.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.core.ui.*
import io.github.alexanderop.papier.feature.library.*

private fun languageLabel(code: String?): String? = when (code) {
    "ger", "deu" -> "German"
    "eng" -> "English"
    else -> code
}

@Composable
internal fun TrackSheet(model: Model, seed: Book, dispatch: (Msg) -> Unit) {
    val part = numbered(seed)
    val existing = seed.volume?.let { model.state.books.volumes(it.group) }.orEmpty()
    val matches = remember(model.state.books, model.seriesMatches, seed) { model.seriesBooks(seed) }
    val numbers = matches.mapNotNull { numbered(it)?.number }.toSet()
    val minimum = existing.lastOrNull()?.volume?.number ?: 1
    val suggested = maxOf(minimum, part?.number ?: 1, numbers.maxOrNull() ?: 1)
    var name by rememberSaveable { mutableStateOf(part?.name ?: seed.title) }
    var number by rememberSaveable { mutableIntStateOf(part?.number ?: 1) }
    var total by rememberSaveable(suggested) { mutableIntStateOf(suggested) }
    val already = existing.readThrough()
    var through by rememberSaveable { mutableIntStateOf(already) }
    val loading = model.seriesRequest != null
    AppSheet(if (existing.isEmpty()) "Track series" else "Update series", { dispatch(Msg.Nav.CloseSheet) }) {
        Text(seed.title, style = MaterialTheme.typography.titleMedium)
        TileNote(listOfNotNull(seed.edition.publisher, languageLabel(seed.edition.language), seed.author.takeIf { it.isNotBlank() }).joinToString(" · "))
        if (loading) {
            Text("Looking for matching volumes…")
            TextButton({ model.seriesRequest?.let { dispatch(Msg.Find.SeriesFound(it, emptyList())) } }) { Text("Enter manually") }
        } else {
            if (existing.isEmpty()) {
                TextInput(name, { name = it.take(MAX_TITLE) }, "Series name")
                if (model.seriesMatches.isEmpty() || part == null) {
                    Text("This book’s number")
                    IntStepper(number, { number = it; total = maxOf(total, it) }, "this volume", min = 1, max = MAX_VOLUMES)
                }
            }
            Text("Volumes to track")
            IntStepper(total, { total = it; through = minOf(through, total) }, "volumes to track", min = maxOf(number, minimum), max = MAX_VOLUMES)
            val missing = total - (numbers + number).count { it <= total }
            TileNote(if (missing > 0) "${counted(missing, "volume")} without a match will have a title and number only. You can edit them later."
                else "Each volume keeps its own reading history.")
            Text("Read through volume")
            IntStepper(through, { through = it }, "read through volume", min = already, max = total, format = { if (it == 0) "None" else "$it" })
            TextButton({ through = total }) { LeadingIcon(Icons.Check); Text("Mark all as read") }
            TileNote("Earlier finishes stay intact. New finishes have no date unless you started reading. Unread volumes go to Want to read.")
            PrimaryButton(if (existing.isEmpty()) "Track ${counted(total, "volume")}" else "Save progress",
                { dispatch(Msg.Books.Track(name, number, total, through)) }, Modifier.fillMaxWidth(), Icons.Layers, enabled = name.isNotBlank())
        }
    }
}

@Composable
internal fun SeriesTile(books: List<Book>, onClick: () -> Unit) {
    val first = books.first()
    val finished = books.count { it.finishedOnce }
    val cover = books.firstOrNull { !it.finishedOnce } ?: first
    Column(Modifier.clickable(role = Role.Button, onClickLabel = "Open series", onClick = onClick), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        BookCover(cover.title, cover.author, cover.edition.cover, Modifier.fillMaxWidth())
        ProgressTrack(finished.toFloat() / books.size, PapierColors.Primary, height = 4.dp)
        Text(first.volume?.name.orEmpty(), style = MaterialTheme.typography.titleSmall)
        TileNote("$finished of ${books.size} read")
    }
}

@Composable
internal fun SeriesScreen(model: Model, group: String, dispatch: (Msg) -> Unit) {
    val books = model.state.books.volumes(group)
    val first = books.firstOrNull() ?: return
    val source = books.firstOrNull { it.edition.isbn != null } ?: first
    val finished = books.count { it.finishedOnce }
    val next = books.firstOrNull { !it.finishedOnce }
    val pages = books.filterNot { it.edition.format == Format.AUDIO }.mapNotNull { it.edition.length }
    val owned = books.count { it.volume?.owned == true }
    var missingOnly by rememberSaveable { mutableStateOf(false) }
    fun open(book: Book) = dispatch(Msg.Nav.Open(Page.BookPage(book.id)))
    Column(Modifier.fillMaxSize()) {
        DetailHeader(first.volume?.name.orEmpty()) { dispatch(Msg.Nav.Back) }
        LazyColumn(contentPadding = PaddingValues(start = ScreenInset, end = ScreenInset, bottom = ScreenBottom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                HeroCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("$finished of ${books.size} finished · ${100 * finished / books.size}%", style = MaterialTheme.typography.titleLarge)
                        ProgressTrack(finished.toFloat() / books.size, PapierColors.Primary)
                        TileNote(listOfNotNull(first.author.takeIf { it.isNotBlank() }, first.edition.publisher, languageLabel(first.edition.language)).joinToString(" · "))
                        if (pages.isNotEmpty()) TileNote((if (books.any { it.edition.rough }) "About " else "") + counted(pages.sum(), "page") +
                            if (pages.size == books.size) " in the series" else " across ${counted(pages.size, "volume")} with lengths")
                        if (next != null) PrimaryButton("Continue · ${next.title}", {
                            dispatch(Msg.Reading.Start(next.id))
                            open(next)
                        }, Modifier.fillMaxWidth(), Icons.Book)
                        SecondaryButton("Update series", { dispatch(Msg.Nav.Show(Sheet.Track(source))) }, Modifier.fillMaxWidth(), Icons.Layers)
                    }
                }
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!missingOnly, { missingOnly = false }, { Text("All · ${books.size}") })
                    FilterChip(missingOnly, { missingOnly = true }, { Text("Not owned · ${books.size - owned}") })
                }
                if (missingOnly && owned == books.size) Text("You own every volume.")
            }
            items(books.filter { !missingOnly || it.volume?.owned != true }, key = { it.id }) { book ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BookCover(book.title, book.author, book.edition.cover, Modifier.width(58.dp))
                    Column(Modifier.weight(1f)) {
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(book) }.heightIn(min = 48.dp)) {
                            Text(book.title, style = MaterialTheme.typography.titleMedium)
                            TileNote(book.shelf.label)
                        }
                        FilterChip(book.volume?.owned == true, { dispatch(Msg.Books.Ownership(book.id)) },
                            { Text(if (book.volume?.owned == true) "Owned" else "Not owned") })
                    }
                }
            }
            item { ConfirmButton("Ungroup series", "Keep books separately", { dispatch(Msg.Books.Ungroup(group)) }, Modifier.fillMaxWidth(), ghost = true) }
        }
    }
}
