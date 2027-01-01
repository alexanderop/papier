package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.MAX_LENGTH
import io.github.alexanderop.papier.core.MAX_TEXT
import io.github.alexanderop.papier.core.Note
import io.github.alexanderop.papier.core.Outcome
import io.github.alexanderop.papier.core.Reading
import io.github.alexanderop.papier.core.Shelf
import io.github.alexanderop.papier.core.readingKind
import io.github.alexanderop.papier.core.clean
import io.github.alexanderop.papier.core.dayOf
import io.github.alexanderop.papier.feature.find.Candidate
import io.github.alexanderop.papier.feature.library.edited
import io.github.alexanderop.papier.feature.library.owned
import io.github.alexanderop.papier.feature.library.problemOf
import io.github.alexanderop.papier.feature.library.withCollection

/** A catalogue's book on a [shelf]. "Read before" has no dates: the reader adds them if they remember. */
internal fun bookOf(candidate: Candidate, shelf: Shelf, env: Env): Book = Book(
    id = env.newId(),
    title = candidate.title,
    authors = candidate.authors,
    edition = candidate.edition,
    subjects = candidate.subjects,
    description = candidate.description,
    work = candidate.work,
    firstPublished = candidate.firstPublished,
    added = env.now,
    kind = candidate.kind,
    readings = when (shelf) {
        Shelf.READING -> listOf(Reading(env.newId(), started = dayOf(env.now, env.zone)))
        Shelf.FINISHED -> listOf(Reading(env.newId(), outcome = Outcome.FINISHED, length = candidate.edition.length))
        Shelf.WANT, Shelf.PAUSED, Shelf.ABANDONED -> emptyList()
    },
)

internal fun books(msg: Msg.Books, model: Model, env: Env): Next = when (msg) {
    is Msg.Books.Track -> trackSeries(model, msg, env)
    is Msg.Books.Ownership -> model.changed(msg.id, "Ownership updated") { book ->
        book.copy(volume = book.volume?.let { it.copy(owned = !it.owned) })
    }
    is Msg.Books.Ungroup -> ungroup(model, msg.group)
    is Msg.Books.Add -> {
        val same = owned(model.state.books, msg.book.edition.isbn, msg.book.title, msg.book.authors)
        if (same != null) model.withNav { copy(pages = pages + Page.BookPage(same.id), sheet = null) }.only(say("Already in your library"))
        else {
            val book = bookOf(msg.book, msg.shelf, env)
            val added = model.withState { copy(books = books + book) }
            when (msg.shelf) {
                Shelf.READING -> added.withNav { copy(pages = pages + Page.BookPage(book.id), sheet = null) }.only(feel(Feel.SUCCESS), say("Happy reading"))
                // The dates and the stars while the book is in mind. Closing the sheet keeps the book without them.
                Shelf.FINISHED -> added.withNav { copy(pages = pages + Page.BookPage(book.id), sheet = Sheet.EditReading(book.id, book.readings.first().id)) }.only(feel(Feel.SUCCESS))
                else -> added.withNav { copy(sheet = null) }.only(feel(Feel.TAP), say("Added to ${Shelf.WANT.label}", "Open", Msg.Nav.Open(Page.BookPage(book.id))))
            }
        }
    }
    is Msg.Books.Save -> {
        val old = model.book(msg.id)
        when {
            problemOf(msg.draft) != null || msg.id != null && old == null -> model.only()
            old != null -> {
                val book = edited(old, msg.draft)
                val group = old.volume?.group
                model.withState {
                    copy(books = books.map {
                        when {
                            it.id == old.id -> book
                            msg.draft.applyKindToSeries && group != null && it.volume?.group == group -> it.copy(kind = book.readingKind)
                            else -> it
                        }
                    })
                }.withNav { copy(pages = pages.filterNot { it is Page.Edit }) }.only()
            }
            else -> {
                val book = edited(Book(env.newId(), "", added = env.now), msg.draft)
                model.withState { copy(books = books + book) }.withNav { copy(pages = pages.filterNot { it is Page.Edit } + Page.BookPage(book.id)) }
                    .only(feel(Feel.TAP), say("Added to ${Shelf.WANT.label}"))
            }
        }
    }
    is Msg.Books.Delete -> {
        val at = model.state.books.indexOfFirst { it.id == msg.id }
        val book = model.state.books.getOrNull(at)
        if (book == null) model.only()
        else model.withState { copy(books = books - book) }
            .withNav { copy(sheet = null) }
            .only(say("Deleted “${short(book.title)}”", "Undo", Msg.Books.PutBack(book, at)))
    }
    is Msg.Books.PutBack ->
        if (model.book(msg.book.id) != null) model.only()
        else model.withState { copy(books = books.toMutableList().apply { add(msg.at.coerceIn(0, size), msg.book) }) }.only()
    is Msg.Books.Revert ->
        if (model.book(msg.after.id) != msg.after) model.only(say("Too late to undo: the book has changed since"))
        else model.withBook(msg.after.id) { msg.before }.copy(celebrating = null).only()
    is Msg.Books.PickCover -> model.withBook(msg.id) { it.copy(edition = it.edition.copy(cover = msg.cover)) }.withNav { copy(sheet = null) }.only()
    is Msg.Books.CoversFound -> {
        val sheet = model.nav.sheet as? Sheet.Cover
        if (sheet == null || model.book(sheet.book)?.work != msg.work) model.only()
        else model.withNav { copy(sheet = sheet.copy(choices = msg.covers)) }.only()
    }
    is Msg.Books.ToggleCollection ->
        if (model.state.collections.none { it.id == msg.collection }) model.only()
        else model.withBook(msg.id) { it.copy(collections = if (msg.collection in it.collections) it.collections - msg.collection else it.collections + msg.collection) }.only()
    is Msg.Books.AddCollection -> {
        val id = env.newId()
        val collections = withCollection(model.state.collections, id, msg.name)
        if (collections == model.state.collections || model.book(msg.id) == null) model.only()
        else model.withState { copy(collections = collections) }.withBook(msg.id) { it.copy(collections = it.collections + id) }.only()
    }
    is Msg.Books.DeleteCollection -> {
        val at = model.state.collections.indexOfFirst { it.id == msg.id }
        val collection = model.state.collections.getOrNull(at)
        if (collection == null) model.only()
        else {
            val inside = model.state.books.filter { msg.id in it.collections }.map { it.id }
            model.withState { copy(collections = collections - collection, books = books.map { if (msg.id in it.collections) it.copy(collections = it.collections - msg.id) else it }) }
                .let { if (it.lenses.library.collection == msg.id) it.copy(lenses = it.lenses.copy(library = it.lenses.library.copy(collection = null))) else it }
                .only(say("Deleted the collection “${short(collection.name)}”", "Undo", Msg.Books.PutBackCollection(collection, at, inside)))
        }
    }
    is Msg.Books.PutBackCollection ->
        if (model.state.collections.any { it.id == msg.collection.id }) model.only()
        else model.withState {
            copy(
                collections = collections.toMutableList().apply { add(msg.at.coerceIn(0, size), msg.collection) },
                books = books.map { if (it.id in msg.books) it.copy(collections = it.collections + msg.collection.id) else it },
            )
        }.only()
}

internal fun short(text: String): String = if (text.length <= SHORT) text else text.take(SHORT - 1).trimEnd() + "…"
private const val SHORT = 32

internal fun notes(msg: Msg.Notes, model: Model, env: Env): Next = when (msg) {
    is Msg.Notes.Review -> {
        val today = io.github.alexanderop.papier.core.dayOf(env.now, env.zone)
        val current = io.github.alexanderop.papier.feature.journal.dailyReview(model.state.books, today).remaining.firstOrNull()
        if (model.nav.page != Page.DailyReview || model.nav.sheet != null || msg.day != today ||
            current == null || current.book.id != msg.book || current.note.id != msg.note) model.only()
        else model.changed(msg.book, "Review saved") { book ->
            book.copy(notes = book.notes.map { note ->
                if (note.id == msg.note) note.copy(repetition =
                    io.github.alexanderop.papier.feature.journal.rateQuote(note.repetition, today, msg.choice))
                else note
            })
        }
    }
    is Msg.Notes.Save -> {
        val text = clean(msg.text, MAX_TEXT)
        val book = model.book(msg.book)
        val old = book?.notes?.firstOrNull { it.id == msg.note }
        val position = msg.position?.coerceIn(0, MAX_LENGTH)
        when {
            book == null || text.isEmpty() || msg.note != null && old == null -> model.only()
            old != null -> model.withBook(book.id) { it.copy(notes = it.notes.map { one -> if (one.id == old.id) one.copy(kind = msg.kind, text = text, position = position, repetition = one.repetition?.takeIf { one.kind == msg.kind && one.text == text }) else one }) }
                .withNav { copy(sheet = null) }.only()
            else -> model.withBook(book.id) { it.copy(notes = it.notes + Note(env.newId(), msg.kind, text, position, env.now)) }
                .withNav { copy(sheet = null) }.only(feel(Feel.TAP), say("${msg.kind.label} saved"))
        }
    }
    is Msg.Notes.Delete -> {
        val kind = model.book(msg.book)?.notes?.firstOrNull { it.id == msg.note }?.kind
        val (next, cmds) = model.changed(msg.book, "Deleted the ${kind?.label?.lowercase().orEmpty()}") { it.copy(notes = it.notes.filterNot { one -> one.id == msg.note }) }
        next.withNav { copy(sheet = if ((sheet as? Sheet.WriteNote)?.note == msg.note) null else sheet) } to cmds
    }
}
