package io.github.alexanderop.papier.feature.reading.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alexanderop.papier.app.elm.Model
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.Sheet
import io.github.alexanderop.papier.app.elm.book
import io.github.alexanderop.papier.app.elm.sessionSeconds
import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.core.author
import io.github.alexanderop.papier.core.clockText
import io.github.alexanderop.papier.core.durationText
import io.github.alexanderop.papier.core.ui.BookCover
import io.github.alexanderop.papier.core.ui.ConfirmButton
import io.github.alexanderop.papier.core.ui.DetailHeader
import io.github.alexanderop.papier.core.ui.Icons
import io.github.alexanderop.papier.core.ui.PapierColors
import io.github.alexanderop.papier.core.ui.PrimaryButton
import io.github.alexanderop.papier.core.ui.ScreenInset
import io.github.alexanderop.papier.core.ui.SecondaryButton
import io.github.alexanderop.papier.core.ui.TabularNumbers
import io.github.alexanderop.papier.feature.reading.progressText

/** A quiet page: the book, the clock, and the two things a reader wants while reading. Back leaves the clock running. */
@Composable
internal fun SessionScreen(model: Model, dispatch: (Msg) -> Unit) {
    val session = model.state.session ?: return
    val book = model.book(session.bookId) ?: return
    val running = session.since != null
    val seconds = model.sessionSeconds()
    Column(Modifier.fillMaxSize().padding(horizontal = ScreenInset)) {
        DetailHeader("Reading session") { dispatch(Msg.Nav.Back) }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        ) {
            BookCover(book.title, book.author, book.edition.cover, Modifier.widthIn(max = 168.dp))
            Text(book.title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            progressText(book)?.let { Text(it, color = PapierColors.MutedForeground, textAlign = TextAlign.Center) }
            Text(
                clockText(seconds),
                Modifier.fillMaxWidth().semantics { contentDescription = "${if (running) "Reading for" else "Paused at"} ${durationText(seconds)}" },
                style = TabularNumbers, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 72.sp),
                color = if (running) PapierColors.Foreground else PapierColors.MutedForeground,
            )
            Text(if (running) "Put the phone away. The clock keeps going." else "Paused", color = PapierColors.MutedForeground, textAlign = TextAlign.Center)
        }
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Done reading", { dispatch(Msg.Session.Stop) }, Modifier.fillMaxWidth(), Icons.Check)
            SecondaryButton(if (running) "Pause" else "Continue", { dispatch(if (running) Msg.Session.Pause else Msg.Session.Resume) }, Modifier.fillMaxWidth(), if (running) Icons.Pause else Icons.Play)
            SecondaryButton("Keep a quote", { dispatch(Msg.Nav.Show(Sheet.WriteNote(book.id, kind = NoteKind.QUOTE))) }, Modifier.fillMaxWidth(), Icons.Quote)
            ConfirmButton("Discard session", "Tap again to discard", { dispatch(Msg.Session.Discard) }, Modifier.fillMaxWidth(), ghost = true)
        }
    }
}
