package io.github.alexanderop.papier

import android.app.Application
import android.os.Looper
import io.github.alexanderop.papier.app.runtime.Backups
import io.github.alexanderop.papier.app.runtime.LocalFiles
import io.github.alexanderop.papier.app.runtime.Persistence
import io.github.alexanderop.papier.app.runtime.StateReadFailure
import io.github.alexanderop.papier.app.runtime.StorageStatus
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.app.state.Loaded
import io.github.alexanderop.papier.app.state.encodeState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class StorageTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun `an unreadable library is never taken for a first launch`() {
        val files = LocalFiles(folder.root)
        assertNull(files.state())
        val file = folder.newFile("papier.json").apply { writeText("{") }
        assertThrows(StateReadFailure::class.java) { files.state() }
        assertEquals("{", file.readText())
    }

    @Test fun `a failed write keeps the old file and can be tried again`() {
        val app = RuntimeEnvironment.getApplication()
        val writer = Persistence(app)
        fun finish() { writer.drain(); shadowOf(Looper.getMainLooper()).idle() }
        writer.save(AppState())
        finish()
        val blocker = app.filesDir.resolve("papier.json.tmp").also { check(it.mkdir()) }
        writer.save(fixture())
        finish()
        assertEquals(StorageStatus.WRITE_FAILED, writer.status)
        assertEquals(AppState(), LocalFiles(app.filesDir).state())
        check(blocker.delete())
        writer.retry()
        finish()
        assertEquals(StorageStatus.SAVED, writer.status)
        assertEquals(fixture(), LocalFiles(app.filesDir).state())
        writer.close()
    }

    @Test fun `a backup brings the reader's photos to the new phone`() {
        val old = folder.newFolder().apply { resolve("photo-p1").writeText("picture"); resolve("covers-openlibrary-org-b-id-7-L-jpg").writeText("catalogue") }
        val state = AppState(books = listOf(aBook().let { it.copy(edition = it.edition.copy(cover = "photo:p1")) }))
        val zip = ByteArrayOutputStream().also { Backups.write(state, old, it) }.toByteArray()
        val new = folder.newFolder()
        assertEquals(Loaded.Ok(state), Backups.read(zip.inputStream(), new))
        assertEquals("only what cannot be fetched again", listOf("photo-p1"), new.list()!!.toList())
        assertEquals("picture", new.resolve("photo-p1").readText())
    }

    @Test fun `a bare library file is a backup too, and nonsense is none`() {
        val covers = folder.newFolder()
        assertEquals(Loaded.Ok(fixture()), Backups.read(encodeState(fixture()).byteInputStream(), covers))
        assertEquals(Loaded.NotPapier, Backups.read("hello".byteInputStream(), covers))
        assertEquals(Loaded.NotPapier, Backups.read(ByteArray(0).inputStream(), covers))
        assertNull(Backups.bounded(ByteArray(11).inputStream(), 10))
        assertEquals(10, Backups.bounded(ByteArray(10).inputStream(), 10)?.size)
    }

    @Test fun `a photo in a zip cannot leave its folder`() {
        val out = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            for ((name, text) in listOf("papier.json" to encodeState(AppState(books = listOf(aBook().let { it.copy(edition = it.edition.copy(cover = "photo:../../evil")) }))), "covers/../../evil" to "x")) { zip.putNextEntry(java.util.zip.ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }
        }
        val covers = folder.newFolder("deep", "covers")
        Backups.read(out.toByteArray().inputStream(), covers)
        assertTrue(covers.list()!!.isEmpty())
        assertFalse(folder.root.resolve("evil").exists())
    }
}
