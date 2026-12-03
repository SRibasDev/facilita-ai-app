package br.com.tetramoto.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import br.com.tetramoto.domain.SessionState
import br.com.tetramoto.domain.SessionStore
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

private val Context.tetraDataStore by dataStore("tetra-session.json", SessionSerializer)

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
        if (!state.settings.isValid) throw CorruptionException("Configuração de custos inválida.")
        state
    } catch (error: SerializationException) {
        throw CorruptionException("Falha ao ler a sessão local.", error)
    }

    override suspend fun writeTo(t: SessionState, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}
