package io.github.alexanderop.papier.feature.stats

import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.countsForYearGoal
import io.github.alexanderop.papier.core.Format
import io.github.alexanderop.papier.core.counted
import io.github.alexanderop.papier.core.parseDay
import io.github.alexanderop.papier.feature.reading.GoalUnit
import io.github.alexanderop.papier.feature.reading.Goals
import io.github.alexanderop.papier.feature.reading.readingDays
import io.github.alexanderop.papier.feature.reading.position
import io.github.alexanderop.papier.feature.reading.steps
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A weekly estimate from the annual goal. The week's budget is set at its start, not moved by today's entries. */
data class ReadingPlan(
    val unit: GoalUnit,
    val typicalBook: Int,
    val estimated: Boolean,
    val weeklyTarget: Int,
    val thisWeek: Int,
    val recentWeek: Int,
    val todayLeft: Int,
    val yearReached: Boolean,
) {
    val weeklyLeft: Int get() = (weeklyTarget - thisWeek).coerceAtLeast(0)
    val fraction: Float get() = if (weeklyTarget == 0) 1f else (thisWeek.toFloat() / weeklyTarget).coerceIn(0f, 1f)
    fun amount(value: Int): String = counted(value, if (unit == GoalUnit.PAGES) "page" else "minute")
    val mission: String get() = when {
        yearReached -> "Year goal reached"
        weeklyLeft == 0 -> "Week goal reached"
        todayLeft == 0 -> "Today's reading done"
        else -> "Today: ${amount(todayLeft)} left"
    }
}

private const val SAMPLE_BOOKS = 20
private const val PACE_WEEKS = 4
private const val DEFAULT_PAGES = 300
private const val DEFAULT_MINUTES = 450

/**
 * Use lengths from recent finished readings (not today's book size). Audiobook lengths are minutes, never pages.
 * With a time goal, only timed print readings and audiobook lengths are samples. Unknown lengths use a labelled
 * estimate until there is history. The first and last weeks are clipped to the year; a missed day shifts the
 * unfinished share over the remaining days rather than breaking a streak.
 */
fun readingPlan(books: List<Book>, goals: Goals, today: String): ReadingPlan? {
    val goal = goals.yearly?.takeIf { it > 0 } ?: return null
    val date = parseDay(today) ?: return null
    val yearStart = LocalDate.of(date.year, 1, 1)
    val yearEnd = LocalDate.of(date.year, 12, 31)
    val weekStart = maxOf(yearStart, date.minusDays((date.dayOfWeek.value - 1).toLong()))
    val weekEnd = minOf(yearEnd, date.plusDays((7 - date.dayOfWeek.value).toLong()))
    fun days(from: LocalDate, to: LocalDate) = ChronoUnit.DAYS.between(from, to).toInt() + 1
    val start = weekStart.toString()
    val goalBooks = books.filter { it.countsForYearGoal }
    val done = finished(goalBooks)
    val completed = done.count { it.reading.ended?.let { day -> day in yearStart.toString()..today } == true }
    val beforeWeek = done.count { it.reading.ended?.let { day -> day >= yearStart.toString() && day < start } == true }
    val history = done.filter { it.reading.ended?.let { day -> day < start } != false }
    val samples = history.mapNotNull { one ->
        when (goals.unit) {
            GoalUnit.PAGES -> if (one.book.edition.format == Format.AUDIO) null else lengthOf(one)
            GoalUnit.MINUTES -> if (one.book.edition.format == Format.AUDIO) lengthOf(one)
                else (steps(one.reading).sumOf { it.entry.seconds.toLong() } / 60).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }?.takeIf { it > 0 }
    }.take(SAMPLE_BOOKS)
    val typical = samples.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        ?: if (goals.unit == GoalUnit.PAGES) DEFAULT_PAGES else DEFAULT_MINUTES
    val reached = completed >= goal
    val remaining = (goal - beforeWeek).coerceAtLeast(0)
    // Give unfinished books their earned share at the start of the week. Use the reading as it was then,
    // even if it is finished later in the week. A percentage of a book is not reported as pages read.
    val partial = goalBooks.flatMap { book ->
        book.readings.filter { it.outcome == null || it.ended?.let { day -> day >= start } == true }.mapNotNull { reading ->
            val length = (reading.length ?: book.edition.length)?.takeIf { it > 0 } ?: return@mapNotNull null
            val progress = position(reading.copy(entries = reading.entries.filter { it.day < start }))
            (progress.toDouble() / length).coerceIn(0.0, 0.99)
        }
    }.sortedDescending().take(remaining).sum()
    val estimate = (remaining - partial).coerceAtLeast(0.0) * typical
    val target = if (reached) 0 else ceil(estimate * days(weekStart, weekEnd) / days(weekStart, yearEnd)).toInt()
    val reads = readingDays(goalBooks)
    fun amount(from: String, to: String, includeEnd: Boolean = true): Int {
        val entries = reads.filterKeys { it >= from && (if (includeEnd) it <= to else it < to) }.values
        val sum = if (goals.unit == GoalUnit.PAGES) entries.sumOf { it.pages.toLong() } else entries.sumOf { it.seconds } / 60
        return sum.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    }
    val previous = amount(start, today, false)
    val current = amount(start, today)
    val recent = amount(weekStart.minusWeeks(PACE_WEEKS.toLong()).toString(), start, false) / PACE_WEEKS
    val share = ceil((target - previous).coerceAtLeast(0).toDouble() / days(date, weekEnd)).toInt()
    return ReadingPlan(goals.unit, typical, samples.isEmpty(), target, current, recent,
        (share - (current - previous)).coerceAtLeast(0), reached)
}

/** A slot is one finished reading (including rereads), an empty place until the goal, or an extra finished book. */
fun bookshelf(books: List<Book>, year: Int, goal: Int?): List<Finished?> {
    val done = finished(books).filter { it.book.countsForYearGoal && it.reading.ended?.take(4) == year.toString() }.asReversed()
    return List(maxOf(done.size, goal ?: 0)) { done.getOrNull(it) }
}
