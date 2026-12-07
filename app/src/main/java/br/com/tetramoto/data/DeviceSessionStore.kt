package br.com.tetramoto.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import br.com.tetramoto.domain.SessionState
import br.com.tetramoto.domain.SessionStore
import br.com.tetramoto.domain.VehicleSettings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

// Sem este handler, um arquivo ilegível faz o DataStore falhar em toda leitura e o app não abre.
// Recomeçar com uma sessão vazia é melhor que travar; o caso comum (ajustes inválidos) é
// tratado antes, em readFrom, sem perder o histórico.
private val Context.tetraDataStore by dataStore(
    fileName = "tetra-session.json",
    serializer = SessionSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { SessionState() },
)

class DeviceSessionStore(context: Context) : SessionStore {
    private val dataStore = context.applicationContext.tetraDataStore
    override val states = dataStore.data

    override suspend fun update(change: (SessionState) -> SessionState) =
        dataStore.updateData(change)
}

private object SessionSerializer : Serializer<SessionState> {
    private val json = Json { ignoreUnknownKeys = true }
    override val defaultValue = SessionState()

    override suspend fun readFrom(input: InputStream): SessionState = try {
        val state = json.decodeFromString<SessionState>(input.readBytes().decodeToString())
        // Ajustes inválidos voltam ao padrão, preservando turnos e histórico.
        if (state.settings.isValid) state else state.copy(settings = VehicleSettings())
    } catch (error: SerializationException) {
        throw CorruptionException("Falha ao ler a sessão local.", error)
    }

    override suspend fun writeTo(t: SessionState, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}
