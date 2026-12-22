package io.github.alexanderop.papier.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alexanderop.papier.core.ui.PapierColors
import kotlinx.coroutines.delay

/*
 * Small pieces the Home tab, the Train tab and the picker share. They live here because
 * these three screens are one part of the port. They could move to ui/Components.kt later.
 */

private const val DISARM_AFTER_MS = 4000L

/**
 * The two taps of a destructive action, for every button that asks them: the first tap arms it, the
 * second confirms. It disarms by itself after [DISARM_AFTER_MS]. Made by [rememberArming].
 */
@Stable
internal class Arming {
    var armed by mutableStateOf(false)
        private set

    /** A tap: arms, or confirms with [onConfirm] when armed. */
    fun tap(onConfirm: () -> Unit) {
        armed = !armed
        if (!armed) onConfirm()
    }

    internal fun disarm() {
        armed = false
    }
}

@Composable
internal fun rememberArming(): Arming {
    val arming = remember { Arming() }
    LaunchedEffect(arming.armed) {
        if (arming.armed) {
            delay(DISARM_AFTER_MS)
            arming.disarm()
        }
    }
    return arming
}

/**
 * A destructive action that needs two taps instead of a dialog, like the PWA's ConfirmButton.
 * The first tap arms it and changes the label. It disarms by itself after a few seconds.
 * `ghost` is the quiet form, for a list row.
 */
@Composable
internal fun ConfirmButton(
    label: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    ghost: Boolean = false,
    height: Dp = 52.dp,
) {
    val arming = rememberArming()
    val armed = arming.armed
    val onClick = { arming.tap(onConfirm) }
    val text = @Composable {
        // Read out the new label, so a screen reader user knows a second tap is needed.
        Text(
            if (armed) confirmLabel else label,
            fontWeight = if (ghost) FontWeight.SemiBold else FontWeight.Bold,
            fontSize = if (height >= 52.dp) 16.sp else 15.sp,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (ghost) {
        TextButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = maxOf(height, 48.dp)),
            colors = ButtonDefaults.textButtonColors(contentColor = PapierColors.Destructive),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) { text() }
    } else {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = height),
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = PapierColors.Muted, contentColor = PapierColors.Destructive),
        ) { text() }
    }
}

/** The small uppercase label above a section. */
@Composable
internal fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = PapierColors.MutedForeground) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
    )
}

/** A lime pill such as "Next" or "New record". */
@Composable
internal fun RecordBadge(label: String) {
    Badge(containerColor = PapierColors.Achievement, contentColor = PapierColors.Background) {
        LeadingIcon(Icons.Trophy)
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun PillBadge(text: String, modifier: Modifier = Modifier) {
    Badge(modifier = modifier, containerColor = PapierColors.Primary, contentColor = PapierColors.OnPrimary) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

private val CardBorder = BorderStroke(1.dp, PapierColors.Border)

/** A raised surface that groups one topic, with shared borders and corners. */
@Composable
internal fun PapierCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.outlinedCardColors(containerColor = PapierColors.Card, contentColor = PapierColors.Foreground)
    if (onClick != null) {
        OutlinedCard(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large, colors = colors, border = CardBorder, content = content)
    } else {
        OutlinedCard(modifier = modifier, shape = MaterialTheme.shapes.large, colors = colors, border = CardBorder, content = content)
    }
}

/** Primary action height for a thumb in the gym. */
internal val ButtonHeight = 52.dp

/**
 * The one card of a screen that says what to do next: the accent's faint ground fading into the card, and the accent's
 * border. One a screen, or none of them is the hero.
 */
@Composable
internal fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val accent = LocalAccent.current
    val colors = CardDefaults.outlinedCardColors(containerColor = PapierColors.Card, contentColor = PapierColors.Foreground)
    OutlinedCard(modifier = modifier, shape = MaterialTheme.shapes.large, colors = colors, border = BorderStroke(1.dp, Color(accent.container))) {
        Column(Modifier.background(Brush.verticalGradient(0f to Color(accent.subtle), HERO_FADE to PapierColors.Card)), content = content)
    }
}

/** How far down a [HeroCard] its tint reaches: the rows below it stand on the plain card. */
private const val HERO_FADE = 0.55f

/** Digits of one width, so numbers below each other line up. */
internal val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

/**
 * [target] as it is drawn: it grows from nothing when the screen first shows and follows every change after that. With
 * the system's animations removed it is [target] at once, see [PapierTheme].
 */
@Composable
internal fun grownFraction(target: Float): Float {
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    val shown = remember { Animatable(0f) }
    LaunchedEffect(target) { shown.animateTo(target, spec) }
    return shown.value
}

/** A ring that is full at [fraction] 1 (and stays full past it), with [content] in its middle. */
@Composable
internal fun ProgressRing(fraction: Float, color: Color, size: Dp, stroke: Dp, modifier: Modifier = Modifier, animate: Boolean = true, content: @Composable BoxScope.() -> Unit = {}) {
    val shown = if (animate) grownFraction(fraction.coerceIn(0f, 1f)) else fraction.coerceIn(0f, 1f)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val width = stroke.toPx()
            val inset = Offset(width / 2, width / 2)
            val arc = Size(this.size.width - width, this.size.height - width)
            drawArc(PapierColors.Muted, 0f, 360f, false, inset, arc, style = Stroke(width))
            if (shown > 0f) drawArc(color, -90f, 360f * shown, false, inset, arc, style = Stroke(width, cap = StrokeCap.Round))
        }
        content()
    }
}

/** A thin bar that is full at [fraction] 1 (and stays full past it). */
@Composable
internal fun ProgressTrack(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp, animate: Boolean = true) {
    val shown = if (animate) grownFraction(fraction.coerceIn(0f, 1f)) else fraction.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(PapierColors.Muted)) {
        if (shown > 0f) Box(Modifier.fillMaxWidth(shown).fillMaxHeight().clip(CircleShape).background(color))
    }
}
