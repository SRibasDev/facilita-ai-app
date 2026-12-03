package br.com.tetramoto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.tetramoto.R
import br.com.tetramoto.TetraViewModel
import br.com.tetramoto.domain.Delivery
import br.com.tetramoto.domain.ShiftMode
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val colors = darkColorScheme(
    primary = Color(0xFFB8F46B),
    onPrimary = Color(0xFF19260E),
    primaryContainer = Color(0xFF304620),
    onPrimaryContainer = Color(0xFFDEFFB6),
    secondary = Color(0xFFC5D1C2),
    secondaryContainer = Color(0xFF2B362C),
    onSecondaryContainer = Color(0xFFE1F0DB),
    background = Color(0xFF101411),
    onBackground = Color(0xFFF2F5F0),
    surface = Color(0xFF1A211B),
    onSurface = Color(0xFFF2F5F0),
    surfaceVariant = Color(0xFF252E26),
    onSurfaceVariant = Color(0xFFBECBBE),
    outline = Color(0xFF819182),
    outlineVariant = Color(0xFF384639),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF490B09),
    errorContainer = Color(0xFF542421),
    onErrorContainer = Color(0xFFFFDAD5),
)

private val type = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black),
    headlineSmall = TextStyle(fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
)

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Início", Icons.Default.Home),
    EARNINGS("Ganhos", Icons.AutoMirrored.Filled.List),
    MAP("Mapa", Icons.Default.Place),
    SETTINGS("Ajustes", Icons.Default.Settings),
}

@Composable
fun TetraApp(model: TetraViewModel) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    val tabs = rememberSaveableStateHolder()
    LaunchedEffect(model) {
        model.messages.collect { snackbars.showSnackbar(it) }
    }
    LaunchedEffect(model) { model.homeRequests.collect { tab = Tab.HOME } }

    MaterialTheme(colorScheme = colors, typography = type) {
        Scaffold(
            topBar = { Header(ui.session?.shift?.mode == ShiftMode.NOTIFICATIONS) },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = {
                                snackbars.currentSnackbarData?.dismiss()
                                tab = item
                            },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbars) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { insets ->
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
                val state = ui.session
                when {
                    ui.readError -> Column(
                        Modifier.widthIn(max = 520.dp).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SectionTitle("Falha ao ler o histórico")
                        SupportingText("Tente abrir os dados locais novamente.")
                        Button(onClick = model::reload, modifier = Modifier.height(48.dp)) {
                            Text("Tentar novamente")
                        }
                    }
                    state == null -> CircularProgressIndicator(Modifier.padding(28.dp))
                    else -> tabs.SaveableStateProvider(tab.name) {
                        val content = Modifier.widthIn(max = 680.dp)
                        if (tab == Tab.SETTINGS) {
                            SettingsScreen(state, ui.access, model, content)
                        } else {
                            Column(
                                content.fillMaxSize().verticalScroll(rememberScrollState())
                                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                when (tab) {
                                    Tab.HOME -> ShiftScreen(state, ui.now, ui.access, model) { tab = Tab.SETTINGS }
                                    Tab.EARNINGS -> EarningsScreen(state, ui.now)
                                    Tab.MAP -> MapScreen(state, model) { tab = Tab.SETTINGS }
                                    Tab.SETTINGS -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(connected: Boolean) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxWidth().statusBarsPadding(), contentAlignment = Alignment.Center) {
            Row(
                Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.ic_facilita_ai),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = Color.Unspecified,
                )
                Text(stringResource(R.string.app_name), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Pill(if (connected) "NOTIFICAÇÕES" else "MODO DE TESTE", highlighted = true)
            }
        }
    }
}

@Composable
internal fun SectionTitle(title: String, large: Boolean = false) {
    Text(
        title,
        modifier = Modifier.semantics { heading() },
        style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall,
    )
}

@Composable
internal fun SupportingText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Pill(label: String, highlighted: Boolean = false) {
    val theme = MaterialTheme.colorScheme
    val foreground = if (highlighted) theme.onPrimaryContainer else theme.onSurfaceVariant
    val background = if (highlighted) theme.primaryContainer else theme.surfaceVariant
    Text(
        label,
        modifier = Modifier.background(background, RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        style = MaterialTheme.typography.labelMedium,
        color = foreground,
    )
}

@Composable
internal fun Panel(modifier: Modifier = Modifier, compact: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            Modifier.padding(if (compact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp),
            content = content,
        )
    }
}

@Composable
internal fun Metric(label: String, value: String, modifier: Modifier = Modifier, emphasized: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SupportingText(label)
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

internal val brazil = Locale.forLanguageTag("pt-BR")

internal fun money(cents: Long): String =
    NumberFormat.getCurrencyInstance(brazil).format(BigDecimal.valueOf(cents, 2))

internal fun decimal(value: BigDecimal, digits: Int): String = NumberFormat.getNumberInstance(brazil).apply {
    maximumFractionDigits = digits
    isGroupingUsed = false
}.format(value)

internal fun distance(meters: Long): String = "${decimal(BigDecimal.valueOf(meters, 3), 1)} km"

internal fun elapsed(milliseconds: Long): String {
    val minutes = milliseconds.coerceAtLeast(0) / 60_000
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}

internal fun localDate(now: Long): LocalDate =
    Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()

internal data class Totals(val gross: Long, val cost: Long, val meters: Long, val estimateIncomplete: Boolean) {
    val net: Long get() = gross - cost
}

internal fun List<Delivery>.totals() = Totals(
    gross = sumOf { it.amountCents?.toLong() ?: 0 },
    cost = sumOf { it.variableCostCents ?: 0 },
    meters = sumOf { it.meters?.toLong() ?: 0 },
    estimateIncomplete = any { it.amountCents == null || it.variableCostCents == null },
)
