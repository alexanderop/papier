package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.coverKey
import io.github.alexanderop.papier.core.dayOf
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.feature.find.Candidate
import io.github.alexanderop.papier.feature.find.PileItem
import io.github.alexanderop.papier.feature.find.PileStatus
import io.github.alexanderop.papier.feature.find.Search
import io.github.alexanderop.papier.feature.library.LibraryView
import kotlinx.serialization.Serializable
import java.time.ZoneId

@Serializable
enum class Tab(val label: String) { TODAY("Today"), LIBRARY("Library"), JOURNAL("Journal"), STATS("Stats") }

/** A page over the tabs. Back takes the top one away. */
@Serializable
sealed interface Page {
    @Serializable data class BookPage(val id: String) : Page
    /** Search, scan or type a book. */
    @Serializable data object Add : Page
    @Serializable data class Series(val group: String) : Page
    @Serializable data object Pile : Page
    /** The form of a book; a null [id] is a new one, with the [isbn] that no catalogue knew. */
    @Serializable data class Edit(val id: String?, val isbn: String = "", val title: String = "") : Page
    @Serializable data object SessionPage : Page
    @Serializable data object Settings : Page
    @Serializable data object Cards : Page
    @Serializable data object Medals : Page
    @Serializable data object DailyReview : Page
}

@Serializable
enum class LookupStatus { TYPING, LOOKING, UNKNOWN, OFFLINE, FAILED }

/** A sheet over the page. What is typed into it stays in the view until it is sent. */
@Serializable
sealed interface Sheet {
    /** Log progress, or correct [entry]. [seconds]: what the stopped session measured. */
    @Serializable data class Log(val book: String, val entry: String? = null, val seconds: Int = 0) : Sheet
    @Serializable data class Finish(val book: String) : Sheet
    /** Dates, rating and review of a reading that ended. */
    @Serializable data class EditReading(val book: String, val reading: String) : Sheet
    /** A quote or a note. Without a [book] the reader picks one of [books]. */
    @Serializable data class WriteNote(val book: String?, val note: String? = null, val kind: NoteKind = NoteKind.QUOTE, val captured: String? = null) : Sheet
    @Serializable data class Isbn(val code: String = "", val status: LookupStatus = LookupStatus.TYPING, val hint: String? = null) : Sheet
    @Serializable data class Track(val seed: Book) : Sheet
    @Serializable data class Preview(val book: Candidate) : Sheet
    @Serializable data class Collections(val book: String) : Sheet
    /** [choices]: null while the other editions' covers load. */
    @Serializable data class Cover(val book: String, val choices: List<String>? = null) : Sheet
}

@Serializable
data class Nav(val tab: Tab = Tab.TODAY, val pages: List<Page> = emptyList(), val sheet: Sheet? = null) {
    val page: Page? get() = pages.lastOrNull()
}

enum class ScanMode { ONE, PILE }

/** The years or all of them, and which half of the Journal: kept here so Back returns to them. */
@Serializable
data class Lenses(
    val library: LibraryView = LibraryView(),
    val journalNotes: Boolean = true,
    val journalQuery: String = "",
    val journalKind: NoteKind? = null,
    /** 0: all years; null: this year. */
    val year: Int? = null,
)

data class Model(
    val state: AppState,
    val now: Long = 0,
    /** The local day of [now]. */
    val today: String = "1970-01-01",
    val zone: ZoneId = ZoneId.of("UTC"),
    val visible: Boolean = false,
    val nav: Nav = Nav(),
    val lenses: Lenses = Lenses(),
    val search: Search = Search(),
    val seriesRequest: String? = null,
    val seriesMatches: List<Book> = emptyList(),
    /** The camera scanner is open, or opens again after the book just read. */
    val scan: ScanMode? = null,
    /** File names of the covers on the phone. A cover that is not in it is drawn from its title. */
    val covers: Set<String> = emptySet(),
    /** Addresses already asked for since the app came to the front. */
    val asked: Set<String> = emptySet(),
    /** A backup that was read and waits for "Replace my library". */
    val restoring: AppState? = null,
    val notificationsAllowed: Boolean = false,
    /** The book just finished, for a moment of confetti on its page. */
    val celebrating: String? = null,
)

/** What the runtime read before the first model. */
data class Flags(val state: AppState?, val covers: Set<String>, val now: Long, val zone: ZoneId, val notificationsAllowed: Boolean)

/** The time and new ids come from outside, so `update` gives the same answer to the same question. */
data class Env(val now: Long, val zone: ZoneId, val newId: () -> String)

typealias Next = Pair<Model, List<Cmd>>

fun init(flags: Flags): Next {
    val state = flags.state ?: AppState()
    // An answer that was on its way when the app ended never comes: ask again.
    val waiting = state.pile.filter { it.status == PileStatus.LOOKING || it.status == PileStatus.OFFLINE }
    val pile = state.pile.map { if (it in waiting) PileItem(it.isbn) else it }
    val model = Model(
        state = state.copy(pile = pile), now = flags.now, today = dayOf(flags.now, flags.zone), zone = flags.zone,
        covers = flags.covers, notificationsAllowed = flags.notificationsAllowed,
    )
    val keep = neededCovers(model).map(::coverKey).toSet()
    return model to listOf(Cmd.KeepCovers(keep)) + waiting.map { Cmd.LookUp(it.isbn) } + Cmd.ShowWidget(widgetContent(model)) + sessionNotice(model)
}
