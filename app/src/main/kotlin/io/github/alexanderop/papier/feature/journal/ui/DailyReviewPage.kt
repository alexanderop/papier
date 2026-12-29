package io.github.alexanderop.papier.feature.journal.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.core.ui.*
import io.github.alexanderop.papier.feature.journal.ReviewChoice
import io.github.alexanderop.papier.feature.journal.dailyReview
import io.github.alexanderop.papier.feature.journal.rateQuote

/** Review one saved quote at a time; the next due day is set by the reader's feedback. */
@Composable
internal fun DailyReviewPage(model: Model, dispatch: (Msg) -> Unit) {
    val review = dailyReview(model.state.books, model.today)
    val current = review.remaining.firstOrNull()
    Column(Modifier.fillMaxSize().padding(horizontal = ScreenInset)) {
        DetailHeader("Daily Review") { dispatch(Msg.Nav.Back) }
        key(current?.book?.id, current?.note?.id) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = ScreenBottom),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (review.quotes == 0) {
                    EmptyPanel("No quotes yet", "Keep a line from a book and it will appear in your daily review.") {
                        if (model.state.books.isNotEmpty()) PrimaryButton("Add quote", { dispatch(Msg.Nav.Show(Sheet.WriteNote(null))) }, Modifier.fillMaxWidth(), Icons.Quote)
                        else PrimaryButton("Add a book first", { dispatch(Msg.Nav.Open(Page.Add)) }, Modifier.fillMaxWidth(), Icons.Plus)
                    }
                } else if (current == null) {
                    EmptyPanel("All caught up", if (review.done == 0) "No quotes are due today. Come back another day." else "${review.done} reviewed today. Come back tomorrow.") {
                        PrimaryButton("Done", { dispatch(Msg.Nav.Back) }, Modifier.fillMaxWidth(), Icons.Check)
                    }
                } else {
                    Text("${review.done} of ${review.total} reviewed", fontWeight = FontWeight.SemiBold)
                    ProgressTrack(review.done.toFloat() / review.total, PapierColors.Primary, animate = false)
                    PapierCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(current.book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (current.book.author.isNotBlank()) TileNote(current.book.author)
                            Text("“${current.note.text}”", style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Serif)
                            current.note.position?.let { TileNote(if (current.book.edition.format == Format.AUDIO) "Minute $it" else "Page $it") }
                        }
                    }
                    Text("What do you take away from this quote?", style = MaterialTheme.typography.titleMedium)
                    TileNote("How soon would you like to see it again?")
                    fun rate(choice: ReviewChoice) = dispatch(Msg.Notes.Review(current.book.id, current.note.id, model.today, choice))
                    SecondaryButton("Again tomorrow", { rate(ReviewChoice.AGAIN) }, Modifier.fillMaxWidth())
                    SecondaryButton("Later · 3 days", { rate(ReviewChoice.LATER) }, Modifier.fillMaxWidth())
                    val interval = rateQuote(current.note.repetition, model.today, ReviewChoice.REMEMBERED).intervalDays
                    PrimaryButton("Remembered · ${counted(interval, "day")}", { rate(ReviewChoice.REMEMBERED) }, Modifier.fillMaxWidth(), Icons.Check)
                }
            }
        }
    }
}
