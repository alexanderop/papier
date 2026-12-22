package io.github.alexanderop.papier.feature.settings.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alexanderop.papier.app.elm.*
import io.github.alexanderop.papier.core.*
import io.github.alexanderop.papier.core.ui.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.alexanderop.papier.feature.reading.GoalUnit
import io.github.alexanderop.papier.feature.reading.MAX_DAILY_GOAL
import io.github.alexanderop.papier.feature.reading.MAX_YEARLY_GOAL

@Composable
internal fun SettingsPage(model: Model, version: String, dispatch: (Msg) -> Unit) {
    val goals = model.state.goals
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { dispatch(Msg.Data.Export(it.toString())) } }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { dispatch(Msg.Data.ReadBackup(it.toString())) } }
    val goodreads = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { dispatch(Msg.Data.ReadGoodreads(it.toString())) } }
    Column(Modifier.fillMaxSize().padding(horizontal = ScreenInset)) {
        DetailHeader("Settings") { dispatch(Msg.Nav.Back) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = ScreenBottom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Goals")
            Toggle("Daily goal", goals.daily != null) { on -> dispatch(Msg.Settings.SetGoals(goals.copy(daily = if (on) 20 else null))) }
            goals.daily?.let { daily ->
                ChoiceGroup(GoalUnit.entries, goals.unit, { it.label }, { dispatch(Msg.Settings.SetGoals(goals.copy(unit = it))) })
                Setting(if (goals.unit == GoalUnit.PAGES) "Pages a day" else "Minutes a day") { IntStepper(daily, { dispatch(Msg.Settings.SetGoals(goals.copy(daily = it))) }, "daily goal", step = 5, snap = 1, min = 1, max = MAX_DAILY_GOAL) }
            }
            Toggle("Yearly goal", goals.yearly != null) { on -> dispatch(Msg.Settings.SetGoals(goals.copy(yearly = if (on) 12 else null))) }
            goals.yearly?.let { yearly -> Setting("Books a year") { IntStepper(yearly, { dispatch(Msg.Settings.SetGoals(goals.copy(yearly = it))) }, "yearly goal", min = 1, max = MAX_YEARLY_GOAL) } }

            SectionTitle("Look and feel")
            Accents(model.state.settings.accent) { dispatch(Msg.Settings.SetAccent(it)) }
            Toggle("Vibrate on taps", model.state.settings.haptics) { dispatch(Msg.Settings.SetHaptics(it)) }
            ActionRow(Icons.Home, "Today's cards", { dispatch(Msg.Nav.Open(Page.Cards)) }, "Choose, resize and reorder")

            SectionTitle("Your data")
            Text("Your library lives on this phone. There is no account. Searches and English series titles go to Open Library. The German National Library can receive ISBNs, series IDs and cover requests. For missing Seven Seas covers, Papier sends the ISBN to Penguin Random House.", color = PapierColors.MutedForeground, style = MaterialTheme.typography.bodyMedium)
            ActionRow(Icons.Share, "Save a backup", { runCatching { export.launch("papier-${model.today}.zip") } }, "Books, readings, notes and your own cover photos")
            ActionRow(Icons.Resume, "Restore a backup", { runCatching { import.launch(arrayOf("application/zip", "application/json", "application/octet-stream")) } }, "Replaces the library on this phone")
            ActionRow(Icons.Layers, "Import from Goodreads", { runCatching { goodreads.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) } }, "The CSV file of My Books, Import and export")

            SectionTitle("About Papier")
            Text("Version $version. Book data and covers come from Open Library, and for German books from the German National Library.", color = PapierColors.MutedForeground, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Shown over any page: the file was read, and only a yes replaces what is here. */
@Composable
internal fun RestoreDialog(model: Model, dispatch: (Msg) -> Unit) {
    val state = model.restoring ?: return
    AlertDialog(
        { dispatch(Msg.Data.Restore(false)) }, { TextButton({ dispatch(Msg.Data.Restore(true)) }) { Text("Replace") } }, dismissButton = { TextButton({ dispatch(Msg.Data.Restore(false)) }) { Text("Cancel") } },
        title = { Text("Replace your library?") },
        text = { Text("The backup has ${counted(state.books.size, "book")}. It takes the place of the ${counted(model.state.books.size, "book")} on this phone.") },
    )
}

@Composable
private fun Setting(label: String, control: @Composable () -> Unit) {
    if (largeText()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(label, style = MaterialTheme.typography.titleMedium); control() }
    else Row(verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); control() }
}

@Composable
private fun Toggle(label: String, on: Boolean, set: (Boolean) -> Unit) {
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { set(!on); haptics.toggle(!on) }.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(on, null)
    }
}

@Composable
private fun Accents(selected: Accent, choose: (Accent) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (accent in Accent.entries) Box(
            Modifier.size(48.dp).clip(CircleShape).selectable(accent == selected, role = Role.RadioButton) { choose(accent) }
                .border(2.dp, if (accent == selected) Color(accent.color) else Color.Transparent, CircleShape).padding(7.dp).clip(CircleShape).background(Color(accent.color)).semantics { contentDescription = accent.label },
            contentAlignment = Alignment.Center,
        ) { if (accent == selected) Icon(Icons.Check, null, tint = Color(accent.onColor)) }
    }
}
