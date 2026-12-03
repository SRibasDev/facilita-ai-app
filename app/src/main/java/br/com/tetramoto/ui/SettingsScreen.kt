package br.com.tetramoto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import br.com.tetramoto.TetraViewModel
import br.com.tetramoto.domain.MockScenario
import br.com.tetramoto.domain.SessionState
import br.com.tetramoto.domain.VehicleSettings
import java.math.BigDecimal

private val decimalInput = Regex("""[0-9]{1,6}([.,][0-9]{1,2})?""")

@Composable
internal fun SettingsScreen(state: SessionState, model: TetraViewModel) {
    val defaults = state.settings
    var fuel by rememberSaveable(defaults.fuelCentsPerLiter) {
        mutableStateOf(inputValue(defaults.fuelCentsPerLiter, 2))
    }
    var efficiency by rememberSaveable(defaults.efficiencyTenths) {
        mutableStateOf(inputValue(defaults.efficiencyTenths, 1))
    }
    var wear by rememberSaveable(defaults.wearCentsPerKm) { mutableStateOf(inputValue(defaults.wearCentsPerKm, 2)) }
    var goal by rememberSaveable(defaults.dailyGoalCents) { mutableStateOf(inputValue(defaults.dailyGoalCents, 2)) }
    var scenario by rememberSaveable(state.scenario) { mutableStateOf(state.scenario) }
    var incomplete by rememberSaveable(state.includeIncomplete) { mutableStateOf(state.includeIncomplete) }

    val fuelValue = parse(fuel, 2)?.takeIf { it in 0..100_000 }
    val efficiencyValue = parse(efficiency, 1)?.takeIf { it in 1..5_000 }
    val wearValue = parse(wear, 2)?.takeIf { it in 0..100_000 }
    val goalValue = parse(goal, 2)?.takeIf { it in 1..10_000_000 }
    val settings = if (fuelValue != null && efficiencyValue != null && wearValue != null && goalValue != null) {
        VehicleSettings(fuelValue, efficiencyValue, wearValue, goalValue)
    } else null
    val changed = settings != defaults || scenario != state.scenario || incomplete != state.includeIncomplete

    SectionTitle("Ajustes", large = true)
    Panel {
        SectionTitle("Custos da moto")
        SupportingText("O custo por km soma combustível e reserva de manutenção.")
        DecimalField("Gasolina · R$/L", fuel, fuelValue != null) { fuel = it }
        DecimalField("Consumo · km/L", efficiency, efficiencyValue != null) { efficiency = it }
        DecimalField("Manutenção · R$/km", wear, wearValue != null) { wear = it }
        DecimalField("Meta diária · R$", goal, goalValue != null) { goal = it }
        settings?.let {
            val cost = decimal(it.costCentsPerKm().movePointLeft(2), 3)
            Text("Custo estimado · R$ $cost/km", style = MaterialTheme.typography.labelLarge)
        }
    }
    Panel {
        SectionTitle("Simulação")
        SupportingText("Escolha a resposta do simulador para o próximo aceite.")
        Column(Modifier.selectableGroup()) {
            MockScenario.entries.forEach { option ->
                val label = when (option) {
                    MockScenario.CONFIRMED -> "Aceite confirmado"
                    MockScenario.FAILED -> "Falha no aceite"
                    MockScenario.UNKNOWN -> "Resultado incerto"
                    MockScenario.MANUAL -> "Encaminhamento manual"
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                        selected = scenario == option, role = Role.RadioButton, onClick = { scenario = option },
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = scenario == option, onClick = null)
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                value = incomplete, role = Role.Switch, onValueChange = { incomplete = it },
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 4.dp)) {
                Text("Incluir oferta incompleta", style = MaterialTheme.typography.bodyLarge)
                SupportingText("Vale a partir do próximo lote.")
            }
            Switch(checked = incomplete, onCheckedChange = null)
        }
    }
    Button(
        onClick = { settings?.let { model.save(it, scenario, incomplete) } },
        enabled = settings != null && changed,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text("Salvar ajustes") }
    SupportingText("Dados de teste armazenados só neste aparelho.")
}

@Composable
private fun DecimalField(label: String, value: String, valid: Boolean, changed: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = changed,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        isError = !valid,
        supportingText = if (valid) null else ({ Text("Informe um valor válido.") }),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

private fun inputValue(value: Int, scale: Int): String =
    BigDecimal.valueOf(value.toLong(), scale).stripTrailingZeros().toPlainString().replace('.', ',')

private fun parse(input: String, scale: Int): Int? {
    val normalized = input.trim()
    if (!decimalInput.matches(normalized)) return null
    return try {
        normalized.replace(',', '.').toBigDecimal().movePointRight(scale).intValueExact()
    } catch (_: ArithmeticException) {
        null
    }
}
