package io.github.alexanderop.papier.app.runtime

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.alexanderop.papier.app.elm.Cmd
import io.github.alexanderop.papier.app.elm.Env
import io.github.alexanderop.papier.app.elm.Model
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.Next
import io.github.alexanderop.papier.app.elm.Sub
import io.github.alexanderop.papier.app.elm.UiEvent
import io.github.alexanderop.papier.app.elm.subscriptions
import io.github.alexanderop.papier.app.elm.update
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.feature.find.Results
import io.github.alexanderop.papier.feature.find.platform.Catalog
import io.github.alexanderop.papier.feature.home.platform.ReadingWidget
import io.github.alexanderop.papier.feature.reading.platform.SessionNotification
import io.github.alexanderop.papier.feature.transfer.ImportAnswer
import io.github.alexanderop.papier.feature.transfer.goodreads
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.Future

/**
 * The runtime of The Elm Architecture, and the only impure part of the app's logic:
 *
 * ```
 * Msg ──► update(msg, model, env) ──► Model ──► view(model, dispatch)
 *                                 └─► Cmds  ──► adapters (file, catalogues, covers, notification, UI)
 * subscriptions(model) ──► Subs ──► sources that send Msgs (the session's clock, midnight)
 * ```
 *
 * It holds the [model] as Compose state, runs [update] for every Msg passed to [dispatch], carries out the Cmds
 * through small adapters and starts or stops the [Sub]s that [subscriptions] asks for. The adapters only do what a Cmd
 * says: an `if` that decides behaviour belongs in `update`. Screens never read this object.
 */
object Papier {
    /** The current model. Only [dispatch] changes it, always on the main thread. */
    var model: Model by mutableStateOf(Model(AppState()))
        private set

    private val events = Channel<UiEvent>(capacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** One-shot work of the activity: haptics, the scanner, permission dialogs, the share sheet. */
    val uiEvents: Flow<UiEvent> = events.receiveAsFlow()

    lateinit var snackbars: Snackbars
        private set

    private lateinit var app: Context
    private lateinit var catalog: Catalog
    private lateinit var storage: Persistence
    private lateinit var answer: (Msg) -> Unit
    private val main = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<Msg>()
    private val waiting = ArrayDeque<() -> Unit>()
    private var running = false
    private var generation = 0L
    private var opening: Future<Result<Next>>? = null
    private val sources = mutableMapOf<Sub, () -> Unit>()
    internal val storageStatus get() = storage.status

    /** The same function every time, so a composable that takes it is skipped when nothing else changed. */
    val dispatch: (Msg) -> Unit = { msg -> dispatch(msg) }

    fun begin(context: Context) {
        if (::app.isInitialized) return
        start(context)
    }

    private fun start(context: Context) {
        app = context.applicationContext
        snackbars = Snackbars(app, dispatch)
        // An answer of the time before a restart belongs to nobody.
        val session = ++generation
        answer = { msg -> main.post { if (session == generation) dispatch(msg) } }
        catalog = Catalog(app)
        storage = Persistence(app)
        opening = storage.read(::finishOpening)
    }

    /** Msgs that came while the file was read wait in the queue, in their order. */
    private fun finishOpening() {
        val task = opening ?: return
        opening = null
        val result = task.get()
        storage.opened(result)
        result.getOrNull()?.let { (initial, cmds) ->
            model = initial
            cmds.forEach(::execute)
            syncSources()
            drainQueue()
        }
        while (waiting.isNotEmpty()) waiting.removeFirst().invoke()
    }

    /** Runs [block] once the library is read: a receiver may be what started the app. */
    fun afterOpen(block: () -> Unit) {
        if (opening == null) block() else waiting.addLast(block)
    }

    internal fun retryStorage() {
        if (storage.status is StorageStatus.ReadFailed) {
            storage.reopening()
            opening = storage.read(::finishOpening)
        } else storage.retry()
    }

    @VisibleForTesting
    internal fun awaitWrites() = storage.drain()

    /** As a new process would start: everything is read from the files again. */
    @VisibleForTesting
    fun restart(context: Context) {
        if (::app.isInitialized) {
            storage.close()
            catalog.close()
            snackbars.close()
            sources.values.forEach { it() }
            sources.clear()
            main.removeCallbacksAndMessages(null)
            while (events.tryReceive().isSuccess) Unit
        }
        queue.clear()
        start(context)
        finishOpening()
    }

    /**
     * Runs [update] for [msg]. May be called from any thread: it hops to the main thread, and Msgs are taken one after
     * the other in the order they arrive.
     */
    fun dispatch(msg: Msg) {
        if (Looper.myLooper() !== Looper.getMainLooper()) {
            main.post { dispatch(msg) }
            return
        }
        queue.addLast(msg)
        if (opening == null && storage.status !is StorageStatus.ReadFailed) drainQueue()
    }

    private fun drainQueue() {
        if (running) return
        running = true
        try {
            while (true) {
                val next = queue.removeFirstOrNull() ?: break
                val (updated, cmds) = update(next, model, Env(System.currentTimeMillis(), ZoneId.systemDefault(), ::newId))
                model = updated
                cmds.forEach(::execute)
                syncSources()
            }
        } finally {
            running = false
        }
    }

    private fun newId(): String = UUID.randomUUID().toString()

    private fun execute(cmd: Cmd) {
        val dispatch = answer
        // One failing adapter must not take the others, or the app, down with it.
        runCatching {
            when (cmd) {
                is Cmd.Save -> storage.save(cmd.state)
                is Cmd.After -> main.postDelayed({ dispatch(cmd.msg) }, cmd.millis)
                is Cmd.Search -> catalog.search(cmd.request, cmd.query) { dispatch(Msg.Find.Searched(cmd.request, it)) }
                is Cmd.FindSeries -> catalog.series(cmd.isbn, cmd.englishTitle) { dispatch(Msg.Find.SeriesFound(cmd.request, it)) }
                is Cmd.LookUp -> catalog.lookUp(cmd.isbn) { dispatch(Msg.Find.Looked(cmd.isbn, it)) }
                is Cmd.FetchDetails -> catalog.details(cmd.source, cmd.work) { dispatch(Msg.Find.Detailed(cmd.source, cmd.work, it)) }
                is Cmd.FindCovers -> catalog.covers(cmd.work) { dispatch(Msg.Books.CoversFound(cmd.work, it)) }
                is Cmd.FetchCovers -> catalog.pictures(cmd.urls, cmd.passing, { dispatch(Msg.App.CoverReady(it)) }, { dispatch(Msg.App.CoverMissing(it)) })
                is Cmd.KeepCovers -> catalog.keepCovers(cmd.keys)
                is Cmd.ShowSession -> SessionNotification.show(app, cmd.notice)
                Cmd.HideSession -> SessionNotification.hide(app)
                is Cmd.ShowWidget -> ReadingWidget.show(app, cmd.content)
                is Cmd.WriteBackup -> Backups.write(app, cmd.uri, cmd.state) { dispatch(Msg.Data.Exported(it)) }
                is Cmd.ReadBackup -> Backups.read(app, cmd.uri) { dispatch(Msg.Data.BackupRead(it)) }
                is Cmd.ReadGoodreads -> Backups.readText(app, cmd.uri) { text ->
                    dispatch(Msg.Data.GoodreadsRead(if (text == null) ImportAnswer.NotGoodreads else goodreads(text, ZoneId.systemDefault(), ::newId)))
                }
                is Cmd.Ui -> when (val event = cmd.event) {
                    is UiEvent.Snackbar -> snackbars.show(event)
                    // Listed one by one, so a new UiEvent does not compile until it says where it goes.
                    is UiEvent.Haptic, UiEvent.ScanBarcode, is UiEvent.Capture, UiEvent.AskNotifications, is UiEvent.ShareText, is UiEvent.SharePicture -> events.trySend(event)
                }
            }
        }.onFailure { Log.w("Papier", "Command failed: ${cmd::class.simpleName}", it) }
    }

    /** Starts the sources the model asks for and stops the ones it no longer does. */
    private fun syncSources() {
        catalog.keep((model.search.results as? Results.Searching)?.request)
        val wanted = subscriptions(model)
        for (sub in sources.keys - wanted) sources.remove(sub)?.invoke()
        for (sub in wanted - sources.keys) sources[sub] = start(sub)
    }

    /** Starts [sub] and returns what stops it. A few milliseconds late, so a tick lands after the change it is for. */
    private fun start(sub: Sub): () -> Unit {
        val tick = object : Runnable {
            override fun run() {
                dispatch(Msg.App.Tick)
                if (sub is Sub.SessionClock && sub in sources) main.postDelayed(this, untilNextSecond(sub.since))
            }
        }
        main.postDelayed(tick, when (sub) {
            is Sub.SessionClock -> untilNextSecond(sub.since)
            is Sub.Midnight -> maxOf(0, sub.at - System.currentTimeMillis()) + 5
        })
        return { main.removeCallbacks(tick) }
    }

    private fun untilNextSecond(anchor: Long): Long = Math.floorMod(anchor - System.currentTimeMillis(), 1000L) + 5
}
