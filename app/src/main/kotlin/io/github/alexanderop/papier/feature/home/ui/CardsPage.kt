package io.github.alexanderop.papier.feature.home.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.alexanderop.papier.feature.home.CardKind
import io.github.alexanderop.papier.feature.home.CardSize
import io.github.alexanderop.papier.feature.home.DEFAULT_CARDS
import io.github.alexanderop.papier.feature.home.TodayCard
import io.github.alexanderop.papier.feature.home.moved

/** Which cards Today shows, how large and in which order. Every change is live: Back shows the result. */
@Composable
internal fun CardsPage(model: Model, dispatch: (Msg) -> Unit) {
    val cards = model.state.today
    fun set(next: List<TodayCard>) = dispatch(Msg.Settings.SetCards(next))
    Column(Modifier.fillMaxSize().padding(horizontal = ScreenInset)) {
        DetailHeader("Today's cards") { dispatch(Msg.Nav.Back) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = ScreenBottom), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Medium cards sit two in a row, simple ones three. Cards of one size next to each other share a row.", color = PapierColors.MutedForeground, style = MaterialTheme.typography.bodyMedium)
            cards.forEachIndexed { index, card ->
                key(card.kind) {
                    PapierCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(card.kind.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                IconButton({ set(moved(cards, card.kind, -1)) }, enabled = index > 0) { Icon(Icons.ChevronUp, "Move ${card.kind.label} up") }
                                IconButton({ set(moved(cards, card.kind, 1)) }, enabled = index < cards.lastIndex) { Icon(Icons.ChevronDown, "Move ${card.kind.label} down") }
                                IconButton({ set(cards - card) }) { Icon(Icons.Close, "Remove ${card.kind.label}") }
                            }
                            ChoiceGroup(CardSize.entries, card.size, { it.label }, { size -> set(cards.map { if (it.kind == card.kind) it.copy(size = size) else it }) },
                                Modifier.padding(end = 8.dp), description = { "${card.kind.label}: ${it.label}" })
                        }
                    }
                }
            }
            val off = CardKind.entries.filter { kind -> cards.none { it.kind == kind } }
            if (off.isNotEmpty()) SectionTitle("More cards")
            for (kind in off) ActionRow(Icons.Plus, "Add ${kind.label}", { set(cards + TodayCard(kind, DEFAULT_CARDS.first { it.kind == kind }.size)) }, kind.about)
            if (cards != DEFAULT_CARDS) TextButton({ set(DEFAULT_CARDS) }) { Text("Back to the standard cards") }
        }
    }
}
