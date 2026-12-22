package io.github.alexanderop.papier.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import io.github.alexanderop.papier.app.elm.asSeed
import io.github.alexanderop.papier.feature.find.LookupAnswer
import io.github.alexanderop.papier.feature.find.dnbAnswer
import io.github.alexanderop.papier.answer
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.Page
import io.github.alexanderop.papier.app.elm.Sheet
import io.github.alexanderop.papier.app.elm.Tab
import io.github.alexanderop.papier.app.runtime.Papier
import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.feature.stats.statsOf
import io.github.alexanderop.papier.feature.stats.ui.recapPicture
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

/**
 * Draws the main screens into the folder `PAPIER_PICTURES` names, for the README and to look at a change. Pictures in
 * its `covers/` (named by `coverKey`) are used as covers. Skipped in a normal run.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
class PicturesTest {
    @get:Rule val app = AppRule("reader")
    private val screen get() = app.screen
    private val folder = System.getenv("PAPIER_PICTURES")?.let(::File)

    private fun save(name: String, bitmap: Bitmap) = File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun shot(name: String, vararg msgs: Msg) {
        screen.runOnUiThread { msgs.forEach(Papier.dispatch) }
        screen.waitForIdle()
        Thread.sleep(400) // Covers are read off the main thread.
        screen.later(2)
        val page = screen.onAllNodes(isRoot()).onLast().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
        // A sheet is a window of its own.
        ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.draw(Canvas(page))
        save(name, page)
    }

    @Test fun `draw the screens`() {
        assumeTrue("PAPIER_PICTURES is not set", folder != null)
        File(folder, "covers").takeIf { it.isDirectory }?.let { covers ->
            covers.copyRecursively(File(app.files, "covers"), overwrite = true)
            // The first picture on this thread: Robolectric cannot load its image decoder on a background one.
            covers.listFiles()?.firstOrNull()?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
            screen.runOnUiThread { for (book in Papier.model.state.books) book.edition.cover?.let { Papier.dispatch(Msg.App.CoverReady(it)) } }
        }
        shot("today")
        shot("library", Msg.Nav.Select(Tab.LIBRARY))
        shot("journal", Msg.Nav.Select(Tab.JOURNAL))
        shot("log", Msg.Nav.ShowJournal(false))
        shot("stats", Msg.Nav.Select(Tab.STATS))
        shot("book", Msg.Nav.Open(Page.BookPage("hail")))
        shot("add", Msg.Nav.Open(Page.Add))
        shot("settings", Msg.Nav.Open(Page.Settings))
        shot("session", Msg.Session.Start("hail"))
        shot("sheet-log", Msg.Session.Discard, Msg.Nav.Show(Sheet.Log("hail")))
        shot("sheet-finish", Msg.Nav.Show(Sheet.Finish("hail")))
        shot("sheet-quote", Msg.Nav.Show(Sheet.WriteNote("hail", kind = NoteKind.QUOTE)))
        save("recap", recapPicture(RuntimeEnvironment.getApplication(), statsOf(Papier.model.state.books, 2026), Papier.model.state.settings.accent))
        val isbn = "9783755501763"
        app.answers("dnb/$isbn", "series/129957730X")
        val seed = (dnbAnswer(200, answer("dnb/$isbn"), isbn) as LookupAnswer.Found).book
        screen.runOnUiThread { Papier.dispatch(Msg.Nav.Show(Sheet.Track(seed.asSeed()))) }
        screen.await("Track 10 volumes")
        repeat(4) { screen.tap("Increase read through volume") }
        shot("series-setup")
        screen.tap("Track 10 volumes")
        screen.runOnUiThread {
            for (book in Papier.model.state.books.filter { it.volume != null }) {
                book.edition.cover?.let { Papier.dispatch(Msg.App.CoverReady(it)) }
            }
        }
        shot("series")
    }
}
