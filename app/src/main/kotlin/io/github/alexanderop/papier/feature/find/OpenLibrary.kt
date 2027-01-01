package io.github.alexanderop.papier.feature.find

import io.github.alexanderop.papier.core.Edition
import io.github.alexanderop.papier.core.MAX_TEXT
import io.github.alexanderop.papier.core.MAX_TITLE
import io.github.alexanderop.papier.core.clean
import io.github.alexanderop.papier.core.isbn13
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/*
 * What Open Library's answers mean. Anybody can edit the catalogue, so nothing in it is taken for granted: a field can
 * be missing, of another type or nonsense, and then it is left out instead of failing the whole book.
 */

const val SEARCH_LIMIT = 25

const val SEARCH_FIELDS = "key,title,author_name,first_publish_year,cover_i,number_of_pages_median,subject," +
    "editions,editions.key,editions.title,editions.subtitle,editions.isbn,editions.cover_i,editions.language,editions.publisher,editions.publish_date"

fun coverById(id: Int): String = "https://covers.openlibrary.org/b/id/$id-L.jpg"

/** For a book that came without a cover id. `default=false` answers 404 instead of a blank picture. */
fun coverByIsbn(isbn: String): String = "https://covers.openlibrary.org/b/isbn/$isbn-L.jpg?default=false"

/** The small picture of a result, and the large one's address for everything else. */
fun thumbnail(cover: String): String = cover.replace("-L.jpg", "-M.jpg")

private val lenient = Json { ignoreUnknownKeys = true; isLenient = true }

private fun parse(body: String?): JsonObject? = body?.let { runCatching { lenient.parseToJsonElement(it) as? JsonObject }.getOrNull() }
private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.let { clean(it, MAX_TITLE) }?.ifEmpty { null }
private fun JsonObject.number(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
private fun JsonObject.list(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()
private fun JsonObject.texts(key: String): List<String> = list(key).mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.let { text -> clean(text, MAX_TITLE) }?.ifEmpty { null } }

/** A search's status and body. Status 0 is no connection. */
fun searchAnswer(status: Int, body: String?, scannedIsbn: String? = null): SearchAnswer {
    if (status == 0) return SearchAnswer.Offline
    val docs = parse(body)?.takeIf { status == 200 && it["docs"] is JsonArray } ?: return SearchAnswer.Failed
    return SearchAnswer.Found(docs.list("docs").mapNotNull { (it as? JsonObject)?.let { doc -> candidate(doc, scannedIsbn) } })
}

/** The work of one search result in the edition that matched best: the language asked for, or the ISBN scanned. */
private fun candidate(doc: JsonObject, scannedIsbn: String?): Candidate? {
    val edition = (doc["editions"] as? JsonObject)?.list("docs")?.firstOrNull() as? JsonObject
    val title = edition?.text("title") ?: doc.text("title") ?: return null
    val subtitle = edition?.text("subtitle")
    val length = sensibleLength(doc.number("number_of_pages_median"))
    val publisher = edition?.texts("publisher")?.firstOrNull()
    val editionCover = edition?.number("cover_i")?.takeIf { it > 0 }?.let(::coverById)
    val workCover = doc.number("cover_i")?.takeIf { it > 0 }?.let(::coverById)
    return Candidate(
        title = if (subtitle != null && VOLUME.containsMatchIn(subtitle) && !VOLUME.containsMatchIn(title)) {
            clean("$title: $subtitle", MAX_TITLE)
        } else title,
        authors = doc.texts("author_name").distinct().take(MAX_AUTHORS),
        edition = Edition(
            isbn = edition?.texts("isbn")?.firstNotNullOfOrNull(::isbn13),
            length = length,
            rough = length != null,
            publisher = publisher,
            published = edition?.texts("publish_date")?.firstOrNull(),
            language = edition?.texts("language")?.firstOrNull(),
            cover = editionCover ?: when {
                scannedIsbn == null -> workCover
                scannedIsbn.startsWith("9783") -> null // Prefer the German edition over another language's cover.
                publisher?.startsWith("Seven Seas Entertainment") == true && workCover == null ->
                    "https://images.penguinrandomhouse.com/cover/700jpg/$scannedIsbn"
                else -> workCover
            },
        ),
        subjects = cleanSubjects(doc.texts("subject")),
        kind = io.github.alexanderop.papier.core.subjectKind(doc.texts("subject")),
        work = doc.text("key"),
        firstPublished = doc.number("first_publish_year"),
        source = edition?.text("key"),
    )
}

private val VOLUME = Regex("""\b(?:vol\.?|volume|band|bd\.)\s*\d+""", RegexOption.IGNORE_CASE)

private const val MAX_AUTHORS = 5
private const val MAX_SUBJECTS = 6

/** Tags of bots ("nyt:mass-market=2021"), shelf codes and duplicates go; "Fiction, science fiction, general" is its last real word. */
fun cleanSubjects(raw: List<String>): List<String> = raw.asSequence()
    .filterNot { ':' in it || '=' in it || '(' in it || it.length > MAX_SUBJECT || NOISE.containsMatchIn(it) }
    .map { subject ->
        val parts = subject.split(',', '/').map { it.trim() }.filterNot { it.equals("general", ignoreCase = true) || it.isEmpty() }
        parts.lastOrNull().orEmpty().trimEnd('.').lowercase().replaceFirstChar { it.uppercase() }
    }
    .filter { it.length > 2 }
    .distinct()
    .take(MAX_SUBJECTS)
    .toList()

private const val MAX_SUBJECT = 45
private val NOISE = Regex("bestseller|reviewed|award|large type|in library|protected daisy|accessible book|open library|long now|reading level", RegexOption.IGNORE_CASE)

/** The exact length, the binding and maybe a description, from `/books/<id>.json` or `/isbn/<isbn>.json`. */
fun editionDetails(body: String?): Details {
    val record = parse(body) ?: return Details()
    val audio = record.text("physical_format")?.let { AUDIO.containsMatchIn(it) } == true
    return Details(
        // The pages of an audiobook record are those of some print edition, not its minutes.
        length = if (audio) null else printPages(record),
        description = description(record),
        audio = audio,
        cover = record.list("covers").firstNotNullOfOrNull { (it as? JsonPrimitive)?.intOrNull?.takeIf { id -> id > 0 } }?.let(::coverById),
    )
}

private fun printPages(record: JsonObject): Int? {
    val pagination = record.text("pagination")
    val count = sensibleLength(record.number("number_of_pages")) ?: return sensibleLength(pagination?.toIntOrNull())
    // "152, [39] p." counts only the first section in number_of_pages. Keep the work estimate.
    if (pagination?.startsWith("$count, [") == true) return null
    return count
}

private val AUDIO = Regex("audio|\\bcd\\b|mp3", RegexOption.IGNORE_CASE)

/** The work's description, or where a merged work moved to. */
data class WorkRecord(val description: String?, val movedTo: String?)

fun workRecord(body: String?): WorkRecord {
    val record = parse(body) ?: return WorkRecord(null, null)
    return WorkRecord(description(record), record.text("location")?.takeIf { WORK.matches(it) })
}

private val WORK = Regex("/works/OL\\d+W")
private val RECORD = Regex("/(works|books)/OL\\d+[WM]")

/** Only a record's own address is ever asked for: what a catalogue calls a key is somebody's text. */
fun isRecord(key: String): Boolean = RECORD.matches(key)

/** Either a text or `{"type": "/type/text", "value": …}`, with the source links the wiki adds at the end cut off. */
private fun description(record: JsonObject): String? {
    val raw = when (val value = record["description"]) {
        is JsonPrimitive -> value.contentOrNull
        is JsonObject -> (value["value"] as? JsonPrimitive)?.contentOrNull
        else -> null
    } ?: return null
    val text = raw.replace("\r\n", "\n").substringBefore("\n----------").replace(Regex("\\(?\\[source]\\[\\d+]\\)?", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1").replace(Regex("(?m)^\\s*\\[\\d+]:.*$"), "")
    return clean(text, MAX_TEXT).ifEmpty { null }
}

/** The covers of a work's editions, each once, from `/works/<id>/editions.json`. */
fun editionCovers(body: String?): List<String> =
    parse(body)?.list("entries").orEmpty()
        .flatMap { entry -> (entry as? JsonObject)?.list("covers").orEmpty().take(1) }
        .mapNotNull { (it as? JsonPrimitive)?.intOrNull?.takeIf { id -> id > 0 } }
        .distinct().take(MAX_COVER_CHOICES).map(::coverById)

private const val MAX_COVER_CHOICES = 24
