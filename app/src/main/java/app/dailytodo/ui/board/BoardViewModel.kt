package app.dailytodo.ui.board

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailytodo.AppContainer
import app.dailytodo.domain.Task
import app.dailytodo.domain.TaskStatus
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

class BoardViewModel(private val c: AppContainer, private val requestSync: () -> Unit) : ViewModel() {
    val tasks: StateFlow<List<Task>> = c.repository.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val pending: StateFlow<Int> = c.repository.observePendingCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val lastSync: StateFlow<Instant?> = c.syncStatus.lastSync.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun toggleDone(id: String) = viewModelScope.launch { c.repository.toggleDone(id) }
    fun move(id: String, s: TaskStatus) = viewModelScope.launch { c.repository.setStatus(id, s) }
    fun syncNow() = requestSync()

    fun logout(onDone: () -> Unit) = viewModelScope.launch {
        runCatching { c.supabase.auth.signOut() }
        c.repository.clearLocal()
        c.syncStatus.clear()
        onDone()
    }
}
