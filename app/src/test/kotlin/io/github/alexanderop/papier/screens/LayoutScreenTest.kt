package io.github.alexanderop.papier.screens

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.dp
import io.github.alexanderop.papier.app.elm.Sheet
import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.Page
import io.github.alexanderop.papier.app.elm.Tab
import io.github.alexanderop.papier.app.runtime.Papier
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every page on a small phone, with large text and on a tablet: nothing crashes, runs off the side or has no name. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LayoutScreenTest {
    @get:Rule val app = AppRule("reader")
    private val screen get() = app.screen

    private fun walk() {
        val problems = mutableListOf<String>()
        val stops = Tab.entries.map { Msg.Nav.Select(it) } +
            listOf(Page.BookPage("hail"), Page.BookPage("piranesi"), Page.Add, Page.Pile, Page.Edit("hail"), Page.Settings, Page.Cards, Page.Medals, Page.DailyReview).map { Msg.Nav.Open(it) } +
            listOf(Msg.Session.Start("hail"), Msg.Nav.ShowJournal(false),
                Msg.Nav.Show(Sheet.Track(Book("", "Homunculus 1"))), Msg.Books.Track("Homunculus", 1, 10, 4))
        for (stop in stops) {
            screen.runOnUiThread { Papier.dispatch(stop) }
            screen.waitForIdle()
            val width = screen.activity.window.decorView.width
            for (node in screen.onAllNodes(SemanticsMatcher("can be tapped") { SemanticsActions.OnClick in it.config }).fetchSemanticsNodes()) {
                val name = (node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + listOfNotNull(node.config.getOrNull(SemanticsProperties.EditableText)?.text)).joinToString(" ")
                val bounds = node.boundsInRoot
                if (name.isBlank() && SemanticsProperties.EditableText !in node.config) problems += "$stop: a control without a name at $bounds"
                // Compose widens the touch of a small control: what counts is what takes the finger.
                if (node.touchBoundsInRoot.height < with(screen.density) { 47.dp.toPx() } && bounds.height > 0) problems += "$stop: '$name' is ${node.touchBoundsInRoot.height} px high"
                if (bounds.width > 0 && bounds.right > width + 1) problems += "$stop: '$name' runs off the side"
            }
        }
        assertEquals(problems.joinToString("\n"), 0, problems.size)
    }

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun `a small phone`() = walk()
    @Test @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f) fun `the largest text`() = walk()
    @Test @Config(qualifiers = "w411dp-h914dp-420dpi", fontScale = 1.3f) fun `larger text`() = walk()
    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi") fun `a tablet`() = walk()
}
