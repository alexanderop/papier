package io.github.alexanderop.papier.core.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The limit wraps a saved row. Its visible children, including a single leftover, determine the actual width. */
@Composable
internal fun gridColumnLimit(): Int {
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return when {
        largeText() || width < 268.dp -> 1
        width < 344.dp -> 2
        else -> 3
    }
}

/** Shared spacing for mixed rows of actions, lists and charts. Allow the tallest tile to set the row height. */
@Composable
internal fun CompactTile(
    title: String, third: Boolean, color: Color, subject: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().heightIn(min = if (third) 108.dp else 136.dp).padding(if (third) 9.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (third) 5.dp else 7.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, Modifier.fillMaxWidth(), style = if (third) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                color = color, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (subject != null) TileNote(subject)
        }
        content()
    }
}

@Composable
internal fun TileValue(value: String, third: Boolean) {
    Text(value, style = MaterialTheme.typography.titleMedium.merge(TabularNumbers),
        fontSize = if (third) 16.sp else 20.sp, lineHeight = if (third) 20.sp else 25.sp,
        fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun TileNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = PapierColors.MutedForeground,
        maxLines = 2, overflow = TextOverflow.Ellipsis)
}
