package io.github.alexanderop.papier

import io.github.alexanderop.papier.app.elm.Cmd
import io.github.alexanderop.papier.app.elm.Env
import io.github.alexanderop.papier.app.elm.Feel
import io.github.alexanderop.papier.app.elm.Flags
import io.github.alexanderop.papier.app.elm.Model
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.UiEvent
import io.github.alexanderop.papier.app.elm.init
import io.github.alexanderop.papier.app.elm.update
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.app.state.Loaded
import io.github.alexanderop.papier.app.state.loadState
import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Edition
import io.github.alexanderop.papier.core.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/*
 * A small driver for `update`, shared by the tests: a Step is the model after a Msg and the Cmds that Msg asked for.
 * Every test goes through `update` alone, like the app does.
 */

val BERLIN: ZoneId = ZoneId.of("Europe/Berlin")

/** Wednesday, 25 November 2026, 10:00 in Berlin: the day `fixtures/reader.json` is written for. */
val NOW: Long = ZonedDateTime.of(2026, 11, 25, 10, 0, 0, 0, BERLIN).toInstant().toEpochMilli()
const val TODAY = "2026-11-25"
const val YESTERDAY = "2026-11-24"

data class Step(val model: Model, val cmds: List<Cmd> = emptyList(), private val ids: Int = 0) {
    val state: AppState get() = model.state
    val uiEvents: List<UiEvent> get() = cmds.filterIsInstance<Cmd.Ui>().map { it.event }
    val feels: List<Feel> get() = uiEvents.filterIsInstance<UiEvent.Haptic>().map { it.feel }
    val snackbar: UiEvent.Snackbar? get() = uiEvents.filterIsInstance<UiEvent.Snackbar>().lastOrNull()

    fun book(id: String): Book = state.books.first { it.id == id }

    fun send(msg: Msg, now: Long = maxOf(NOW, model.now)): Step {
        var used = ids
        val (next, cmds) = update(msg, model, Env(now, BERLIN) { "id${++used}" })
        return Step(next, cmds, used)
    }

    /** Takes the Undo (or other action) the last snackbar offers. */
    fun act(): Step = send(requireNotNull(snackbar?.onAction) { "no action in $uiEvents" })
}

fun stepOf(state: AppState = AppState()): Step = Step(init(Flags(state, emptySet(), NOW, BERLIN, notificationsAllowed = true)).first).send(Msg.App.Foreground(true))

fun fixture(name: String = "reader"): AppState = (loadState(File("../fixtures/$name.json").readText()) as Loaded.Ok).state

fun aBook(id: String = "b", length: Int? = 300, title: String = "Dune", author: String = "Frank Herbert") =
    Book(id, title, listOf(author), Edition(length = length), added = NOW)

fun entry(id: String, day: String, position: Int, seconds: Int = 0) = Entry(id, day, NOW, position, seconds)

/** A recorded answer of a catalogue (`search/dune`). */
fun answer(name: String): String = File("src/test/resources/catalog/$name").readText()

/** Nothing changed and nothing is asked for. */
fun assertIgnored(before: Step, msg: Msg) {
    val after = before.send(msg)
    assertEquals(before.model, after.model)
    assertTrue("expected no Cmds for $msg, got ${after.cmds}", after.cmds.isEmpty())
}

/** The shortest part of [trail] that still fails, in its order: what a property test reports. */
fun <T> shrink(trail: List<T>, fails: (List<T>) -> Boolean): List<T> {
    var current = trail
    var size = maxOf(1, current.size / 2)
    while (true) {
        var removed = false
        var at = 0
        while (at < current.size) {
            val candidate = current.subList(0, at) + current.subList(minOf(at + size, current.size), current.size)
            if (candidate.isNotEmpty() && fails(candidate)) {
                current = candidate
                removed = true
            } else at += size
        }
        if (size == 1 && !removed) return current
        size = maxOf(1, size / 2)
    }
}
