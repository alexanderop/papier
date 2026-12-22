package io.github.alexanderop.papier.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The one filled button of a page or sheet: what most readers came to do. */
@Composable
internal fun PrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    Button(onClick, modifier = modifier.heightIn(min = ButtonHeight), enabled = enabled, shapes = pressShapes(14.dp), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)) {
        if (icon != null) LeadingIcon(icon)
        Text(label, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun SecondaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    FilledTonalButton(
        onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled, shapes = pressShapes(14.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = PapierColors.Muted, contentColor = PapierColors.Foreground),
    ) {
        if (icon != null) LeadingIcon(icon)
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

/** A sheet of the app: opens all the way, scrolls when it is taller than the screen, and Back or a swipe closes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberFullSheetState(), containerColor = PapierColors.Card) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                IconButton(onClose) { Icon(Icons.Close, contentDescription = "Close") }
            }
            content()
        }
    }
}

/** A row that opens something: an icon, what it is, and optionally what it holds now. */
@Composable
internal fun ActionRow(icon: ImageVector, label: String, onClick: () -> Unit, note: String? = null, tint: Color = PapierColors.Primary, inset: Dp = 0.dp) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = inset, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = if (tint == PapierColors.Destructive) tint else PapierColors.Foreground)
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = PapierColors.MutedForeground)
        }
    }
}

@Composable
internal fun TextInput(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, lines: Int = 1, number: Boolean = false,
    error: String? = null, words: Boolean = false, onDone: (() -> Unit)? = null, action: ImeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
    leading: ImageVector? = null, trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = lines == 1, minLines = lines, isError = error != null,
        supportingText = error?.let { { Text(it) } }, shape = MaterialTheme.shapes.medium,
        leadingIcon = leading?.let { { Icon(it, null, tint = PapierColors.MutedForeground) } }, trailingIcon = trailing,
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = PapierColors.Border, unfocusedLabelColor = PapierColors.MutedForeground),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (number) KeyboardType.Number else KeyboardType.Text, imeAction = action,
            capitalization = if (words) KeyboardCapitalization.Words else if (lines > 1) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
        ),
        keyboardActions = if (onDone == null) KeyboardActions.Default else KeyboardActions { onDone() },
    )
}

/** One bar. [description] is what TalkBack reads for it, in full: "March: 2 books". */
internal data class BarData(val label: String, val value: Int, val description: String, val strong: Boolean = false)

/** Bars on one baseline with their labels. A zero keeps a sliver, so an empty day is a day and not a gap. */
@Composable
internal fun Bars(bars: List<BarData>, height: Dp, modifier: Modifier = Modifier, goal: Int? = null) {
    val top = maxOf(bars.maxOfOrNull { it.value } ?: 0, goal ?: 0, 1)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        for (bar in bars) {
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = bar.description }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.height(height).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val share = grownFraction(bar.value.toFloat() / top)
                    Box(
                        Modifier.widthIn(max = 26.dp).fillMaxWidth().fillMaxHeight(share.coerceAtLeast(0.03f)).clip(RoundedCornerShape(5.dp))
                            .background(if (bar.value == 0) PapierColors.Border else if (goal == null || bar.value >= goal) PapierColors.Primary else PapierColors.Primary.copy(alpha = 0.55f)),
                    )
                }
                Text(bar.label, fontSize = 12.sp, fontWeight = if (bar.strong) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 1,
                    color = if (bar.strong) PapierColors.Primary else PapierColors.MutedForeground)
            }
        }
    }
}

/** A number that matters and what it counts. */
@Composable
internal fun Figure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { }) {
        Text(value, style = MaterialTheme.typography.titleLarge.merge(TabularNumbers), fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = PapierColors.MutedForeground)
    }
}

/** The title of a section with room for one quiet action. */
@Composable
internal fun SectionTitle(title: String, modifier: Modifier = Modifier, action: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        action()
    }
}
