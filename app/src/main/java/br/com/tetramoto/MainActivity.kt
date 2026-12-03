package br.com.tetramoto

import android.app.Application
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.tetramoto.data.DeviceSessionStore
import br.com.tetramoto.domain.AppPreferences
import br.com.tetramoto.domain.MockScenario
import br.com.tetramoto.domain.Platform
import br.com.tetramoto.domain.SessionState
import br.com.tetramoto.domain.ShiftMode
import br.com.tetramoto.domain.ShiftService
import br.com.tetramoto.domain.VehicleSettings
import br.com.tetramoto.platform.DeliveryApps
import br.com.tetramoto.platform.OfferNotificationListener
import br.com.tetramoto.platform.OfferSignals
import br.com.tetramoto.ui.TetraApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

class MainActivity : ComponentActivity() {
    private val model: TetraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { TetraApp(model) }
    }

    override fun onResume() {
        super.onResume()
        OfferSignals.appVisible = true
        OfferSignals.dismiss()
        model.refreshPermissions()
    }

    override fun onPause() {
        OfferSignals.appVisible = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == OfferSignals.OPEN_OFFERS) model.openHome()
    }
}

data class AndroidAccess(val notifications: Boolean = false, val overlay: Boolean = false)

data class TetraUiState(
    val session: SessionState? = null,
    val now: Long = System.currentTimeMillis(),
    val readError: Boolean = false,
    val access: AndroidAccess = AndroidAccess(),
)

class TetraViewModel(private val application: Application) : AndroidViewModel(application) {
    private val store = DeviceSessionStore(application)
    private val shifts = ShiftService(store, connected = OfferNotificationListener.actions)
    private var reader: Job? = null
    private val session = MutableStateFlow<SessionState?>(null)
    private val readError = MutableStateFlow(false)
    private val alerts = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val home = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val access = MutableStateFlow(AndroidAccess())
    val messages = alerts.asSharedFlow()
    val homeRequests = home.asSharedFlow()

    private val clock = flow {
        while (true) {
            emit(Unit)
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }

    val ui = combine(session, clock, readError, access) { stored, _, error, permissions ->
        TetraUiState(stored, System.currentTimeMillis(), error, permissions)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TetraUiState())

    init {
        reload()
    }

    fun reload() {
        reader?.cancel()
        reader = viewModelScope.launch {
            readError.value = false
            try {
                shifts.recoverInterrupted()
                if (!DeliveryApps.notificationsAllowed(application)) shifts.invalidateNotifications()
                store.states.collect { session.value = it }
            } catch (_: IOException) {
                session.value = null
                readError.value = true
            }
        }
    }

    fun startShift(mode: ShiftMode = ShiftMode.SIMULATION) = execute {
        if (mode == ShiftMode.NOTIFICATIONS && (!DeliveryApps.notificationsAllowed(application) ||
                session.value?.preferences?.platforms.isNullOrEmpty())
        ) {
            alerts.emit("Autorize as notificações e selecione as plataformas em Ajustes.")
        } else shifts.startShift(mode)
    }
    fun endShift() = execute { shifts.endShift() }
    fun generateOffers() = execute { shifts.generateOffers() }
    fun accept(offerId: String) = execute { shifts.accept(offerId) }
    fun reject(offerId: String) = execute { shifts.reject(offerId) }
    fun reconcile(confirmed: Boolean) = execute { shifts.reconcile(confirmed) }
    fun complete(region: String = "") = execute { shifts.complete(region) }
    fun cancel() = execute { shifts.cancel() }
    fun clearNotice() = execute { shifts.clearNotice() }

    fun save(settings: VehicleSettings, scenario: MockScenario, includeIncomplete: Boolean, preferences: AppPreferences) = execute {
        shifts.configure(settings, scenario, includeIncomplete, preferences)
        alerts.emit("Ajustes salvos no aparelho.")
    }

    fun refreshPermissions() {
        val updated = AndroidAccess(DeliveryApps.notificationsAllowed(application), Settings.canDrawOverlays(application))
        access.value = updated
        if (!updated.notifications && session.value?.shift?.mode == ShiftMode.NOTIFICATIONS) {
            execute { shifts.invalidateNotifications() }
        }
    }

    fun requestNotifications() = openSetting(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    fun requestOverlay() = openSetting(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${application.packageName}")))

    fun testSound() {
        if (!OfferSignals.play(application)) alerts.tryEmit("Confira o modo silencioso e o volume de notificações.")
    }

    fun testCard() {
        if (!OfferSignals.showCard(application, "Oferta de teste · FacilitaAi", "R$ 18,50")) {
            alerts.tryEmit("Libere a sobreposição para testar o cartão.")
        }
    }

    fun openPlatform(platform: Platform) {
        if (!DeliveryApps.open(application, platform)) alerts.tryEmit("App de ${platform.label} indisponível no aparelho.")
    }

    fun showMap(place: String) {
        if (!DeliveryApps.showMap(application, place)) alerts.tryEmit("App de mapas indisponível no aparelho.")
    }

    fun navigate(place: String) {
        if (!DeliveryApps.navigate(application, place)) alerts.tryEmit("App de navegação indisponível no aparelho.")
    }

    fun openHome() { home.tryEmit(Unit) }

    private fun openSetting(intent: Intent) {
        if (!DeliveryApps.open(application, intent)) alerts.tryEmit("Ajuste de permissão indisponível no aparelho.")
    }

    private fun execute(command: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                command()
            } catch (_: IOException) {
                alerts.emit("Falha ao gravar a operação. Confira o estado antes de tentar novamente.")
                reload()
            }
        }
    }
}
