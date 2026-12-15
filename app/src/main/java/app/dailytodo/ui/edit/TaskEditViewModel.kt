package app.dailytodo.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailytodo.data.TaskRepository
import app.dailytodo.domain.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** `taskId == null` => tarea nueva. */
class TaskEditViewModel(private val repo: TaskRepository, taskId: String?) : ViewModel() {
    private val _task = MutableStateFlow<Task?>(null)
    val task: StateFlow<Task?> = _task
    val isNew = taskId == null

    init {
        viewModelScope.launch { _task.value = taskId?.let { repo.get(it) } ?: repo.newDraft() }
    }

    fun update(f: (Task) -> Task) { _task.value = _task.value?.let(f) }

    fun save(onDone: () -> Unit) {
        val t = _task.value ?: return
        if (t.title.isBlank()) return
        viewModelScope.launch { repo.save(t); onDone() }
    }

    fun delete(onDone: () -> Unit) {
        val t = _task.value ?: return
        viewModelScope.launch { repo.delete(t.id); onDone() }
    }
}
