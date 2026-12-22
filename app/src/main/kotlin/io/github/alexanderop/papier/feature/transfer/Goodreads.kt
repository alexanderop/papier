package io.github.alexanderop.papier.feature.transfer

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Edition
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.MAX_LENGTH
import io.github.alexanderop.papier.core.MAX_TEXT
import io.github.alexanderop.papier.core.MAX_TITLE
import io.github.alexanderop.papier.core.Outcome
import io.github.alexanderop.papier.core.Reading
import io.github.alexanderop.papier.core.clean
import io.github.alexanderop.papier.core.isbn13
import io.github.alexanderop.papier.core.parseDay
import io.github.alexanderop.papier.feature.find.coverByIsbn
import java.time.ZoneId

/** The rows of a CSV file. Quoted fields may hold commas, quotes ("") and line breaks: reviews have all three. */
fun csvRows(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var at = if (text.startsWith('\uFEFF')) 1 else 0
    fun endField() { row += field.toString(); field.setLength(0) }
    fun endRow() { endField(); if (row.any { it.isNotBlank() }) rows += row; row = mutableListOf() }
    while (at < text.length) {
        val char = text[at]
        when {
            quoted && char == '"' && text.getOrNull(at + 1) == '"' -> { field.append('"'); at++ }
            char == '"' -> quoted = !quoted
            quoted -> field.append(char)
            char == ',' -> endField()
            char == '\n' -> endRow()
            char != '\r' -> field.append(char)
        }
        at++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

/** One row as a book, and the reader's own shelves it was on. */
data class Imported(val book: Book, val shelves: List<String>)

sealed interface ImportAnswer {
    data class Read(val books: List<Imported>) : ImportAnswer
    data object NotGoodreads : ImportAnswer
}

/** The export of Goodreads (My Books, Import and export). StoryGraph and others write the same columns. */
fun goodreads(text: String, zone: ZoneId, newId: () -> String): ImportAnswer {
    val rows = csvRows(text)
    val header = rows.firstOrNull()?.map { it.trim() }.orEmpty()
    if ("Title" !in header || "Author" !in header || "Exclusive Shelf" !in header) return ImportAnswer.NotGoodreads
    return ImportAnswer.Read(rows.drop(1).mapNotNull { row -> imported(header.zip(row).toMap(), zone, newId) })
}

private fun day(text: String?): String? = text?.trim()?.replace('/', '-')?.takeIf { parseDay(it) != null }

private fun imported(row: Map<String, String>, zone: ZoneId, newId: () -> String): Imported? {
    val title = clean(row["Title"].orEmpty(), MAX_TITLE).ifEmpty { return null }
    // Written as ="9780735211292", so a spreadsheet keeps the digits.
    val isbn = listOf("ISBN13", "ISBN").firstNotNullOfOrNull { key -> row[key]?.filter { it.isLetterOrDigit() }?.let(::isbn13) }
    val binding = row["Binding"].orEmpty().lowercase()
    val format = when {
        "audio" in binding || "audible" in binding -> Format.AUDIO
        "kindle" in binding || "ebook" in binding || "nook" in binding -> Format.EBOOK
        else -> Format.PAPER
    }
    // An audiobook's "pages" here are not its minutes.
    val length = if (format == Format.AUDIO) null else row["Number of Pages"]?.trim()?.toIntOrNull()?.takeIf { it in 1..MAX_LENGTH }
    val rating = row["My Rating"]?.trim()?.toIntOrNull()?.takeIf { it in 1..5 }?.times(2)
    val review = clean(row["My Review"].orEmpty().replace(Regex("<br\\s*/?>"), "\n").replace(Regex("<[^>]+>"), ""), MAX_TEXT)
    val exclusive = row["Exclusive Shelf"].orEmpty().trim()
    val added = day(row["Date Added"])
    val done = when {
        exclusive == "read" -> Outcome.FINISHED
        exclusive in ABANDONED -> Outcome.ABANDONED
        else -> null
    }
    val reading = when {
        done != null -> Reading(newId(), ended = day(row["Date Read"]), outcome = done, length = length, rating = rating, review = review)
        exclusive == "currently-reading" -> Reading(newId(), started = added)
        else -> null
    }
    val own = row["Bookshelves"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() && it != exclusive && it !in STANDARD }
    val book = Book(
        id = newId(),
        title = title,
        authors = (listOf(row["Author"].orEmpty()) + row["Additional Authors"].orEmpty().split(','))
            .map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotEmpty() }.distinct().take(5),
        edition = Edition(format, isbn, length, publisher = row["Publisher"]?.trim()?.ifEmpty { null }, published = row["Year Published"]?.trim()?.ifEmpty { null }, cover = isbn?.let(::coverByIsbn)),
        firstPublished = row["Original Publication Year"]?.trim()?.toIntOrNull(),
        added = added?.let(::parseDay)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0,
        readings = listOfNotNull(reading),
    )
    return Imported(book, own.map { shelf -> shelf.replace('-', ' ').replaceFirstChar { it.uppercase() } })
}

private val ABANDONED = setOf("dnf", "did-not-finish", "abandoned", "gave-up")
private val STANDARD = setOf("read", "currently-reading", "to-read")
