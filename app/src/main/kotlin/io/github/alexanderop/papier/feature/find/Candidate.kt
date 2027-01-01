package io.github.alexanderop.papier.feature.find

import io.github.alexanderop.papier.core.BookKind
import io.github.alexanderop.papier.core.Edition
import io.github.alexanderop.papier.core.MAX_LENGTH
import kotlinx.serialization.Serializable

/** A book a catalogue knows, before the reader puts it on a shelf. */
@Serializable
data class Candidate(
    val title: String,
    val authors: List<String> = emptyList(),
    val edition: Edition = Edition(),
    val subjects: List<String> = emptyList(),
    val description: String? = null,
    val work: String? = null,
    val firstPublished: Int? = null,
    /** The edition's record in Open Library (`/books/OL32663508M`): where the exact length is. */
    val source: String? = null,
    val kind: BookKind? = null,
)

/** The rest of a [Candidate], from the edition's and the work's own records. */
data class Details(val length: Int? = null, val description: String? = null, val audio: Boolean = false, val cover: String? = null)

fun Candidate.with(details: Details): Candidate = copy(
    edition = edition.copy(length = details.length ?: edition.length, rough = edition.rough && details.length == null, cover = edition.cover ?: details.cover),
    description = description ?: details.description,
)

/** Fill gaps from the same ISBN without losing the edition title, cover or work links. */
fun Candidate.supplementedBy(local: Candidate): Candidate = copy(
    authors = authors.ifEmpty { local.authors },
    kind = when {
        kind == BookKind.MANGA || local.kind == BookKind.MANGA -> BookKind.MANGA
        else -> kind ?: local.kind
    },
    edition = edition.copy(
        cover = edition.cover ?: local.edition.cover,
        language = edition.language ?: local.edition.language,
        publisher = edition.publisher ?: local.edition.publisher,
        published = edition.published ?: local.edition.published,
    ),
).with(Details(length = local.edition.length.takeIf { edition.rough || edition.length == null }))

sealed interface SearchAnswer {
    data class Found(val books: List<Candidate>) : SearchAnswer
    data object Offline : SearchAnswer
    /** The catalogue answered with an error, or with something that is not an answer. */
    data object Failed : SearchAnswer
}

sealed interface LookupAnswer {
    data class Found(val book: Candidate) : LookupAnswer
    data object Unknown : LookupAnswer
    data object Offline : LookupAnswer
    data object Failed : LookupAnswer
}

internal fun sensibleLength(length: Int?): Int? = length?.takeIf { it in 1..MAX_LENGTH }
