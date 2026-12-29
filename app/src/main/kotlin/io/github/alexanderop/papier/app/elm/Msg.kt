package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.app.state.Loaded
import io.github.alexanderop.papier.core.Accent
import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Collection
import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.core.Shelf
import io.github.alexanderop.papier.feature.find.Candidate
import io.github.alexanderop.papier.feature.find.Details
import io.github.alexanderop.papier.feature.find.LookupAnswer
import io.github.alexanderop.papier.feature.find.PhotoLine
import io.github.alexanderop.papier.feature.find.SearchAnswer
import io.github.alexanderop.papier.feature.home.TodayCard
import io.github.alexanderop.papier.feature.journal.ReviewChoice
import io.github.alexanderop.papier.feature.library.BookDraft
import io.github.alexanderop.papier.feature.library.LibraryView
import io.github.alexanderop.papier.feature.reading.Goals
import io.github.alexanderop.papier.feature.transfer.ImportAnswer

enum class ScanFailure { CANCELLED, UNAVAILABLE, INSTALLING, FAILED }

/** What a photo is for. */
@kotlinx.serialization.Serializable
sealed interface CaptureFor {
    /** The front of a book, to search by its title. */
    @kotlinx.serialization.Serializable data object Find : CaptureFor
    /** A page, to keep a passage of it. */
    @kotlinx.serialization.Serializable data object Quote : CaptureFor
    /** The cover of [book], saved as the photo [photo]. */
    @kotlinx.serialization.Serializable data class Cover(val book: String, val photo: String) : CaptureFor
}

/** Everything that can happen, named after what happened. */
sealed interface Msg {
    sealed interface App : Msg {
        data class Foreground(val notificationsAllowed: Boolean) : App
        data object Background : App
        /** A second of a running session, or midnight. */
        data object Tick : App
        data class CoverReady(val url: String) : App
        /** The catalogue has no such picture. A picture that did not come for want of a network says nothing. */
        data class CoverMissing(val url: String) : App
        data class NotificationsAnswered(val allowed: Boolean) : App
    }

    sealed interface Nav : Msg {
        data class Select(val tab: Tab) : Nav
        data class Open(val page: Page) : Nav
        data object Back : Nav
        data class Show(val sheet: Sheet) : Nav
        data object CloseSheet : Nav
        data class Restore(val nav: io.github.alexanderop.papier.app.elm.Nav, val lenses: Lenses) : Nav
        data class ShowLibrary(val view: LibraryView) : Nav
        data class ShowJournal(val notes: Boolean, val query: String = "", val kind: NoteKind? = null) : Nav
        /** Null for all years. */
        data class ShowYear(val year: Int?) : Nav
    }

    sealed interface Books : Msg {
        /** [shelf]: WANT, READING, or FINISHED for one read before. */
        data class Track(val name: String, val number: Int, val total: Int, val through: Int) : Books
        data class Ownership(val id: String) : Books
        data class Ungroup(val group: String) : Books
        data class Add(val book: Candidate, val shelf: Shelf) : Books
        data class Save(val id: String?, val draft: BookDraft) : Books
        data class Delete(val id: String) : Books
        /** Undo of [Delete]. */
        data class PutBack(val book: Book, val at: Int) : Books
        /** Undo of a change inside a book, while the book is still as the change left it. */
        data class Revert(val before: Book, val after: Book) : Books
        data class PickCover(val id: String, val cover: String?) : Books
        data class CoversFound(val work: String, val covers: List<String>) : Books
        data class ToggleCollection(val id: String, val collection: String) : Books
        /** A new collection, with the book [id] in it right away. */
        data class AddCollection(val id: String, val name: String) : Books
        data class DeleteCollection(val id: String) : Books
        data class PutBackCollection(val collection: Collection, val at: Int, val books: List<String>) : Books
    }

    sealed interface Reading : Msg {
        data class Start(val book: String) : Reading
        data class Log(val book: String, val position: Int, val day: String, val seconds: Int, val entry: String? = null, val totalPages: Int? = null) : Reading
        data class DeleteEntry(val book: String, val entry: String) : Reading
        data class Pause(val book: String, val paused: Boolean) : Reading
        data class Finish(val book: String, val day: String, val rating: Int?, val review: String) : Reading
        data class Abandon(val book: String) : Reading
        data class Edit(val book: String, val reading: String, val started: String?, val ended: String?, val rating: Int?, val review: String) : Reading
        data class Delete(val book: String, val reading: String) : Reading
    }

    sealed interface Session : Msg {
        data class Start(val book: String) : Session
        data object Pause : Session
        data object Resume : Session
        /** Pauses and asks where the reader got to. Closing that sheet keeps the session. */
        data object Stop : Session
        data object Discard : Session
    }

    sealed interface Notes : Msg {
        data class Save(val book: String, val note: String?, val kind: NoteKind, val text: String, val position: Int?) : Notes
        data class Delete(val book: String, val note: String) : Notes
        data class Review(val book: String, val note: String, val day: String, val choice: ReviewChoice) : Notes
    }

    sealed interface Find : Msg {
        data class Type(val text: String) : Find
        data object Submit : Find
        data class Searched(val request: String, val answer: SearchAnswer) : Find
        data class Choose(val book: Candidate) : Find
        data class Detailed(val source: String?, val work: String?, val details: Details) : Find
        data class SeriesFound(val request: String, val books: List<Candidate>) : Find
        data class LookUp(val code: String) : Find
        data class Looked(val isbn: String, val answer: LookupAnswer) : Find
        data class Scan(val mode: ScanMode) : Find
        /** Open the camera again for the next book of the pile. */
        data object ScanNext : Find
        data class Scanned(val code: String) : Find
        data class ScanFailed(val why: ScanFailure) : Find
        data class Capture(val purpose: CaptureFor) : Find
        data class TextRead(val purpose: CaptureFor, val lines: List<PhotoLine>) : Find
        data class PhotoSaved(val book: String, val photo: String) : Find
        data object CaptureFailed : Find
    }

    sealed interface Pile : Msg {
        data class Remove(val isbn: String) : Pile
        data object Retry : Pile
        data class AddAll(val shelf: Shelf) : Pile
        data object Clear : Pile
    }

    sealed interface Settings : Msg {
        data class SetAccent(val accent: Accent) : Settings
        data class SetHaptics(val on: Boolean) : Settings
        data class SetGoals(val goals: Goals) : Settings
        data class SetCards(val cards: List<TodayCard>) : Settings
    }

    sealed interface Data : Msg {
        data class Export(val uri: String) : Data
        data class Exported(val ok: Boolean) : Data
        data class ReadBackup(val uri: String) : Data
        data class BackupRead(val loaded: Loaded) : Data
        /** The answer to "Replace my library?". */
        data class Restore(val yes: Boolean) : Data
        /** Undo of a restore or an import. */
        data class PutBackState(val before: AppState, val after: AppState) : Data
        data class ReadGoodreads(val uri: String) : Data
        data class GoodreadsRead(val answer: ImportAnswer) : Data
        data class ShareRecap(val year: Int?, val picture: Boolean) : Data
        data object ShareFailed : Data
    }
}
