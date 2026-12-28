package io.github.alexanderop.papier.app.elm

import io.github.alexanderop.papier.core.parseDay
import io.github.alexanderop.papier.app.state.AppState
import io.github.alexanderop.papier.feature.stats.Stats

enum class Feel { TAP, WARNING, SUCCESS, DONE }

/** What the running session shows outside the app. [startedAt]: when it would have started had it never paused. */
data class SessionNotice(val title: String, val startedAt: Long, val running: Boolean, val text: String)

/** The home-screen widget. A null [percent] shows no bar. */
data class WidgetContent(val book: String?, val title: String, val line: String, val percent: Int?, val cover: String?, val mission: String = "")

/** A side effect as data. The runtime carries it out and decides nothing. */
sealed interface Cmd {
    data class Save(val state: AppState) : Cmd
    data class After(val millis: Long, val msg: Msg) : Cmd
    data class Search(val request: String, val query: String) : Cmd
    data class FindSeries(val request: String, val isbn: String, val englishTitle: String? = null) : Cmd
    data class LookUp(val isbn: String) : Cmd
    data class FetchDetails(val source: String?, val work: String?) : Cmd
    data class FindCovers(val work: String) : Cmd
    data class FetchCovers(val urls: List<String>, /** Of these the small pictures of search results. */ val passing: Set<String>) : Cmd
    /** Deletes the pictures of books that are gone. Only at the start, so an Undo still finds its cover. */
    data class KeepCovers(val keys: Set<String>) : Cmd
    data class ShowSession(val notice: SessionNotice) : Cmd
    data object HideSession : Cmd
    data class ShowWidget(val content: WidgetContent) : Cmd
    data class WriteBackup(val uri: String, val state: AppState) : Cmd
    data class ReadBackup(val uri: String) : Cmd
    data class ReadGoodreads(val uri: String) : Cmd
    data class Ui(val event: UiEvent) : Cmd
}

/** What the screen does once. */
sealed interface UiEvent {
    data class Haptic(val feel: Feel) : UiEvent
    data class Snackbar(
        val text: String, val actionLabel: String? = null, val onAction: Msg? = null, val onDismiss: Msg? = null,
        val tag: String? = null, val millis: Long = if (actionLabel != null) 8_000 else 4_000,
    ) : UiEvent
    data object ScanBarcode : UiEvent
    data class Capture(val purpose: CaptureFor) : UiEvent
    data object AskNotifications : UiEvent
    data class ShareText(val text: String) : UiEvent
    data class SharePicture(val stats: Stats) : UiEvent
}

/** A source that sends Msgs while the model asks for it. */
sealed interface Sub {
    /** Every whole second of the session that started to run at [since], while it is on screen. */
    data class SessionClock(val since: Long) : Sub
    /** Once at midnight: Today is another day, also when nobody touches the phone. */
    data class Midnight(val at: Long) : Sub
}

fun subscriptions(model: Model): Set<Sub> = buildSet {
    if (!model.visible) return@buildSet
    model.state.session?.since?.let { add(Sub.SessionClock(it)) }
    parseDay(model.today)?.plusDays(1)?.atStartOfDay(model.zone)?.toInstant()?.toEpochMilli()?.let { add(Sub.Midnight(it)) }
}
