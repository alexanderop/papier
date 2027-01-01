package io.github.alexanderop.papier.feature.find.ui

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
import androidx.compose.ui.text.input.ImeAction
import io.github.alexanderop.papier.feature.find.Candidate
import io.github.alexanderop.papier.feature.find.MIN_QUERY
import io.github.alexanderop.papier.feature.find.PileItem
import io.github.alexanderop.papier.feature.find.PileStatus
import io.github.alexanderop.papier.feature.find.Results
import io.github.alexanderop.papier.feature.library.lovedAuthors
import io.github.alexanderop.papier.feature.library.owned
import io.github.alexanderop.papier.feature.reading.lengthText

/** Every way to a book on one page: type its title, scan it, photograph it, or write it down. */
@Composable
internal fun AddScreen(model: Model, dispatch: (Msg) -> Unit) {
    val search = model.search
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val submit = { keyboard?.hide(); dispatch(Msg.Find.Submit) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = ScreenInset)) { DetailHeader("Add a book") { dispatch(Msg.Nav.Back) } }
        LazyColumn(Modifier.weight(1f).keyboardPadding(), contentPadding = PaddingValues(start = ScreenInset, end = ScreenInset, bottom = ScreenBottom), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "search") {
                TextInput(search.query, { dispatch(Msg.Find.Type(it)) }, "Title, author or ISBN", leading = Icons.Search, onDone = submit, action = ImeAction.Search,
                    trailing = if (search.query.isEmpty()) null else ({ IconButton({ dispatch(Msg.Find.Type("")) }) { Icon(Icons.Close, "Clear search") } }))
            }
            if (search.query.trim().length >= MIN_QUERY && search.query.trim() != search.asked) item(key = "go") { PrimaryButton("Search", submit, Modifier.fillMaxWidth(), Icons.Search) }
            when (val results = search.results) {
                Results.Idle -> item(key = "ways") { Ways(model, dispatch) }
                is Results.Searching -> item(key = "wait") { Row(Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(28.dp)); Text("Searching Open Library") } }
                Results.Offline -> item(key = "off") { EmptyPanel("No connection", "The search needs the internet. Everything else in Papier works without it.") { SecondaryButton("Try again", submit); ByHand(search.query, dispatch) } }
                Results.Failed -> item(key = "failed") { EmptyPanel("Open Library did not answer", "It is busy or down. Try again in a moment.") { SecondaryButton("Try again", submit); ByHand(search.query, dispatch) } }
                is Results.Shown -> {
                    if (results.books.isEmpty()) item(key = "nothing") { EmptyPanel("Nothing found for “${search.asked}”", "Check the spelling, or try only the title.") { ByHand(search.query, dispatch) } }
                    items(results.books.size, key = { "${results.books[it].work}-$it" }) { index ->
                        val book = results.books[index]
                        Result(book, owned(model.state.books, book.edition.isbn, book.title, book.authors) != null) { keyboard?.hide(); dispatch(Msg.Find.Choose(book)) }
                    }
                    if (results.books.isNotEmpty()) item(key = "hand") { Row(verticalAlignment = Alignment.CenterVertically) { Text("Not here?", color = PapierColors.MutedForeground); ByHand(search.query, dispatch) } }
                }
            }
        }
    }
}

@Composable
private fun ByHand(title: String, dispatch: (Msg) -> Unit) = TextButton({ dispatch(Msg.Nav.Open(Page.Edit(null, title = title.trim()))) }) { Text("Add by hand") }

@Composable
private fun Ways(model: Model, dispatch: (Msg) -> Unit) {
    Column {
        ActionRow(Icons.Barcode, "Scan a barcode", { dispatch(Msg.Find.Scan(ScanMode.ONE)) }, "On the back of the book")
        ActionRow(Icons.Layers, "Scan a whole shelf", { dispatch(if (model.state.pile.isEmpty()) Msg.Find.Scan(ScanMode.PILE) else Msg.Nav.Open(Page.Pile)) },
            if (model.state.pile.isEmpty()) "One book after the other, added together" else "${counted(model.state.pile.size, "book")} on your pile")
        ActionRow(Icons.Camera, "Photograph the front", { dispatch(Msg.Find.Capture(CaptureFor.Find)) }, "For a book without a barcode")
        ActionRow(Icons.Search, "Type the ISBN", { dispatch(Msg.Nav.Show(Sheet.Isbn())) }, "Printed above the barcode")
        ActionRow(Icons.Pencil, "Write it down yourself", { dispatch(Msg.Nav.Open(Page.Edit(null))) }, "Title, author and pages")
        val loved = lovedAuthors(model.state.books)
        if (loved.isNotEmpty()) SectionTitle("More by authors you loved")
        for (author in loved) ActionRow(Icons.Star, author, { dispatch(Msg.Find.Type(author)); dispatch(Msg.Find.Submit) })
    }
}

private fun factsOf(book: Candidate): String = listOfNotNull(
    book.firstPublished?.toString() ?: book.edition.published,
    book.edition.length?.let { (if (book.edition.rough) "about " else "") + lengthText(it, book.edition.format) },
).joinToString(" · ")

@Composable
private fun Result(book: Candidate, owned: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        BookCover(book.title, book.authors.joinToString(", "), book.edition.cover, Modifier.width(54.dp))
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (book.authors.isNotEmpty()) Text(book.authors.joinToString(", "), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            TileNote(if (owned) "In your library" else factsOf(book))
        }
        Icon(if (owned) Icons.Check else Icons.Plus, null, tint = PapierColors.Primary)
    }
}

/** A catalogue's book before it is added: enough to see it is the right one, and where to put it. */
@Composable
internal fun PreviewSheet(sheet: Sheet.Preview, dispatch: (Msg) -> Unit) {
    val candidate = sheet.book
    var selectedKind by rememberSaveable(candidate.title, candidate.edition.isbn) { mutableStateOf<BookKind?>(null) }
    val book = candidate.copy(kind = selectedKind ?: candidate.kind)
    AppSheet("Is this the one?", { dispatch(Msg.Nav.CloseSheet) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BookCover(book.title, book.authors.joinToString(", "), book.edition.cover, Modifier.width(104.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(book.title, style = MaterialTheme.typography.titleLarge)
                if (book.authors.isNotEmpty()) Text(book.authors.joinToString(", "))
                TileNote(factsOf(book))
                book.edition.publisher?.let { TileNote(it) }
            }
        }
        Text("Type", color = PapierColors.MutedForeground, style = MaterialTheme.typography.labelLarge)
        ChoiceGroup(BookKind.entries, book.kind ?: subjectKind(book.subjects) ?: BookKind.BOOK, { it.label }, { selectedKind = it })
        PrimaryButton("Want to read", { dispatch(Msg.Books.Add(book, Shelf.WANT)) }, Modifier.fillMaxWidth(), Icons.Bookmark)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Start reading", { dispatch(Msg.Books.Add(book, Shelf.READING)) }, Modifier.weight(1f), Icons.Book)
            SecondaryButton("Already read", { dispatch(Msg.Books.Add(book, Shelf.FINISHED)) }, Modifier.weight(1f), Icons.Check)
        }
        SecondaryButton("Track entire series", { dispatch(Msg.Nav.Show(Sheet.Track(book.asSeed()))) }, Modifier.fillMaxWidth(), Icons.Layers)
        book.description?.let { Text(it, color = PapierColors.MutedForeground, maxLines = 8, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
internal fun IsbnSheet(sheet: Sheet.Isbn, dispatch: (Msg) -> Unit) {
    var code by rememberSaveable { mutableStateOf(sheet.code) }
    val valid = isbn13(code) != null
    val digits = code.count { it.isLetterOrDigit() }
    val look = { if (valid) dispatch(Msg.Find.LookUp(code)) }
    AppSheet("Find by ISBN", { dispatch(Msg.Nav.CloseSheet) }) {
        sheet.hint?.let { Text(it, color = PapierColors.MutedForeground) }
        TextInput(code, { code = it.take(20) }, "ISBN, 10 or 13 digits", onDone = look, action = ImeAction.Search, error = if (!valid && digits >= 13) "Check the digits: this is not a valid ISBN" else null)
        when (if (isbn13(code) == sheet.code) sheet.status else LookupStatus.TYPING) {
            LookupStatus.LOOKING -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp)); Text("Looking it up") }
            LookupStatus.UNKNOWN -> {
                Text("No catalogue knows this ISBN. You can write the book down yourself.")
                PrimaryButton("Add by hand", { dispatch(Msg.Nav.Open(Page.Edit(null, isbn = sheet.code))) }, Modifier.fillMaxWidth(), Icons.Pencil)
            }
            LookupStatus.OFFLINE -> { Text("No connection. Check it and try again."); PrimaryButton("Try again", look, Modifier.fillMaxWidth()) }
            LookupStatus.FAILED -> { Text("The catalogue did not answer. Try again in a moment."); PrimaryButton("Try again", look, Modifier.fillMaxWidth()) }
            LookupStatus.TYPING -> PrimaryButton("Look up", look, Modifier.fillMaxWidth(), Icons.Search, enabled = valid)
        }
    }
}

/** The books scanned one after the other. Nothing is on a shelf until the button at the bottom puts it there. */
@Composable
internal fun PileScreen(model: Model, dispatch: (Msg) -> Unit) {
    val pile = model.state.pile
    val found = pile.count { it.status == PileStatus.FOUND }
    Column(Modifier.fillMaxSize().padding(horizontal = ScreenInset)) {
        DetailHeader("Your pile") { dispatch(Msg.Nav.Back) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pile.isEmpty()) item(key = "empty") { EmptyPanel("Scan book after book", "The camera opens again after each one. Close it when you are through, then put them all on a shelf.") }
            if (pile.any { it.status == PileStatus.OFFLINE }) item(key = "retry") { SecondaryButton("Look up the missing ones again", { dispatch(Msg.Pile.Retry) }, Modifier.fillMaxWidth()) }
            items(pile, key = { it.isbn }) { PileRow(it, dispatch) }
        }
        Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (found > 0) {
                PrimaryButton("Add ${counted(found, "book")} to Want to read", { dispatch(Msg.Pile.AddAll(Shelf.WANT)) }, Modifier.fillMaxWidth(), Icons.Bookmark)
                SecondaryButton("I have read ${if (found == 1) "it" else "them"}", { dispatch(Msg.Pile.AddAll(Shelf.FINISHED)) }, Modifier.fillMaxWidth(), Icons.Check)
                SecondaryButton("Scan more", { dispatch(Msg.Find.Scan(ScanMode.PILE)) }, Modifier.fillMaxWidth(), Icons.Barcode)
            } else PrimaryButton(if (pile.isEmpty()) "Start scanning" else "Scan more", { dispatch(Msg.Find.Scan(ScanMode.PILE)) }, Modifier.fillMaxWidth(), Icons.Barcode)
            if (pile.isNotEmpty()) ConfirmButton("Clear the pile", "Tap again to clear", { dispatch(Msg.Pile.Clear) }, Modifier.fillMaxWidth(), ghost = true)
        }
    }
}

@Composable
private fun PileRow(item: PileItem, dispatch: (Msg) -> Unit) {
    val book = item.book
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(42.dp), contentAlignment = Alignment.Center) {
            if (book != null) BookCover(book.title, book.authors.joinToString(", "), book.edition.cover)
            else if (item.status == PileStatus.LOOKING) CircularProgressIndicator(Modifier.size(24.dp))
            else Icon(Icons.Barcode, null, tint = PapierColors.MutedForeground)
        }
        Column(Modifier.weight(1f)) {
            Text(book?.title ?: item.isbn, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            TileNote(when (item.status) {
                PileStatus.LOOKING -> "Looking it up"
                PileStatus.FOUND -> book?.authors.orEmpty().joinToString(", ").ifEmpty { "Found" }
                PileStatus.OWNED -> "Already in your library"
                PileStatus.UNKNOWN -> "No catalogue knows it"
                PileStatus.OFFLINE -> "No connection yet"
            })
        }
        if (item.status == PileStatus.UNKNOWN) TextButton({ dispatch(Msg.Pile.Remove(item.isbn)); dispatch(Msg.Nav.Open(Page.Edit(null, isbn = item.isbn))) }) { Text("Write down") }
        IconButton({ dispatch(Msg.Pile.Remove(item.isbn)) }) { Icon(Icons.Close, contentDescription = "Remove ${book?.title ?: item.isbn}", tint = PapierColors.MutedForeground) }
    }
}
