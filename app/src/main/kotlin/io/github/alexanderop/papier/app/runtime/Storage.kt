package io.github.alexanderop.papier.app.runtime

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import io.github.alexanderop.papier.app.elm.Flags
import io.github.alexanderop.papier.app.elm.Next
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.app.state.Loaded
import io.github.alexanderop.papier.app.state.encodeState
import io.github.alexanderop.papier.app.state.loadState
import io.github.alexanderop.papier.core.PHOTO_PREFIX
import io.github.alexanderop.papier.core.coverKey
import io.github.alexanderop.papier.feature.find.platform.CoverFiles
import io.github.alexanderop.papier.feature.reading.platform.SessionNotification
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import io.github.alexanderop.papier.app.elm.init as initialModel

internal enum class ReadProblem { DAMAGED, NEWER_VERSION, STORAGE }

internal class StateReadFailure(val problem: ReadProblem) : IllegalStateException("Cannot read saved state: $problem")

internal const val STATE_FILE = "papier.json"

/** The state file. A write goes to a second file first and replaces the old one in a single step, so one of them is always whole. */
internal class LocalFiles(private val directory: File) {
    private val file = File(directory, STATE_FILE)

    /** Null on a first launch. A file that is there and cannot be read is an error, never a fresh start over it. */
    fun state(): AppState? {
        val text = try {
            Files.newBufferedReader(file.toPath()).use { it.readText() }
        } catch (_: NoSuchFileException) {
            return null
        }
        return when (val loaded = loadState(text)) {
            is Loaded.Ok -> loaded.state
            is Loaded.TooNew -> throw StateReadFailure(ReadProblem.NEWER_VERSION)
            is Loaded.Broken, Loaded.NotPapier -> throw StateReadFailure(ReadProblem.DAMAGED)
        }
    }

    fun write(state: AppState) {
        val next = File(directory, "$STATE_FILE.tmp")
        FileOutputStream(next).use { out ->
            out.write(encodeState(state).toByteArray())
            out.fd.sync()
        }
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}

internal sealed interface StorageStatus {
    data object LOADING : StorageStatus
    data class ReadFailed(val reason: ReadProblem) : StorageStatus
    data object SAVING : StorageStatus
    data object WRITE_FAILED : StorageStatus
    data object SAVED : StorageStatus
}

/** Only the worker touches the file. Main keeps the newest state that is not confirmed yet, so a failed write can be tried again. */
internal class Persistence(private val app: Context) {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var revision = 0L
    private var pending: AppState? = null
    var status by mutableStateOf<StorageStatus>(StorageStatus.LOADING)
        private set

    fun read(ready: () -> Unit): Future<Result<Next>> = worker.submit<Result<Next>> {
        val result = runCatching {
            initialModel(Flags(LocalFiles(app.filesDir).state(), CoverFiles(app).keys(), System.currentTimeMillis(), ZoneId.systemDefault(), SessionNotification.allowed(app)))
        }.onFailure { Log.e("Papier", "Opening local data failed", it) }
        main.post(ready)
        result
    }

    fun reopening() {
        status = StorageStatus.LOADING
    }

    fun opened(result: Result<Next>) {
        status = when (val failure = result.exceptionOrNull()) {
            null -> StorageStatus.SAVED
            is StateReadFailure -> StorageStatus.ReadFailed(failure.problem)
            else -> StorageStatus.ReadFailed(ReadProblem.STORAGE)
        }
    }

    fun save(state: AppState) {
        pending = state
        submit()
    }

    fun retry() {
        if (status == StorageStatus.WRITE_FAILED) submit()
    }

    private fun submit() {
        val state = pending ?: return
        val id = ++revision
        status = StorageStatus.SAVING
        worker.execute {
            val result = runCatching { LocalFiles(app.filesDir).write(state) }.onFailure { Log.e("Papier", "Local save failed", it) }
            main.post {
                // An older write says nothing about the newest state.
                if (revision == id) {
                    if (result.isSuccess) pending = null
                    status = if (result.isSuccess) StorageStatus.SAVED else StorageStatus.WRITE_FAILED
                }
            }
        }
    }

    fun drain(): Any? = worker.submit(Runnable {}).get(10, TimeUnit.SECONDS)

    fun close() {
        worker.shutdown()
        check(worker.awaitTermination(10, TimeUnit.SECONDS))
        main.removeCallbacksAndMessages(null)
    }
}

/**
 * A backup is a zip: `papier.json` and the photos the reader took as covers. Covers from the catalogue are left out,
 * they are fetched again. A bare `papier.json` is read as well.
 */
internal object Backups {
    private val worker = Executors.newSingleThreadExecutor()
    const val MAX_STATE_BYTES = 64 * 1024 * 1024
    private const val MAX_PHOTO_BYTES = 8 * 1024 * 1024
    private const val PHOTOS = "covers/"
    private val PHOTO_NAME = Regex("[A-Za-z0-9-]{1,100}")

    private fun photos(state: AppState) = state.books.mapNotNull { it.edition.cover }.filter { it.startsWith(PHOTO_PREFIX) }.map(::coverKey).distinct()

    fun write(state: AppState, covers: File, out: OutputStream) = ZipOutputStream(out).use { zip ->
        zip.putNextEntry(ZipEntry(STATE_FILE))
        zip.write(encodeState(state).toByteArray())
        zip.closeEntry()
        for (key in photos(state)) {
            val file = File(covers, key).takeIf { it.isFile } ?: continue
            zip.putNextEntry(ZipEntry(PHOTOS + key))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    /** Photos are put beside the library at once: their names are ids, so they can replace nothing but themselves. */
    fun read(stream: InputStream, covers: File): Loaded {
        val input = stream.buffered()
        input.mark(2)
        val zipped = input.read() == 'P'.code && input.read() == 'K'.code
        input.reset()
        if (!zipped) return bounded(input, MAX_STATE_BYTES)?.let { loadState(it.decodeToString()) } ?: Loaded.Broken("too large")
        var loaded: Loaded = Loaded.NotPapier
        val photos = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                val key = entry.name.removePrefix(PHOTOS)
                when {
                    entry.name == STATE_FILE -> loaded = bounded(zip, MAX_STATE_BYTES)?.let { loadState(it.decodeToString()) } ?: Loaded.Broken("too large")
                    entry.name.startsWith(PHOTOS) && PHOTO_NAME.matches(key) -> bounded(zip, MAX_PHOTO_BYTES)?.let { photos[key] = it }
                }
            }
        }
        val state = (loaded as? Loaded.Ok)?.state ?: return loaded
        covers.mkdirs()
        for (key in photos(state)) photos[key]?.let { File(covers, key).writeBytes(it) }
        return loaded
    }

    /** The bytes of [stream], or null when there are more than [limit]: a document provider may not know the length. */
    fun bounded(stream: InputStream, limit: Int): ByteArray? {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val count = stream.read(buffer, 0, minOf(buffer.size, limit - bytes.size() + 1))
            if (count < 0) return bytes.toByteArray()
            if (bytes.size() + count > limit) return null
            bytes.write(buffer, 0, count)
        }
    }

    private fun <T> open(context: Context, uri: String, read: (InputStream) -> T): T? = runCatching {
        context.contentResolver.openInputStream(uri.toUri())?.use(read)
    }.onFailure { Log.w("Papier", "A file could not be read", it) }.getOrNull()

    fun read(context: Context, uri: String, done: (Loaded) -> Unit) = worker.execute {
        done(open(context, uri) { read(it, File(context.filesDir, "covers")) } ?: Loaded.NotPapier)
    }

    fun readText(context: Context, uri: String, done: (String?) -> Unit) = worker.execute {
        done(open(context, uri) { bounded(it, MAX_STATE_BYTES)?.decodeToString() })
    }

    fun write(context: Context, uri: String, state: AppState, done: (Boolean) -> Unit) = worker.execute {
        done(runCatching {
            val target: Uri = uri.toUri()
            // "wt" empties the file first, so a shorter backup over an old one leaves no tail behind.
            context.contentResolver.openOutputStream(target, "wt")?.use { write(state, File(context.filesDir, "covers"), it) } != null
        }.onFailure { Log.w("Papier", "The backup could not be written", it) }.getOrDefault(false))
    }
}
