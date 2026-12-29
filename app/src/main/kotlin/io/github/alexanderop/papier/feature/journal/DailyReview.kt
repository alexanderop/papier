package io.github.alexanderop.papier.feature.journal

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.core.QuoteRepetition
import io.github.alexanderop.papier.core.MAX_QUOTE_INTERVAL
import io.github.alexanderop.papier.core.parseDay
import io.github.alexanderop.papier.core.valid
import java.time.LocalDate

const val DAILY_REVIEW_LIMIT = 5

enum class ReviewChoice(val label: String) {
    AGAIN("Again tomorrow"),
    LATER("Later"),
    REMEMBERED("Remembered"),
}

/** A small daily goal; already rated quotes are never reintroduced until their next due day. */
data class DailyReview(val quotes: Int, val done: Int, val remaining: List<BookNote>) {
    val total: Int get() = done + remaining.size
}

private fun due(repetition: QuoteRepetition?): LocalDate? =
    repetition?.takeIf { it.valid() }?.let { progress -> parseDay(progress.reviewedOn)?.plusDays(progress.intervalDays.toLong()) }

fun dailyReview(books: List<Book>, today: String): DailyReview {
    val quotes = notes(books, "", NoteKind.QUOTE)
    val day = parseDay(today) ?: return DailyReview(quotes.size, 0, emptyList())
    val done = quotes.count { it.note.repetition?.reviewedOn == today }.coerceAtMost(DAILY_REVIEW_LIMIT)
    val dueNow = quotes.filter {
        val progress = it.note.repetition
        progress?.reviewedOn != today && due(progress)?.let { date -> date <= day } != false
    }.sortedWith(compareBy<BookNote> { due(it.note.repetition) ?: day }
        .thenBy { it.note.repetition == null }.thenBy { it.note.at }.thenBy { it.book.id }.thenBy { it.note.id })
    return DailyReview(quotes.size, done, dueNow.take(DAILY_REVIEW_LIMIT - done))
}

fun rateQuote(old: QuoteRepetition?, today: String, choice: ReviewChoice): QuoteRepetition {
    val previous = old?.intervalDays?.coerceIn(1, MAX_QUOTE_INTERVAL) ?: 0
    val interval = when (choice) {
        ReviewChoice.AGAIN -> 1
        ReviewChoice.LATER -> 3
        ReviewChoice.REMEMBERED -> (previous * 2).coerceIn(7, MAX_QUOTE_INTERVAL)
    }
    return QuoteRepetition(today, interval)
}
