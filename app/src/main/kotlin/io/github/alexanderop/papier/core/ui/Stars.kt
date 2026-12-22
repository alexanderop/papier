package io.github.alexanderop.papier.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alexanderop.papier.core.starsText

private val Filled = pathIcon("StarFilled", "M12 1.800l3.200 6.500 7.200 1-5.200 5.100 1.200 7.200L12 18.200l-6.400 3.400 1.200-7.200L1.600 9.300l7.200-1z", filled = true)

/** One star, filled from the left by [half] steps of two. */
@Composable
private fun Star(half: Int, size: Dp) {
    Box(Modifier.size(size)) {
        Icon(Filled, null, Modifier.size(size), tint = PapierColors.Border)
        if (half > 0) Icon(Filled, null, Modifier.size(size).drawWithContent { clipRect(right = this.size.width * if (half == 1) 0.5f else 1f) { this@drawWithContent.drawContent() } }, tint = PapierColors.Achievement)
    }
}

/** A rating to read, in half stars from 1 to 10. */
@Composable
fun Stars(rating: Int, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    Row(modifier.clearAndSetSemantics { contentDescription = "${starsText(rating)} of 5 stars" }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (star in 1..5) Star((rating - (star - 1) * 2).coerceIn(0, 2), size)
    }
}

/** The rating after a tap on [star]: the whole star, on the same one again its half, then none. */
fun ratingAfter(rating: Int?, star: Int): Int? = when (rating) {
    star * 2 -> star * 2 - 1
    star * 2 - 1 -> null
    else -> star * 2
}

/** A rating to give. Five targets of 48 dp instead of ten narrow halves. */
@Composable
fun StarPicker(rating: Int?, onRate: (Int?) -> Unit) {
    val haptics = rememberHaptics()
    Column {
        Row {
            for (star in 1..5) IconButton(
                onClick = { onRate(ratingAfter(rating, star)); haptics.perform(Haptic.STEP) },
                modifier = Modifier.size(52.dp),
            ) { Box(Modifier.clearAndSetSemantics { contentDescription = "Rate $star of 5" }) { Star(((rating ?: 0) - (star - 1) * 2).coerceIn(0, 2), 34.dp) } }
        }
        Text(if (rating == null) "Not rated. Tap a star twice for a half" else "${starsText(rating)} of 5 stars", color = PapierColors.MutedForeground, style = MaterialTheme.typography.bodyMedium)
    }
}
