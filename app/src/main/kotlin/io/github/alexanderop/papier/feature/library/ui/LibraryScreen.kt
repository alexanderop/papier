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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import io.github.alexanderop.papier.feature.library.LibraryView
import io.github.alexanderop.papier.feature.library.Sort
import io.github.alexanderop.papier.feature.library.visible
import io.github.alexanderop.papier.feature.reading.fraction
import io.github.alexanderop.papier.feature.reading.position

/** Every book, as covers on a shelf. Search, shelf, collection and order stay as they were on the next visit. */
@Composable
internal fun LibraryScreen(model: Model, dispatch: (Msg) -> Unit) {
    val view = model.lenses.library
    fun show(next: LibraryView) = dispatch(Msg.Nav.ShowLibrary(next))
    val books = visible(model.state.books, view)
    LazyVerticalGrid(
        GridCells.Adaptive(if (largeText()) 140.dp else 104.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = ScreenInset, end = ScreenInset, bottom = ScreenBottom),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScreenTitle("Library", Modifier.weight(1f))
                    TextButton({ dispatch(Msg.Nav.Open(Page.Add)) }) { LeadingIcon(Icons.Plus); Text("Add book") }
                }
                if (model.state.books.isNotEmpty()) {
                    TextInput(view.query, { show(view.copy(query = it)) }, "Search your library", action = ImeAction.Search, leading = Icons.Search,
                        trailing = if (view.query.isEmpty()) null else ({ IconButton({ show(view.copy(query = "")) }) { Icon(Icons.Close, "Clear search") } }))
                    val shelves = listOf<Shelf?>(null) + Shelf.entries
                    ChipRow(selected = shelves.indexOf(view.shelf), contentPadding = PaddingValues(0.dp)) {
                        items(shelves.size) { index ->
                            val shelf = shelves[index]
                            val count = if (shelf == null) model.state.books.size else model.on(shelf).size
                            FilterChip(view.shelf == shelf, { show(view.copy(shelf = shelf)) }, { Text("${shelf?.label ?: "All"} · $count") })
                        }
                    }
                    if (model.state.collections.isNotEmpty()) ChipRow(selected = model.state.collections.indexOfFirst { it.id == view.collection }.takeIf { it >= 0 }, contentPadding = PaddingValues(0.dp)) {
                        items(model.state.collections.size) { index ->
                            val one = model.state.collections[index]
                            FilterChip(view.collection == one.id, { show(view.copy(collection = if (view.collection == one.id) null else one.id)) },
                                { Text(one.name, Modifier.widthIn(max = ChipLabelMax), maxLines = 1, overflow = TextOverflow.Ellipsis) }, leadingIcon = { Icon(Icons.Layers, null, Modifier.size(18.dp)) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(counted(books.size, "book"), Modifier.weight(1f), color = PapierColors.MutedForeground)
                        SortMenu(view.sort) { show(view.copy(sort = it)) }
                    }
                }
            }
        }
        if (model.state.books.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyPanel("An empty shelf", "Scan the barcodes of the books around you, one after the other, or search for a title.") {
                PrimaryButton("Scan a shelf", { dispatch(Msg.Find.Scan(ScanMode.PILE)) }, icon = Icons.Barcode)
                SecondaryButton("Search", { dispatch(Msg.Nav.Open(Page.Add)) }, Modifier.heightIn(min = ButtonHeight), Icons.Search)
            }
        } else if (books.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
            EmptyPanel("No book here", if (view.query.isBlank()) "This shelf is empty." else "Nothing in your library matches “${view.query.trim()}”.") {
                SecondaryButton("Show all books", { show(LibraryView(sort = view.sort)) })
                if (view.query.isNotBlank()) SecondaryButton("Search online", { dispatch(Msg.Find.Type(view.query)); dispatch(Msg.Nav.Open(Page.Add)); dispatch(Msg.Find.Submit) }, icon = Icons.Search)
            }
        }
        val grouped = view.shelf == null && view.collection == null && view.query.isBlank()
        val groups = if (grouped) books.filter { it.volume != null }.groupBy { it.volume?.group } else emptyMap()
        val tiles = if (grouped)
            books.distinctBy { it.volume?.group?.let { group -> "series:$group" } ?: "book:${it.id}" } else books
        items(tiles, key = { it.id }) { book ->
            val group = book.volume?.group
            if (group != null && grouped) {
                SeriesTile(groups[group].orEmpty().sortedBy { it.volume?.number }) { dispatch(Msg.Nav.Open(Page.Series(group))) }
            } else CoverTile(book) { dispatch(Msg.Nav.Open(Page.BookPage(book.id))) }
        }
    }
}

@Composable
private fun SortMenu(sort: Sort, choose: (Sort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }) { Text("Sort: ${sort.label}"); Icon(Icons.ChevronDown, null, Modifier.padding(start = 4.dp).size(18.dp)) }
        DropdownMenu(open, { open = false }) {
            for (one in Sort.entries) DropdownMenuItem({ Text(one.label) }, { open = false; choose(one) }, trailingIcon = { if (one == sort) Icon(Icons.Check, "Selected") })
        }
    }
}

@Composable
private fun CoverTile(book: Book, onClick: () -> Unit) {
    Column(Modifier.clickable(role = Role.Button, onClickLabel = "Open the book", onClick = onClick), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        BookCover(book.title, book.author, book.edition.cover, Modifier.fillMaxWidth())
        val reading = book.current
        val share = reading?.let { fraction(position(it), book.edition.length) }
        if (share != null) ProgressTrack(share, PapierColors.Primary, height = 4.dp)
        Text(book.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        book.rating?.let { Stars(it, size = 12.dp) } ?: if (book.author.isNotEmpty()) TileNote(book.author) else Unit
    }
}
