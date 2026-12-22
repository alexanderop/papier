package io.github.alexanderop.papier.core.ui

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.alexanderop.papier.core.Accent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The accent the reader picked in Settings. [PapierTheme] provides it; everything that is the loud colour reads it. */
val LocalAccent = staticCompositionLocalOf { Accent.PAPER }

/** Dark surfaces shared by the app and its workout controls. */
object PapierColors {
    val Background = Color(0xFF0B0C0E)
    val Foreground = Color(0xFFF4F5F7)
    val Card = Color(0xFF15171B)
    /** The one loud colour: the reader's [Accent], paper unless they picked another. */
    val Primary: Color
        @Composable @ReadOnlyComposable get() = Color(LocalAccent.current.color)
    val OnPrimary: Color
        @Composable @ReadOnlyComposable get() = Color(LocalAccent.current.onColor)
    val Muted = Color(0xFF1F2228)
    val MutedForeground = Color(0xFFA4ABB7)
    val Border = Color(0xFF2B2F37)
    val Destructive = Color(0xFFFF6464)
    val Achievement = Color(0xFFFFD166)
    /** Missed reps and deloads, and the "Get ready" of the interval timers. */
    val Warn = Color(0xFFFFB020)
    /** The rest of an interval timer: calm, and told apart from work across the room. */
    val Rest = Color(0xFF5BC8FF)
}

private fun schemeOf(accent: Accent) = darkColorScheme(
    primary = Color(accent.color),
    onPrimary = Color(accent.onColor),
    primaryContainer = Color(accent.container),
    onPrimaryContainer = Color(accent.onContainer),
    secondary = Color(accent.color),
    onSecondary = Color(accent.onColor),
    secondaryContainer = Color(accent.subtle),
    onSecondaryContainer = Color(accent.onContainer),
    tertiary = PapierColors.Warn,
    onTertiary = Color(0xFF2A1C00),
    background = PapierColors.Background,
    onBackground = PapierColors.Foreground,
    surface = PapierColors.Background,
    onSurface = PapierColors.Foreground,
    surfaceVariant = PapierColors.Muted,
    onSurfaceVariant = PapierColors.MutedForeground,
    surfaceContainerLowest = PapierColors.Background,
    surfaceContainerLow = PapierColors.Card,
    surfaceContainer = PapierColors.Card,
    surfaceContainerHigh = PapierColors.Muted,
    surfaceContainerHighest = PapierColors.Muted,
    surfaceBright = PapierColors.Muted,
    surfaceDim = PapierColors.Background,
    outline = PapierColors.Border,
    outlineVariant = PapierColors.Border,
    error = PapierColors.Destructive,
    onError = Color(0xFF2B0A0A),
    errorContainer = Color(0xFF4A1A1A),
    onErrorContainer = Color(0xFFFFDAD6),
    // Snackbars: a raised dark surface with a lime action, not the default pale one.
    inverseSurface = PapierColors.Border,
    inverseOnSurface = PapierColors.Foreground,
    inversePrimary = Color(accent.color),
    scrim = Color.Black,
)

private val Schemes = Accent.entries.associateWith(::schemeOf)

private val PapierShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Expressive motion: things that move or change size spring and settle, colours and fades follow
 * the effects springs. Screens read it as `MaterialTheme.motionScheme`. With the system's animations
 * removed ([rememberReducedMotion]) every one of them is a snap: the end state on the next frame.
 */
@Composable
fun PapierTheme(accent: Accent = Accent.PAPER, content: @Composable () -> Unit) {
    val motion = if (rememberReducedMotion()) InstantMotion else MotionScheme.expressive()
    CompositionLocalProvider(LocalAccent provides accent) {
        MaterialTheme(typography = PapierType, colorScheme = Schemes.getValue(accent), motionScheme = motion, shapes = PapierShapes) {
            Surface(color = PapierColors.Background, contentColor = PapierColors.Foreground, content = content)
        }
    }
}

/**
 * The system's "Remove animations" (animator duration scale 0). Compose's own springs and tweens do
 * not follow that setting, so the theme and the wavy bars ask for it. Read when the screen first draws.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** The motion scheme with animations removed: everything lands at once. */
private object InstantMotion : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/**
 * A button's [corner] and the squarer shape it morphs to while pressed, the press feedback of
 * Material 3 Expressive. For the buttons a reader hits with a sweaty thumb: Start, Pause, Done.
 */
fun pressShapes(corner: Dp): ButtonShapes = ButtonShapes(RoundedCornerShape(corner), RoundedCornerShape(corner * PRESSED_CORNER))

private const val PRESSED_CORNER = 0.4f

/**
 * [pressShapes] for a tap area that is not a Material button (the big round counter): the shape to
 * clip it to, squarer while [press] is pressed. Drawing only, the tap itself is not delayed.
 */
@Composable
fun pressedShape(press: InteractionSource, corner: Dp): Shape {
    val pressed by press.collectIsPressedAsState()
    val now by animateDpAsState(if (pressed) corner * PRESSED_CORNER else corner, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
    return RoundedCornerShape(now.coerceAtLeast(0.dp))
}
