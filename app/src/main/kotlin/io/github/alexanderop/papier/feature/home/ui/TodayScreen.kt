package io.github.alexanderop.papier.feature.home.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.core.ui.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import io.github.alexanderop.papier.feature.home.CardKind
import io.github.alexanderop.papier.feature.home.CardSize
import io.github.alexanderop.papier.feature.home.rowsOf
import io.github.alexanderop.papier.feature.journal.quoteOfTheDay
import io.github.alexanderop.papier.feature.journal.dailyReview
import io.github.alexanderop.papier.feature.library.LibraryView
import io.github.alexanderop.papier.feature.reading.GoalUnit
import io.github.alexanderop.papier.feature.reading.dailyProgress
import io.github.alexanderop.papier.feature.reading.daysLeft
import io.github.alexanderop.papier.feature.reading.fraction
import io.github.alexanderop.papier.feature.reading.longestStreak
import io.github.alexanderop.papier.feature.reading.percentText
import io.github.alexanderop.papier.feature.reading.position
import io.github.alexanderop.papier.feature.reading.progressText
import io.github.alexanderop.papier.feature.reading.readingDays
import io.github.alexanderop.papier.feature.reading.streak
import io.github.alexanderop.papier.feature.stats.finished
import io.github.alexanderop.papier.feature.stats.readingPlan
import io.github.alexanderop.papier.feature.stats.week
import io.github.alexanderop.papier.feature.stats.yearProgress
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Today: the cards the reader chose, in their order. Each opens what it is about. */
@Composable
internal fun TodayScreen(model: Model, dispatch: (Msg) -> Unit) {
    val rows = rowsOf(model.state.today, gridColumnLimit())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = ScreenInset, end = ScreenInset, bottom = ScreenBottom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "header") {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    parseDay(model.today)?.let { Eyebrow(it.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH))) }
                    ScreenTitle("Today")
                }
                IconButton({ dispatch(Msg.Nav.Open(Page.Settings)) }) { Icon(Icons.Gear, contentDescription = "Settings") }
            }
        }
        if (model.state.books.isEmpty()) {
            item(key = "first") { FirstBook(dispatch) }
        } else {
            items(rows, key = { it.cards.first().name }) { row ->
                // Cards side by side are as tall as the tallest. A single one is not measured twice: a row of covers cannot be.
                Row(Modifier.fillMaxWidth().then(if (row.cards.size > 1) Modifier.height(IntrinsicSize.Max) else Modifier), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (kind in row.cards) Box(Modifier.weight(1f).then(if (row.cards.size > 1) Modifier.fillMaxHeight() else Modifier)) { TodayCardView(kind, row.size, model, dispatch) }
                }
            }
            if (rows.isEmpty()) item(key = "none") { EmptyPanel("A blank page", "Choose the cards you want to see here.") }
            item(key = "edit") { TextButton({ dispatch(Msg.Nav.Open(Page.Cards)) }) { Text("Edit cards") } }
        }
    }
}

@Composable
private fun FirstBook(dispatch: (Msg) -> Unit) {
    HeroCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("What are you reading?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text("Scan the barcode on the back of a book. Papier finds its cover, author and length.", color = PapierColors.MutedForeground)
            PrimaryButton("Scan a book", { dispatch(Msg.Find.Scan(ScanMode.ONE)) }, Modifier.fillMaxWidth(), Icons.Barcode)
            SecondaryButton("Search by title", { dispatch(Msg.Nav.Open(Page.Add)) }, Modifier.fillMaxWidth(), Icons.Search)
            SecondaryButton("Scan a whole shelf", { dispatch(Msg.Find.Scan(ScanMode.PILE)) }, Modifier.fillMaxWidth(), Icons.Layers)
            Text("Coming from Goodreads? Import your export in Settings.", color = PapierColors.MutedForeground, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun TodayCardView(kind: CardKind, size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    when (kind) {
        CardKind.READING -> ReadingCard(size, model, dispatch)
        CardKind.GOAL -> GoalCard(size, model, dispatch)
        CardKind.STREAK -> StreakCard(size, model, dispatch)
        CardKind.WEEK -> WeekCard(size, model, dispatch)
        CardKind.YEAR -> YearCard(size, model, dispatch)
        CardKind.NEXT -> NextCard(size, model, dispatch)
        CardKind.RECENT -> RecentCard(size, model, dispatch)
        CardKind.QUOTE -> QuoteCard(size, model, dispatch)
        CardKind.DAILY_REVIEW -> ReviewCard(size, model, dispatch)
    }
}

/** The frame of every card but the hero: a title in the card's colour, then what it says. */
@Composable
private fun Tile(title: String, size: CardSize, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    PapierCard(if (size == CardSize.FULL) Modifier.fillMaxWidth() else Modifier.fillMaxSize(), onClick) {
        val third = size == CardSize.SIMPLE
        Column(Modifier.fillMaxWidth().heightIn(min = if (third) 104.dp else if (size == CardSize.MEDIUM) 132.dp else 0.dp).padding(if (third) 10.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(if (third) 5.dp else 8.dp)) {
            Text(title, style = if (third) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, color = PapierColors.Primary, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

private fun openShelf(shelf: Shelf): Msg = Msg.Nav.ShowLibrary(LibraryView(shelf = shelf))

@Composable
private fun ReadingCard(size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    val books = model.readingNow
    val book = books.firstOrNull()
    if (book == null) {
        val next = model.upNext.firstOrNull()
        return Tile("Reading now", size, { dispatch(if (next == null) Msg.Nav.Open(Page.Add) else openShelf(Shelf.WANT)) }) {
            TileValue("No open book", size == CardSize.SIMPLE)
            TileNote(if (next == null) "Add one to start" else "Pick one from Want to read")
        }
    }
    val share = book.current?.let { fraction(position(it), book.edition.length) }
    if (size != CardSize.FULL) return Tile("Reading now", size, { dispatch(Msg.Nav.Open(Page.BookPage(book.id))) }) {
        if (size == CardSize.MEDIUM) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BookCover(book.title, book.author, book.edition.cover, Modifier.width(46.dp))
            Text(book.title, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        } else Text(book.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        if (share != null) ProgressTrack(share, PapierColors.Primary)
        TileNote(share?.let(::percentText) ?: progressText(book).orEmpty())
    }
    val session = model.state.session?.takeIf { it.bookId == book.id }
    HeroCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open the book") { dispatch(Msg.Nav.Open(Page.BookPage(book.id))) }, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BookCover(book.title, book.author, book.edition.cover, Modifier.width(92.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Eyebrow(if (session == null) "Reading now" else if (session.since == null) "Session paused" else "Session running", color = PapierColors.Primary)
                    Text(book.title, style = MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (book.author.isNotEmpty()) Text(book.author, color = PapierColors.MutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(progressText(book).orEmpty(), style = MaterialTheme.typography.bodyMedium)
                    daysLeft(book, model.today)?.let { TileNote("About ${counted(it, "day")} left at your pace") }
                }
            }
            if (share != null) ProgressTrack(share, PapierColors.Primary)
            if (session != null) PrimaryButton("${clockText(model.sessionSeconds())} · Open session", { dispatch(Msg.Nav.Open(Page.SessionPage)) }, Modifier.fillMaxWidth(), Icons.Clock)
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Log progress", { dispatch(Msg.Nav.Show(Sheet.Log(book.id))) }, Modifier.weight(1f), Icons.Bookmark)
                SecondaryButton("Start session", { dispatch(Msg.Session.Start(book.id)) }, Modifier.weight(1f).heightIn(min = ButtonHeight), Icons.Play)
            }
            for (other in books.drop(1).take(MORE_BOOKS)) {
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { dispatch(Msg.Nav.Open(Page.BookPage(other.id))) }.heightIn(min = 56.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    BookCover(other.title, other.author, other.edition.cover, Modifier.width(34.dp))
                    Column(Modifier.weight(1f)) {
                        Text(other.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TileNote(progressText(other).orEmpty())
                    }
                    IconButton({ dispatch(Msg.Nav.Show(Sheet.Log(other.id))) }) { Icon(Icons.Bookmark, contentDescription = "Log progress in ${other.title}", tint = PapierColors.Primary) }
                }
            }
            if (books.size > MORE_BOOKS + 1) TextButton({ dispatch(openShelf(Shelf.READING)) }) { Text("All ${counted(books.size, "open book")}") }
        }
    }
}

private const val MORE_BOOKS = 3

@Composable
private fun GoalCard(size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    val goal = dailyProgress(model.state.goals, model.readToday)
    val third = size == CardSize.SIMPLE
    if (goal == null) return Tile("Daily goal", size, { dispatch(Msg.Nav.Open(Page.Settings)) }) { TileValue("No goal", third); TileNote("Set one in Settings") }
    Tile("Daily goal", size, { dispatch(Msg.Nav.Open(Page.Settings)) }) {
        val ring = @Composable { ProgressRing(goal.fraction, PapierColors.Primary, if (third) 34.dp else 52.dp, if (third) 5.dp else 7.dp) { if (goal.met) Icon(Icons.Check, null, tint = PapierColors.Primary, modifier = Modifier.size(if (third) 16.dp else 24.dp)) } }
        if (third) { ring(); TileNote(goal.doneText) }
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ring()
            Column(Modifier.weight(1f)) { TileValue(goal.doneText, false); TileNote(goal.leftText) }
        }
    }
}

@Composable
private fun StreakCard(size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    val days = readingDays(model.state.books).keys
    val now = streak(days, model.today)
    Tile("Streak", size, { dispatch(Msg.Nav.Select(Tab.STATS)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (now > 0) Icon(Icons.Streak, null, Modifier.padding(end = 6.dp).size(if (size == CardSize.SIMPLE) 18.dp else 24.dp), tint = PapierColors.Achievement)
            TileValue(counted(now, "day"), size == CardSize.SIMPLE)
        }
        TileNote(when {
            now == 0 -> "Read today to start one"
            model.today !in days -> "Read today to keep it"
            size == CardSize.SIMPLE -> "Read today"
            else -> "Longest: ${counted(longestStreak(days), "day")}"
        })
    }
}

@Composable
private fun WeekCard(size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    val days = week(model.state.books, model.today)
    val pages = model.state.goals.unit == GoalUnit.PAGES
    fun amount(read: io.github.alexanderop.papier.feature.reading.DayRead) = if (pages) read.pages else (read.seconds / 60).toInt()
    fun text(amount: Int) = if (pages) counted(amount, "page") else durationText(amount * 60L)
    val total = days.sumOf { amount(it.read) }
    val plan = remember(model.state.books, model.state.goals, model.today) { readingPlan(model.state.books, model.state.goals, model.today) }
    Tile("This week", size, { dispatch(Msg.Nav.Select(Tab.STATS)) }) {
        TileValue(text(total), size == CardSize.SIMPLE)
        if (size == CardSize.SIMPLE) TileNote("since Monday")
        else Bars(days.map { BarData(it.letter, amount(it.read), "${dayText(it.day, model.today)}: ${text(amount(it.read))}", it.day == model.today) }, if (size == CardSize.FULL) 72.dp else 40.dp, goal = model.state.goals.daily)
        if (size == CardSize.FULL) TileNote("Read on ${days.count { it.read.pages > 0 || it.read.seconds > 0 }} of ${days.count { it.day <= model.today }} days")
        if (plan != null) {
            if (size != CardSize.SIMPLE && !plan.yearReached) {
                Text("Reading plan", style = MaterialTheme.typography.labelLarge, color = PapierColors.Primary, fontWeight = FontWeight.Bold)
                TileNote("${plan.amount(plan.thisWeek)} of ${plan.amount(plan.weeklyTarget)} this week")
                ProgressTrack(plan.fraction, PapierColors.Primary)
            }
            TileNote(plan.mission)
            if (size == CardSize.FULL && !plan.yearReached) {
                TileNote("Book goal only · Based on ${plan.amount(plan.typicalBook)} per book${if (plan.estimated) " (estimate)" else " from your recent books"}")
                TileNote("Recent pace: ${plan.amount(plan.recentWeek)} per week · Make up missed days any time this week")
            }
        }
    }
}

@Composable
private fun YearCard(size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    val year = yearProgress(model.state.books, model.state.goals.yearly, model.today)
    val counts = remember(model.state.books, model.today) {
        finished(model.state.books).filter { it.reading.ended?.take(4) == model.today.take(4) }
    }
    val third = size == CardSize.SIMPLE
    Tile("${model.today.take(4)} goal", size, { dispatch(Msg.Nav.Select(Tab.STATS)) }) {
        if (year == null) { TileValue(counted(counts.count { it.book.countsForYearGoal }, "book"), third); TileNote("finished this year") }
        else {
            TileValue("${year.done} of ${year.goal}", third)
            if (!third) ProgressTrack(year.fraction, PapierColors.Primary)
            TileNote(if (third) "books" else year.text)
        }
        TileNote("${counts.count { it.book.readingKind == BookKind.MANGA }} manga · ${counted(counts.count { it.book.readingKind == BookKind.COMIC }, "comic")}")
    }
}

@Composable
private fun NextCard(size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    val books = model.upNext
    val third = size == CardSize.SIMPLE
    if (books.isEmpty()) return Tile("Up next", size, { dispatch(Msg.Nav.Open(Page.Add)) }) { TileValue("Nothing yet", third); TileNote("Add a book you want to read") }
    if (size == CardSize.FULL) return Shelfie("Up next", counted(books.size, "book") + " waiting", books, { dispatch(openShelf(Shelf.WANT)) }, dispatch)
    Tile("Up next", size, { dispatch(Msg.Nav.Open(Page.BookPage(books.first().id))) }) {
        if (!third) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (book in books.take(3)) BookCover(book.title, book.author, book.edition.cover, Modifier.width(38.dp)) }
        Text(books.first().title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        if (third) TileNote(counted(books.size, "book") + " waiting")
    }
}

@Composable
private fun RecentCard(size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    val done = finished(model.state.books).distinctBy { it.book.id }
    val last = done.firstOrNull()
    val third = size == CardSize.SIMPLE
    if (last == null) return Tile("Recently finished", size, { dispatch(Msg.Nav.Select(Tab.LIBRARY)) }) { TileValue("None yet", third); TileNote("Your finished books land here") }
    if (size == CardSize.FULL) return Shelfie("Recently finished", null, done.map { it.book }, { dispatch(openShelf(Shelf.FINISHED)) }, dispatch)
    Tile(if (third) "Finished" else "Recently finished", size, { dispatch(Msg.Nav.Open(Page.BookPage(last.book.id))) }) {
        if (!third) BookCover(last.book.title, last.book.author, last.book.edition.cover, Modifier.width(38.dp))
        Text(last.book.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        last.reading.rating?.let { Stars(it, size = if (third) 11.dp else 14.dp) } ?: last.reading.ended?.let { TileNote(dayText(it, model.today)) }
    }
}

/** A row of covers to swipe through, each opening its book. */
@Composable
private fun Shelfie(title: String, note: String?, books: List<Book>, onAll: () -> Unit, dispatch: (Msg) -> Unit) {
    PapierCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Show all", onClick = onAll).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = PapierColors.Primary, fontWeight = FontWeight.Bold)
                if (note != null) TileNote(note)
            }
            Icon(Icons.ChevronRight, null, tint = PapierColors.MutedForeground)
        }
        ChipRow(Modifier.padding(bottom = 14.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
            items(books.take(12), key = { it.id }) { book ->
                Box(Modifier.width(72.dp).clickable(role = Role.Button) { dispatch(Msg.Nav.Open(Page.BookPage(book.id))) }.semantics { contentDescription = "Open ${book.title}" }) {
                    BookCover(book.title, book.author, book.edition.cover)
                }
            }
        }
    }
}

@Composable
private fun QuoteCard(size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    val one = quoteOfTheDay(model.state.books, model.today)
    if (one == null) return Tile("A quote", size, { dispatch(Msg.Nav.Show(Sheet.WriteNote(null))) }) { TileValue("No quotes yet", size == CardSize.SIMPLE); TileNote("Keep a line you like") }
    Tile("A quote", size, { dispatch(Msg.Nav.Open(Page.BookPage(one.book.id))) }) {
        Text("“${one.note.text}”", fontFamily = FontFamily.Serif, maxLines = when (size) { CardSize.FULL -> 6; CardSize.MEDIUM -> 4; CardSize.SIMPLE -> 3 }, overflow = TextOverflow.Ellipsis,
            style = if (size == CardSize.FULL) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall)
        TileNote(one.book.title)
    }
}


@Composable
private fun ReviewCard(size: CardSize, model: Model, dispatch: (Msg) -> Unit) {
    val review = dailyReview(model.state.books, model.today)
    Tile("Daily Review", size, { dispatch(Msg.Nav.Open(Page.DailyReview)) }) {
        TileValue(when {
            review.quotes == 0 -> "No quotes yet"
            review.remaining.isEmpty() -> "All done"
            else -> "${review.done} of ${review.total}"
        }, size == CardSize.SIMPLE)
        if (review.total > 0) ProgressTrack(review.done.toFloat() / review.total, PapierColors.Primary, animate = false)
        TileNote(when {
            review.quotes == 0 -> "Save a passage to start"
            review.remaining.isEmpty() -> "Come back tomorrow"
            else -> "${review.remaining.size} left today"
        })
    }
}
