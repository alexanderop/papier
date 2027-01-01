package io.github.alexanderop.papier.feature.stats.ui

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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.alexanderop.papier.feature.reading.streak
import io.github.alexanderop.papier.feature.reading.readingDays
import io.github.alexanderop.papier.feature.stats.Finished
import io.github.alexanderop.papier.feature.stats.Named
import io.github.alexanderop.papier.feature.stats.Stats
import io.github.alexanderop.papier.feature.stats.bookshelf
import io.github.alexanderop.papier.feature.stats.calendar
import io.github.alexanderop.papier.feature.stats.lengthOf
import io.github.alexanderop.papier.feature.stats.statsOf
import io.github.alexanderop.papier.feature.stats.yearProgress
import io.github.alexanderop.papier.feature.stats.years

@Composable
internal fun StatsScreen(model: Model, dispatch: (Msg) -> Unit, medals: @Composable () -> Unit) {
    val year = model.shownYear
    val books = model.state.books
    val stats = remember(books, year) { statsOf(books, year) }
    val years = remember(books, model.today) { years(books, model.today) }
    val currentYear = model.today.take(4).toIntOrNull()
    val nextYear = currentYear?.plus(1)
    val goal = model.state.goals.yearly.takeIf { year != null && (year == currentYear || year == nextYear) }
    val slots = remember(books, year, goal) { if (year == null) emptyList() else bookshelf(books, year, goal) }
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val columns = if (largeText()) 3 else if (width < 360.dp) 4 else 5
    val shelfRows = slots.chunked(columns)
    var shelfExpanded by rememberSaveable(year) { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = ScreenInset, end = ScreenInset, bottom = ScreenBottom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "header") {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScreenTitle("Stats", Modifier.weight(1f))
                    if (!stats.empty) IconButton({ dispatch(Msg.Data.ShareRecap(year, picture = true)) }) { Icon(Icons.Share, contentDescription = "Share ${year ?: "all years"} as a picture") }
                }
                val choices = (listOfNotNull(nextYear) + years).distinct() + listOf(null)
                ChipRow(selected = choices.indexOf(year), contentPadding = PaddingValues(0.dp)) {
                    items(choices.size) { index -> FilterChip(year == choices[index], { dispatch(Msg.Nav.ShowYear(choices[index])) }, { Text(choices[index]?.toString() ?: "All years") }) }
                }
            }
        }
        item(key = "medals") { medals() }
        if (!stats.empty) item(key = "total") { Total(stats, model) }
        if (year != null && (slots.isNotEmpty() || year == currentYear || year == nextYear)) {
            item(key = "shelf-header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("$year bookshelf")
                    Text(if (goal == null) "${counted(stats.booksFinished, "book")} finished" else "${stats.booksFinished} of ${counted(goal, "book")}", color = PapierColors.MutedForeground)
                    TileNote("${counted(stats.mangaFinished, "manga volume")} · ${counted(stats.comicsFinished, "comic")} finished separately")
                    if (year == nextYear) TileNote("Plan ahead · Uses your yearly goal in Settings")
                    if (goal == null && (year == currentYear || year == nextYear)) SecondaryButton("Set yearly goal", { dispatch(Msg.Nav.Open(Page.Settings)) })
                }
            }
            items(if (shelfExpanded) shelfRows.size else minOf(2, shelfRows.size), key = { "shelf-$it" }) { index ->
                ShelfRow(shelfRows[index], columns, dispatch)
            }
            if (shelfRows.size > 2) item(key = "shelf-expand") {
                SecondaryButton(if (shelfExpanded) "Show less" else "Show all ${slots.size} slots", { shelfExpanded = !shelfExpanded })
            }
        }
        if (stats.empty) {
            item(key = "empty") { EmptyPanel("Nothing read ${if (year == null) "yet" else "in $year"}", "Log your reading and this page fills with your year in books.") }
            return@LazyColumn
        }
        item(key = "bars") {
            Panel(if (year == null) "Books by year" else "Books by month") {
                Bars(stats.bars.map { BarData(it.label, it.books, "${it.name}: ${counted(it.books, "book")}, ${counted(it.pages, "page")}") }, 96.dp)
            }
        }
        if (stats.mangaFinished > 0) item(key = "manga-bars") {
            Panel(if (year == null) "Manga by year" else "Manga by month") {
                Bars(stats.bars.map { BarData(it.label, it.manga, "${it.name}: ${counted(it.manga, "manga volume")}") }, 72.dp)
            }
        }
        if (stats.comicsFinished > 0) item(key = "comic-bars") {
            Panel(if (year == null) "Comics by year" else "Comics by month") {
                Bars(stats.bars.map { BarData(it.label, it.comics, "${it.name}: ${counted(it.comics, "comic")}") }, 72.dp)
            }
        }
        if (year != null) item(key = "days") { Panel("Days with a book") { Calendar(model, year); TileNote("${counted(stats.activeDays, "day")} read, longest streak ${counted(stats.longestStreak, "day")}") } }
        if (stats.averageRating != null) item(key = "ratings") {
            Panel("Your ratings") {
                Text("%.1f".format(java.util.Locale.US, stats.averageRating / 2) + " stars on average", fontWeight = FontWeight.SemiBold)
                Bars(stats.ratings.mapIndexed { index, count -> BarData("${index + 1}", count, "${counted(index + 1, "star")}: ${counted(count, "book")}") }, 56.dp)
            }
        }
        if (stats.authors.isNotEmpty()) item(key = "authors") { Panel("Most read authors") { Ranking(stats.authors) } }
        if (stats.subjects.isNotEmpty()) item(key = "subjects") { Panel("Subjects") { Ranking(stats.subjects) } }
        if (stats.formats.size > 1) item(key = "formats") { Panel("Formats") { Ranking(stats.formats) } }
        if (stats.longest != null || stats.fastest != null) item(key = "extremes") {
            Panel("Extremes") {
                stats.longest?.let { Extreme("Longest", it, counted(lengthOf(it) ?: 0, "page"), dispatch) }
                stats.fastest?.let { (one, days) -> Extreme("Fastest", one, counted(days, "day"), dispatch) }
            }
        }
        item(key = "share") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Share picture", { dispatch(Msg.Data.ShareRecap(year, picture = true)) }, icon = Icons.Picture)
                SecondaryButton("Share as text", { dispatch(Msg.Data.ShareRecap(year, picture = false)) }, icon = Icons.Share)
            }
        }
    }
}

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) = PapierCard(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = PapierColors.Primary, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun Total(stats: Stats, model: Model) {
    HeroCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("${counted(stats.booksFinished, "book")} finished", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            TileNote("${counted(stats.mangaFinished, "manga volume")} · ${counted(stats.comicsFinished, "comic")} finished")
            val goal = if (stats.year?.toString() == model.today.take(4)) yearProgress(model.state.books, model.state.goals.yearly, model.today) else null
            if (goal != null) { ProgressTrack(goal.fraction, PapierColors.Primary, height = 8.dp); Text("${goal.done} of ${goal.goal} · ${goal.text}", color = PapierColors.MutedForeground) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Figure(grouped(stats.pages), "pages")
                Figure(durationText(stats.seconds), "with a book")
                if (stats.year?.toString() == model.today.take(4)) Figure(counted(streak(readingDays(model.state.books).keys, model.today), "day"), "current streak")
                else Figure(counted(stats.longestStreak, "day"), "longest streak")
            }
        }
    }
}

private val Square = 13.dp
private val Gap = 3.dp

/** A square a day, a column a week. It opens on the latest weeks. */
@Composable
private fun Calendar(model: Model, year: Int) {
    val weeks = remember(model.state.books, year, model.today) { calendar(model.state.books, year, model.today) }
    val scroll = rememberScrollState(Int.MAX_VALUE)
    val full = PapierColors.Primary
    val days = weeks.sumOf { week -> week.count { (it?.level ?: 0) > 0 } }
    Box(Modifier.fillMaxWidth().scrollFade(scroll).horizontalScroll(scroll)) {
        Canvas(Modifier.size((Square + Gap) * weeks.size, (Square + Gap) * 7).semantics { contentDescription = "Calendar of $year: read on ${counted(days, "day")}" }) {
            weeks.forEachIndexed { column, week ->
                week.forEachIndexed { row, square ->
                    if (square != null) drawRoundRect(
                        if (square.level == 0) PapierColors.Muted else full.copy(alpha = 0.22f + 0.26f * (square.level - 1)),
                        Offset((Square + Gap).toPx() * column, (Square + Gap).toPx() * row), Size(Square.toPx(), Square.toPx()), CornerRadius(3.dp.toPx()),
                    )
                }
            }
        }
    }
}

@Composable
private fun Ranking(names: List<Named>) {
    val top = names.maxOf { it.count }
    for (one in names) Column(Modifier.semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row { Text(one.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(counted(one.count, "book"), color = PapierColors.MutedForeground) }
        ProgressTrack(one.count.toFloat() / top, PapierColors.Primary, height = 5.dp)
    }
}

@Composable
private fun Extreme(label: String, one: Finished, value: String, dispatch: (Msg) -> Unit) {
    val book = one.book
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { dispatch(Msg.Nav.Open(Page.BookPage(book.id))) }.heightIn(min = 56.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        BookCover(book.title, book.author, book.edition.cover, Modifier.width(36.dp))
        Column(Modifier.weight(1f)) { Text(book.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis); TileNote("$label · $value") }
    }
}

/** One shelf at a time: large goals do not compose hundreds of covers offscreen. */
@Composable
private fun ShelfRow(slots: List<Finished?>, columns: Int, dispatch: (Msg) -> Unit) {
    PapierCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (one in slots) {
                    if (one == null) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).border(1.dp, PapierColors.MutedForeground.copy(alpha = 0.4f), RoundedCornerShape(5.dp)).background(PapierColors.Muted.copy(alpha = 0.3f), RoundedCornerShape(5.dp)).semantics { contentDescription = "Empty bookshelf slot" })
                        }
                    } else {
                        val book = one.book
                        Column(Modifier.weight(1f).clickable(role = Role.Button) { dispatch(Msg.Nav.Open(Page.BookPage(book.id))) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            BookCover(book.title, book.author, book.edition.cover, Modifier.fillMaxWidth())
                            Text(book.title, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                repeat(columns - slots.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.fillMaxWidth().padding(top = 5.dp).height(3.dp).background(PapierColors.Muted))
        }
    }
}
