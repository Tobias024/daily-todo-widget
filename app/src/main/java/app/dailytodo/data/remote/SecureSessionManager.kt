package app.dailytodo.data.remote

import android.content.Context
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Guarda la sesión de Supabase Auth cifrada con una clave del Android Keystore. */
class SecureSessionManager(context: Context) : SessionManager {
    private val prefs = context.getSharedPreferences("secure_session", Context.MODE_PRIVATE)
    private val cipher = KeystoreCipher()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun saveSession(session: UserSession) = withContext(Dispatchers.IO) {
        val enc = cipher.encrypt(json.encodeToString(UserSession.serializer(), session))
        prefs.edit().putString(KEY, enc).apply()
    }

    override suspend fun loadSession(): UserSession? = withContext(Dispatchers.IO) {
        val enc = prefs.getString(KEY, null) ?: return@withContext null
        runCatching { json.decodeFromString(UserSession.serializer(), cipher.decrypt(enc)) }
            .onFailure { prefs.edit().remove(KEY).apply() }
            .getOrNull()
    }

    override suspend fun deleteSession() = withContext(Dispatchers.IO) {
        prefs.edit().remove(KEY).apply()
    }

    private companion object { const val KEY = "session" }
}
