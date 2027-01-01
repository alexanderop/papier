package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.find.Candidate
import io.github.alexanderop.papier.feature.library.*

fun Candidate.asSeed() = Book("", title, authors, edition, subjects, description, work, firstPublished, kind = kind)

internal fun showSeries(model: Model, sheet: Sheet.Track, env: Env): Next {
    val isbn = sheet.seed.edition.isbn?.let(::isbn13)
    val known = omnibusBooks(isbn)
    val english = numbered(sheet.seed)?.name?.takeIf {
        known.isEmpty() && isbn?.startsWith("9783") != true && sheet.seed.edition.language == "eng" && !sheet.seed.edition.publisher.isNullOrBlank()
    }?.filter { it.isLetterOrDigit() || it.isWhitespace() }
    val request = if (isbn != null && (isbn.startsWith("9783") || !english.isNullOrBlank())) env.newId() else null
    val shown = model.withNav { copy(sheet = sheet) }.copy(seriesRequest = request, seriesMatches = known)
    return if (request != null && isbn != null) shown.only(Cmd.FindSeries(request, isbn, english)) else shown.only()
}

/** Only an exact ISBN or the same numbered title, author, publisher and language can join an edition. */
fun Model.seriesBooks(seed: Book): List<Book> {
    val group = seed.volume?.group
    val found = seriesMatches.filter { numbered(it) != null }
    val isbns = found.mapNotNull { it.edition.isbn }.toSet()
    return state.books.filter {
        if (it.volume != null) it.volume.group == group
        else it.id == seed.id || it.edition.isbn in isbns || sameSeries(seed, it)
    } + found
}

private fun Book.readBefore(env: Env): Book {
    if (finishedOnce) return this
    val open = current
    val finished = (open ?: Reading(env.newId())).copy(outcome = Outcome.FINISHED, length = edition.length, paused = false,
        ended = if (open != null) dayOf(env.now, env.zone) else null)
    return copy(readings = (if (open == null) readings else readings.dropLast(1)) + finished)
}

internal fun trackSeries(model: Model, msg: Msg.Books.Track, env: Env): Next {
    if (model.seriesRequest != null) return model.only()
    val sheet = model.nav.sheet as? Sheet.Track ?: return model.only()
    val seed = if (sheet.seed.id.isEmpty()) sheet.seed else model.book(sheet.seed.id) ?: return model.only()
    val name = clean(msg.name, MAX_TITLE)
    if (name.isBlank() || msg.total !in 1..MAX_VOLUMES || msg.number !in 1..msg.total || msg.through !in 0..msg.total) return model.only()
    val group = seed.volume?.group ?: env.newId()
    val existing = model.state.books.volumes(group)
    if (existing.any { (it.volume?.number ?: 0) > msg.total } || seed.volume?.let { it.number != msg.number } == true) return model.only()
    val matches = model.seriesBooks(seed).filterNot { it.id.isNotEmpty() && it.id == seed.id }
    val slots = mutableMapOf<Int, Book>()
    for (book in existing + seed + matches) {
        val number = if (book == seed) msg.number else numbered(book)?.number ?: continue
        if (number !in 1..msg.total) continue
        val prior = slots[number]
        if (prior != null && prior.edition.isbn != null && book.edition.isbn != null && prior.edition.isbn != book.edition.isbn) {
            return model.only(say("Two editions match volume $number. Check the series before adding it."))
        }
        when {
            prior == null || prior.id.isEmpty() && book.id.isNotEmpty() -> slots[number] = book
            prior.edition.isbn == null && book.edition.isbn != null && book.id.isEmpty() ->
                slots[number] = prior.withEdition(book)
        }
    }
    val byIsbn = model.state.books.mapNotNull { b -> b.edition.isbn?.let { it to b } }.toMap()
    val updated = model.state.books.associateByTo(linkedMapOf()) { it.id }
    val used = mutableSetOf<String>()
    for (number in 1..msg.total) {
        val match = slots[number]
        val known = match?.edition?.isbn?.let { byIsbn[it] }
        if (known?.volume?.group?.let { it != group } == true) return model.only(say("This edition is already tracked in another series"))
        val source = match?.takeIf { it.id.isNotEmpty() } ?: known ?: match ?: Book("", clean("$name $number", MAX_TITLE), seed.authors,
            Edition(format = seed.edition.format, publisher = seed.edition.publisher, language = seed.edition.language))
        val inferred = seed.kind ?: subjectKind(seed.subjects)
        val book = if (source.id.isEmpty()) source.copy(id = env.newId(), added = env.now,
            kind = inferred ?: source.kind ?: subjectKind(source.subjects)) else source
        if (!used.add(book.id)) return model.only(say("Check the volume numbers"))
        val volume = Volume(group, name, number, book.volume?.owned ?: false)
        updated[book.id] = (if (number <= msg.through) book.readBefore(env) else book).copy(volume = volume)
    }
    val state = model.state.copy(books = updated.values.toList(), session = model.state.session?.takeIf { updated[it.bookId]?.shelf == Shelf.READING })
    return model.copy(state = state, nav = Nav(Tab.LIBRARY, listOf(Page.Series(group))), lenses = model.lenses.copy(library = LibraryView()))
        .only(feel(Feel.SUCCESS), say("Tracking ${counted(msg.total, "volume")}", "Undo", Msg.Data.PutBackState(model.state, state)))
}

internal fun ungroup(model: Model, group: String): Next {
    val state = model.state.copy(books = model.state.books.map { if (it.volume?.group == group) it.copy(volume = null) else it })
    return model.copy(state = state).only(say("Series ungrouped", "Undo", Msg.Data.PutBackState(model.state, state)))
}

internal fun seriesFound(model: Model, seed: Book, results: List<Candidate>): Next {
    val name = numbered(seed)?.name
    val found = results.map { it.asSeed() }.filter { book ->
        val part = numbered(book)
        part != null && book.edition.isbn != null && (seed.edition.isbn?.startsWith("9783") == true ||
            name != null && folded(part.name) == folded(name) && book.edition.language == seed.edition.language &&
            book.edition.publisher.equals(seed.edition.publisher, ignoreCase = true))
    }.distinctBy { it.edition.isbn }.groupBy { numbered(it)?.number }
        .values.mapNotNull { it.singleOrNull() }
        .filter { numbered(it)?.number != numbered(seed)?.number || it.edition.isbn == seed.edition.isbn }
    return model.copy(seriesRequest = null, seriesMatches = found).only()
}

/** A scan can supply the missing edition of a numbered book already on the shelf. */
internal fun fillVolume(model: Model, candidate: Candidate): Next? {
    val seed = candidate.asSeed()
    val part = numbered(seed) ?: return null
    val book = model.state.books.singleOrNull {
        it.volume?.number == part.number && it.edition.isbn == null && sameSeries(it, seed)
    } ?: return null
    val updated = model.changed(book.id, "Added edition details") {
        it.withEdition(seed)
    }
    return updated.first.withNav { copy(sheet = null, pages = pages + Page.BookPage(book.id)) } to updated.second
}

private fun Book.withEdition(match: Book) = copy(
    title = match.title,
    edition = match.edition.copy(
        cover = edition.cover ?: match.edition.cover,
        length = edition.length ?: match.edition.length,
        rough = if (edition.length == null) match.edition.rough else edition.rough,
    ),
    work = work ?: match.work,
    description = description ?: match.description,
    kind = kind ?: match.kind ?: subjectKind(match.subjects),
)
