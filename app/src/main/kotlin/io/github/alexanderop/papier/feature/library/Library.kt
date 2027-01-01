package io.github.alexanderop.papier.feature.library

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.BookKind
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.readingKind
import io.github.alexanderop.papier.core.Collection
import io.github.alexanderop.papier.core.Edition
import io.github.alexanderop.papier.core.MAX_COLLECTION_NAME
import io.github.alexanderop.papier.core.MAX_LENGTH
import io.github.alexanderop.papier.core.MAX_TEXT
import io.github.alexanderop.papier.core.MAX_TITLE
import io.github.alexanderop.papier.core.Shelf
import io.github.alexanderop.papier.core.author
import io.github.alexanderop.papier.core.clean
import io.github.alexanderop.papier.core.isbn13
import io.github.alexanderop.papier.core.rating
import io.github.alexanderop.papier.core.shelf
import io.github.alexanderop.papier.feature.reading.entryOrder
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.Normalizer

@Serializable
enum class Sort(val label: String) {
    @SerialName("recent") RECENT("Recent"),
    @SerialName("title") TITLE("Title"),
    @SerialName("author") AUTHOR("Author"),
    @SerialName("rating") RATING("Rating"),
    @SerialName("length") LENGTH("Length"),
}

/** What the Library shows. Kept in the model, so it stands when the reader comes back from a book. */
@Serializable
data class LibraryView(
    val query: String = "",
    /** Null: every shelf. */
    val shelf: Shelf? = null,
    val collection: String? = null,
    val sort: Sort = Sort.RECENT,
    val kind: BookKind? = null,
    val format: Format? = null,
    val subject: String? = null,
)

/** Case and accent insensitive, but exact tags: "fiction" does not match "nonfiction". */
fun librarySubjects(books: List<Book>): List<String> =
    books.flatMap { it.subjects }.filter { it.isNotBlank() }.distinctBy(::folded).sortedBy(::folded)

/** Lower case without accents, so "wusten" finds "Wüstenplanet". */
fun folded(text: String): String =
    Normalizer.normalize(text.lowercase().replace("ß", "ss"), Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

/** Every word of [query] is in the title, an author, a subject or the ISBN. */
fun matches(book: Book, query: String): Boolean {
    val words = folded(query).split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return true
    val text = folded((listOf(book.title) + book.authors + book.subjects + listOfNotNull(book.edition.isbn)).joinToString(" "))
    return words.all { it in text || it.filter(Char::isDigit).length >= 9 && it.replace("-", "") in text }
}

/** The last time something happened to the book: logged, started, ended or added. */
fun lastTouched(book: Book): String {
    val last = book.readings.lastOrNull()
    return listOfNotNull(last?.entries?.maxWithOrNull(entryOrder)?.day, last?.ended, last?.started).maxOrNull().orEmpty()
}

/** "The Hobbit" sorts under H, and so do the German and French articles. */
fun titleKey(title: String): String = folded(title).replace(ARTICLE, "")

private val ARTICLE = Regex("^(the|a|an|der|die|das|ein|eine|le|la|les|el|los|las) (?=\\S)|^l'")

/** "Frank Herbert" sorts under Herbert. */
fun authorKey(book: Book): String = folded(book.authors.firstOrNull()?.trim()?.substringAfterLast(' ').orEmpty())

fun visible(books: List<Book>, view: LibraryView): List<Book> {
    val shown = books.filter { book ->
        (view.shelf == null || book.shelf == view.shelf) &&
            (view.collection == null || view.collection in book.collections) &&
            (view.kind == null || book.readingKind == view.kind) &&
            (view.format == null || book.edition.format == view.format) &&
            (view.subject == null || book.subjects.any { folded(it) == folded(view.subject) }) &&
            matches(book, view.query)
    }
    return when (view.sort) {
        Sort.RECENT -> shown.sortedWith(compareByDescending<Book> { lastTouched(it) }.thenByDescending { it.added })
        Sort.TITLE -> shown.sortedBy { titleKey(it.title) }
        // A book without an author, a rating or a length goes to the end, whichever way the rest is sorted.
        Sort.AUTHOR -> shown.sortedWith(compareBy({ it.author.isEmpty() }, ::authorKey, { titleKey(it.title) }))
        Sort.RATING -> shown.sortedWith(compareByDescending<Book> { it.rating ?: 0 }.thenBy { titleKey(it.title) })
        Sort.LENGTH -> shown.sortedWith(compareBy({ it.edition.length == null }, { it.edition.length ?: 0 }, { titleKey(it.title) }))
    }
}

/** The book of the library that [title] and [isbn] name: the same ISBN, or the same title by the same first author. */
fun owned(books: List<Book>, isbn: String?, title: String, authors: List<String>): Book? =
    books.firstOrNull { isbn != null && it.edition.isbn == isbn }
        ?: books.firstOrNull { folded(it.title) == folded(title) && folded(it.authors.firstOrNull().orEmpty()) == folded(authors.firstOrNull().orEmpty()) }

/** The authors the reader gave four stars and more, best first: whose next book is worth a look. */
fun lovedAuthors(books: List<Book>): List<String> =
    books.filter { (it.rating ?: 0) >= LOVED && it.authors.isNotEmpty() }.groupBy { it.authors.first() }
        .map { (author, theirs) -> author to theirs.sumOf { (it.rating ?: 0) - LOVED + 1 } }
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }).take(3).map { it.first }

private const val LOVED = 8

/** What the reader can type about a book. */
@Serializable
data class BookDraft(
    val title: String = "",
    val authors: String = "",
    val edition: Edition = Edition(),
    val isbn: String = "",
    val subjects: String = "",
    val description: String = "",
    val kind: BookKind? = null,
    val applyKindToSeries: Boolean = false,
)

fun draftOf(book: Book) = BookDraft(
    title = book.title,
    authors = book.author,
    edition = book.edition,
    isbn = book.edition.isbn.orEmpty(),
    subjects = book.subjects.joinToString(", "),
    description = book.description.orEmpty(),
    kind = book.kind,
)

/** Why a draft cannot be saved, or null. */
fun problemOf(draft: BookDraft): String? = when {
    draft.title.isBlank() -> "Give the book a title"
    draft.isbn.isNotBlank() && isbn13(draft.isbn) == null -> "This is not a valid ISBN"
    else -> null
}

private fun listed(text: String) = text.split(',', ';').map { clean(it, MAX_TITLE) }.filter { it.isNotEmpty() }.distinct()

/** [book] with what [draft] says. A field nobody touched stays exactly as it was, a comma inside a name included. */
fun edited(book: Book, draft: BookDraft): Book {
    if (problemOf(draft) != null) return book
    val before = draftOf(book)
    return book.copy(
        kind = draft.kind,
        title = if (draft.title == before.title) book.title else clean(draft.title, MAX_TITLE),
        authors = if (draft.authors == before.authors) book.authors else listed(draft.authors),
        edition = draft.edition.copy(
            isbn = if (draft.isbn == before.isbn) book.edition.isbn else isbn13(draft.isbn),
            rough = draft.edition.rough && draft.edition.length == book.edition.length,
            length = draft.edition.length?.takeIf { it > 0 }?.coerceAtMost(MAX_LENGTH),
            publisher = draft.edition.publisher?.takeIf { it.isNotBlank() },
            published = draft.edition.published?.takeIf { it.isNotBlank() },
        ),
        subjects = if (draft.subjects == before.subjects) book.subjects else listed(draft.subjects),
        description = if (draft.description == before.description) book.description else clean(draft.description, MAX_TEXT).ifEmpty { null },
    )
}

/** [collections] with one more, or the same list when the name is empty or taken. */
fun withCollection(collections: List<Collection>, id: String, name: String): List<Collection> {
    val clean = clean(name, MAX_COLLECTION_NAME)
    if (clean.isEmpty() || collections.any { folded(it.name) == folded(clean) || it.id == id }) return collections
    return collections + Collection(id, clean)
}
