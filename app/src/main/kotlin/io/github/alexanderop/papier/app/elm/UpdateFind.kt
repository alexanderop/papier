package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.feature.library.LibraryView
import io.github.alexanderop.papier.core.PHOTO_PREFIX
import io.github.alexanderop.papier.core.Shelf
import io.github.alexanderop.papier.core.counted
import io.github.alexanderop.papier.core.coverKey
import io.github.alexanderop.papier.core.isbn13
import io.github.alexanderop.papier.feature.find.Candidate
import io.github.alexanderop.papier.feature.find.LookupAnswer
import io.github.alexanderop.papier.feature.find.PileItem
import io.github.alexanderop.papier.feature.find.PileStatus
import io.github.alexanderop.papier.feature.find.SearchEvent
import io.github.alexanderop.papier.feature.find.answered
import io.github.alexanderop.papier.feature.find.coverQuery
import io.github.alexanderop.papier.feature.find.quoteText
import io.github.alexanderop.papier.feature.find.scanned
import io.github.alexanderop.papier.feature.find.searchAfter
import io.github.alexanderop.papier.feature.find.with
import io.github.alexanderop.papier.feature.library.owned

/** Between two books of a pile: long enough to see the cover come in, short enough to keep the rhythm. */
const val NEXT_SCAN_MILLIS = 900L

private fun searched(model: Model, event: SearchEvent, env: Env): Next {
    val step = searchAfter(model.search, event, env.newId)
    return model.copy(search = step.search) to listOfNotNull(step.request?.let { Cmd.Search(it.id, it.query) })
}

/** Shows [book] and asks for what the search does not say: the exact length and a description. */
private fun preview(model: Model, book: Candidate): Next {
    val more = (book.edition.rough || book.description == null) && (book.source != null || book.work != null)
    return model.withNav { copy(sheet = Sheet.Preview(book)) } to listOfNotNull(Cmd.FetchDetails(book.source, book.work).takeIf { more })
}

internal fun find(msg: Msg.Find, model: Model, env: Env): Next = when (msg) {
    is Msg.Find.SeriesFound -> if (model.seriesRequest != msg.request || model.nav.sheet !is Sheet.Track) model.only()
        else seriesFound(model, model.nav.sheet.seed, msg.books)
    is Msg.Find.Type -> searched(model, SearchEvent.Type(msg.text), env)
    Msg.Find.Submit -> searched(model, SearchEvent.Submit, env)
    is Msg.Find.Searched -> searched(model, SearchEvent.Answered(msg.request, msg.answer), env)
    is Msg.Find.Choose -> owned(model.state.books, msg.book.edition.isbn, msg.book.title, msg.book.authors)
        ?.let { model.withNav { copy(pages = pages + Page.BookPage(it.id), sheet = null) }.only() } ?: preview(model, msg.book)
    is Msg.Find.Detailed -> {
        val sheet = model.nav.sheet as? Sheet.Preview
        val shown = if (sheet != null && sheet.book.source == msg.source && sheet.book.work == msg.work) model.withNav { copy(sheet = Sheet.Preview(sheet.book.with(msg.details))) } else model
        // The reader was faster than the catalogue: the book is on its shelf already.
        shown.withState {
            copy(books = books.map { book ->
                if (msg.work == null || book.work != msg.work) book
                else book.copy(
                    description = book.description ?: msg.details.description,
                    edition = if (book.edition.rough && msg.details.length != null) book.edition.copy(length = msg.details.length, rough = false) else book.edition,
                )
            })
        }.only()
    }
    is Msg.Find.LookUp -> lookUp(model, msg.code)
    is Msg.Find.Looked -> looked(model, msg)
    is Msg.Find.Scan -> model.copy(scan = msg.mode).withNav { copy(pages = if (msg.mode == ScanMode.PILE && page != Page.Pile) pages + Page.Pile else pages, sheet = null) }.only(Cmd.Ui(UiEvent.ScanBarcode))
    Msg.Find.ScanNext -> model.only(*listOfNotNull(Cmd.Ui(UiEvent.ScanBarcode).takeIf { model.scan == ScanMode.PILE && model.visible }).toTypedArray())
    is Msg.Find.Scanned -> when (model.scan) {
        null -> model.only()
        ScanMode.ONE -> isbn13(msg.code)?.let { lookUp(model.copy(scan = null), it, Feel.TAP) }
            ?: model.copy(scan = null).only(feel(Feel.WARNING), say("That is not a book's barcode. It starts with 978 or 979", "Scan again", Msg.Find.Scan(ScanMode.ONE)))
        ScanMode.PILE -> {
            val again = Cmd.After(NEXT_SCAN_MILLIS, Msg.Find.ScanNext)
            val isbn = isbn13(msg.code)
            if (isbn == null) model.only(feel(Feel.WARNING), say("Not a book's barcode. Skipped"), again)
            else {
                val own = model.state.books.firstOrNull { it.edition.isbn == isbn }?.let { Candidate(it.title, it.authors, it.edition) }
                val pile = scanned(model.state.pile, isbn, own)
                val ask = pile.first().status == PileStatus.LOOKING && model.state.pile.none { it.isbn == isbn && it.status == PileStatus.LOOKING }
                model.withState { copy(pile = pile) } to listOfNotNull(feel(if (own == null) Feel.SUCCESS else Feel.WARNING), Cmd.LookUp(isbn).takeIf { ask }, again)
            }
        }
    }
    is Msg.Find.ScanFailed -> {
        val pile = model.scan == ScanMode.PILE
        val stopped = model.copy(scan = null)
        val hint = when (msg.why) {
            ScanFailure.CANCELLED -> null
            ScanFailure.INSTALLING -> "The scanner is being installed. Type this ISBN, the next scan will work."
            ScanFailure.UNAVAILABLE -> "This phone has no barcode scanner. The ISBN is printed above the barcode."
            ScanFailure.FAILED -> "The barcode could not be read. The ISBN is printed above it."
        }
        when {
            model.scan == null -> model.only()
            hint == null -> stopped.only()
            pile -> stopped.only(say(hint))
            else -> stopped.withNav { copy(sheet = Sheet.Isbn(hint = hint)) }.only()
        }
    }
    is Msg.Find.Capture -> model.only(Cmd.Ui(UiEvent.Capture(if (msg.purpose is CaptureFor.Cover) msg.purpose.copy(photo = env.newId()) else msg.purpose)))
    is Msg.Find.TextRead -> when (msg.purpose) {
        CaptureFor.Find -> coverQuery(msg.lines).let { words ->
            if (words.isEmpty()) model.only(say("No title found on the photo. Try again or type it"))
            else searched(model, SearchEvent.Type(words), env).first.withNav { copy(pages = if (page == Page.Add) pages else pages + Page.Add, sheet = null) }.let { searched(it, SearchEvent.Submit, env) }
        }
        CaptureFor.Quote -> {
            val text = quoteText(msg.lines)
            val sheet = model.nav.sheet as? Sheet.WriteNote
            if (text.isEmpty() || sheet == null) model.only(say("No text found on the photo")) else model.withNav { copy(sheet = sheet.copy(captured = text)) }.only()
        }
        is CaptureFor.Cover -> model.only()
    }
    is Msg.Find.PhotoSaved -> {
        val cover = PHOTO_PREFIX + msg.photo
        if (model.book(msg.book) == null) model.only()
        else model.copy(covers = model.covers + coverKey(cover)).withBook(msg.book) { it.copy(edition = it.edition.copy(cover = cover)) }.withNav { copy(sheet = null) }.only()
    }
    Msg.Find.CaptureFailed -> model.only(say("The photo could not be read"))
}

private fun lookUp(model: Model, code: String, feel: Feel? = null): Next {
    val isbn = isbn13(code) ?: return model.only()
    val own = model.state.books.firstOrNull { it.edition.isbn == isbn }
    val cmds = listOfNotNull(feel?.let(::feel))
    if (own != null) return model.withNav { copy(pages = pages + Page.BookPage(own.id), sheet = null) } to cmds + say("Already in your library")
    return model.withNav { copy(sheet = Sheet.Isbn(isbn, LookupStatus.LOOKING)) } to cmds + Cmd.LookUp(isbn)
}

/** The sheet and the pile can wait for the same book. An answer nobody waits for changes nothing. */
private fun looked(model: Model, msg: Msg.Find.Looked): Next {
    val piled = answered(model.state.pile, msg.isbn, msg.answer).let { if (it == model.state.pile) model else model.withState { copy(pile = it) } }
    val sheet = model.nav.sheet as? Sheet.Isbn
    if (sheet?.code != msg.isbn || sheet.status != LookupStatus.LOOKING) return piled.only()
    fun status(status: LookupStatus) = piled.withNav { copy(sheet = sheet.copy(status = status)) }.only()
    return when (val answer = msg.answer) {
        is LookupAnswer.Found -> fillVolume(piled, answer.book) ?: preview(piled, answer.book).let { (next, _) -> next.only(feel(Feel.SUCCESS)) }
        LookupAnswer.Unknown -> status(LookupStatus.UNKNOWN)
        LookupAnswer.Offline -> status(LookupStatus.OFFLINE)
        LookupAnswer.Failed -> status(LookupStatus.FAILED)
    }
}

internal fun pile(msg: Msg.Pile, model: Model, env: Env): Next = when (msg) {
    is Msg.Pile.Remove -> model.withState { copy(pile = pile.filterNot { it.isbn == msg.isbn }) }.only()
    Msg.Pile.Retry -> {
        val again = model.state.pile.filter { it.status == PileStatus.OFFLINE }.map { it.isbn }
        if (again.isEmpty()) model.only()
        else model.withState { copy(pile = pile.map { if (it.isbn in again) PileItem(it.isbn) else it }) } to again.map { Cmd.LookUp(it) }
    }
    is Msg.Pile.AddAll -> {
        // What is still being looked up or is unknown stays on the pile: nothing scanned is lost.
        val books = model.state.pile.filter { it.status == PileStatus.FOUND }.mapNotNull { it.book }.reversed()
            .fold(model.state.books) { all, one -> if (owned(all, one.edition.isbn, one.title, one.authors) != null) all else all + bookOf(one, msg.shelf, env) }
        val added = books.size - model.state.books.size
        val left = model.state.pile.filterNot { it.status == PileStatus.FOUND || it.status == PileStatus.OWNED }
        if (added == 0) model.only()
        else model.withState { copy(books = books, pile = left) }
            .let { next -> if (left.isEmpty()) next.copy(lenses = next.lenses.copy(library = LibraryView(shelf = msg.shelf))).withNav { Nav(Tab.LIBRARY) } else next }
            .only(feel(Feel.DONE), say("${counted(added, "book")} added to ${(if (msg.shelf == Shelf.FINISHED) Shelf.FINISHED else Shelf.WANT).label}"))
    }
    Msg.Pile.Clear -> model.withState { copy(pile = emptyList()) }.withNav { copy(pages = pages.filterNot { it == Page.Pile }) }.only()
}
