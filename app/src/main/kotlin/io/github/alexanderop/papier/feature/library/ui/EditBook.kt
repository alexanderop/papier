package io.github.alexanderop.papier.feature.library.ui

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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.alexanderop.papier.app.state.StateJson
import io.github.alexanderop.papier.feature.library.BookDraft
import io.github.alexanderop.papier.feature.library.draftOf
import io.github.alexanderop.papier.feature.library.problemOf

private val DraftSaver = androidx.compose.runtime.saveable.Saver<BookDraft, String>(
    save = { StateJson.encodeToString(BookDraft.serializer(), it) }, restore = { StateJson.decodeFromString(BookDraft.serializer(), it) },
)

/** Everything about a book the reader can type. Leaving with changes asks first. */
@Composable
internal fun EditPage(model: Model, page: Page.Edit, dispatch: (Msg) -> Unit) {
    val book = model.book(page.id)
    val start = remember(page) { book?.let(::draftOf) ?: BookDraft(title = page.title, isbn = page.isbn) }
    var draft by rememberSaveable(page, stateSaver = DraftSaver) { mutableStateOf(start) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val leave = { if (draft == start) dispatch(Msg.Nav.Back) else leaving = true }
    BackHandler(draft != start) { leaving = true }
    if (leaving) AlertDialog(
        { leaving = false }, { TextButton({ leaving = false; dispatch(Msg.Nav.Back) }) { Text("Discard") } }, dismissButton = { TextButton({ leaving = false }) { Text("Keep editing") } },
        title = { Text("Discard your changes?") },
    )
    Column(Modifier.fillMaxSize().padding(horizontal = ScreenInset)) {
        DetailHeader(if (book == null) "New book" else "Edit book", leave)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).keyboardPadding().padding(bottom = ScreenBottom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val problem = problemOf(draft).takeIf { tried }
            TextInput(draft.title, { draft = draft.copy(title = it) }, "Title", words = true, error = problem.takeIf { draft.title.isBlank() })
            TextInput(draft.authors, { draft = draft.copy(authors = it) }, "Authors, separated by commas", words = true)
            Text("Type", color = PapierColors.MutedForeground, style = MaterialTheme.typography.labelLarge)
            ChoiceGroup(BookKind.entries, draft.kind ?: subjectKind(draft.subjects.split(',', ';')) ?: BookKind.BOOK,
                { it.label }, { draft = draft.copy(kind = it) })
            if (book?.volume != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(draft.applyKindToSeries, { draft = draft.copy(applyKindToSeries = it) })
                    Text("Apply type to all volumes")
                }
            }
            Text("Format", color = PapierColors.MutedForeground, style = MaterialTheme.typography.labelLarge)
            ChoiceGroup(Format.entries, draft.edition.format, { it.label }, { draft = draft.copy(edition = draft.edition.copy(format = it)) })
            val audio = draft.edition.format == Format.AUDIO
            TextInput(draft.edition.length?.toString().orEmpty(), { text ->
                val length = text.filter(Char::isDigit).take(5).toIntOrNull()?.coerceAtMost(MAX_LENGTH)
                draft = draft.copy(edition = draft.edition.copy(length = length))
            }, if (audio) "Length in minutes" else "Pages", number = true)
            TextInput(draft.isbn, { draft = draft.copy(isbn = it.take(20)) }, "ISBN", error = problem.takeIf { draft.title.isNotBlank() })
            TextInput(draft.edition.publisher.orEmpty(), { draft = draft.copy(edition = draft.edition.copy(publisher = it.ifEmpty { null })) }, "Publisher", words = true)
            TextInput(draft.edition.published.orEmpty(), { draft = draft.copy(edition = draft.edition.copy(published = it.ifEmpty { null })) }, "Published")
            TextInput(draft.subjects, { draft = draft.copy(subjects = it) }, "Subjects, separated by commas", words = true)
            TextInput(draft.description, { draft = draft.copy(description = it) }, "Description", lines = 4)
            PrimaryButton(if (book == null) "Add to library" else "Save book", { tried = true; dispatch(Msg.Books.Save(page.id, draft)) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun CollectionsSheet(model: Model, sheet: Sheet.Collections, dispatch: (Msg) -> Unit) {
    val book = model.book(sheet.book) ?: return
    var name by rememberSaveable { mutableStateOf("") }
    val add = { if (name.isNotBlank()) { dispatch(Msg.Books.AddCollection(book.id, name)); name = "" } }
    AppSheet("Collections", { dispatch(Msg.Nav.CloseSheet) }) {
        Text("Your own shelves. A book can be in several.", color = PapierColors.MutedForeground)
        for (one in model.state.collections) Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Checkbox) { dispatch(Msg.Books.ToggleCollection(book.id, one.id)) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(one.id in book.collections, null, Modifier.padding(end = 12.dp))
                Text(one.name)
            }
            IconButton({ dispatch(Msg.Books.DeleteCollection(one.id)) }) { Icon(Icons.Trash, contentDescription = "Delete the collection ${one.name}", tint = PapierColors.MutedForeground) }
        }
        TextInput(name, { name = it.take(MAX_COLLECTION_NAME) }, "New collection", words = true, onDone = add)
        PrimaryButton("Create and add", add, Modifier.fillMaxWidth(), enabled = name.isNotBlank())
    }
}

/** Another picture for the book: from another edition, a photo of the copy in hand, or the title on cloth. */
@Composable
internal fun CoverSheet(model: Model, sheet: Sheet.Cover, dispatch: (Msg) -> Unit) {
    val book = model.book(sheet.book) ?: return
    AppSheet("Cover", { dispatch(Msg.Nav.CloseSheet) }) {
        PrimaryButton("Photograph your copy", { dispatch(Msg.Find.Capture(CaptureFor.Cover(book.id, ""))) }, Modifier.fillMaxWidth(), Icons.Camera)
        if (book.edition.cover != null) SecondaryButton("Use the title instead", { dispatch(Msg.Books.PickCover(book.id, null)) }, Modifier.fillMaxWidth(), Icons.Book)
        val choices = sheet.choices
        when {
            choices == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { CircularProgressIndicator(Modifier.size(24.dp)); Text("Looking for other editions") }
            choices.isEmpty() -> Text("No covers of other editions found.", color = PapierColors.MutedForeground)
            else -> {
                Text("Other editions", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    choices.forEachIndexed { index, cover ->
                        Box(Modifier.width(84.dp).semantics { contentDescription = "Cover ${index + 1} of ${choices.size}" }.clickable(role = Role.Button) { dispatch(Msg.Books.PickCover(book.id, cover)) }) { BookCover(book.title, book.author, cover) }
                    }
                }
            }
        }
    }
}
