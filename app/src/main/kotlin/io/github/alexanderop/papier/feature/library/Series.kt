package io.github.alexanderop.papier.feature.library

import io.github.alexanderop.papier.core.*

data class NumberedTitle(val name: String, val number: Int)

private val NUMBER = Regex("""^(.+?)[,\s–-]+(?:(?:vol(?:ume)?|bd|band)\.?\s*)?0*(\d{1,4})\.?(?:\s*[:–]\s*.+)?$""", RegexOption.IGNORE_CASE)

/** The five Seven Seas books each contain a pair. Count the physical books, not the ten Japanese volumes.
 * ISBN and print length from https://sevenseasentertainment.com/series/homunculus/ */
private val omnibuses = listOf(
    "9781685797294" to 672, "9781685799267" to 664, "9781685799526" to 680,
    "9798888433546" to 672, "9798888434727" to 712,
)

fun numbered(book: Book): NumberedTitle? {
    book.volume?.let { return NumberedTitle(it.name, it.number) }
    val omnibus = omnibuses.indexOfFirst { it.first == book.edition.isbn }
    if (omnibus >= 0) return NumberedTitle("Homunculus (Omnibus)", omnibus + 1)
    val match = NUMBER.matchEntire(book.title.trim()) ?: return null
    val number = match.groupValues[2].toIntOrNull()?.takeIf { it in 1..MAX_VOLUMES } ?: return null
    return NumberedTitle(match.groupValues[1].trim(), number)
}

fun omnibusBooks(isbn: String?): List<Book> {
    if (omnibuses.none { it.first == isbn }) return emptyList()
    return omnibuses.mapIndexed { index, (isbn, pages) ->
        Book("", "Homunculus (Omnibus) Vol. ${index * 2 + 1}-${index * 2 + 2}", listOf("Hideo Yamamoto"),
            Edition(isbn = isbn, length = pages, publisher = "Seven Seas Entertainment, LLC", language = "eng",
                cover = "https://images.penguinrandomhouse.com/cover/700jpg/$isbn"), kind = BookKind.MANGA)
    }
}

fun sameSeries(seed: Book, other: Book): Boolean {
    val title = numbered(seed) ?: return false
    val otherTitle = numbered(other) ?: return false
    return folded(title.name) == folded(otherTitle.name) && seed.edition.format == other.edition.format &&
        seed.edition.language == other.edition.language && seed.edition.publisher == other.edition.publisher &&
        seed.authors == other.authors
}

val Book.finishedOnce: Boolean get() = readings.any { it.outcome == Outcome.FINISHED }

fun List<Book>.volumes(group: String): List<Book> = filter { it.volume?.group == group }.sortedBy { it.volume?.number }

fun List<Book>.readThrough(): Int {
    var through = 0
    for (book in this) {
        if (book.volume?.number != through + 1 || !book.finishedOnce) break
        through++
    }
    return through
}
