package io.github.alexanderop.papier.feature.shell.ui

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
import io.github.alexanderop.papier.feature.awards.ui.MedalsCard
import io.github.alexanderop.papier.feature.awards.ui.MedalsPage
import io.github.alexanderop.papier.feature.find.ui.AddScreen
import io.github.alexanderop.papier.feature.find.ui.IsbnSheet
import io.github.alexanderop.papier.feature.find.ui.PileScreen
import io.github.alexanderop.papier.feature.find.ui.PreviewSheet
import io.github.alexanderop.papier.feature.home.ui.CardsPage
import io.github.alexanderop.papier.feature.home.ui.TodayScreen
import io.github.alexanderop.papier.feature.journal.ui.JournalScreen
import io.github.alexanderop.papier.feature.journal.ui.DailyReviewPage
import io.github.alexanderop.papier.feature.journal.ui.NoteSheet
import io.github.alexanderop.papier.feature.library.ui.SeriesScreen
import io.github.alexanderop.papier.feature.library.ui.TrackSheet
import io.github.alexanderop.papier.feature.library.ui.BookScreen
import io.github.alexanderop.papier.feature.library.ui.CollectionsSheet
import io.github.alexanderop.papier.feature.library.ui.CoverSheet
import io.github.alexanderop.papier.feature.library.ui.EditPage
import io.github.alexanderop.papier.feature.library.ui.LibraryScreen
import io.github.alexanderop.papier.feature.reading.ui.FinishSheet
import io.github.alexanderop.papier.feature.reading.ui.LogSheet
import io.github.alexanderop.papier.feature.reading.ui.ReadingSheet
import io.github.alexanderop.papier.feature.reading.ui.SessionScreen
import io.github.alexanderop.papier.feature.settings.ui.RestoreDialog
import io.github.alexanderop.papier.feature.settings.ui.SettingsPage
import io.github.alexanderop.papier.feature.stats.ui.StatsScreen

@Composable
internal fun TabContent(tab: Tab, model: Model, dispatch: (Msg) -> Unit) = when (tab) {
    Tab.TODAY -> TodayScreen(model, dispatch)
    Tab.LIBRARY -> LibraryScreen(model, dispatch)
    Tab.JOURNAL -> JournalScreen(model, dispatch)
    Tab.STATS -> StatsScreen(model, dispatch) { MedalsCard(model, dispatch) }
}

@Composable
internal fun PageContent(page: Page, model: Model, version: String, dispatch: (Msg) -> Unit) {
    when (page) {
        is Page.BookPage -> model.book(page.id)?.let { BookScreen(model, it, dispatch) }
        is Page.Series -> SeriesScreen(model, page.group, dispatch)
        Page.Add -> AddScreen(model, dispatch)
        Page.Pile -> PileScreen(model, dispatch)
        is Page.Edit -> EditPage(model, page, dispatch)
        Page.SessionPage -> SessionScreen(model, dispatch)
        Page.Settings -> SettingsPage(model, version, dispatch)
        Page.Cards -> CardsPage(model, dispatch)
        Page.Medals -> MedalsPage(model, dispatch)
        Page.DailyReview -> DailyReviewPage(model, dispatch)
    }
}

/** The one sheet that is open. Keyed by its kind and book, so the next one starts with fresh fields. */
@Composable
internal fun SheetHost(model: Model, dispatch: (Msg) -> Unit) {
    RestoreDialog(model, dispatch)
    when (val sheet = model.nav.sheet) {
        null -> Unit
        is Sheet.Log -> key(sheet) { LogSheet(model, sheet, dispatch) }
        is Sheet.Finish -> key(sheet) { FinishSheet(model, sheet, dispatch) }
        is Sheet.EditReading -> key(sheet) { ReadingSheet(model, sheet, dispatch) }
        is Sheet.WriteNote -> key(sheet.book, sheet.note) { NoteSheet(model, sheet, dispatch) }
        is Sheet.Isbn -> IsbnSheet(sheet, dispatch)
        is Sheet.Track -> key(sheet.seed.id) { TrackSheet(model, sheet.seed, dispatch) }
        is Sheet.Preview -> PreviewSheet(sheet, dispatch)
        is Sheet.Collections -> CollectionsSheet(model, sheet, dispatch)
        is Sheet.Cover -> CoverSheet(model, sheet, dispatch)
    }
}
