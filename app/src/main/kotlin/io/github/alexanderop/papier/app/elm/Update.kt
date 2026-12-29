package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.feature.reading.MAX_DAILY_GOAL
import io.github.alexanderop.papier.feature.reading.MAX_YEARLY_GOAL
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Shelf
import io.github.alexanderop.papier.core.coverKey
import io.github.alexanderop.papier.core.dayOf
import io.github.alexanderop.papier.core.shelf

/*
 * The one place the model changes. Each group of Msgs has its part: UpdateBooks, UpdateReading, UpdateFind, UpdateData.
 * A Msg that makes no sense right now (a stale tap, an answer nobody waits for) gives back the same model.
 */

internal fun Model.only(vararg cmds: Cmd): Next = this to cmds.toList()
internal fun feel(feel: Feel): Cmd = Cmd.Ui(UiEvent.Haptic(feel))
internal fun say(text: String): Cmd = Cmd.Ui(UiEvent.Snackbar(text))
internal fun say(text: String, action: String, msg: Msg): Cmd = Cmd.Ui(UiEvent.Snackbar(text, action, msg))
internal fun Model.withState(change: AppState.() -> AppState): Model = copy(state = state.change())
internal fun Model.withNav(change: Nav.() -> Nav): Model = copy(nav = nav.change())

/** The book [id] changed by [change], every other one the same. */
internal fun Model.withBook(id: String, change: (Book) -> Book): Model =
    withState { copy(books = books.map { if (it.id == id) change(it) else it }) }

/** A change inside a book, with an Undo that ends when the book changes again. */
internal fun Model.changed(id: String, text: String, change: (Book) -> Book): Next {
    val before = book(id) ?: return only()
    val after = change(before)
    if (after == before) return only()
    return withBook(id) { after }.only(say(text, "Undo", Msg.Books.Revert(before, after)))
}

fun update(msg: Msg, model: Model, env: Env): Next {
    val (next, cmds) = when (msg) {
        is Msg.App -> app(msg, model, env)
        is Msg.Nav -> nav(msg, model, env)
        is Msg.Books -> books(msg, model, env)
        is Msg.Reading -> reading(msg, model, env)
        is Msg.Session -> session(msg, model, env)
        is Msg.Notes -> notes(msg, model, env)
        is Msg.Find -> find(msg, model, env)
        is Msg.Pile -> pile(msg, model, env)
        is Msg.Settings -> settings(msg, model)
        is Msg.Data -> data(msg, model, env)
    }
    if (next == model) return model to cmds
    return follow(model, settled(next.copy(now = env.now, today = dayOf(env.now, env.zone), zone = env.zone)), cmds)
}

/**
 * What has to hold after every change, whichever Msg made it. A session belongs to a book that is being read: finishing,
 * pausing or deleting the book ends it. A page or a sheet about something that is gone closes.
 */
private fun settled(model: Model): Model {
    val session = model.state.session
    val next = if (session == null || model.book(session.bookId)?.shelf == Shelf.READING) model else model.withState { copy(session = null) }
    val shown = next.withNav { standing(next) }
    return if (shown.nav.sheet is Sheet.Track || shown.seriesRequest == null && shown.seriesMatches.isEmpty()) shown
    else shown.copy(seriesRequest = null, seriesMatches = emptyList())
}

/** The part of a navigation that still leads somewhere. */
private fun Nav.standing(model: Model): Nav =
    if (pages.all { exists(it, model) } && sheet?.let { exists(it, model) } != false) this
    else copy(pages = pages.filter { exists(it, model) }, sheet = sheet?.takeIf { exists(it, model) })

/** What every change brings along: the save, the pictures it needs, the notification of the session. */
private fun follow(before: Model, after: Model, cmds: List<Cmd>): Next {
    val pictures = if (after.visible) missingCovers(after) else null
    val model = if (pictures == null) after else after.copy(asked = after.asked + pictures.urls)
    val notice = before.state.session != after.state.session || before.notificationsAllowed != after.notificationsAllowed ||
        after.state.session != null && before.book(after.state.session.bookId) != after.book(after.state.session.bookId)
    return model to buildList {
        if (before.state != after.state) add(Cmd.Save(after.state))
        addAll(cmds)
        if (pictures != null) add(pictures)
        if (notice) addAll(sessionNotice(model))
        if (model.state.books != before.state.books || model.state.goals != before.state.goals ||
            model.state.session?.bookId != before.state.session?.bookId || model.today != before.today || model.covers != before.covers) {
            val widget = widgetContent(model)
            if (widget != widgetContent(before)) add(Cmd.ShowWidget(widget))
        }
    }
}

private fun app(msg: Msg.App, model: Model, env: Env): Next = when (msg) {
    // Pictures that did not come before (no network then) are asked for again.
    is Msg.App.Foreground -> model.copy(visible = true, now = env.now, asked = emptySet(), notificationsAllowed = msg.notificationsAllowed).only()
    Msg.App.Background -> model.copy(visible = false).only()
    Msg.App.Tick -> model.copy(now = env.now).only()
    is Msg.App.CoverReady -> model.copy(covers = model.covers + coverKey(msg.url)).only()
    is Msg.App.CoverMissing ->
        if (model.state.books.none { it.edition.cover == msg.url } && model.state.pile.none { it.book?.edition?.cover == msg.url }) model.only()
        else model.withState {
            copy(
                books = books.map { if (it.edition.cover == msg.url) it.copy(edition = it.edition.copy(cover = null)) else it },
                pile = pile.map { item -> if (item.book?.edition?.cover == msg.url) item.copy(book = item.book.copy(edition = item.book.edition.copy(cover = null))) else item },
            )
        }.only()
    is Msg.App.NotificationsAnswered -> model.copy(notificationsAllowed = msg.allowed).only()
}

private fun nav(msg: Msg.Nav, model: Model, env: Env): Next {
    val still = model.copy(celebrating = null)
    return when (msg) {
        is Msg.Nav.Select -> still.withNav { Nav(msg.tab) }.only()
        is Msg.Nav.Open -> if (exists(msg.page, model)) still.withNav { copy(pages = if (page == msg.page) pages else pages + msg.page, sheet = null) }.only() else model.only()
        Msg.Nav.Back -> when {
            model.nav.sheet != null -> still.withNav { copy(sheet = null) }.only()
            model.nav.pages.isNotEmpty() -> still.withNav { copy(pages = pages.dropLast(1)) }.only()
            else -> still.withNav { copy(tab = Tab.TODAY) }.only()
        }
        is Msg.Nav.Show -> {
            val sheet = msg.sheet
            val session = model.state.session
            when {
                !exists(sheet, model) -> model.only()
                // Logging a book whose session runs takes the session's time along.
                sheet is Sheet.Log && sheet.entry == null && session?.bookId == sheet.book -> stopSession(model.copy(now = env.now))
                sheet is Sheet.Track -> showSeries(model, sheet, env)
                sheet is Sheet.Cover -> model.withNav { copy(sheet = sheet) }.let { shown ->
                    val work = model.book(sheet.book)?.work
                    if (work == null) shown.withNav { copy(sheet = sheet.copy(choices = emptyList())) }.only() else shown.only(Cmd.FindCovers(work))
                }
                else -> model.withNav { copy(sheet = sheet) }.only()
            }
        }
        Msg.Nav.CloseSheet -> model.withNav { copy(sheet = null) }.only()
        // After the process ended: what was open comes back, as far as it still exists.
        is Msg.Nav.Restore -> model.copy(
            nav = msg.nav.standing(model),
            lenses = msg.lenses,
        ).only()
        is Msg.Nav.ShowLibrary -> model.copy(lenses = model.lenses.copy(library = msg.view), nav = if (model.nav.tab == Tab.LIBRARY) model.nav else Nav(Tab.LIBRARY)).only()
        is Msg.Nav.ShowJournal -> model.copy(lenses = model.lenses.copy(journalNotes = msg.notes, journalQuery = msg.query, journalKind = msg.kind)).only()
        is Msg.Nav.ShowYear -> model.copy(lenses = model.lenses.copy(year = msg.year ?: 0)).only()
    }
}

private fun exists(page: Page, model: Model): Boolean = when (page) {
    is Page.Series -> model.state.books.any { it.volume?.group == page.group }
    is Page.BookPage -> model.book(page.id) != null
    is Page.Edit -> page.id == null || model.book(page.id) != null
    Page.SessionPage -> model.state.session != null
    Page.Add, Page.Pile, Page.Settings, Page.Cards, Page.Medals, Page.DailyReview -> true
}

private fun exists(sheet: Sheet, model: Model): Boolean = when (sheet) {
    is Sheet.Log -> model.book(sheet.book)?.let { book -> sheet.entry == null || book.readings.any { one -> one.entries.any { it.id == sheet.entry } } } == true
    is Sheet.Finish -> model.book(sheet.book)?.readings?.lastOrNull()?.outcome == null && model.book(sheet.book)?.readings?.isNotEmpty() == true
    is Sheet.EditReading -> model.book(sheet.book)?.readings?.any { it.id == sheet.reading } == true
    is Sheet.WriteNote -> if (sheet.book == null) model.state.books.isNotEmpty() else model.book(sheet.book)?.let { book -> sheet.note == null || book.notes.any { it.id == sheet.note } } == true
    is Sheet.Collections -> model.book(sheet.book) != null
    is Sheet.Cover -> model.book(sheet.book) != null
    is Sheet.Track -> sheet.seed.id.isEmpty() || model.book(sheet.seed.id) != null
    is Sheet.Isbn, is Sheet.Preview -> true
}

private fun settings(msg: Msg.Settings, model: Model): Next = when (msg) {
    is Msg.Settings.SetAccent -> model.withState { copy(settings = settings.copy(accent = msg.accent)) }
    is Msg.Settings.SetHaptics -> model.withState { copy(settings = settings.copy(haptics = msg.on)) }
    is Msg.Settings.SetGoals -> model.withState {
        copy(goals = msg.goals.copy(
            daily = msg.goals.daily?.coerceIn(1, MAX_DAILY_GOAL),
            yearly = msg.goals.yearly?.coerceIn(1, MAX_YEARLY_GOAL),
        ))
    }
    is Msg.Settings.SetCards -> model.withState { copy(today = msg.cards.distinctBy { it.kind }) }
}.only()
