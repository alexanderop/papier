package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Entry
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.MAX_LENGTH
import io.github.alexanderop.papier.core.MAX_SECONDS
import io.github.alexanderop.papier.core.MAX_TEXT
import io.github.alexanderop.papier.core.Outcome
import io.github.alexanderop.papier.core.Reading
import io.github.alexanderop.papier.core.clean
import io.github.alexanderop.papier.core.current
import io.github.alexanderop.papier.core.dayOf
import io.github.alexanderop.papier.core.parseDay
import io.github.alexanderop.papier.feature.reading.Session
import io.github.alexanderop.papier.feature.reading.dailyProgress
import io.github.alexanderop.papier.feature.reading.elapsed
import io.github.alexanderop.papier.feature.reading.position
import io.github.alexanderop.papier.feature.reading.progressText

/** [book] with an open reading: the paused one goes on, otherwise a new one starts on [day]. */
private fun opened(book: Book, day: String, env: Env): Book {
    val open = book.current ?: return book.copy(readings = book.readings + Reading(env.newId(), started = day))
    return if (open.paused) book.withCurrent { it.copy(paused = false) } else book
}

private fun Book.withCurrent(change: (Reading) -> Reading): Book =
    copy(readings = readings.mapIndexed { index, one -> if (index == readings.lastIndex && one.outcome == null) change(one) else one })

/** A day the reader picked: a real one, not in the future. */
private fun pastDay(day: String?, today: String): String? = day?.takeIf { parseDay(it) != null && it <= today }

private fun rated(rating: Int?): Int? = rating?.takeIf { it in 1..10 }

internal fun reading(msg: Msg.Reading, model: Model, env: Env): Next {
    val today = dayOf(env.now, env.zone)
    return when (msg) {
        is Msg.Reading.Start -> {
            val book = model.book(msg.book) ?: return model.only()
            val next = opened(book, today, env)
            if (next == book) model.only() else model.withBook(book.id) { next }.only(feel(Feel.SUCCESS))
        }
        is Msg.Reading.Log -> log(msg, model, env, today)
        is Msg.Reading.DeleteEntry -> {
            val (next, cmds) = model.changed(msg.book, "Deleted the entry") { book ->
                book.copy(readings = book.readings.map { one -> if (one.entries.any { it.id == msg.entry }) one.copy(entries = one.entries.filterNot { it.id == msg.entry }) else one })
            }
            next.withNav { copy(sheet = if ((sheet as? Sheet.Log)?.entry == msg.entry) null else sheet) } to cmds
        }
        is Msg.Reading.Pause -> model.changed(msg.book, if (msg.paused) "Paused" else "Reading again") { book -> book.withCurrent { it.copy(paused = msg.paused) } }
        is Msg.Reading.Finish -> finish(msg, model, env, today)
        is Msg.Reading.Abandon -> {
            if (model.book(msg.book)?.current == null) return model.only()
            model.changed(msg.book, "Moved to Did not finish") { book ->
                book.withCurrent { it.copy(outcome = Outcome.ABANDONED, ended = today, paused = false, length = book.edition.length) }
            }
        }
        is Msg.Reading.Edit -> {
            val book = model.book(msg.book) ?: return model.only()
            model.withBook(book.id) {
                it.copy(readings = it.readings.map { one ->
                    if (one.id != msg.reading) return@map one
                    val ended = if (one.outcome == null) null else pastDay(msg.ended, today)
                    val started = pastDay(msg.started, today)
                    one.copy(started = if (started != null && ended != null) minOf(started, ended) else started, ended = ended, rating = rated(msg.rating), review = clean(msg.review, MAX_TEXT))
                })
            }.withNav { copy(sheet = null) }.only()
        }
        is Msg.Reading.Delete -> {
            val (next, cmds) = model.changed(msg.book, "Deleted this reading") { book -> book.copy(readings = book.readings.filterNot { it.id == msg.reading }) }
            next.withNav { copy(sheet = null) } to cmds
        }
    }
}

private fun log(msg: Msg.Reading.Log, model: Model, env: Env, today: String): Next {
    val before = model.book(msg.book) ?: return model.only()
    val day = pastDay(msg.day, today) ?: return model.only()
    val seconds = msg.seconds.coerceIn(0, MAX_SECONDS)
    if (msg.entry != null) {
        // A correction stays with its reading, also one that ended long ago.
        val at = before.readings.firstOrNull { one -> one.entries.any { it.id == msg.entry } } ?: return model.only()
        val position = msg.position.coerceIn(0, at.length ?: before.edition.length ?: MAX_LENGTH)
        return model.withBook(before.id) { book ->
            book.copy(readings = book.readings.map { one ->
                if (one.id != at.id) one
                else one.copy(entries = one.entries.map { if (it.id == msg.entry) it.copy(day = day, position = position, seconds = seconds) else it }, started = one.started?.let { minOf(it, day) })
            })
        }.withNav { copy(sheet = null) }.only()
    }
    val edition = before.edition
    val book = msg.totalPages?.let { total ->
        if (edition.format == Format.AUDIO || (edition.length != null && !edition.rough)) return model.only()
        if (total !in 1..MAX_LENGTH || total < msg.position) return model.only()
        before.copy(edition = edition.copy(length = total, rough = false))
    } ?: before
    val position = msg.position.coerceIn(0, book.edition.length ?: MAX_LENGTH)
    val after = opened(book, day, env).withCurrent { one ->
        one.copy(entries = one.entries + Entry(env.newId(), day, env.now, position, seconds), started = minOf(one.started ?: day, day))
    }
    // The sheet that opened from a stopped session has used up its time.
    val fromSession = (model.nav.sheet as? Sheet.Log)?.let { it.book == before.id && it.entry == null } == true && model.state.session?.bookId == before.id
    val goalBefore = dailyProgress(model.state.goals, model.copy(today = today).readToday)
    val logged = model.withBook(before.id) { after }.withState { if (fromSession) copy(session = null) else this }
        .let { next -> if (fromSession) next.withNav { copy(pages = pages.filterNot { it == Page.SessionPage }) } else next }
    val goalAfter = dailyProgress(logged.state.goals, logged.copy(today = today).readToday)
    val reached = goalAfter?.met == true && goalBefore?.met != true
    val done = position(after.current ?: return model.only()) == after.edition.length
    if (done) return logged.withNav { copy(sheet = Sheet.Finish(before.id)) }.only(feel(Feel.SUCCESS))
    val text = (if (reached) "Daily goal reached · " else "") + progressText(after).orEmpty()
    return logged.withNav { copy(sheet = null) }.only(feel(if (reached) Feel.SUCCESS else Feel.TAP), say(text, "Undo", Msg.Books.Revert(before, after)))
}

private fun finish(msg: Msg.Reading.Finish, model: Model, env: Env, today: String): Next {
    val before = model.book(msg.book) ?: return model.only()
    val open = before.current ?: return model.only()
    val day = pastDay(msg.day, today) ?: return model.only()
    val length = before.edition.length
    // Somebody who logs as they go has read the last pages too. Without entries the completion date supplies the daily total in readingDays.
    val last = if (length != null && open.entries.isNotEmpty() && position(open) < length) listOf(Entry(env.newId(), day, env.now, length)) else emptyList()
    val after = before.withCurrent {
        it.copy(
            outcome = Outcome.FINISHED, ended = day, paused = false, length = length, rating = rated(msg.rating), review = clean(msg.review, MAX_TEXT),
            started = it.started?.let { from -> minOf(from, day) }, entries = it.entries + last,
        )
    }
    return model.withBook(before.id) { after }
        .withNav { copy(pages = pages.filterNot { it == Page.SessionPage }.let { if (it.lastOrNull() == Page.BookPage(before.id)) it else it + Page.BookPage(before.id) }, sheet = null) }
        .copy(celebrating = before.id)
        .only(feel(Feel.DONE), say("Finished “${short(before.title)}”", "Undo", Msg.Books.Revert(before, after)))
}

internal fun session(msg: Msg.Session, model: Model, env: Env): Next {
    val running = model.state.session
    return when (msg) {
        is Msg.Session.Start -> {
            val book = model.book(msg.book) ?: return model.only()
            when {
                running?.bookId == book.id -> model.withNav { copy(pages = if (page == Page.SessionPage) pages else pages + Page.SessionPage, sheet = null) }.only()
                running != null -> model.only(say("A session of “${short(model.book(running.bookId)?.title.orEmpty())}” is open", "Show", Msg.Nav.Open(Page.SessionPage)))
                else -> model.withBook(book.id) { opened(it, dayOf(env.now, env.zone), env) }
                    .withState { copy(session = Session(book.id, env.now)) }
                    .withNav { copy(pages = pages + Page.SessionPage, sheet = null) }
                    .let { if (model.notificationsAllowed) it.only(feel(Feel.TAP)) else it.only(feel(Feel.TAP), Cmd.Ui(UiEvent.AskNotifications)) }
            }
        }
        Msg.Session.Pause -> if (running?.since == null) model.only() else model.withState { copy(session = held(running, env.now)) }.only(feel(Feel.TAP))
        Msg.Session.Resume -> if (running == null || running.since != null) model.only() else model.withState { copy(session = running.copy(since = env.now)) }.only(feel(Feel.TAP))
        Msg.Session.Stop -> stopSession(model.copy(now = env.now))
        Msg.Session.Discard ->
            if (running == null) model.only()
            else model.withState { copy(session = null) }.withNav { copy(pages = pages.filterNot { it == Page.SessionPage }, sheet = null) }.only()
    }
}

private fun held(session: Session, now: Long) = session.copy(since = null, before = session.before + (session.since?.let { maxOf(0, now - it) } ?: 0))

internal fun stopSession(model: Model): Next {
    val session = model.state.session ?: return model.only()
    return model.withState { copy(session = held(session, model.now)) }
        .withNav { copy(sheet = Sheet.Log(session.bookId, seconds = elapsed(session, model.now).toInt())) }.only(feel(Feel.TAP))
}
