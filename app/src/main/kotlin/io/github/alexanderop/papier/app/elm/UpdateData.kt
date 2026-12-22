package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.core.PHOTO_PREFIX
import io.github.alexanderop.papier.core.coverKey
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.app.state.Loaded
import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.counted
import io.github.alexanderop.papier.feature.library.folded
import io.github.alexanderop.papier.feature.library.withCollection
import io.github.alexanderop.papier.feature.stats.recapText
import io.github.alexanderop.papier.feature.stats.statsOf
import io.github.alexanderop.papier.feature.transfer.ImportAnswer
import io.github.alexanderop.papier.feature.transfer.Imported

internal fun data(msg: Msg.Data, model: Model, env: Env): Next = when (msg) {
    is Msg.Data.Export -> model.only(Cmd.WriteBackup(msg.uri, model.state))
    is Msg.Data.Exported -> model.only(say(if (msg.ok) "Backup saved" else "The backup could not be saved there"))
    is Msg.Data.ReadBackup -> model.only(Cmd.ReadBackup(msg.uri))
    is Msg.Data.BackupRead -> when (val loaded = msg.loaded) {
        is Loaded.Ok -> model.copy(restoring = loaded.state).only()
        is Loaded.TooNew -> model.only(say("This backup is from a newer Papier. Update the app first"))
        is Loaded.Broken -> model.only(say("This backup is damaged. Nothing was changed"))
        Loaded.NotPapier -> model.only(say("This is not a Papier backup"))
    }
    is Msg.Data.Restore -> {
        val state = model.restoring
        when {
            state == null -> model.only()
            !msg.yes -> model.copy(restoring = null).only()
            // The covers arrive as needed: `follow` asks for each one that is not on the phone.
            else -> model.copy(state = state, restoring = null, covers = model.covers + photoKeys(state), nav = Nav(Tab.LIBRARY), lenses = Lenses())
                .only(say("Library replaced: ${counted(state.books.size, "book")}", "Undo", Msg.Data.PutBackState(model.state, state)))
        }
    }
    is Msg.Data.PutBackState ->
        if (model.state != msg.after) model.only(say("Too late to undo: your library has changed since"))
        else model.copy(state = msg.before, nav = Nav(model.nav.tab)).only()
    is Msg.Data.ReadGoodreads -> model.only(Cmd.ReadGoodreads(msg.uri))
    is Msg.Data.GoodreadsRead -> when (val answer = msg.answer) {
        ImportAnswer.NotGoodreads -> model.only(say("This is not a Goodreads export. It is the CSV file of Import and export"))
        is ImportAnswer.Read -> {
            val merged = merged(model.state, answer.books, env.newId)
            val added = merged.books.size - model.state.books.size
            val known = answer.books.size - added
            if (added == 0) model.only(say(if (known == 0) "The file has no books" else "Every book of the file is already here"))
            else model.copy(state = merged, nav = Nav(Tab.LIBRARY), lenses = Lenses()).only(
                feel(Feel.DONE),
                say("Imported ${counted(added, "book")}" + if (known > 0) ", $known already here" else "", "Undo", Msg.Data.PutBackState(model.state, merged)),
            )
        }
    }
    is Msg.Data.ShareRecap -> {
        val stats = statsOf(model.state.books, msg.year)
        model.only(Cmd.Ui(if (msg.picture) UiEvent.SharePicture(stats) else UiEvent.ShareText(recapText(stats))))
    }
    Msg.Data.ShareFailed -> model.only(say("There is no app to share with"))
}

/** The library with the books of an import it does not have yet, and their shelves as collections. */
internal fun merged(state: AppState, books: List<Imported>, newId: () -> String): AppState {
    fun key(book: Book) = folded(book.title) + "|" + folded(book.authors.firstOrNull().orEmpty())
    val isbns = state.books.mapNotNull { it.edition.isbn }.toMutableSet()
    val keys = state.books.map(::key).toMutableSet()
    var collections = state.collections
    val added = books.mapNotNull { (book, shelves) ->
        val isbn = book.edition.isbn
        if (isbn != null && isbn in isbns || key(book) in keys) return@mapNotNull null
        isbn?.let(isbns::add)
        keys += key(book)
        for (shelf in shelves) collections = withCollection(collections, newId(), shelf)
        book.copy(collections = shelves.mapNotNull { shelf -> collections.firstOrNull { folded(it.name) == folded(shelf.take(40).trim()) }?.id }.distinct())
    }
    return state.copy(books = state.books + added, collections = collections)
}

/** The photos of a backup: the reader of the file has put them beside the library already. */
private fun photoKeys(state: AppState): Set<String> =
    state.books.mapNotNull { it.edition.cover }.filter { it.startsWith(PHOTO_PREFIX) }.map(::coverKey).toSet()
