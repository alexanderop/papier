package io.github.alexanderop.papier.core.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

/** The widest a chip with a name somebody typed gets: a longer name ends in an ellipsis, so the next chip still shows. */
val ChipLabelMax = 220.dp

/** How much of the chip before or after the lit one stays in view when the row moves to it. */
private val Peek = 32.dp

/**
 * A row of chips that scrolls sideways when there are more than fit. Every such row in the app is this
 * one, so each of them keeps the two promises a row that scrolls has to keep:
 *
 * - The lit chip is in view. [selected] is its index; the row starts on it and moves to it when the
 *   choice changes, also when it changed somewhere else (a finished workout moves "next" on).
 * - A side that has more fades out ([scrollFade]), so a chip cut by the edge reads as "more this way"
 *   and not as a row that does not fit.
 *
 * [contentPadding] is the room the chips keep from the row's ends while nothing is scrolled.
 */
@Composable
fun ChipRow(
    modifier: Modifier = Modifier,
    selected: Int? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    content: LazyListScope.() -> Unit,
) {
    val state = rememberLazyListState()
    val peek = with(LocalDensity.current) { Peek.roundToPx() }
    LaunchedEffect(selected) {
        if (selected == null || selected < 0) return@LaunchedEffect
        // The first run comes before the first layout: wait for it, then jump. Later runs are a change, and slide.
        val first = state.layoutInfo.totalItemsCount == 0
        val info = snapshotFlow { state.layoutInfo }.first { it.totalItemsCount > 0 }
        val item = info.visibleItemsInfo.firstOrNull { it.index == selected }
        val end = info.viewportEndOffset - info.afterContentPadding
        when {
            item == null -> if (first) state.scrollToItem(selected, -peek) else state.animateScrollToItem(selected, -peek)
            item.offset < 0 -> (item.offset - peek).toFloat().let { if (first) state.scrollBy(it) else state.animateScrollBy(it) }
            item.offset + item.size > end -> (item.offset + item.size - end + peek).toFloat().let { if (first) state.scrollBy(it) else state.animateScrollBy(it) }
        }
    }
    LazyRow(
        modifier = modifier.scrollFade(state),
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/**
 * Fades out the side of a row that scrolls sideways while there is more on that side. It goes before
 * the modifier that scrolls: `Modifier.scrollFade(state).horizontalScroll(state)`.
 */
fun Modifier.scrollFade(state: ScrollableState, width: Dp = 24.dp): Modifier = this
    // Its own layer, so the fade cuts the chips out and shows whatever is behind the row.
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = width.toPx()
        val ltr = layoutDirection == LayoutDirection.Ltr
        val left = if (ltr) state.canScrollBackward else state.canScrollForward
        val right = if (ltr) state.canScrollForward else state.canScrollBackward
        if (left) drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = fade),
            size = Size(fade, size.height),
            blendMode = BlendMode.DstIn,
        )
        if (right) drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - fade, endX = size.width),
            topLeft = Offset(size.width - fade, 0f),
            size = Size(fade, size.height),
            blendMode = BlendMode.DstIn,
        )
    }
