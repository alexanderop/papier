package io.github.alexanderop.papier.feature.find

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The pile: books scanned one after the other, put on a shelf together at the end. It is saved with everything else,
 * so thirty scanned spines survive a phone call.
 */

@Serializable
enum class PileStatus {
    @SerialName("looking") LOOKING,
    @SerialName("found") FOUND,
    /** Already in the library: shown, never added twice. */
    @SerialName("owned") OWNED,
    @SerialName("unknown") UNKNOWN,
    @SerialName("offline") OFFLINE,
}

@Serializable
data class PileItem(val isbn: String, val status: PileStatus = PileStatus.LOOKING, val book: Candidate? = null)

/** The most books of one pile: a bookcase, not a library. */
const val MAX_PILE = 200

/** The newest goes on top. The same book twice stays one, and moves up. */
fun scanned(pile: List<PileItem>, isbn: String, owned: Candidate?): List<PileItem> {
    val known = pile.firstOrNull { it.isbn == isbn }
    val item = when {
        owned != null -> PileItem(isbn, PileStatus.OWNED, owned)
        known != null && known.status in setOf(PileStatus.FOUND, PileStatus.LOOKING) -> known
        else -> PileItem(isbn)
    }
    return (listOf(item) + pile.filterNot { it.isbn == isbn }).take(MAX_PILE)
}

/** The answer for [isbn]; the same pile when nobody waits for it. */
fun answered(pile: List<PileItem>, isbn: String, answer: LookupAnswer): List<PileItem> {
    if (pile.none { it.isbn == isbn && it.status == PileStatus.LOOKING }) return pile
    return pile.map { item ->
        if (item.isbn != isbn) item
        else when (answer) {
            is LookupAnswer.Found -> item.copy(status = PileStatus.FOUND, book = answer.book)
            LookupAnswer.Unknown -> item.copy(status = PileStatus.UNKNOWN)
            LookupAnswer.Offline, LookupAnswer.Failed -> item.copy(status = PileStatus.OFFLINE)
        }
    }
}
