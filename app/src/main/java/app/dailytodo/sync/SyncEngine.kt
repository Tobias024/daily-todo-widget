package app.dailytodo.sync

import android.util.Log
import app.dailytodo.data.SyncStatusStore
import app.dailytodo.data.local.TaskDao
import app.dailytodo.data.remote.RemoteTask
import app.dailytodo.data.remote.SupabaseFactory
import app.dailytodo.data.remote.toLocal
import app.dailytodo.data.remote.toRemote
import app.dailytodo.data.remote.updatedInstant
import app.dailytodo.notify.ReminderScheduler
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import java.time.Instant

/**
 * Sincronización offline-first:
 *  1. push: sube las filas locales `dirty` (incluye tombstones) con upsert.
 *  2. pull: baja lo cambiado en el servidor desde el último cursor `synced_at`.
 * Conflictos: gana el `updated_at` más nuevo (last-write-wins).
 */
class SyncEngine(
    private val supabase: SupabaseClient,
    private val dao: TaskDao,
    private val status: SyncStatusStore,
    private val reminders: ReminderScheduler,
) {
    enum class Result { OK, NOT_LOGGED_IN }

    suspend fun sync(): Result {
        if (!SupabaseFactory.isConfigured) return Result.NOT_LOGGED_IN
        supabase.auth.awaitInitialization()
        if (supabase.auth.currentSessionOrNull() == null) return Result.NOT_LOGGED_IN
        push()
        val cursor = pull()
        status.onSynced(Instant.now(), cursor)
        return Result.OK
    }

    private suspend fun push() {
        val pending = dao.pending()
        if (pending.isEmpty()) return
        supabase.from(TABLE).upsert(pending.map { it.toRemote() })
        pending.forEach { dao.markSynced(it.id, it.updatedAt) }
        dao.purgeSyncedTombstones()
        Log.d(TAG, "push: ${pending.size}")
    }

    private suspend fun pull(): String? {
        val since = status.cursor()
        val rows = supabase.from(TABLE).select {
            // gte (no gt): volver a traer la última fila es inocuo y evita perder commits concurrentes.
            if (since != null) filter { gte("synced_at", since) }
            order("synced_at", Order.ASCENDING)
        }.decodeList<RemoteTask>()
        rows.forEach { merge(it) }
        Log.d(TAG, "pull: ${rows.size}")
        return rows.lastOrNull()?.syncedAt ?: since
    }

    private suspend fun merge(remote: RemoteTask) {
        val local = dao.get(remote.id)
        if (local != null && local.dirty && !local.updatedAt.isBefore(remote.updatedInstant())) return
        if (remote.deleted) {
            dao.hardDelete(remote.id)
            reminders.cancel(remote.id)
        } else {
            val task = remote.toLocal()
            dao.upsert(task)
            reminders.schedule(task)
        }
    }

    private companion object {
        const val TABLE = "tasks"
        const val TAG = "SyncEngine"
    }
}
