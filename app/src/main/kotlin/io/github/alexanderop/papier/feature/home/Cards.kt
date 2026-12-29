package io.github.alexanderop.papier.feature.home

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What Today can show. Each has a full, a medium and a simple form. */
@Serializable
enum class CardKind(val label: String, val about: String) {
    @SerialName("reading") READING("Reading now", "Your open books, one tap from logging"),
    @SerialName("goal") GOAL("Daily goal", "Today against your goal"),
    @SerialName("streak") STREAK("Streak", "Days in a row with reading"),
    @SerialName("week") WEEK("This week", "Pages or minutes, Monday to Sunday"),
    @SerialName("year") YEAR("Year goal", "Books finished this year"),
    @SerialName("next") NEXT("Up next", "The top of your want to read shelf"),
    @SerialName("recent") RECENT("Recently finished", "The last books you finished"),
    @SerialName("quote") QUOTE("A quote", "One of your quotes, a new one each day"),
    @SerialName("daily_review") DAILY_REVIEW("Daily Review", "Revisit up to five saved quotes each day"),
}

@Serializable
enum class CardSize(val label: String, val perRow: Int) {
    @SerialName("full") FULL("Full", 1),
    @SerialName("medium") MEDIUM("Medium", 2),
    @SerialName("simple") SIMPLE("Simple", 3),
}

@Serializable
data class TodayCard(val kind: CardKind, val size: CardSize)

val DEFAULT_CARDS = listOf(
    TodayCard(CardKind.READING, CardSize.FULL),
    TodayCard(CardKind.GOAL, CardSize.MEDIUM),
    TodayCard(CardKind.STREAK, CardSize.MEDIUM),
    TodayCard(CardKind.DAILY_REVIEW, CardSize.FULL),
    TodayCard(CardKind.WEEK, CardSize.FULL),
    TodayCard(CardKind.YEAR, CardSize.MEDIUM),
    TodayCard(CardKind.NEXT, CardSize.MEDIUM),
    TodayCard(CardKind.RECENT, CardSize.FULL),
    TodayCard(CardKind.QUOTE, CardSize.FULL),
)

/** The cards that share a line, and the size they have room for there. */
data class CardRow(val cards: List<CardKind>, val size: CardSize)

/**
 * Neighbours of one size share a row, as many as fit. A row that does not fill up gives its cards the room: a lone
 * medium card is drawn full. [most] is what the screen's width and the text size allow.
 */
fun rowsOf(cards: List<TodayCard>, most: Int = 3): List<CardRow> {
    val rows = mutableListOf<CardRow>()
    var at = 0
    while (at < cards.size) {
        val size = cards[at].size
        val run = cards.drop(at).takeWhile { it.size == size }.take(minOf(size.perRow, most.coerceAtLeast(1)))
        rows += CardRow(run.map { it.kind }, CardSize.entries.first { it.perRow == run.size })
        at += run.size
    }
    return rows
}

fun moved(cards: List<TodayCard>, kind: CardKind, by: Int): List<TodayCard> {
    val from = cards.indexOfFirst { it.kind == kind }
    val to = from + by
    if (from < 0 || to !in cards.indices || by == 0) return cards
    return cards.toMutableList().apply { add(to, removeAt(from)) }
}
