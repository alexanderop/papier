package io.github.alexanderop.papier.feature.reading

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.Outcome
import io.github.alexanderop.papier.core.parseDay
import io.github.alexanderop.papier.core.counted
import io.github.alexanderop.papier.core.durationText
import io.github.alexanderop.papier.core.plusDays
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What was read on one day over all books. Minutes of an audiobook count as time, never as pages. */
data class DayRead(val pages: Int = 0, val seconds: Long = 0) {
    operator fun plus(other: DayRead) = DayRead(pages + other.pages, seconds + other.seconds)
}

/**
 * Days with entries, plus dated finished readings without entries: in the absence of a daily log, the reader's
 * chosen finish day receives the known page count. No date means no day, and no timer means no duration.
 * Detailed entries always take precedence; changing or clearing the finish date never creates a second log.
 */
fun readingDays(books: List<Book>): Map<String, DayRead> {
    val days = sortedMapOf<String, DayRead>()
    for (book in books) for (reading in book.readings) {
        val audio = book.edition.format == Format.AUDIO
        for (step in steps(reading)) {
            // An audiobook entry without a timer: the minutes it moved on are the minutes listened.
            val seconds = if (audio && step.entry.seconds == 0) step.read * 60L else step.entry.seconds.toLong()
            days.merge(step.entry.day, DayRead(if (audio) 0 else step.read, seconds), DayRead::plus)
        }
        val ended = reading.ended
        if (reading.outcome == Outcome.FINISHED && reading.entries.isEmpty() && ended != null && parseDay(ended) != null) {
            val pages = if (audio) 0 else reading.length ?: book.edition.length ?: 0
            days.merge(ended, DayRead(pages), DayRead::plus)
        }
    }
    return days
}

/**
 * Days in a row with reading, up to today. A day that has not been read on yet does not break it: until midnight the
 * streak of yesterday stands.
 */
fun streak(days: Set<String>, today: String): Int {
    var day = if (today in days) today else plusDays(today, -1)
    var count = 0
    while (day in days) {
        count++
        day = plusDays(day, -1)
    }
    return count
}

fun longestStreak(days: Set<String>): Int {
    var best = 0
    for (start in days) {
        if (plusDays(start, -1) in days) continue
        var length = 1
        while (plusDays(start, length.toLong()) in days) length++
        best = maxOf(best, length)
    }
    return best
}

@Serializable
enum class GoalUnit(val label: String) {
    @SerialName("pages") PAGES("Pages"),
    @SerialName("minutes") MINUTES("Minutes"),
}

/** What the reader aims for. Null amounts: no such goal, and its card says how to set one. */
@Serializable
data class Goals(
    val unit: GoalUnit = GoalUnit.PAGES,
    val daily: Int? = null,
    val yearly: Int? = null,
)

/**
 * What a new library starts with. Not the defaults of [Goals]: a field that is null is left out of the file, and a goal
 * switched off would come back as its default.
 */
val FIRST_GOALS = Goals(daily = 20, yearly = 12)

const val MAX_DAILY_GOAL = 1_000
const val MAX_YEARLY_GOAL = 500

/** Today against the daily goal. */
data class DailyProgress(val done: Int, val goal: Int, val unit: GoalUnit) {
    val met: Boolean get() = done >= goal
    val fraction: Float get() = (done.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val doneText: String get() = amountText(done, unit)
    val leftText: String get() = if (met) "Goal reached" else "${amountText(goal - done, unit)} to go"
}

private fun amountText(amount: Int, unit: GoalUnit): String = if (unit == GoalUnit.PAGES) counted(amount, "page") else durationText(amount * 60L)

fun dailyProgress(goals: Goals, day: DayRead): DailyProgress? =
    goals.daily?.let { DailyProgress(if (goals.unit == GoalUnit.PAGES) day.pages else (day.seconds / 60).toInt(), it, goals.unit) }
