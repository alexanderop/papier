package io.github.alexanderop.papier

import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.app.state.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.feature.find.*
import io.github.alexanderop.papier.feature.home.*
import io.github.alexanderop.papier.feature.journal.ReviewChoice
import io.github.alexanderop.papier.feature.journal.dailyReview
import io.github.alexanderop.papier.feature.library.*
import io.github.alexanderop.papier.feature.reading.*
import io.github.alexanderop.papier.feature.transfer.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/**
 * Random walks through the app: thousands of Msgs, sensible ones and stale ones, and after each the rules of
 * [assertRules] and of the program. A failing walk is cut down to the few steps that matter.
 */
class WalkTest {
    private data class Sent(val msg: Msg, val now: Long)

    private val isbns = listOf("9780441172719", "9780735211292", "9783446276239", "not an isbn", "4006381333931")
    private val reached = mutableMapOf<String, Int>()

    private fun Random.msg(step: Step): Msg {
        val model = step.model
        fun <T> any(list: List<T>, other: T): T = if (list.isEmpty() || nextInt(12) == 0) other else list.random(this)
        val book = any(model.state.books, aBook("gone"))
        val id = book.id
        val reading = any(book.readings, Reading("gone"))
        val entry = any(book.readings.flatMap { it.entries }, entry("gone", TODAY, 1)).id
        val note = any(book.notes.map { it.id }, "gone")
        val day = listOf(TODAY, model.today, YESTERDAY, plusDays(model.today, -nextLong(400)), plusDays(model.today, 1), "nonsense").random(this)
        val page = listOf(0, nextInt(400), nextInt(400), book.edition.length ?: 9, -3, Int.MAX_VALUE).random(this)
        val isbn = isbns.random(this)
        val candidate = Candidate("Book ${nextInt(9)}", listOf("Author ${nextInt(3)}"), Edition(isbn = isbn13(isbn).takeIf { nextBoolean() }, length = nextInt(1, 900).takeIf { nextBoolean() }, rough = nextBoolean(), cover = coverById(nextInt(1, 5))), work = "/works/OL${nextInt(3)}W", kind = listOf(null, *BookKind.entries.toTypedArray()).random(this))
        val shelf = Shelf.entries.random(this)
        val text = listOf("", "  ", "Words", "x".repeat(50)).random(this)
        val snack = step.snackbar?.onAction
        if (snack != null && nextInt(4) == 0) return snack
        return when (nextInt(67)) {
            66 -> {
                val current = dailyReview(model.state.books, model.today).remaining.firstOrNull()
                Msg.Notes.Review(current?.book?.id ?: id, current?.note?.id ?: note, model.today, ReviewChoice.entries.random(this))
            }
            62 -> Msg.Books.Ownership(id)
            63 -> Msg.Books.Ungroup(book.volume?.group ?: "missing")
            64 -> Msg.Find.SeriesFound(model.seriesRequest ?: "stale", emptyList())
            65 -> if (model.nav.sheet is Sheet.Track) Msg.Books.Track("Book", 1, 3, 2) else Msg.Nav.Show(Sheet.Track(book))
            0 -> Msg.App.Foreground(nextBoolean()); 1 -> Msg.App.Background; 2 -> Msg.App.Tick
            3 -> Msg.App.CoverReady(coverById(nextInt(1, 5))); 4 -> Msg.App.CoverMissing(coverById(nextInt(1, 5))); 5 -> Msg.App.NotificationsAnswered(nextBoolean())
            6 -> Msg.Nav.Select(Tab.entries.random(this))
            7 -> Msg.Nav.Open(listOf(Page.BookPage(id), Page.Add, Page.Pile, Page.Edit(id), Page.Edit(null), Page.SessionPage, Page.Settings, Page.Cards, Page.Medals, Page.DailyReview).random(this))
            8 -> Msg.Nav.Back
            9, 10 -> Msg.Nav.Show(listOf(Sheet.Log(id), Sheet.Log(id, entry), Sheet.Finish(id), Sheet.EditReading(id, reading.id), Sheet.WriteNote(id), Sheet.WriteNote(null), Sheet.WriteNote(id, note), Sheet.Isbn(), Sheet.Preview(candidate), Sheet.Collections(id), Sheet.Cover(id)).random(this))
            11 -> Msg.Nav.CloseSheet
            12 -> Msg.Nav.Restore(Nav(Tab.LIBRARY, listOf(Page.BookPage(id)), Sheet.Log(id)), Lenses())
            13 -> Msg.Nav.ShowLibrary(LibraryView(text, shelf, "id${nextInt(50)}", Sort.entries.random(this), kind = listOf(null, *BookKind.entries.toTypedArray()).random(this), format = listOf(null, *Format.entries.toTypedArray()).random(this), subject = text.takeIf { nextBoolean() })); 14 -> Msg.Nav.ShowJournal(nextBoolean(), text); 15 -> Msg.Nav.ShowYear(listOf(null, 2026).random(this))
            16, 17, 18, 19 -> Msg.Books.Add(candidate, listOf(Shelf.WANT, Shelf.READING, Shelf.FINISHED).random(this))
            20 -> Msg.Books.Save(listOf(null, id).random(this), BookDraft(text, text, Edition(length = nextInt(-5, 99_999)), if (nextBoolean()) isbn else "", kind = listOf(null, *BookKind.entries.toTypedArray()).random(this), applyKindToSeries = nextBoolean()))
            21 -> Msg.Books.Delete(id); 22 -> Msg.Books.PutBack(book, nextInt(-1, 9)); 23 -> Msg.Books.Revert(book.copy(title = "Old"), book)
            24 -> Msg.Books.PickCover(id, listOf(null, coverById(3)).random(this)); 25 -> Msg.Books.CoversFound(book.work.orEmpty(), listOf(coverById(9)))
            26 -> Msg.Books.ToggleCollection(id, any(model.state.collections.map { it.id }, "gone")); 27 -> Msg.Books.AddCollection(id, text + nextInt(4)); 28 -> Msg.Books.DeleteCollection(any(model.state.collections.map { it.id }, "gone"))
            29 -> Msg.Books.PutBackCollection(Collection("id${nextInt(50)}", "Old ${nextInt()}"), nextInt(-1, 5), listOf(id))
            30 -> Msg.Reading.Start(id); 31, 32, 33 -> Msg.Reading.Log(id, page, day, nextInt(-5, 200_000)); 34 -> Msg.Reading.Log(id, page, day, 60, entry)
            35 -> Msg.Reading.DeleteEntry(id, entry); 36 -> Msg.Reading.Pause(id, nextBoolean()); 37 -> Msg.Reading.Finish(id, day, nextInt(-1, 14), text); 38 -> Msg.Reading.Abandon(id)
            39 -> Msg.Reading.Edit(id, reading.id, listOf(null, day).random(this), listOf(null, YESTERDAY, day).random(this), nextInt(0, 12), text); 40 -> Msg.Reading.Delete(id, reading.id)
            41, 42 -> Msg.Session.Start(id); 43 -> Msg.Session.Pause; 44 -> Msg.Session.Resume; 45 -> Msg.Session.Stop; 46 -> Msg.Session.Discard
            47 -> Msg.Notes.Save(id, listOf(null, note).random(this), NoteKind.entries.random(this), text, page); 48 -> Msg.Notes.Delete(id, note)
            49 -> listOf(Msg.Find.Type(text), Msg.Find.Submit, Msg.Find.Searched((model.search.results as? Results.Searching)?.request ?: "old", listOf(SearchAnswer.Found(listOf(candidate)), SearchAnswer.Offline, SearchAnswer.Failed).random(this))).random(this)
            50 -> Msg.Find.Choose(candidate); 51 -> Msg.Find.Detailed(null, "/works/OL${nextInt(3)}W", Details(nextInt(1, 900), "About"))
            52 -> Msg.Find.LookUp(isbn); 53 -> Msg.Find.Looked(any(model.state.pile.map { it.isbn }, isbn), listOf(LookupAnswer.Found(candidate), LookupAnswer.Unknown, LookupAnswer.Offline, LookupAnswer.Failed).random(this))
            54 -> Msg.Find.Scan(ScanMode.entries.random(this)); 55 -> listOf(Msg.Find.Scanned(isbn), Msg.Find.ScanNext).random(this); 56 -> Msg.Find.ScanFailed(ScanFailure.entries.random(this))
            57 -> listOf(Msg.Find.Capture(CaptureFor.Cover(id, "")), Msg.Find.TextRead(listOf(CaptureFor.Find, CaptureFor.Quote).random(this), listOf(PhotoLine(text, 30, 0))), Msg.Find.PhotoSaved(id, "p${nextInt(3)}"), Msg.Find.CaptureFailed).random(this)
            58 -> listOf(Msg.Pile.Remove(isbn), Msg.Pile.Retry, Msg.Pile.AddAll(shelf), Msg.Pile.Clear).random(this)
            59 -> listOf(Msg.Settings.SetAccent(Accent.entries.random(this)), Msg.Settings.SetHaptics(nextBoolean()), Msg.Settings.SetGoals(Goals(GoalUnit.entries.random(this), listOf(null, nextInt(-3, 9_999)).random(this), listOf(null, nextInt(-3, 9_999)).random(this))), Msg.Settings.SetCards(List(4) { TodayCard(CardKind.entries.random(this), CardSize.entries.random(this)) })).random(this)
            60 -> listOf(Msg.Data.Export("x"), Msg.Data.Exported(nextBoolean()), Msg.Data.ReadBackup("x"), Msg.Data.BackupRead(listOf(Loaded.NotPapier, Loaded.Broken("x"), Loaded.TooNew(9)).random(this)), Msg.Data.Restore(nextBoolean()), Msg.Data.PutBackState(AppState(), AppState()), Msg.Data.ReadGoodreads("x"), Msg.Data.ShareRecap(null, nextBoolean()), Msg.Data.ShareFailed).random(this)
            else -> if (nextInt(8) == 0) Msg.Data.BackupRead(Loaded.Ok(fixture())) else Msg.Data.GoodreadsRead(listOf(ImportAnswer.NotGoodreads, ImportAnswer.Read(listOf(Imported(aBook("g${nextLong()}", title = "G${nextInt(9)}"), listOf("Shelf ${nextInt(3)}"))))).random(this))
        }
    }

    private fun check(before: Step, sent: Sent): Step {
        val after = before.send(sent.msg, sent.now)
        assertEquals("update gives the same answer twice", after.model to after.cmds, before.send(sent.msg, sent.now).let { it.model to it.cmds })
        assertRules(after.state)
        assertEquals("saved exactly when it changed", before.state != after.state, after.cmds.any { it == Cmd.Save(after.state) })
        assertEquals("a saved state reads back the same", Loaded.Ok(after.state), loadState(encodeState(after.state)))
        assertTrue("an open sheet is about something that exists", before.send(Msg.Nav.Restore(after.model.nav, after.model.lenses)).let { true } && after.send(Msg.Nav.Restore(after.model.nav, after.model.lenses)).model.nav == after.model.nav)
        if (after.state.session != before.state.session && after.model.notificationsAllowed) assertTrue("the notification follows the session", after.cmds.any { it is Cmd.ShowSession || it == Cmd.HideSession })
        return after
    }

    private fun fails(trail: List<Sent>): Boolean = runCatching { trail.fold(stepOf(), ::check) }.isFailure

    @Test fun `no order of taps breaks a rule`() {
        val kinds = mutableSetOf<Class<*>>()
        for (seed in 1..60) {
            val random = Random(seed)
            val trail = mutableListOf<Sent>()
            var step = stepOf()
            var now = NOW
            repeat(400) {
                now += random.nextLong(0, if (random.nextInt(40) == 0) 90_000_000 else 60_000)
                val sent = Sent(random.msg(step), now)
                trail += sent
                kinds += sent.msg.javaClass
                val next = runCatching { check(step, sent) }.getOrElse { error ->
                    val short = shrink(trail, ::fails)
                    throw AssertionError("seed $seed: ${error.message}\n" + short.joinToString("\n") { "  ${it.msg}" }, error)
                }
                fun reach(what: String, holds: Boolean) { if (holds) reached.merge(what, 1, Int::plus) }
                reach("finished", next.state.books.any { it.shelf == Shelf.FINISHED } && step.state.books.none { it.shelf == Shelf.FINISHED })
                reach("sessions", next.state.session != null && step.state.session == null)
                reach("piled", next.state.pile.size > step.state.pile.size)
                reach("undone", sent.msg is Msg.Books.Revert && next.state != step.state)
                reach("reread", next.state.books.any { it.readings.size > 1 } && step.state.books.none { it.readings.size > 1 })
                step = next
            }
        }
        for (what in listOf("finished", "sessions", "piled", "undone", "reread")) assertTrue("the walks hardly ever $what: $reached", (reached[what] ?: 0) >= 20)
        val all = Msg::class.sealedSubclasses.flatMap { it.sealedSubclasses }.map { it.java }.toSet<Class<*>>()
        assertEquals("a kind of Msg no walk sends: add it to msg()", emptySet<Class<*>>(), all - kinds)
    }

    @Test fun `a failing walk is cut down to the steps that matter`() {
        val walk = (1..300).toList()
        assertEquals(listOf(7, 213), shrink(walk) { part -> part.indexOf(7) in 0 until part.indexOf(213) })
        for (culprit in listOf(1, 150, 300)) assertEquals(listOf(culprit), shrink(walk) { culprit in it })
    }
}
