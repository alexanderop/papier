package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.PHOTO_PREFIX
import io.github.alexanderop.papier.core.Shelf
import io.github.alexanderop.papier.core.coverKey
import io.github.alexanderop.papier.core.current
import io.github.alexanderop.papier.core.shelf
import io.github.alexanderop.papier.feature.find.Results
import io.github.alexanderop.papier.feature.find.thumbnail
import io.github.alexanderop.papier.feature.library.lastTouched
import io.github.alexanderop.papier.feature.reading.DayRead
import io.github.alexanderop.papier.feature.reading.elapsed
import io.github.alexanderop.papier.feature.reading.fraction
import io.github.alexanderop.papier.feature.reading.percentOf
import io.github.alexanderop.papier.feature.reading.position
import io.github.alexanderop.papier.feature.reading.progressText
import io.github.alexanderop.papier.feature.reading.readingDays
import io.github.alexanderop.papier.feature.stats.readingPlan

fun Model.book(id: String?): Book? = state.books.firstOrNull { it.id == id }

fun Model.on(shelf: Shelf): List<Book> = state.books.filter { it.shelf == shelf }

/** The open books, the one touched last first: that is the one on the bedside table. */
val Model.readingNow: List<Book> get() = on(Shelf.READING).sortedWith(compareByDescending<Book> { it.id == state.session?.bookId }.thenByDescending { lastTouched(it) }.thenByDescending { it.added })

/** Oldest wish first: the book that has waited longest. */
val Model.upNext: List<Book> get() = on(Shelf.WANT).sortedWith(compareBy({ it.added }, { it.title }))

val Model.readToday: DayRead get() = readingDays(state.books)[today] ?: DayRead()

/** The year Stats shows; null for all. */
val Model.shownYear: Int? get() = when (val year = lenses.year) {
    0 -> null
    null -> today.take(4).toIntOrNull()
    else -> year
}

fun Model.sessionSeconds(): Long = state.session?.let { elapsed(it, now) } ?: 0

fun handlesBack(model: Model): Boolean = model.nav.pages.isNotEmpty() || model.nav.tab != Tab.TODAY

/** Covers of saved books: they stay on the phone. */
fun neededCovers(model: Model): List<String> =
    (model.state.books.mapNotNull { it.edition.cover } + model.state.pile.mapNotNull { it.book?.edition?.cover }).distinct()

/** Pictures only this screen needs: small ones of the results, the preview and the choice of covers. */
fun passingCovers(model: Model): List<String> {
    val results = (model.search.results as? Results.Shown)?.books.orEmpty().mapNotNull { it.edition.cover }
    val sheet = when (val sheet = model.nav.sheet) {
        is Sheet.Preview -> listOfNotNull(sheet.book.edition.cover)
        is Sheet.Cover -> sheet.choices.orEmpty()
        else -> emptyList()
    }
    return (results + sheet).map(::thumbnail).distinct()
}

/** The pictures to ask for now: needed, not on the phone and not asked for yet. */
fun missingCovers(model: Model): Cmd.FetchCovers? {
    fun missing(urls: List<String>) = urls.filter { !it.startsWith(PHOTO_PREFIX) && it !in model.asked && coverKey(it) !in model.covers }
    val passing = missing(passingCovers(model))
    val needed = missing(neededCovers(model))
    return if (passing.isEmpty() && needed.isEmpty()) null else Cmd.FetchCovers((passing + needed).distinct(), (passing - needed.toSet()).toSet())
}

/** The book touched last, or what to do without one. The cover only once it is on the phone. */
fun widgetContent(model: Model): WidgetContent {
    val mission = readingPlan(model.state.books, model.state.goals, model.today)?.mission.orEmpty()
    val book = model.readingNow.firstOrNull() ?: return WidgetContent(null, "No open book", "Tap to pick one", null, null, mission)
    val share = book.current?.let { fraction(position(it), book.edition.length) }
    return WidgetContent(book.id, book.title, progressText(book).orEmpty(), share?.let(::percentOf), book.edition.cover?.takeIf { coverKey(it) in model.covers }, mission)
}

fun sessionNotice(model: Model): List<Cmd> {
    val session = model.state.session ?: return listOf(Cmd.HideSession)
    val book = model.book(session.bookId) ?: return listOf(Cmd.HideSession)
    if (!model.notificationsAllowed) return emptyList()
    val running = session.since != null
    val startedAt = (session.since ?: model.now) - session.before
    return listOf(Cmd.ShowSession(SessionNotice(book.title, startedAt, running, if (running) progressText(book).orEmpty() else "Paused")))
}
