package br.com.tetramoto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.com.tetramoto.TetraViewModel
import br.com.tetramoto.domain.SessionState
import br.com.tetramoto.domain.ShiftMode
import java.time.Instant
import java.time.ZoneId

private enum class TimeOfDay(val label: String, val hours: IntRange) {
    ALL("Todo o dia", 0..23),
    MORNING("Manhã", 6..11),
    AFTERNOON("Tarde", 12..17),
    NIGHT("Noite", 18..23),
    EARLY("Madrugada", 0..5),
}

@Composable
internal fun MapScreen(state: SessionState, model: TetraViewModel, editHome: () -> Unit) {
    var period by rememberSaveable { mutableStateOf(TimeOfDay.ALL) }
    var mode by rememberSaveable { mutableStateOf(state.preferredHistoryMode()) }
    val zone = ZoneId.systemDefault()
    val regions = remember(state.deliveries, period, mode, zone) {
        state.deliveries.filter {
            it.mode == mode && it.region.isNotBlank() &&
                Instant.ofEpochMilli(it.confirmedAt).atZone(zone).hour in period.hours
        }.groupBy { it.region.lowercase(brazil) }.values
            .sortedByDescending { group -> group.totals().net }
    }

    SectionTitle("Mapa", large = true)
    Panel {
        SectionTitle("Voltar para casa")
        val home = state.preferences.home
        if (home.isNotBlank()) {
            SupportingText(home)
            Button({ model.navigate(home) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Navegar para casa")
            }
        } else {
            OutlinedButton(editHome, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Configurar endereço de casa")
            }
        }
    }

    SectionTitle("Ganhos por região")
    HistoryModeSelector(mode) { mode = it }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TimeOfDay.entries.forEach { option ->
            FilterChip(selected = period == option, onClick = { period = option }, label = { Text(option.label) })
        }
    }
    if (regions.isEmpty()) {
        Panel {
            Text("Nenhuma região no período", style = MaterialTheme.typography.titleMedium)
            SupportingText("Informe o bairro e a cidade ao concluir uma entrega para ver os ganhos aqui.")
        }
    }
    regions.forEach { group ->
        val region = group.last().region
        val totals = group.totals()
        Panel {
            Text(region, style = MaterialTheme.typography.titleMedium)
            SupportingText(if (group.size == 1) "1 entrega" else "${group.size} entregas")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Metric("Receita", money(totals.gross), Modifier.weight(1f))
                Metric("Lucro estimado", if (totals.estimateIncomplete) "Parcial" else money(totals.net),
                    Modifier.weight(1f), emphasized = true)
            }
            OutlinedButton({ model.showMap(region) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Abrir região no mapa")
            }
        }
    }
}

internal fun SessionState.preferredHistoryMode(): ShiftMode =
    shift?.mode ?: deliveries.lastOrNull()?.mode ?: ShiftMode.SIMULATION

@Composable
internal fun HistoryModeSelector(mode: ShiftMode, selected: (ShiftMode) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = mode == ShiftMode.SIMULATION,
            onClick = { selected(ShiftMode.SIMULATION) },
            label = { Text("Simuladas") },
        )
        FilterChip(
            selected = mode == ShiftMode.NOTIFICATIONS,
            onClick = { selected(ShiftMode.NOTIFICATIONS) },
            label = { Text("Reais") },
        )
    }
}
