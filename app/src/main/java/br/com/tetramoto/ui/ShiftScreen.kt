package br.com.tetramoto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.tetramoto.TetraViewModel
import br.com.tetramoto.domain.AcceptanceStatus
import br.com.tetramoto.domain.Notice
import br.com.tetramoto.domain.Offer
import br.com.tetramoto.domain.RankedOffer
import br.com.tetramoto.domain.SessionState
import br.com.tetramoto.domain.rankOffers
import br.com.tetramoto.domain.toRoundedCents

private data class Confirmation(
    val title: String,
    val description: String,
    val label: String,
    val action: () -> Unit,
)

@Composable
internal fun ShiftScreen(state: SessionState, now: Long, model: TetraViewModel) {
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }
    val day = localDate(now)
    val totals = remember(state.deliveries, day) {
        state.deliveries.filter { localDate(it.completedAt) == day }.totals()
    }
    val shift = state.shift
    val offerFormat: (Offer) -> String = { offer ->
        listOfNotNull(
            offer.platform.label,
            offer.amountCents?.toLong()?.let(::money),
            offer.meters?.toLong()?.let(::distance),
        ).joinToString(" · ")
    }

    SectionTitle("Seu turno", large = true)
    Panel {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (shift == null) "Disponibilidade local" else "Turno em andamento",
                    style = MaterialTheme.typography.titleMedium)
                SupportingText(if (shift == null) "Inicie para testar a comparação." else elapsed(now - shift.startedAt))
            }
            Pill(if (shift == null) "INATIVO" else "ATIVO", highlighted = shift != null)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("Ganhos hoje", money(totals.gross), Modifier.weight(1f))
            Metric("Lucro estimado", if (totals.estimateIncomplete) "Parcial" else money(totals.net),
                Modifier.weight(1f), emphasized = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Meta diária", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            SupportingText("${money(totals.gross)} de ${money(state.settings.dailyGoalCents.toLong())}")
        }
        LinearProgressIndicator(
            progress = { (totals.gross.toDouble() / state.settings.dailyGoalCents).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            drawStopIndicator = {},
        )
        if (shift == null) {
            Button(model::startShift, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text("Iniciar turno")
            }
        } else {
            OutlinedButton(
                onClick = {
                    confirmation = Confirmation("Encerrar turno?", "As entregas concluídas ficam em Ganhos.",
                        "Encerrar turno", model::endShift)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                enabled = !state.locked,
            ) { Text("Encerrar turno") }
        }
    }
    state.notice?.let { NoticePanel(it, model::clearNotice) }

    val accepting = state.acceptance
    if (accepting != null) {
        val offer = state.offers.first { it.id == accepting.offerId }
        Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            val title = when (accepting.status) {
                AcceptanceStatus.PENDING -> "Verificando aceite"
                AcceptanceStatus.UNKNOWN -> "Aceite incerto"
                AcceptanceStatus.MANUAL -> "Encaminhamento simulado"
            }
            SectionTitle(title)
            Text(offerFormat(offer), style = MaterialTheme.typography.titleMedium)
            if (accepting.status == AcceptanceStatus.PENDING) {
                SupportingText("Aguarde o resultado do simulador.")
            } else {
                SupportingText("Informe o resultado para liberar os próximos aceites.")
                Button(
                    onClick = { model.reconcile(true) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Confirmar que aceitei") }
                OutlinedButton(
                    onClick = { model.reconcile(false) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Registrar sem aceite") }
            }
        }
    }

    state.active?.let { active ->
        val offer = state.offers.first { it.id == active.offerId }
        Panel {
            Pill("ACEITE CONFIRMADO", highlighted = true)
            SectionTitle("Entrega ativa")
            Text(offerFormat(offer), style = MaterialTheme.typography.titleMedium)
            SupportingText("Tempo desde o aceite · ${elapsed(now - active.confirmedAt)}")
            Button(
                onClick = {
                    confirmation = Confirmation("Concluir entrega?", "O valor e a distância da oferta entram em Ganhos.",
                        "Concluir entrega", model::complete)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Concluir entrega") }
            TextButton(
                onClick = {
                    confirmation = Confirmation("Cancelar entrega?", "A simulação será encerrada sem registrar ganhos.",
                        "Cancelar entrega", model::cancel)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Cancelar entrega") }
        }
    }

    if (shift != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionTitle("Ofertas")
            SupportingText("Ofertas simuladas, ordenadas por lucro estimado por hora.")
        }
        val available = state.offers.filter { it.availableAt(now) }
        val ranked = remember(available, state.settings) { rankOffers(available, state.settings) }
        if (ranked.isEmpty()) {
            Panel { Text("Nenhuma oferta disponível", style = MaterialTheme.typography.titleMedium) }
        }
        ranked.forEachIndexed { index, rankedOffer ->
            OfferCard(
                rankedOffer,
                recommended = index == 0 && rankedOffer.estimate?.hourlyCents?.signum() == 1,
                now = now,
                enabled = !state.locked,
                onAccept = {
                    confirmation = Confirmation(
                        "Aceitar oferta?", offerFormat(rankedOffer.offer), "Confirmar aceite"
                    ) { model.accept(rankedOffer.offer.id) }
                },
                onReject = { model.reject(rankedOffer.offer.id) },
            )
        }
        if (!state.locked) {
            OutlinedButton(model::generateOffers, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Gerar novas ofertas")
            }
        }
    } else {
        Panel {
            Text("Treine com ofertas de teste", style = MaterialTheme.typography.titleMedium)
            SupportingText("Use as ofertas fictícias para comparar custos e experimentar os cenários de aceite em Ajustes.")
        }
    }

    confirmation?.let { dialog ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(dialog.title) },
            text = { Text(dialog.description) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmation = null
                        dialog.action()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(dialog.label) }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Voltar")
                }
            },
        )
    }
}

@Composable
private fun OfferCard(
    ranked: RankedOffer,
    recommended: Boolean,
    now: Long,
    enabled: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val offer = ranked.offer
    val expiry = (offer.expiresAt - now + 999) / 1000
    Panel {
        if (recommended) Pill("RECOMENDADA", highlighted = true)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(offer.platform.label, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text(offer.amountCents?.toLong()?.let(::money) ?: "Valor ausente", style = MaterialTheme.typography.titleLarge)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SupportingText(offer.meters?.toLong()?.let(::distance) ?: "Distância ausente")
            SupportingText(offer.minutes?.let { "$it min" } ?: "Tempo ausente")
            SupportingText("Expira em ${expiry / 60}:${(expiry % 60).toString().padStart(2, '0')}")
        }
        val estimate = ranked.estimate
        if (estimate != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("Lucro estimado", money(estimate.profitCents.toRoundedCents()), Modifier.weight(1f))
                Metric("Lucro por hora", money(estimate.hourlyCents.toRoundedCents()), Modifier.weight(1f),
                    emphasized = recommended)
            }
        } else {
            Pill("DADOS INCOMPLETOS")
            SupportingText("Previsão de lucro por hora indisponível.")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onAccept, Modifier.weight(1f).heightIn(min = 48.dp), enabled = enabled) { Text("Aceitar") }
            OutlinedButton(
                onReject, Modifier.weight(1f).heightIn(min = 48.dp), enabled = enabled,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Recusar") }
        }
    }
}

@Composable
private fun NoticePanel(notice: Notice, dismiss: () -> Unit) {
    val message = when (notice) {
        Notice.OFFER_UNAVAILABLE -> "Oferta indisponível ou expirada."
        Notice.ACTION_BLOCKED -> "Resolva a entrega ou o aceite em andamento."
        Notice.ACCEPT_FAILED -> "O aceite simulado falhou. As demais ofertas continuam disponíveis."
        Notice.REJECTED -> "Oferta recusada na simulação."
        Notice.COMPLETED -> "Entrega registrada no histórico."
        Notice.CANCELLED -> "Entrega cancelada na simulação."
        Notice.SHIFT_ENDED -> "Turno encerrado."
    }
    val error = notice in setOf(Notice.OFFER_UNAVAILABLE, Notice.ACTION_BLOCKED, Notice.ACCEPT_FAILED)
    Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            IconButton(onClick = dismiss) { Icon(Icons.Default.Close, contentDescription = "Dispensar mensagem") }
        }
    }
}
