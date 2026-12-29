package io.github.alexanderop.papier.screens

import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.TODAY
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailyReviewScreenTest {
    @get:Rule val app = AppRule("reader")
    private val screen get() = app.screen

    @Test fun `rate a quote from Journal and resume the daily review after restart`() = with(screen) {
        tab("Today")
        tap("Daily Review")
        has("0 of 2 reviewed")
        tap("Again tomorrow")
        has("1 of 2 reviewed")
        back()
        app.restart()
        tab("Journal")
        tap("Daily Review")
        has("1 of 2 reviewed")
        tap("Remembered · 7 days")
        has("All caught up", "2 reviewed today. Come back tomorrow.")
        val notes = persistedState().books.flatMap { it.notes }
        assertEquals(listOf(1, 7), notes.filter { it.kind == NoteKind.QUOTE }.map { it.repetition?.intervalDays }.sortedBy { it })
        assertEquals(2, notes.count { it.repetition?.reviewedOn == TODAY })
        assertEquals(0, notes.count { it.kind == NoteKind.NOTE && it.repetition != null })
    }
}
