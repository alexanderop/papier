package io.github.alexanderop.papier.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How an edition is read, and what its length and positions count: pages, or minutes for an audiobook. */
@Serializable
enum class Format(val label: String, val unit: String) {
    @SerialName("paper") PAPER("Print", "page"),
    @SerialName("ebook") EBOOK("E-book", "page"),
    @SerialName("audio") AUDIO("Audiobook", "minute"),
}

/** What is being read, independent of the edition's physical or digital format. */
@Serializable
enum class BookKind(val label: String, val plural: String) {
    @SerialName("book") BOOK("Book", "Books"),
    @SerialName("manga") MANGA("Manga", "Manga"),
    @SerialName("comic") COMIC("Comic", "Comics"),
}

/** Explicit categories in catalogue subjects, never a guess from title, author or series number. */
fun subjectKind(subjects: List<String>): BookKind? {
    val tags = subjects.flatMap { it.lowercase().split(',', '/', ';') }.map { it.trim().trimEnd('.') }.toSet()
    return when {
        tags.any { it in setOf("manga", "form:manga", "form:manga volume") } -> BookKind.MANGA
        tags.any { it in setOf("comic", "comics", "comic books", "graphic novel", "graphic novels", "comics & graphic novels", "comics and graphic novels") } -> BookKind.COMIC
        else -> null
    }
}

/** The copy in the reader's hands. The same book in another binding has another ISBN, length and cover. */
@Serializable
data class Edition(
    val format: Format = Format.PAPER,
    /** ISBN-13, digits only, with a valid check digit (see [isbn13]). */
    val isbn: String? = null,
    /** Pages, or minutes of an audiobook. Null: not known, so progress has a position but no percentage. */
    val length: Int? = null,
    /** True while [length] is the usual one of the work, not of this edition: shown as "about". */
    val rough: Boolean = false,
    val publisher: String? = null,
    /** As the catalogue writes it: "2016" or "Jan 11, 2016". */
    val published: String? = null,
    val language: String? = null,
    /** A picture's web address, or [PHOTO_PREFIX] and an id for a photo the reader took. See [coverKey]. */
    val cover: String? = null,
)

/** The furthest position logged at one time. Where it started is the entry before it: see `steps` in feature/reading. */
@Serializable
data class Entry(
    val id: String,
    /** The local day it counts for, `2026-12-22`. The reader can log yesterday today. */
    val day: String,
    /** When it was logged, for the order within a day. */
    val at: Long,
    val position: Int,
    /** Time spent, 0 when only the position was logged. */
    val seconds: Int = 0,
)

@Serializable
enum class Outcome {
    @SerialName("finished") FINISHED,
    @SerialName("abandoned") ABANDONED,
}

/** One time through the book. Reading it again adds another, and leaves this one as it was. */
@Serializable
data class Reading(
    val id: String,
    /** Null for a book finished before Papier, whose dates nobody remembers. */
    val started: String? = null,
    val ended: String? = null,
    /** Null while the reading is open. */
    val outcome: Outcome? = null,
    val paused: Boolean = false,
    val entries: List<Entry> = emptyList(),
    /** The edition's length when the reading ended, so a later change of edition does not rewrite the past. */
    val length: Int? = null,
    /** Half stars, 1 to 10. */
    val rating: Int? = null,
    val review: String = "",
)

@Serializable
enum class NoteKind(val label: String) {
    @SerialName("quote") QUOTE("Quote"),
    @SerialName("note") NOTE("Note"),
}

@Serializable
data class Note(
    val id: String,
    val kind: NoteKind,
    val text: String,
    val position: Int? = null,
    val at: Long,
    /** Local calendar day and interval of the last Daily Review rating; null for an unreviewed quote. */
    val repetition: QuoteRepetition? = null,
)

@Serializable
data class QuoteRepetition(val reviewedOn: String, val intervalDays: Int)

const val MAX_QUOTE_INTERVAL = 90

fun QuoteRepetition.valid(): Boolean =
    parseDay(reviewedOn)?.year?.let { it in 1..9999 } == true && intervalDays in 1..MAX_QUOTE_INTERVAL

@Serializable
data class Book(
    val id: String,
    val title: String,
    val authors: List<String> = emptyList(),
    val edition: Edition = Edition(),
    val subjects: List<String> = emptyList(),
    val description: String? = null,
    /** The work in Open Library (`/works/OL893414W`), which every edition shares. */
    val work: String? = null,
    val firstPublished: Int? = null,
    val added: Long = 0,
    /** Ids of the reader's own collections. */
    val collections: List<String> = emptyList(),
    val readings: List<Reading> = emptyList(),
    val notes: List<Note> = emptyList(),
    val volume: Volume? = null,
    /** Explicit choice or reliable catalogue metadata. Null falls back to subjects, then ordinary book. */
    val kind: BookKind? = null,
)

/** The category used for filters and reading goals. A reader's correction wins over catalogue tags. */
val Book.readingKind: BookKind get() = kind ?: subjectKind(subjects) ?: BookKind.BOOK
val Book.countsForYearGoal: Boolean get() = readingKind == BookKind.BOOK

/** A shelf the reader named. */
@Serializable
data class Collection(val id: String, val name: String)

/** Where a book stands. Never saved: [shelf] reads it off the readings, so the two cannot disagree. */
enum class Shelf(val label: String) {
    READING("Reading"),
    WANT("Want to read"),
    PAUSED("Paused"),
    FINISHED("Finished"),
    ABANDONED("Did not finish"),
}

/** The reading that is still open. A book has at most one, and it is the last. */
val Book.current: Reading? get() = readings.lastOrNull()?.takeIf { it.outcome == null }

val Book.shelf: Shelf
    get() {
        val last = readings.lastOrNull() ?: return Shelf.WANT
        return when (last.outcome) {
            null -> if (last.paused) Shelf.PAUSED else Shelf.READING
            Outcome.FINISHED -> Shelf.FINISHED
            Outcome.ABANDONED -> Shelf.ABANDONED
        }
    }

val Book.author: String get() = authors.joinToString(", ")

/** Half stars of the latest reading that has any. */
val Book.rating: Int? get() = readings.lastOrNull { it.rating != null }?.rating

const val PHOTO_PREFIX = "photo:"

/** The file name of a cover, safe for a file system and the same for the same picture. */
fun coverKey(cover: String): String =
    cover.removePrefix("https://").removePrefix("http://").map { if (it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9') it else '-' }
        .joinToString("").takeLast(MAX_COVER_KEY)

private const val MAX_COVER_KEY = 100

/** The most pages or minutes an edition has. The longest novels stay under 15,000. */
const val MAX_LENGTH = 20_000

/** A day has no more: the longest one session or entry can be. */
const val MAX_SECONDS = 24 * 60 * 60
const val MAX_TITLE = 300
const val MAX_TEXT = 20_000
const val MAX_COLLECTION_NAME = 40

const val MAX_VOLUMES = 1000

/** A physical volume in one edition of a series. Ownership is independent of reading. */
@Serializable
data class Volume(val group: String, val name: String, val number: Int, val owned: Boolean = false)
