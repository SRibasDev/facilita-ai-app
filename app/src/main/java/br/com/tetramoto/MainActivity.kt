package br.com.tetramoto

import android.app.Application
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.tetramoto.data.DeviceSessionStore
import br.com.tetramoto.domain.MockScenario
import br.com.tetramoto.domain.SessionState
import br.com.tetramoto.domain.ShiftService
import br.com.tetramoto.domain.VehicleSettings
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
}

data class TetraUiState(
    val session: SessionState? = null,
    val now: Long = System.currentTimeMillis(),
    val readError: Boolean = false,
)

class TetraViewModel(application: Application) : AndroidViewModel(application) {
    private val store = DeviceSessionStore(application)
    private val shifts = ShiftService(store)
    private var reader: Job? = null
    private val session = MutableStateFlow<SessionState?>(null)
    private val readError = MutableStateFlow(false)
    private val alerts = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = alerts.asSharedFlow()

    private val clock = flow {
        while (true) {
            emit(Unit)
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }

    val ui = combine(session, clock, readError) { stored, _, error ->
        TetraUiState(stored, System.currentTimeMillis(), error)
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
                store.states.collect { session.value = it }
            } catch (_: IOException) {
                session.value = null
                readError.value = true
            }
        }
    }

    fun startShift() = execute { shifts.startShift() }
    fun endShift() = execute { shifts.endShift() }
    fun generateOffers() = execute { shifts.generateOffers() }
    fun accept(offerId: String) = execute { shifts.accept(offerId) }
    fun reject(offerId: String) = execute { shifts.reject(offerId) }
    fun reconcile(confirmed: Boolean) = execute { shifts.reconcile(confirmed) }
    fun complete() = execute { shifts.complete() }
    fun cancel() = execute { shifts.cancel() }
    fun clearNotice() = execute { shifts.clearNotice() }

    fun save(settings: VehicleSettings, scenario: MockScenario, includeIncomplete: Boolean) = execute {
        shifts.configure(settings, scenario, includeIncomplete)
        alerts.emit("Ajustes salvos no aparelho.")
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
