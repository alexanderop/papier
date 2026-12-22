package io.github.alexanderop.papier

import android.app.Application
import io.github.alexanderop.papier.feature.find.LookupAnswer
import io.github.alexanderop.papier.feature.find.platform.Catalog
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Replay real ISBN responses through the same catalogue selection as a barcode scan. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class MangaLookupTest {
    @Test fun `German print editions keep the series, volume and local page count`() {
        checkVolumes(
            "ger",
            Volume("9783755501763", "Homunculus 1", 322),
            Volume("9783755501770", "Homunculus 2", 344),
            Volume("9783866071711", "Berserk max Bd. 1", 472),
            Volume("9783551742339", "Attack on Titan 01", 191),
            Volume("9783551737151", "Monster Perfect Edition 1", 418),
            Volume("9783551744401", "ONE PIECE 100", 208),
            Volume("9783770428472", "Chainsaw Man, Vol. 1", 192),
            // The catalogue says "circa 192 Seiten".
            Volume("9783964332806", "Demon slayer 1: Grausamkeit", 192, rough = true),
            Volume("9783865806116", "Death note Bd. 1", 191),
            Volume("9783753905617", "Frieren - nach dem Ende der Reise 1", 188),
        )
    }

    @Test fun `English print editions include volume numbers and omnibus lengths`() {
        checkVolumes(
            "eng",
            Volume("9781685797294", "Homunculus (Omnibus) Vol. 1-2", 672),
            Volume("9798888433546", "Homunculus (Omnibus) Vol. 7-8", 672),
            Volume("9798888434727", "Homunculus (Omnibus) Vol. 9-10", 712),
            Volume("9781974732173", "ONE PIECE 100", 216),
            Volume("9781974709939", "Chainsaw Man, Vol. 1", 192),
            Volume("9781612620244", "Attack On Titan 1", 208),
            Volume("9781421501680", "Death Note, Vol. 1", 200),
            Volume("9781974725762", "Frieren: Beyond Journey’s End 1", 192),
            Volume("9781974700523", "Demon slayer: Kimetsu no yaiba. Volume 1", 192, rough = true),
            Volume("9781506711980", "Berserk Deluxe Volume 1", 696),
        )
    }

    private data class Volume(val isbn: String, val title: String, val pages: Int, val rough: Boolean = false)

    private fun checkVolumes(language: String, vararg volumes: Volume) {
        val app = RuntimeEnvironment.getApplication()
        val catalog = Catalog(app)
        try {
            for (volume in volumes) {
                val isbn = volume.isbn
                File("src/test/resources/catalog/isbn/$isbn").copyTo(File(app.filesDir, "catalog/isbn/$isbn"), overwrite = true)
                for (kind in listOf("edition", "dnb")) {
                    val file = File("src/test/resources/catalog/$kind/$isbn")
                    if (file.exists()) file.copyTo(File(app.filesDir, "catalog/$kind/$isbn"), overwrite = true)
                }
                val result = CompletableFuture<LookupAnswer>()
                catalog.lookUp(isbn) { result.complete(it) }
                val book = (result.get(5, TimeUnit.SECONDS) as LookupAnswer.Found).book
                assertEquals(isbn, volume.title, book.title)
                assertEquals(isbn, book.edition.isbn)
                assertEquals(isbn, language, book.edition.language)
                assertEquals(isbn, volume.pages, book.edition.length)
                assertEquals(isbn, volume.rough, book.edition.rough)
                assertTrue(isbn, book.authors.isNotEmpty())
                assertNotNull(isbn, book.edition.publisher)
                assertNotNull(isbn, book.edition.cover)
                when (isbn) {
                    "9783755501763", "9783551737151" -> assertEquals("https://portal.dnb.de/opac/mvb/cover?isbn=$isbn", book.edition.cover)
                    "9781685797294" -> assertEquals("https://images.penguinrandomhouse.com/cover/700jpg/$isbn", book.edition.cover)
                }
            }
        } finally {
            catalog.close()
        }
    }
}
