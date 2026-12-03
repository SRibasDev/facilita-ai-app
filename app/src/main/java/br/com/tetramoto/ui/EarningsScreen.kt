package br.com.tetramoto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.com.tetramoto.domain.Delivery
import br.com.tetramoto.domain.Platform
import br.com.tetramoto.domain.SessionState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun EarningsScreen(state: SessionState, now: Long) {
    var todayOnly by rememberSaveable { mutableStateOf(true) }
    var platform by rememberSaveable { mutableStateOf<Platform?>(null) }
    var mode by rememberSaveable { mutableStateOf(state.preferredHistoryMode()) }
    val date = localDate(now)
    val deliveries = remember(state.deliveries, date, todayOnly, platform, mode) {
        state.deliveries.asReversed().filter {
            it.mode == mode && (!todayOnly || localDate(it.completedAt) == date) &&
                (platform == null || it.platform == platform)
        }
    }
    val totals = remember(deliveries) { deliveries.totals() }
    val todayStart = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val shifts = (state.pastShifts + listOfNotNull(state.shift)).filter { it.mode == mode }
    val onDuty = shifts.sumOf { shift ->
        val start = if (todayOnly) maxOf(todayStart, shift.startedAt) else shift.startedAt
        ((shift.endedAt ?: now) - start).coerceAtLeast(0)
    }

    SectionTitle("Ganhos", large = true)
    SupportingText("Receitas e custos variáveis das entregas concluídas.")
    HistoryModeSelector(mode) { mode = it }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = todayOnly, onClick = { todayOnly = true }, label = { Text("Hoje") })
        FilterChip(selected = !todayOnly, onClick = { todayOnly = false }, label = { Text("Todo o histórico") })
    }
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("Receita", money(totals.gross), Modifier.weight(1f))
            Metric("Lucro estimado", if (totals.estimateIncomplete) "Parcial" else money(totals.net),
                Modifier.weight(1f), emphasized = true)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("Custo variável", money(totals.cost), Modifier.weight(1f))
            Metric("Distância", distance(totals.meters), Modifier.weight(1f))
        }
        SupportingText("Tempo em turno no período · ${elapsed(onDuty)}")
    }

    SectionTitle("Entregas")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = platform == null, onClick = { platform = null }, label = { Text("Todas") })
        Platform.entries.forEach { item ->
            FilterChip(selected = platform == item, onClick = { platform = item }, label = { Text(item.label) })
        }
    }
    if (deliveries.isEmpty()) {
        Panel {
            Text("Nenhuma entrega no período", style = MaterialTheme.typography.titleMedium)
            SupportingText("Conclua uma oferta neste modo para registrar uma entrega aqui.")
        }
    }
    deliveries.forEach { DeliveryRow(it) }
}

@Composable
private fun DeliveryRow(delivery: Delivery) {
    val date = remember(delivery.completedAt) {
        DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm", brazil)
            .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(delivery.completedAt))
    }
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(delivery.platform.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(delivery.amountCents?.toLong()?.let(::money) ?: "Valor ausente",
                style = MaterialTheme.typography.titleMedium)
        }
        SupportingText(date)
        SupportingText(listOfNotNull(
            delivery.meters?.toLong()?.let(::distance),
            delivery.variableCostCents?.let { "Custo estimado ${money(it)}" },
        ).joinToString(" · ").ifEmpty { "Custos e distância indisponíveis." })
    }
}
