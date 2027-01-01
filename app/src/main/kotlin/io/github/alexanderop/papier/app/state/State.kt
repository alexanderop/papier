package io.github.alexanderop.papier.app.state

import io.github.alexanderop.papier.core.Accent
import io.github.alexanderop.papier.core.Book
import io.github.alexanderop.papier.core.subjectKind
import io.github.alexanderop.papier.core.Collection
import io.github.alexanderop.papier.core.MAX_VOLUMES
import io.github.alexanderop.papier.core.MAX_LENGTH
import io.github.alexanderop.papier.core.MAX_SECONDS
import io.github.alexanderop.papier.core.Outcome
import io.github.alexanderop.papier.core.NoteKind
import io.github.alexanderop.papier.core.valid
import io.github.alexanderop.papier.core.Reading
import io.github.alexanderop.papier.core.Shelf
import io.github.alexanderop.papier.core.isbn13
import io.github.alexanderop.papier.core.parseDay
import io.github.alexanderop.papier.core.shelf
import io.github.alexanderop.papier.feature.find.MAX_PILE
import io.github.alexanderop.papier.feature.find.PileItem
import io.github.alexanderop.papier.feature.home.DEFAULT_CARDS
import io.github.alexanderop.papier.feature.home.TodayCard
import io.github.alexanderop.papier.feature.reading.FIRST_GOALS
import io.github.alexanderop.papier.feature.reading.Goals
import io.github.alexanderop.papier.feature.reading.MAX_DAILY_GOAL
import io.github.alexanderop.papier.feature.reading.MAX_YEARLY_GOAL
import io.github.alexanderop.papier.feature.reading.Session
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Raise it with a change an older app cannot read, and add the step from the version before to [MIGRATIONS]. */
const val STATE_VERSION = 4

@Serializable
data class Settings(val accent: Accent = Accent.PAPER, val haptics: Boolean = true)

/** Everything Papier keeps, in one file. Pictures lie beside it, named by `coverKey`. */
@Serializable
data class AppState(
    val app: String = APP,
    val version: Int = STATE_VERSION,
    val books: List<Book> = emptyList(),
    val collections: List<Collection> = emptyList(),
    val goals: Goals = FIRST_GOALS,
    val session: Session? = null,
    val pile: List<PileItem> = emptyList(),
    val today: List<TodayCard> = DEFAULT_CARDS,
    val settings: Settings = Settings(),
)

private const val APP = "papier"

val StateJson = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }

/** The name and the version are always written, though they are defaults: a reader of the file goes by them. */
fun encodeState(state: AppState): String {
    val json = StateJson.encodeToJsonElement(AppState.serializer(), state) as JsonObject
    return JsonObject(mapOf("app" to JsonPrimitive(APP), "version" to JsonPrimitive(STATE_VERSION)) + json).toString()
}

sealed interface Loaded {
    data class Ok(val state: AppState) : Loaded
    data class TooNew(val version: Int) : Loaded
    data class Broken(val why: String) : Loaded
    data object NotPapier : Loaded
}

/** From each version to the next, on the JSON: the classes only know the newest form. */
private val MIGRATIONS: Map<Int, (JsonObject) -> JsonObject> = mapOf(
    // Version 1 books are standalone. The optional volume field defaults to null.
    1 to { old -> JsonObject(old + ("version" to JsonPrimitive(2))) },
    // Version 2 notes have no repetition history, so every quote starts unreviewed.
    2 to { old -> JsonObject(old + ("version" to JsonPrimitive(3))) },
    // Version 3 books have no category override. Subjects provide the initial classification.
    3 to { old -> JsonObject(old + ("version" to JsonPrimitive(4))) },
)

fun loadState(text: String): Loaded {
    var json = runCatching { StateJson.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return Loaded.NotPapier
    if (runCatching { json["app"]?.jsonPrimitive?.content }.getOrNull() != APP) return Loaded.NotPapier
    val version = runCatching { json["version"]?.jsonPrimitive?.intOrNull }.getOrNull() ?: return Loaded.Broken("no version")
    if (version > STATE_VERSION) return Loaded.TooNew(version)
    for (from in version until STATE_VERSION) json = MIGRATIONS[from]?.invoke(json) ?: return Loaded.Broken("no way from version $from")
    return runCatching { StateJson.decodeFromJsonElement(AppState.serializer(), json) }
        .fold({ Loaded.Ok(repaired(if (version < 4) classifyLegacySeries(it) else it)) }, { Loaded.Broken(it.message.orEmpty()) })
}

/** Old series may have catalogue tags on only some volumes. Fill an unclassified slot only
 * when all available evidence in its recorded series agrees. Ordinary numbered novels are not manga. */
private fun classifyLegacySeries(state: AppState): AppState {
    val kinds = state.books.filter { it.volume != null }.groupBy { it.volume?.group }
        .mapValues { (_, volumes) -> volumes.mapNotNull { it.kind ?: subjectKind(it.subjects) }.distinct().singleOrNull() }
    return state.copy(books = state.books.map { book ->
        if (book.kind != null || subjectKind(book.subjects) != null || book.volume == null) book
        else book.copy(kind = kinds[book.volume.group])
    })
}

/**
 * A backup can be edited by hand or written by another version. What the rest of the app relies on (`StateRules` in the
 * tests lists it) is put right here once, so no screen has to check it. A state the app wrote itself comes back equal.
 */
fun repaired(state: AppState): AppState {
    val collections = state.collections.distinctBy { it.id }
    val known = collections.map { it.id }.toSet()
    val slots = mutableSetOf<Pair<String, Int>>()
    val books = state.books.distinctBy { it.id }.map { book ->
        book.copy(
            volume = book.volume?.takeIf {
                it.group.isNotBlank() && it.name.isNotBlank() && it.number in 1..MAX_VOLUMES && slots.add(it.group to it.number)
            },
            collections = book.collections.distinct().filter { it in known },
            edition = book.edition.copy(isbn = book.edition.isbn?.let(::isbn13), length = book.edition.length?.takeIf { it in 1..MAX_LENGTH }),
            readings = book.readings.distinctBy { it.id }.let { all -> all.mapIndexed { index, reading -> repaired(reading, last = index == all.lastIndex) } },
            notes = book.notes.distinctBy { it.id }.map { note ->
                note.copy(repetition = note.repetition?.takeIf { note.kind == NoteKind.QUOTE && it.valid() })
            },
        )
    }
    return state.copy(
        version = STATE_VERSION,
        collections = collections,
        books = books,
        session = state.session?.takeIf { session -> books.any { it.id == session.bookId && it.shelf == Shelf.READING } },
        pile = state.pile.distinctBy { it.isbn }.take(MAX_PILE),
        today = state.today.distinctBy { it.kind },
        goals = state.goals.copy(daily = state.goals.daily?.coerceIn(1, MAX_DAILY_GOAL), yearly = state.goals.yearly?.coerceIn(1, MAX_YEARLY_GOAL)),
    )
}

private fun repaired(reading: Reading, last: Boolean): Reading = reading.copy(
    started = reading.started?.takeIf { parseDay(it) != null },
    ended = reading.ended?.takeIf { parseDay(it) != null && (reading.outcome != null || !last) },
    // Only the last reading can be open: one before it was over when the next began.
    outcome = reading.outcome ?: if (last) null else Outcome.ABANDONED,
    paused = reading.paused && reading.outcome == null && last,
    rating = reading.rating?.takeIf { it in 1..10 },
    entries = reading.entries.distinctBy { it.id }.filter { parseDay(it.day) != null }
        .map { it.copy(position = it.position.coerceIn(0, MAX_LENGTH), seconds = it.seconds.coerceIn(0, MAX_SECONDS)) },
)
