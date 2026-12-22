package io.github.alexanderop.papier.feature.find

/*
 * The online search as a small machine that never sees the Model:
 *
 *   searchAfter(search, event, newRequest) -> SearchStep(search, request?)
 *
 * One request per search. An answer counts only when it carries the id of the request that still runs, so the answer of
 * a search the reader has replaced cannot show under the new words.
 */

const val MIN_QUERY = 2
const val MAX_QUERY = 200

sealed interface Results {
    data object Idle : Results
    data class Searching(val request: String) : Results
    data class Shown(val books: List<Candidate>) : Results
    data object Offline : Results
    data object Failed : Results
}

/** [asked]: the words [results] belong to. Typing on leaves the old results on screen until the next search. */
data class Search(val query: String = "", val asked: String = "", val results: Results = Results.Idle)

sealed interface SearchEvent {
    data class Type(val text: String) : SearchEvent
    data object Submit : SearchEvent
    data class Answered(val request: String, val answer: SearchAnswer) : SearchEvent
}

data class SearchRequest(val id: String, val query: String)
data class SearchStep(val search: Search, val request: SearchRequest? = null)

fun searchAfter(search: Search, event: SearchEvent, newRequest: () -> String): SearchStep = when (event) {
    is SearchEvent.Type -> {
        val text = event.text.take(MAX_QUERY)
        when {
            text == search.query -> SearchStep(search)
            // An emptied field is a fresh start, not the results of nothing.
            text.isBlank() -> SearchStep(Search(query = text))
            else -> SearchStep(search.copy(query = text))
        }
    }
    SearchEvent.Submit -> {
        val query = search.query.trim()
        val same = query == search.asked && (search.results is Results.Searching || search.results is Results.Shown)
        if (query.length < MIN_QUERY || same) SearchStep(search)
        else newRequest().let { id -> SearchStep(search.copy(asked = query, results = Results.Searching(id)), SearchRequest(id, query)) }
    }
    is SearchEvent.Answered ->
        if ((search.results as? Results.Searching)?.request != event.request) SearchStep(search)
        else SearchStep(
            search.copy(
                results = when (val answer = event.answer) {
                    is SearchAnswer.Found -> Results.Shown(answer.books)
                    SearchAnswer.Offline -> Results.Offline
                    SearchAnswer.Failed -> Results.Failed
                },
            ),
        )
}
