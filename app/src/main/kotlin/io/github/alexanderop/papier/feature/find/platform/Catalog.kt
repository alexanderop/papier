package io.github.alexanderop.papier.feature.find.platform

import android.content.Context
import android.util.Log
import io.github.alexanderop.papier.BuildConfig
import io.github.alexanderop.papier.core.coverKey
import io.github.alexanderop.papier.feature.library.omnibusBooks
import io.github.alexanderop.papier.feature.find.Candidate
import io.github.alexanderop.papier.feature.find.seriesParent
import io.github.alexanderop.papier.feature.find.seriesRecords
import io.github.alexanderop.papier.feature.find.Details
import io.github.alexanderop.papier.feature.find.LookupAnswer
import io.github.alexanderop.papier.feature.find.SEARCH_FIELDS
import io.github.alexanderop.papier.feature.find.SEARCH_LIMIT
import io.github.alexanderop.papier.feature.find.SearchAnswer
import io.github.alexanderop.papier.feature.find.dnbAnswer
import io.github.alexanderop.papier.feature.find.editionCovers
import io.github.alexanderop.papier.feature.find.editionDetails
import io.github.alexanderop.papier.feature.find.isRecord
import io.github.alexanderop.papier.feature.find.searchAnswer
import io.github.alexanderop.papier.feature.find.supplementedBy
import io.github.alexanderop.papier.feature.find.with
import io.github.alexanderop.papier.feature.find.publisherEdition
import io.github.alexanderop.papier.feature.find.workRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

/**
 * The requests to Open Library and the German National Library, owned by the runtime. Plain `HttpURLConnection` on
 * `Dispatchers.IO`. What an answer means is decided in `feature/find` (pure). Only an ISBN, the typed words or the
 * address of a record leaves the phone, and the User-Agent names the app, never a person.
 *
 * Debug builds answer from the app's `files/catalog/` when that folder exists (`search/<query>`, `isbn/<isbn>`,
 * `edition/<isbn>`, `dnb/<isbn>`, `record/<key>`, `cover/<key>`; a file that is missing is no network), so the tests
 * need no internet. Release builds never look there.
 */
class Catalog(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val answers = File(context.filesDir, "catalog")
    private val files = CoverFiles(context)
    private var search: Pair<String, Job>? = null

    private data class Wanted(val url: String, val passing: Boolean, val ready: (String) -> Unit, val missing: (String) -> Unit)

    /** Pictures come over a few connections at once, in the order they were asked for. */
    private val pictures = Channel<Wanted>(Channel.UNLIMITED)

    init {
        repeat(PICTURES_AT_ONCE) { scope.launch { for (one in pictures) picture(one) } }
    }

    /** One search at a time: a new one cancels the one before it, and a cancelled one never answers. */
    fun search(request: String, query: String, done: (SearchAnswer) -> Unit) {
        search?.second?.cancel()
        search = request to scope.launch {
            val language = Locale.getDefault().language
            val answer = get("search", query.lowercase(), "$BASE/search.json?q=${encode(query)}&limit=$SEARCH_LIMIT&lang=${encode(language)}&fields=${encode(SEARCH_FIELDS)}")
                .let { searchAnswer(it.status, it.text) }
            ensureActive()
            done(answer)
        }
    }

    /** Cancels the search unless the model still waits for [request]. */
    fun keep(request: String?) {
        val (running, job) = search ?: return
        if (running == request) return
        job.cancel()
        search = null
    }

    /** Open Library first, its exact edition with it; the German National Library for what it does not know. */
    fun lookUp(isbn: String, done: (LookupAnswer) -> Unit) {
        scope.launch {
            // Some physical omnibus pairs have no Open Library entry.
            val pair = omnibusBooks(isbn).firstOrNull { it.edition.isbn == isbn }
            if (pair != null) {
                done(LookupAnswer.Found(Candidate(pair.title, pair.authors, pair.edition)))
                return@launch
            }
            val known = publisherEdition(isbn)
            if (known != null) {
                done(LookupAnswer.Found(known))
                return@launch
            }
            val found = get("isbn", isbn, "$BASE/search.json?q=${encode("isbn:$isbn")}&limit=5&fields=${encode(SEARCH_FIELDS)}").let { searchAnswer(it.status, it.text, isbn) }
            done(
                when (found) {
                    SearchAnswer.Offline -> LookupAnswer.Offline
                    is SearchAnswer.Found -> {
                        // A duplicate work without an author ranks beside the real one.
                        val book = found.books.sortedByDescending { it.authors.isNotEmpty() }.firstOrNull()
                        if (book == null) german(isbn)
                        else {
                            val details = editionDetails(get("edition", isbn, "$BASE/isbn/$isbn.json").text)
                            val matched = book.copy(edition = book.edition.copy(isbn = isbn)).with(details)
                            val exact = if (isbn.startsWith("9783") && !details.audio && (details.length == null || matched.edition.cover == null)) {
                                val local = (german(isbn) as? LookupAnswer.Found)?.book
                                local?.let { matched.supplementedBy(it) } ?: matched
                            } else matched
                            LookupAnswer.Found(if (exact.description == null) exact.with(work(exact.work)) else exact)
                        }
                    }
                    SearchAnswer.Failed -> german(isbn).let { if (it is LookupAnswer.Found) it else LookupAnswer.Failed }
                },
            )
        }
    }

    fun series(isbn: String, englishTitle: String?, done: (List<Candidate>) -> Unit) {
        scope.launch {
            if (englishTitle != null) {
                val query = encode("title:\"$englishTitle\" language:eng")
                val response = get("series", isbn, "$BASE/search.json?q=$query&lang=en&limit=100&fields=${encode(SEARCH_FIELDS)}")
                done((searchAnswer(response.status, response.text) as? SearchAnswer.Found)?.books.orEmpty())
                return@launch
            }
            val parent = seriesParent(germanRecord(isbn).text)
            if (parent == null) done(emptyList()) else {
                val url = "$DNB?version=1.1&operation=searchRetrieve&query=${encode("partOf=$parent")}&recordSchema=MARC21-xml&maximumRecords=100"
                done(seriesRecords(get("series", parent, url).text, parent, isbn))
            }
        }
    }

    private suspend fun german(isbn: String): LookupAnswer =
        germanRecord(isbn).let { dnbAnswer(it.status, it.text, isbn) }

    private suspend fun germanRecord(isbn: String): Answer =
        get("dnb", isbn, "$DNB?version=1.1&operation=searchRetrieve&query=${encode("num=$isbn")}&recordSchema=MARC21-xml&maximumRecords=1")

    fun details(source: String?, work: String?, done: (Details) -> Unit) {
        scope.launch {
            val edition = source?.takeIf(::isRecord)?.let { editionDetails(record(it)) } ?: Details()
            done(if (edition.description != null) edition else edition.copy(description = work(work).description))
        }
    }

    /** The description of [work], following one merge to the work it became. */
    private suspend fun work(work: String?): Details {
        if (work == null || !isRecord(work)) return Details()
        val first = workRecord(record(work))
        val moved = first.movedTo ?: return Details(description = first.description)
        return Details(description = workRecord(record(moved)).description)
    }

    private suspend fun record(key: String): String? = get("record", key.trim('/').replace('/', '-'), "$BASE$key.json").text

    fun covers(work: String, done: (List<String>) -> Unit) {
        scope.launch { done(if (isRecord(work)) editionCovers(get("record", "${work.trim('/').replace('/', '-')}-editions", "$BASE$work/editions.json?limit=100").text) else emptyList()) }
    }

    fun pictures(urls: List<String>, passing: Set<String>, ready: (String) -> Unit, missing: (String) -> Unit) {
        for (url in urls) pictures.trySend(Wanted(url, url in passing, ready, missing))
    }

    private suspend fun picture(one: Wanted) {
        // Open Library counts requests by ISBN (100 in 5 minutes) but not those by cover id.
        if ("/b/isbn/" in one.url && !answers.isDirectory) delay(ISBN_COVER_GAP_MS)
        val answer = get("cover", coverKey(one.url), one.url)
        when {
            answer.status == 200 && answer.bytes != null && answer.bytes.size > SMALLEST_PICTURE -> try {
                files.save(one.url, answer.bytes, one.passing)
                one.ready(one.url)
            } catch (error: IOException) {
                Log.w(TAG, "a cover could not be saved", error)
            }
            answer.status == 404 || answer.status == 200 -> one.missing(one.url)
        }
    }

    fun keepCovers(keys: Set<String>) {
        scope.launch { files.keep(keys) }
    }

    fun close() {
        pictures.close()
        scope.cancel()
    }

    private class Answer(val status: Int, val bytes: ByteArray?) {
        val text: String? get() = if (status == 200) bytes?.decodeToString() else null
    }

    private fun encode(value: String) = URLEncoder.encode(value, Charsets.UTF_8)

    private suspend fun get(kind: String, key: String, url: String): Answer {
        if (BuildConfig.DEBUG && answers.isDirectory) {
            val file = File(answers, "$kind/$key")
            return if (file.isFile) Answer(200, file.readBytes()) else Answer(0, null)
        }
        val connection = try {
            (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
            }
        } catch (error: IOException) {
            Log.i(TAG, "no connection: ${error.javaClass.simpleName}")
            return Answer(0, null)
        }
        return suspendCancellableCoroutine { waiting ->
            val io = Dispatchers.IO.asExecutor()
            // Off the cancelling thread, which is the main thread when the runtime cancels.
            waiting.invokeOnCancellation { io.execute { connection.disconnect() } }
            io.execute {
                val answer = try {
                    val status = connection.responseCode
                    Answer(status, if (status == 200) connection.inputStream.use { it.readNBytes(MAX_ANSWER) } else null)
                } catch (error: IOException) {
                    if (waiting.isActive) Log.i(TAG, "no answer to $kind: ${error.javaClass.simpleName}")
                    Answer(0, null)
                } finally {
                    connection.disconnect()
                }
                waiting.resume(answer)
            }
        }
    }

    private companion object {
        const val TAG = "PapierFind"
        const val BASE = "https://openlibrary.org"
        const val DNB = "https://services.dnb.de/sru/dnb"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 20_000
        const val PICTURES_AT_ONCE = 4
        const val ISBN_COVER_GAP_MS = 12_000L
        const val SMALLEST_PICTURE = 200
        const val MAX_ANSWER = 8 * 1024 * 1024
        /** The form Open Library asks for, with the project's page as the contact. */
        val USER_AGENT = "Papier/${BuildConfig.VERSION_NAME} (Android; https://github.com/alexanderop/papier)"
    }
}
