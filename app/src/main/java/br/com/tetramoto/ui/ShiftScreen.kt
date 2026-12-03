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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.tetramoto.AndroidAccess
import br.com.tetramoto.TetraViewModel
import br.com.tetramoto.domain.AcceptanceStatus
import br.com.tetramoto.domain.Notice
import br.com.tetramoto.domain.Offer
import br.com.tetramoto.domain.OfferDecision
import br.com.tetramoto.domain.RankedOffer
import br.com.tetramoto.domain.SessionState
import br.com.tetramoto.domain.ShiftMode
import br.com.tetramoto.domain.rankOffers
import br.com.tetramoto.domain.toRoundedCents

private data class Confirmation(
    val title: String,
    val description: String,
    val label: String,
    val action: () -> Unit,
)

@Composable
internal fun ShiftScreen(
    state: SessionState,
    now: Long,
    access: AndroidAccess,
    model: TetraViewModel,
    openSettings: () -> Unit,
) {
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }
    val day = localDate(now)
    val mode = state.preferredHistoryMode()
    val live = state.shift?.mode == ShiftMode.NOTIFICATIONS
    val totals = remember(state.deliveries, day, mode) {
        state.deliveries.filter { it.mode == mode && localDate(it.completedAt) == day }.totals()
    }
    val shift = state.shift

    SectionTitle("Seu turno", large = true)
    Panel(compact = true) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (shift == null) "Disponibilidade local" else "Turno em andamento",
                    style = MaterialTheme.typography.titleMedium)
                SupportingText(if (shift == null) "Escolha como receber ofertas." else elapsed(now - shift.startedAt))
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
            Button({ model.startShift() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text("Iniciar turno")
            }
            val enabled = access.notifications && state.preferences.platforms.isNotEmpty()
            OutlinedButton(
                onClick = { if (enabled) model.startShift(ShiftMode.NOTIFICATIONS) else openSettings() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (enabled) "Iniciar por notificações" else "Configurar apps de entrega") }
        } else {
            TextButton(
                onClick = {
                    confirmation = Confirmation("Encerrar turno?", "As entregas concluídas ficam em Ganhos.",
                        "Encerrar turno") { model.endShift() }
                },
                modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
                enabled = !state.locked,
            ) { Text("Encerrar turno") }
        }
    }
    state.notice?.let { NoticePanel(it, live, model::clearNotice) }
    if (live && !access.notifications) {
        Panel {
            Text("Acesso às notificações desativado", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(openSettings, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Revisar acesso em Ajustes")
            }
        }
    }

    state.acceptance?.let { pending ->
        val offer = state.offers.first { it.id == pending.offerId }
        val rejecting = pending.decision == OfferDecision.REJECT
        Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            val title = when (pending.status) {
                AcceptanceStatus.PENDING -> if (rejecting) "Verificando recusa" else "Verificando aceite"
                AcceptanceStatus.UNKNOWN -> if (rejecting) "Recusa incerta" else "Aceite incerto"
                AcceptanceStatus.MANUAL -> if (live) "Confirmação no app de entrega" else "Encaminhamento simulado"
            }
            SectionTitle(title)
            Text(offer.summary(), style = MaterialTheme.typography.titleMedium)
            if (pending.status == AcceptanceStatus.PENDING) {
                SupportingText(if (live) "Aguarde o envio da decisão." else "Aguarde o resultado do simulador.")
            } else {
                SupportingText(
                    if (live) "Confira o resultado no app de origem antes de liberar as próximas ações."
                    else "Informe o resultado para liberar os próximos aceites.",
                )
                if (live) {
                    Button({ model.openPlatform(offer.platform) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Abrir ${offer.platform.label}")
                    }
                }
                val confirmText = if (rejecting) "Confirmar que recusei" else "Confirmar que aceitei"
                val cancelText = if (rejecting) "Registrar sem recusa" else "Registrar sem aceite"
                OutlinedButton(
                    onClick = { model.reconcile(true) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(confirmText) }
                OutlinedButton(
                    onClick = { model.reconcile(false) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(cancelText) }
            }
        }
    }

    state.active?.let { active ->
        val offer = state.offers.first { it.id == active.offerId }
        var region by rememberSaveable(active.offerId) { mutableStateOf("") }
        var address by rememberSaveable(active.offerId) { mutableStateOf("") }
        var showRoute by rememberSaveable(active.offerId) { mutableStateOf(false) }
        Panel {
            Pill("ACEITE CONFIRMADO", highlighted = true)
            SectionTitle("Entrega ativa")
            Text(offer.summary(), style = MaterialTheme.typography.titleMedium)
            SupportingText("Tempo desde o aceite · ${elapsed(now - active.confirmedAt)}")
            active.estimatedCostCents?.let { SupportingText("Custo no aceite · ${money(it)}") }
            OutlinedButton(
                onClick = { showRoute = !showRoute },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (showRoute) "Fechar navegação" else "Navegar para entrega") }
            if (showRoute) {
                OutlinedTextField(
                    address, { address = it.take(160) }, label = { Text("Endereço de destino") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                )
                OutlinedButton(
                    onClick = {
                        model.navigate(address.trim())
                        showRoute = false
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    enabled = address.isNotBlank(),
                ) { Text("Iniciar navegação") }
            }
            OutlinedTextField(
                region, { region = it.take(96) }, label = { Text("Bairro e cidade · opcional") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Button(
                onClick = {
                    val description = if (live) "Conclua no app de origem e registre a entrega aqui."
                        else "O valor e a distância da oferta entram em Ganhos."
                    confirmation = Confirmation("Concluir entrega?", description, "Concluir entrega") {
                        model.complete(region)
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Concluir entrega") }
            TextButton(
                onClick = {
                    val description = if (live) "Cancele no app de origem antes de registrar o cancelamento."
                        else "A simulação será encerrada sem registrar ganhos."
                    confirmation = Confirmation("Cancelar entrega?", description, "Cancelar entrega") { model.cancel() }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Cancelar entrega") }
        }
    }

    if (shift != null) {
        val available = state.offers.filter { it.availableAt(now) }
        val ranked = remember(available, state.settings) { rankOffers(available, state.settings) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Ofertas")
            if (ranked.isNotEmpty()) Pill(if (ranked.size == 1) "1 disponível" else "${ranked.size} disponíveis")
        }
        if (ranked.isEmpty()) {
            Panel(compact = true) {
                Text("Nenhuma oferta disponível", style = MaterialTheme.typography.titleMedium)
                if (live && access.notifications) SupportingText("Aguardando notificações de entrega dos apps selecionados.")
            }
        }
        ranked.forEachIndexed { index, rankedOffer ->
            val offer = rankedOffer.offer
            OfferCard(
                rankedOffer,
                recommended = index == 0 && rankedOffer.estimate?.hourlyCents?.signum() == 1,
                now = now,
                live = live,
                enabled = !state.locked,
                onAccept = {
                    confirmation = Confirmation("Aceitar oferta?", offer.summary(), "Confirmar aceite") {
                        model.accept(offer.id)
                    }
                },
                onReject = {
                    if (live) {
                        confirmation = Confirmation("Recusar oferta?", offer.summary(), "Confirmar recusa") {
                            model.reject(offer.id)
                        }
                    } else model.reject(offer.id)
                },
            )
        }
        if (!state.locked && !live) {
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

private fun Offer.summary(): String = listOfNotNull(
    platform.label, amountCents?.toLong()?.let(::money), meters?.toLong()?.let(::distance),
).joinToString(" · ")

@Composable
private fun OfferCard(
    ranked: RankedOffer,
    recommended: Boolean,
    now: Long,
    live: Boolean,
    enabled: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val offer = ranked.offer
    val expiry = (offer.expiresAt - now + 999) / 1000
    Panel(compact = true) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(offer.platform.label, style = MaterialTheme.typography.titleMedium)
                if (recommended) Pill("RECOMENDADA", highlighted = true)
            }
            Text(offer.amountCents?.toLong()?.let(::money) ?: "Valor ausente", style = MaterialTheme.typography.titleMedium)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SupportingText(offer.meters?.toLong()?.let(::distance) ?: "Distância ausente")
            SupportingText(offer.minutes?.let { "$it min" } ?: "Tempo ausente")
            val time = "${expiry / 60}:${(expiry % 60).toString().padStart(2, '0')}"
            SupportingText(if (live) "Janela local $time" else "Expira em $time")
        }
        val estimate = ranked.estimate
        if (estimate != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SupportingText("Lucro ${money(estimate.profitCents.toRoundedCents())}", Modifier.weight(1f))
                Text("${money(estimate.hourlyCents.toRoundedCents())}/h", style = MaterialTheme.typography.titleMedium,
                    color = if (recommended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
        } else {
            SupportingText("DADOS INCOMPLETOS · Lucro por hora indisponível")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onAccept, Modifier.weight(1f).heightIn(min = 48.dp), enabled = enabled) { Text("Aceitar") }
            OutlinedButton(
                onReject, Modifier.weight(1f).heightIn(min = 48.dp), enabled = enabled,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text("Recusar") }
        }
    }
}

@Composable
private fun NoticePanel(notice: Notice, connected: Boolean, dismiss: () -> Unit) {
    val message = when (notice) {
        Notice.OFFER_UNAVAILABLE -> "Oferta indisponível ou expirada."
        Notice.ACTION_BLOCKED -> "Resolva a entrega ou a confirmação em andamento."
        Notice.ACCEPT_FAILED -> if (connected) "Falha ao enviar o aceite."
            else "O aceite simulado falhou. As demais ofertas continuam disponíveis."
        Notice.REJECT_FAILED -> "Falha ao enviar a recusa."
        Notice.REJECTED -> if (connected) "Recusa registrada." else "Oferta recusada na simulação."
        Notice.COMPLETED -> "Entrega registrada no histórico."
        Notice.CANCELLED -> if (connected) "Cancelamento registrado." else "Entrega cancelada na simulação."
        Notice.SHIFT_ENDED -> "Turno encerrado."
    }
    val error = notice in setOf(Notice.OFFER_UNAVAILABLE, Notice.ACTION_BLOCKED, Notice.ACCEPT_FAILED, Notice.REJECT_FAILED)
    Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, compact = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            IconButton(onClick = dismiss) { Icon(Icons.Default.Close, contentDescription = "Dispensar mensagem") }
        }
    }
}
