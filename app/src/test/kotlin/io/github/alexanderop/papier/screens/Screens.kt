package io.github.alexanderop.papier.screens

import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.rules.ActivityScenarioRule
import io.github.alexanderop.papier.BERLIN
import io.github.alexanderop.papier.MainActivity
import io.github.alexanderop.papier.NOW
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.ScanFailure
import io.github.alexanderop.papier.app.runtime.Papier
import io.github.alexanderop.papier.feature.find.platform.BarcodeScanner
import io.github.alexanderop.papier.app.state.Loaded
import io.github.alexanderop.papier.app.state.loadState
import java.io.File
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper

/*
 * The screen tests: the real MainActivity, the real update and the real saved library, on the JVM under Robolectric. A
 * flow takes a second or two. What only a phone can show (the camera, notifications, the release build under R8) stays
 * with `bin/papierctl`.
 *
 * The clock is Robolectric's: `robolectric.properties` in this package instruments the app's classes, so its
 * `System.currentTimeMillis()` reads the same fake clock as the main looper. Every test starts at [NOW] in Berlin, and
 * [later] moves the clock and everything posted on the main thread with it.
 */

/** The library `fixtures/make.py` writes; unit tests run in `app`. */
private val FIXTURES = File("../fixtures")

/** The recorded answers of the catalogues, as a debug build reads them from its `files/catalog/`. */
private val ANSWERS = File("src/test/resources/catalog")

/** A test that starts on another fixture than its class's [AppRule]: `@Fixture("reader")`. */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.FUNCTION)
annotation class Fixture(val name: String)

typealias Screen = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/**
 * The app as a new process finds it: the saved state of the fixture [state] (none: a fresh install), read before the
 * activity starts, at [NOW]. Use it as `@get:Rule val app = AppRule("reader")` and the screen as `app.screen`.
 */
class AppRule(private val state: String? = null) : TestRule {
    val screen: Screen = createAndroidComposeRule<MainActivity>()

    private val context get() = RuntimeEnvironment.getApplication()

    /** The app's `files/`, where it keeps `papier.json`, `covers/` and a debug build's `catalog/` answers. */
    val files: File get() = context.filesDir

    private var zone: TimeZone? = null

    private val install = object : ExternalResource() {
        override fun before() {
            zone = TimeZone.getDefault()
            TimeZone.setDefault(TimeZone.getTimeZone(BERLIN))
            android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
            SystemClock.setCurrentTimeMillis(NOW)
            // A session shows its notification without asking first.
            org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
            Papier.awaitWrites()
            files.deleteRecursively()
            files.mkdirs()
            answers() // Never a live request.
            val saved = File(files, "papier.json")
            val state = fixture ?: state
            if (state != null) File(FIXTURES, "$state.json").also { require(it.isFile) { "no fixture $it" } }.copyTo(saved, overwrite = true)
            camera { it(Msg.Find.ScanFailed(ScanFailure.UNAVAILABLE)) }
            Papier.restart(context)
        }

        override fun after() {
            Papier.awaitWrites()
            TimeZone.setDefault(zone)
        }
    }

    private val chain = RuleChain.outerRule(install).around(screen)

    /** The fixture a test names with [Fixture], in place of the class's. */
    private var fixture: String? = null

    override fun apply(base: org.junit.runners.model.Statement, description: org.junit.runner.Description): org.junit.runners.model.Statement {
        fixture = description.getAnnotation(Fixture::class.java)?.name
        return chain.apply(base, description)
    }

    /**
     * The catalogues answer from the recorded [answers] (`search/dune`, `dnb/9783446276239`). With the folder there, an
     * answer that is missing is no network.
     */
    fun answers(vararg answers: String) {
        File(files, "catalog").mkdirs()
        for (answer in answers) File(ANSWERS, answer).copyTo(File(files, "catalog/$answer"), overwrite = true)
    }

    /** What happens when the app opens the barcode scanner. Without it the phone has none. */
    fun camera(scan: ((Msg) -> Unit) -> Unit) { BarcodeScanner.camera = scan }

    /**
     * The process is killed and started again from the launcher: everything the app keeps is read from its files again
     * and the activity is made anew. What lived only in memory (the model, a snackbar) is gone.
     */
    fun restart() {
        val state = File(files, "papier.json")
        // The app writes its file off the main thread: the new process reads what the old one wrote last.
        Papier.awaitWrites()
        check((loadState(state.readText()) as? Loaded.Ok)?.state == Papier.model.state) { "Saved state differs from the model" }
        screen.runOnUiThread { Papier.restart(context) }
        screen.activityRule.scenario.recreate()
        screen.waitForIdle()
    }
}

/** What the writer committed to `papier.json`, at [path] (`books.0.readings`; empty: all of it). A key that is not there is [JsonNull]. */
fun saved(path: String = ""): JsonElement {
    val disk = savedFile()
    return path.split('.').filter { it.isNotEmpty() }.fold(json(disk)) { at, key ->
        when (at) {
            is JsonObject -> at[key] ?: JsonNull
            JsonNull -> JsonNull
            else -> key.toIntOrNull()?.let { at.jsonArray.getOrNull(it) } ?: JsonNull
        }
    }
}

private fun savedFile(): String {
    Papier.awaitWrites()
    return File(RuntimeEnvironment.getApplication().filesDir, "papier.json").readText()
}

/** Optional fields with defaults can be absent on disk. Check their decoded value. */
fun persistedState() = (loadState(savedFile()) as Loaded.Ok).state

/** Each element of the array at [path] cut down to [keys], as jq's `map([.name, .amount, .kcal])`. */
fun savedRows(path: String, vararg keys: String): JsonElement =
    JsonArray(saved(path).jsonArray.map { row -> JsonArray(keys.map { key -> row.jsonObject[key] ?: JsonNull }) })

/** JSON written out, to compare with [saved]: `json("[5, null, null, null, null]")`. A number is its value: 118.0 is 118. */
fun json(text: String): JsonElement = numbers(Json.parseToJsonElement(text))

private fun numbers(element: JsonElement): JsonElement = when (element) {
    is JsonObject -> JsonObject(element.mapValues { numbers(it.value) })
    is JsonArray -> JsonArray(element.map(::numbers))
    is JsonPrimitive -> if (element.isString) element else element.content.toBigDecimalOrNull()?.let { JsonPrimitive(it.stripTrailingZeros().toPlainString().toBigDecimal()) } ?: element
    else -> element
}

/** What the screen shows: every text and description, in order, for a message that says what was there instead. */
fun Screen.texts(): List<String> {
    fun walk(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            listOfNotNull(node.config.getOrNull(SemanticsProperties.EditableText)?.text) +
            node.children.flatMap(::walk)
    return onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap(::walk)
}

private fun Screen.missing(handle: Any) = "'$handle' is not on screen. It shows: ${texts().joinToString(" / ")}"

/** A text or a description on screen, scrolled into view first when it is in a list. */
fun Screen.find(handle: String): SemanticsNodeInteraction = find(matcher(handle), handle)

/** The first node whose whole text or description matches [pattern], scrolled into view first when it is in a list. */
fun Screen.find(pattern: Regex): SemanticsNodeInteraction = find(matcher(pattern), pattern)

/** Match the phone's current viewport. Only an explicit journey "reach" may scroll. */
fun Screen.onScreen(pattern: Regex): SemanticsNodeInteraction {
    awaitSavedUi()
    val nodes = onAllNodes(matcher(pattern))
    val index = nodes.fetchSemanticsNodes().indexOfFirst { node ->
        node.boundsInRoot.width > 0 && node.boundsInRoot.height > 0
    }
    check(index >= 0) { missing(pattern) }
    return nodes[index].assertIsDisplayed()
}

/** Compose can be idle while the writer still holds the recap behind its progress indicator.
 * Drain the actual write, then let the main thread render its success or failure before looking for a control. */
private fun Screen.awaitSavedUi() {
    Papier.awaitWrites()
    waitForIdle()
}

private fun Screen.find(matcher: SemanticsMatcher, handle: Any): SemanticsNodeInteraction {
    awaitSavedUi()
    check(reach(matcher)) { missing(handle) }
    // A lazy list composes rows near the screen that it has not placed: a tap there lands on nothing. Scroll to it.
    if (runCatching { onAllNodes(matcher).onFirst().assertIsDisplayed() }.isFailure) scrollTo(matcher)
    return onAllNodes(matcher).onFirst().also { runCatching { it.performScrollTo() } }
}

fun Screen.tap(handle: String) {
    find(handle).performClick()
    waitForIdle()
}

fun Screen.tap(pattern: Regex) {
    find(pattern).performClick()
    waitForIdle()
}

/** The [index]-th node (from 0) with [handle], for texts that show more than once. */
fun Screen.tap(handle: String, index: Int) {
    awaitSavedUi()
    onAllNodes(matcher(handle))[index].performClick()
    waitForIdle()
}

/** Text into the field that has the focus, or into the one field on screen: Robolectric shows no keyboard. */
fun Screen.type(text: String) {
    awaitSavedUi()
    val focused = isFocused().and(hasSetTextAction())
    val field = if (onAllNodes(focused).fetchSemanticsNodes().isNotEmpty()) onNode(focused) else onNode(hasSetTextAction())
    field.performTextInput(text)
    waitForIdle()
}

/** The keyboard's Done or Search key on the field being typed in. */
fun Screen.done() {
    awaitSavedUi()
    onNode(isFocused().and(hasSetTextAction())).performImeAction()
    waitForIdle()
}

/** The system's back. Robolectric has no keyboard, so a recipe's `back` that only put the keyboard away is left out. */
fun Screen.back() {
    runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
    waitForIdle()
}

/** The clock moves on by [seconds]: whatever the app posted on the main thread for that time runs, in order. */
fun Screen.later(seconds: Double) {
    waitForIdle()
    var left = (seconds * 1000).toLong()
    // A frame at a time, so the screen draws what each tick changed and a tap guard sees the time pass.
    while (left > 0) {
        val step = minOf(left, 100L)
        ShadowLooper.idleMainLooper(step, TimeUnit.MILLISECONDS)
        left -= step
    }
    waitForIdle()
}

fun Screen.later(seconds: Int) = later(seconds.toDouble())

/** Waits for an answer from another thread (the catalogues read off the main thread). */
fun Screen.await(handle: String) {
    runCatching { waitUntil(5_000) { present(matcher(handle)) } }.onFailure { error(missing(handle)) }
}

fun Screen.await(pattern: Regex) {
    waitUntil(5_000) { present(matcher(pattern)) }
}

/** Check the whole lazy list after deletion, including rows outside the viewport. */
fun Screen.absentFromList(handle: String) {
    awaitSavedUi()
    check(!reach(matcher(handle))) { "'$handle' is still in the list" }
}

/** A tab of the bar: "Today", "Library", "Journal" or "Stats" (the last of the same text on screen). */
fun Screen.tab(name: String) {
    awaitSavedUi()
    onAllNodesWithText(name).onLast().performClick()
    waitForIdle()
}

private fun matcher(handle: String) = hasText(handle).or(hasContentDescription(handle))

private fun matcher(pattern: Regex) = SemanticsMatcher("text or description matches $pattern") { node ->
    (node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty())
        .any(pattern::matches)
}

private fun Screen.present(matcher: SemanticsMatcher): Boolean = onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

/**
 * Brings [matcher] into the composition: a lazy list only composes what is near the screen, so a row further down is
 * scrolled to through every list on screen. False when no list has it.
 */
private fun Screen.reach(matcher: SemanticsMatcher): Boolean = present(matcher) || scrollTo(matcher)

/** Scrolls every list on screen until one shows [matcher], inner rows before the page they sit in. False when none has it. */
private fun Screen.scrollTo(matcher: SemanticsMatcher): Boolean {
    for (index in onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices.reversed()) {
        if (runCatching { onAllNodes(hasScrollToNodeAction())[index].performScrollToNode(matcher) }.isSuccess) {
            waitForIdle()
            if (present(matcher)) return true
        }
    }
    return false
}

/** Each handle is on the screen (as text or as a description), scrolled to when it is in a list. */
fun Screen.has(vararg handles: String) {
    awaitSavedUi()
    for (handle in handles) check(reach(matcher(handle))) { missing(handle) }
}

/** Something on screen matches each pattern whole. */
fun Screen.has(vararg patterns: Regex) {
    awaitSavedUi()
    for (pattern in patterns) check(reach(matcher(pattern))) { missing(pattern) }
}

/**
 * Each handle is in view as the screen stands, with nothing scrolled to: what somebody sees without moving a finger.
 * [has] finds a chip that is scrolled out of its row; this does not.
 */
fun Screen.inView(vararg handles: String) {
    awaitSavedUi()
    for (handle in handles) {
        val shown = onAllNodes(matcher(handle)).fetchSemanticsNodes().any { node ->
            val bounds = node.boundsInRoot
            val root = generateSequence(node) { it.parent }.last().boundsInRoot
            bounds.width > 0 && bounds.left >= root.left && bounds.right <= root.right && bounds.top >= root.top && bounds.bottom <= root.bottom
        }
        check(shown) { "'$handle' is not in view. Composed: ${texts().joinToString(" / ")}" }
    }
}

/** None of the handles is on screen. */
fun Screen.gone(vararg handles: String) {
    awaitSavedUi()
    for (handle in handles) check(!present(matcher(handle))) { "'$handle' is on screen" }
}
