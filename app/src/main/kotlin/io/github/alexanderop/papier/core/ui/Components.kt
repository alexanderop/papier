package io.github.alexanderop.papier.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alexanderop.papier.core.TypedAffixes
import io.github.alexanderop.papier.core.formatNumber
import io.github.alexanderop.papier.core.typedAffixes
import io.github.alexanderop.papier.core.NumberEntry
import io.github.alexanderop.papier.core.NumberEntryEvent
import io.github.alexanderop.papier.core.numberEntryAfter
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * An icon from SVG path data on a 24×24 grid. `filled` paths are filled, the others are
 * drawn as 2px round strokes, which is how the Lucide icons of the PWA are made.
 */
fun pathIcon(name: String, vararg paths: String, filled: Boolean = false): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        for (data in paths) {
            val nodes = PathParser().parsePathString(data).toNodes()
            if (filled) addPath(nodes, fill = SolidColor(Color.Black))
            else addPath(
                nodes,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
                strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
            )
        }
    }.build()

/** Pair with visible text. Compact controls keep the label at large font scales. */
@Composable
fun LeadingIcon(icon: ImageVector, tint: Color = LocalContentColor.current) {
    if (!largeText()) Icon(icon, null, Modifier.padding(end = 6.dp).size(18.dp), tint = tint)
}

/** Icons shared by actions, metrics and navigation: 24 dp grid, 2 dp round strokes, or filled for the tabs. */
object Icons {
    val Play = pathIcon("Play", "M7 4.5v15l12-7.5z")
    val Pause = pathIcon("Pause", "M8 5v14 M16 5v14")
    val Resume = pathIcon("Resume", "M3 9a9 9 0 1 1 1 9 M3 4v5h5 M10 8v8l6-4z")
    val Calendar = pathIcon("Calendar", "M5 5h14q2 0 2 2v12q0 2-2 2H5q-2 0-2-2V7q0-2 2-2 M7 3v4 M17 3v4 M3 10h18")
    val Finish = pathIcon("Finish", "M5 22V4q4-3 8 0t8 0v10q-4 3-8 0t-8 0 M5 9q4-3 8 0t8 0 M13 4v10")
    val Goal = pathIcon("Goal", "M20 8a9 9 0 1 0 1 5 M15 8a5 5 0 1 0 2 5 M9 11l3 3 9-10")
    val Streak = pathIcon("Streak", "M12 2q2 7-3 10l-2-5Q3 12 4 16a8 8 0 0 0 16-2q0-6-8-12Z M9 20q-1-3 3-6 4 3 3 6")
    val Trophy = pathIcon("Trophy", "M6 3H18V9A6 6 0 0 1 6 9Z", "M6 5H2V7Q2 11 6 11M18 5H22V7Q22 11 18 11M12 15V21M7 21H17")
    val Clock = pathIcon("Clock", "M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18z M12 7v5l3 2")
    val Book = pathIcon("Book", "M12 6.5v14 M12 6.5Q8 4 3 4.500v14q5-.5 9 2 4-2.500 9-2v-14q-5-.5-9 2z")
    val Bookmark = pathIcon("Bookmark", "M6 3h12v18l-6-4.500-6 4.500z")
    val Barcode = pathIcon("Barcode", "M3 7V5q0-2 2-2h2 M17 3h2q2 0 2 2v2 M21 17v2q0 2-2 2h-2 M7 21H5q-2 0-2-2v-2 M8 8v8 M12 8v8 M16 8v8")
    val Camera = pathIcon("Camera", "M4 7h3l2-3h6l2 3h3q2 0 2 2v9q0 2-2 2H4q-2 0-2-2V9q0-2 2-2z M12 9.500a3.500 3.500 0 1 0 0 7 3.500 3.500 0 1 0 0-7z")
    val Picture = pathIcon("Picture", "M5 3h14q2 0 2 2v14q0 2-2 2H5q-2 0-2-2V5q0-2 2-2z M3 17l5-5 4 4 3-3 6 5 M15.500 7.500h.01")
    val Quote = pathIcon("Quote", "M9 7Q5 8 5 13v4h5v-5H6 M19 7q-4 1-4 6v4h5v-5h-4")
    val Note = pathIcon("Note", "M5 3h14v18H5z M9 8h6 M9 12h6 M9 16h3")
    val Share = pathIcon("Share", "M12 15V3 M7.500 7.500 12 3l4.500 4.500 M5 12v7q0 2 2 2h10q2 0 2-2v-7")
    val More = pathIcon("More", "M12 5h.01 M12 12h.01 M12 19h.01")
    val Layers = pathIcon("Layers", "M3 7l9-4 9 4-9 4z M3 12l9 4 9-4 M3 17l9 4 9-4")
    val Repeat = pathIcon("Repeat", "M4 12V9q0-3 3-3h13 M17 3l3 3-3 3 M20 12v3q0 3-3 3H4 M7 21l-3-3 3-3")
    val Star = pathIcon("Star", "M12 2.800l2.900 5.900 6.500.9-4.700 4.600 1.100 6.500L12 17.600l-5.800 3.100 1.100-6.500L2.600 9.600l6.500-.9z")
    val Home = pathIcon("Home", "M3 11.5 12 4l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z", filled = true)
    val Shelves = pathIcon("Shelves", "M4 3h3.500v18H4zM9 3h3.500v18H9zM14.300 4.200l3.400-.9 4 16.800-3.400.9z", filled = true)
    val Journal = pathIcon("Journal", "M6 2h13v20H6a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2zM8 6v2h8V6zM8 10.500v2h5.500v-2z", filled = true)
    val Stats = pathIcon("Stats", "M4 20V10h3.5v10zM10.25 20V4h3.5v16zM16.5 20v-7H20v7z", filled = true)
    // Lucide's settings: the gear that opens Settings from Today.
    val Gear = pathIcon(
        "Gear",
        "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
        "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z",
    )
    val Minus = pathIcon("Minus", "M5 12h14")
    val Plus = pathIcon("Plus", "M5 12h14", "M12 5v14")
    val Close = pathIcon("Close", "M18 6 6 18", "m6 6 12 12")
    val Search = pathIcon("Search", "m21 21-4.34-4.34", "M11 3a8 8 0 1 0 0 16 8 8 0 1 0 0-16z")
    val Back = pathIcon("Back", "m12 19-7-7 7-7", "M19 12H5")
    val ChevronRight = pathIcon("ChevronRight", "m9 18 6-6-6-6")
    val ChevronUp = pathIcon("ChevronUp", "m18 15-6-6-6 6")
    val ChevronDown = pathIcon("ChevronDown", "m6 9 6 6 6-6")
    val Check = pathIcon("Check", "M20 6 9 17l-5-5")
    val Trash = pathIcon("Trash", "M3 6h18", "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6", "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2")
    val Pencil = pathIcon("Pencil", "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z", "m15 5 4 4")
}

/**
 * Changes a number with thumb-sized buttons: pages, minutes, goals. Like the number
 * controls of other apps it also takes a typed value (tap the number), repeats while + or − is
 * held, and moves step by step when the number is dragged sideways.
 *
 * - [snap]: the grid a typed number is rounded to. The buttons always move by [step].
 * - [large]: the big number of the settings sheets.
 * - [typedSuffix]: shown after the typed number when [format] does not show the plain number,
 *   such as a time "1:30" that is typed in seconds.
 * - [autoFocus]: starts with the keyboard open. [onDone] gets the final value after the keyboard's Done key.
 */
@Composable
fun Stepper(
    value: Double,
    onValueChange: (Double) -> Unit,
    step: Double,
    label: String,
    modifier: Modifier = Modifier,
    min: Double = 0.0,
    max: Double = Double.POSITIVE_INFINITY,
    format: (Double) -> String = { formatNumber(it) },
    snap: Double = step,
    large: Boolean = false,
    typedSuffix: String? = null,
    autoFocus: Boolean = false,
    onDone: ((Double) -> Unit)? = null,
) = NumberStepper(value, onValueChange, step, label, modifier, min, max, format, snap, large, typedSuffix, autoFocus, onDone, whole = false)

/** A stepper for whole numbers: sets, reps, seconds. */
@Composable
fun IntStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    step: Int = 1,
    min: Int = 0,
    max: Int = Int.MAX_VALUE,
    format: (Int) -> String = { it.toString() },
    snap: Int = step,
    large: Boolean = false,
    typedSuffix: String? = null,
    autoFocus: Boolean = false,
    onDone: ((Int) -> Unit)? = null,
) = NumberStepper(
    value = value.toDouble(),
    onValueChange = { onValueChange(it.roundToInt()) },
    step = step.toDouble(),
    label = label,
    modifier = modifier,
    min = min.toDouble(),
    max = max.toDouble(),
    format = { format(it.roundToInt()) },
    snap = snap.toDouble(),
    large = large,
    typedSuffix = typedSuffix,
    autoFocus = autoFocus,
    onDone = onDone?.let { done -> { done(it.roundToInt()) } },
    whole = true,
)

private const val FIRST_REPEAT_MS = 400L
private const val SECOND_REPEAT_MS = 250L
private const val FASTEST_REPEAT_MS = 60L
private const val MAX_TYPED_LENGTH = 8
private val ScrubDistance = 24.dp
private val NumberShape = RoundedCornerShape(12.dp)
private val SmallNumber = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
private val LargeNumber = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.68).sp, textAlign = TextAlign.Center)

/** The value as last sent, so steps that come faster than the next recomposition still add up. */
private class Latest(var value: Double)

private fun typedText(value: Double, whole: Boolean): String = if (whole) value.roundToLong().toString() else formatNumber(value)

@Composable
private fun NumberStepper(
    value: Double,
    onValueChange: (Double) -> Unit,
    step: Double,
    label: String,
    modifier: Modifier,
    min: Double,
    max: Double,
    format: (Double) -> String,
    snap: Double,
    large: Boolean,
    typedSuffix: String?,
    autoFocus: Boolean,
    onDone: ((Double) -> Unit)?,
    whole: Boolean,
) {
    val haptics = rememberHaptics()
    val latest = remember { Latest(value) }
    latest.value = value
    val change by rememberUpdatedState(onValueChange)
    // Showing the number, or typing over it: see `NumberEntry`.
    var entry by remember { mutableStateOf(if (autoFocus) NumberEntry.Typing(value, typedText(value, whole)) else NumberEntry.Showing) }

    fun send(next: Double) {
        latest.value = next
        change(next)
    }

    fun enter(event: NumberEntryEvent) {
        val step = numberEntryAfter(entry, event, latest.value, min, max, snap)
        entry = step.entry
        step.send?.let(::send)
    }

    // Every valid keystroke is sent right away. Tapping "Save" does not take the focus from the
    // field, so a value kept back until the keyboard closes would be lost on the way.
    fun type(typed: String) = enter(NumberEntryEvent.Type(typed))

    fun finishTyping() = enter(NumberEntryEvent.Finish)

    fun startTyping() = enter(NumberEntryEvent.Start(latest.value, typedText(latest.value, whole)))

    /** One step from the latest value. False at the limit, so a held button stops. */
    fun stepBy(direction: Int): Boolean {
        finishTyping()
        val next = (latest.value + direction * step).coerceIn(min, max)
        if (next == latest.value) return false
        send(next)
        haptics.perform(Haptic.STEP)
        return true
    }
    val stepNow by rememberUpdatedState<(Int) -> Boolean> { stepBy(it) }

    val shown = format(value)
    // "+5kg" is typed as 5 between "+" and "kg". A value shown as a word ("None") borrows them from one step away.
    val probe = if (value + step <= max) value + step else value - step
    val (prefix, suffix) = if (typedSuffix != null) TypedAffixes("", typedSuffix)
    else typedAffixes(value, probe, format) { typedText(it, whole) }
    val style = if (large) LargeNumber else SmallNumber
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val typing = entry as? NumberEntry.Typing
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        RepeatButton(Icons.Minus, "Decrease $label", enabled = value > min) { stepNow(-1) }
        Box(
            Modifier
                .widthIn(min = if (large) 132.dp else 84.dp)
                .heightIn(min = 48.dp)
                .clip(NumberShape)
                .then(
                    if (typing != null) {
                        Modifier.background(PapierColors.Muted)
                    } else {
                        Modifier
                            .semantics {
                                contentDescription = "$label $shown"
                                customActions = listOf(
                                    CustomAccessibilityAction("Increase $label") { stepNow(1) },
                                    CustomAccessibilityAction("Decrease $label") { stepNow(-1) },
                                )
                            }
                            .clickable(role = Role.Button, onClickLabel = "Edit value") { startTyping() }
                            // Sideways only, so a vertical drag still scrolls the page or pulls the sheet down.
                            .pointerInput(rtl) {
                                val distance = ScrubDistance.toPx()
                                var travelled = 0f
                                detectHorizontalDragGestures(onDragStart = { travelled = 0f }) { change, dx ->
                                    change.consume()
                                    travelled += if (rtl) -dx else dx
                                    while (abs(travelled) >= distance) {
                                        val direction = if (travelled > 0) 1 else -1
                                        travelled -= direction * distance
                                        stepNow(direction)
                                    }
                                }
                            }
                    },
                )
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (typing != null) {
                NumberField(
                    initial = typing.text,
                    prefix = prefix,
                    suffix = suffix,
                    style = style,
                    label = label,
                    whole = whole,
                    allowMinus = min < 0,
                    onType = ::type,
                    onFinish = ::finishTyping,
                    onDone = { typed ->
                        type(typed)
                        finishTyping()
                        onDone?.invoke(latest.value)
                    },
                )
            } else {
                Text(shown, style = style, maxLines = 1)
            }
        }
        RepeatButton(Icons.Plus, "Increase $label", enabled = value < max) { stepNow(1) }
    }
}

/** The number as a text field, with the whole text selected so typing replaces it. */
@Composable
private fun NumberField(
    initial: String,
    prefix: String,
    suffix: String,
    style: TextStyle,
    label: String,
    whole: Boolean,
    allowMinus: Boolean,
    onType: (String) -> Unit,
    onFinish: () -> Unit,
    onDone: (String) -> Unit,
) {
    val state = remember { TextFieldState(initial, TextRange(0, initial.length)) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val type by rememberUpdatedState(onType)
    val finish by rememberUpdatedState(onFinish)
    val done by rememberUpdatedState(onDone)

    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.collect { type(it) } }
    // Back closes the keyboard but leaves the field focused, so a closed keyboard ends the typing too.
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var keyboardSeen by remember { mutableStateOf(false) }
    LaunchedEffect(keyboardOpen) {
        if (keyboardOpen) keyboardSeen = true else if (keyboardSeen) finish()
    }
    // A sheet closed while typing keeps the typed number, or puts back the old one for garbage.
    DisposableEffect(Unit) { onDispose { finish() } }
    var hadFocus by remember { mutableStateOf(false) }

    val content = LocalContentColor.current
    val affix = style.copy(color = PapierColors.MutedForeground)
    BasicTextField(
        state = state,
        modifier = Modifier
            .focusRequester(focus)
            .onFocusChanged { if (it.isFocused) hadFocus = true else if (hadFocus) finish() }
            .semantics { contentDescription = label },
        textStyle = style.copy(color = content),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (whole) KeyboardType.Number else KeyboardType.Decimal,
            imeAction = ImeAction.Done,
            autoCorrectEnabled = false,
        ),
        onKeyboardAction = KeyboardActionHandler {
            keyboard?.hide()
            // The text as it is now: the last keystroke may not have reached onType yet.
            done(state.text.toString())
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        inputTransformation = InputTransformation.maxLengthReject(MAX_TYPED_LENGTH).then(numberCharacters(whole, allowMinus)),
        cursorBrush = SolidColor(PapierColors.Primary),
        decorator = TextFieldDecorator { inner ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (prefix.isNotEmpty()) Text(prefix, style = affix, maxLines = 1)
                inner()
                if (suffix.isNotEmpty()) Text(suffix, style = affix, maxLines = 1)
            }
        },
    )
}

/** Keeps out what cannot be part of a number, such as letters from a pasted text or a hardware keyboard. */
private fun numberCharacters(whole: Boolean, allowMinus: Boolean) = InputTransformation {
    val fits = asCharSequence().all { char ->
        char in '0'..'9' || (!whole && (char == '.' || char == ',')) || (allowMinus && char == '-')
    }
    if (!fits) revertAllChanges()
}

/**
 * A round + or − button. A tap is one step. Held, it repeats after [FIRST_REPEAT_MS], faster and
 * faster down to [FASTEST_REPEAT_MS], until the finger lifts, slides away or the limit is reached.
 *
 * The press is Pressed, then Repeating once the first repeat stepped. Both live in the gesture below,
 * which ends with the touch: a Repeating press takes its lift away from the click (it consumes it first),
 * so the hold's steps get no tap on top, and nothing of it is left for the next TalkBack or keyboard click.
 */
@Composable
private fun RepeatButton(icon: ImageVector, description: String, enabled: Boolean, onStep: () -> Boolean) {
    val colors = IconButtonDefaults.filledTonalIconButtonColors()
    val step by rememberUpdatedState(onStep)
    Box(
        Modifier
            .size(52.dp)
            // Watches the press next to the click below, which keeps tap, keyboard and TalkBack working as usual.
            .pointerInput(Unit) {
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var repeating = false
                        val repeat = launch {
                            delay(FIRST_REPEAT_MS)
                            var gap = SECOND_REPEAT_MS
                            while (step()) {
                                repeating = true
                                delay(gap)
                                gap = (gap * 4 / 5).coerceAtLeast(FASTEST_REPEAT_MS)
                            }
                        }
                        try {
                            while (true) {
                                // Before the click below sees it, so a lift after repeating can be taken from it.
                                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (repeating) change.consume()
                                    break
                                }
                                if (change.isOutOfBounds(size, extendedTouchPadding)) break
                                // A scroll around took the touch.
                                if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.id == down.id && it.isConsumed }) break
                            }
                        } finally {
                            repeat.cancel()
                        }
                    }
                }
            }
            .clip(CircleShape)
            .background(if (enabled) colors.containerColor else colors.disabledContainerColor)
            .clickable(enabled = enabled, role = Role.Button, interactionSource = null, indication = ripple()) { step() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (enabled) colors.contentColor else colors.disabledContentColor)
    }
}

/**
 * Bottom padding for the part of the keyboard that covers this layout. A tab sits above the bottom
 * bar, which the keyboard covers as well, so plain imePadding() would leave a gap of the bar's height.
 */
@Composable
fun Modifier.keyboardPadding(): Modifier {
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime.getBottom(density)
    var below by remember { mutableIntStateOf(0) }
    return onGloballyPositioned { layout ->
        val window = layout.findRootCoordinates().size.height
        below = (window - layout.positionInRoot().y - layout.size.height).roundToInt().coerceAtLeast(0)
    }.padding(bottom = with(density) { (keyboard - below).coerceAtLeast(0).toDp() })
}

@OptIn(ExperimentalMaterial3Api::class)
private val FULL_SHEET = setOf(SheetValue.Hidden, SheetValue.Expanded)

/**
 * The state of the app's bottom sheets: they open all the way and close all the way, never half.
 * What Material's deprecated `rememberModalBottomSheetState(skipPartiallyExpanded = true)` did: without
 * the half-open stop, the new flag about that stop changes nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberFullSheetState(): SheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = FULL_SHEET)
