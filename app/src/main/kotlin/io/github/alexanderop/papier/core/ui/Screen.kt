package io.github.alexanderop.papier.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ScreenInset = 16.dp
val ScreenBottom = 24.dp

/** Let content stack before labels and units start competing for a line. */
@Composable
fun largeText(): Boolean = LocalDensity.current.fontScale > 1.25f

internal val PapierType = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp, fontWeight = FontWeight.ExtraBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun ScreenTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
}

@Composable
fun <T> SectionTabs(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val haptics = rememberHaptics()
    SecondaryTabRow(
        selectedTabIndex = options.indexOfFirst { it.first == selected },
        containerColor = PapierColors.Background,
        contentColor = PapierColors.Primary,
        modifier = Modifier.padding(bottom = 12.dp),
    ) {
        for ((value, label) in options) {
            Tab(
                modifier = Modifier.heightIn(min = 48.dp),
                selected = value == selected,
                onClick = {
                    if (value != selected) {
                        haptics.perform(Haptic.TOGGLE_ON)
                        onSelect(value)
                    }
                },
                selectedContentColor = PapierColors.Primary,
                unselectedContentColor = PapierColors.MutedForeground,
            ) {
                val style = MaterialTheme.typography.labelLarge
                Text(
                    label,
                    Modifier.padding(vertical = 12.dp),
                    style = style,
                    textAlign = TextAlign.Center,
                    // Let two words wrap, but keep a single word like Strength together at large font scales.
                    maxLines = if (' ' in label) 2 else 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = style.fontSize),
                )
            }
        }
    }
}

@Composable
fun DetailHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.Back, contentDescription = "Back") }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun EmptyPanel(title: String, description: String, actions: (@Composable () -> Unit)? = null) {
    PapierCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(ScreenInset), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(description, color = PapierColors.MutedForeground, style = MaterialTheme.typography.bodyMedium)
            if (actions != null) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}
