package io.github.alexanderop.papier.feature.shell.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/** The round button of every tab: what a reader does with a book in the other hand. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickActions(model: Model, dispatch: (Msg) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        FilledIconButton({ open = true }, Modifier.size(56.dp)) { Icon(Icons.Plus, contentDescription = "Quick actions", modifier = Modifier.size(32.dp)) }
    }
    if (!open) return
    fun send(msg: Msg) { open = false; dispatch(msg) }
    ModalBottomSheet({ open = false }, sheetState = rememberFullSheetState(), containerColor = PapierColors.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text("Quick actions", Modifier.padding(horizontal = 20.dp, vertical = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            val book = model.readingNow.firstOrNull()
            val session = model.state.session
            if (session != null) ActionRow(Icons.Clock, "Open session", { send(Msg.Nav.Open(Page.SessionPage)) }, model.book(session.bookId)?.title, inset = 20.dp)
            if (book != null) {
                ActionRow(Icons.Bookmark, "Log progress", { send(Msg.Nav.Show(Sheet.Log(book.id))) }, book.title, inset = 20.dp)
                if (session == null) ActionRow(Icons.Play, "Start session", { send(Msg.Session.Start(book.id)) }, book.title, inset = 20.dp)
            }
            ActionRow(Icons.Barcode, "Scan a book", { send(Msg.Find.Scan(ScanMode.ONE)) }, inset = 20.dp)
            ActionRow(Icons.Layers, if (model.state.pile.isEmpty()) "Scan a whole shelf" else "Continue your pile", { send(if (model.state.pile.isEmpty()) Msg.Find.Scan(ScanMode.PILE) else Msg.Nav.Open(Page.Pile)) }, inset = 20.dp)
            ActionRow(Icons.Search, "Search for a book", { send(Msg.Nav.Open(Page.Add)) }, inset = 20.dp)
            if (model.state.books.isNotEmpty()) ActionRow(Icons.Quote, "Keep a quote", { send(Msg.Nav.Show(Sheet.WriteNote(null))) }, inset = 20.dp)
        }
    }
}
