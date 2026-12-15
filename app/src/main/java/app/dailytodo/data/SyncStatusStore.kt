package app.dailytodo.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant

private val Context.syncStore by preferencesDataStore("sync_status")

/** Hora de la última sincronización exitosa y cursor de pull incremental (synced_at del servidor). */
class SyncStatusStore(private val context: Context) {
    private val lastSyncKey = longPreferencesKey("last_sync_ms")
    private val cursorKey = stringPreferencesKey("pull_cursor")

    val lastSync: Flow<Instant?> = context.syncStore.data.map { p -> p[lastSyncKey]?.let(Instant::ofEpochMilli) }

    suspend fun cursor(): String? = context.syncStore.data.first()[cursorKey]

    suspend fun onSynced(at: Instant, newCursor: String?) {
        context.syncStore.edit { p ->
            p[lastSyncKey] = at.toEpochMilli()
            if (newCursor != null) p[cursorKey] = newCursor
        }
    }

    suspend fun clear() { context.syncStore.edit { it.clear() } }
}
