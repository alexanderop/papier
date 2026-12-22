package io.github.alexanderop.papier.feature.awards.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.semantics.semantics
import io.github.alexanderop.papier.feature.awards.medals

@Composable
internal fun MedalsPage(model: Model, dispatch: (Msg) -> Unit) {
    val all = remember(model.state.books) { medals(model.state.books) }
    Column(Modifier.fillMaxSize().padding(horizontal = ScreenInset)) {
        DetailHeader("Medals") { dispatch(Msg.Nav.Back) }
        LazyColumn(contentPadding = PaddingValues(bottom = ScreenBottom), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(all.sortedByDescending { it.earned }, key = { it.id }) { medal ->
                PapierCard(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
                    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(medal.fraction, PapierColors.Achievement, 52.dp, 5.dp) { Icon(Icons.Trophy, null, tint = if (medal.earned) PapierColors.Achievement else PapierColors.MutedForeground) }
                        Column(Modifier.weight(1f)) {
                            Text(medal.title, style = MaterialTheme.typography.titleMedium)
                            TileNote(medal.how)
                            Text(if (medal.earned) "Earned" else "${grouped(medal.have)} of ${grouped(medal.need)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = if (medal.earned) PapierColors.Achievement else PapierColors.MutedForeground)
                        }
                    }
                }
            }
        }
    }
}

/** How many there are, and which one is closest. */
@Composable
internal fun MedalsCard(model: Model, dispatch: (Msg) -> Unit) {
    val all = remember(model.state.books) { medals(model.state.books) }
    val next = all.filterNot { it.earned }.maxByOrNull { it.fraction }
    PapierCard(Modifier.fillMaxWidth(), { dispatch(Msg.Nav.Open(Page.Medals)) }) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Trophy, null, tint = PapierColors.Achievement)
            Column(Modifier.weight(1f)) {
                Text("Medals: ${all.count { it.earned }} of ${all.size}", style = MaterialTheme.typography.titleMedium)
                if (next != null) TileNote("Next: ${next.title}, ${grouped(next.have)} of ${grouped(next.need)}")
            }
            Icon(Icons.ChevronRight, null, tint = PapierColors.MutedForeground)
        }
    }
}
