package app.dailytodo.ui.board

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dailytodo.domain.Task
import app.dailytodo.domain.TaskRules
import app.dailytodo.domain.TaskStatus
import app.dailytodo.ui.components.PriorityChip
import app.dailytodo.ui.components.TaskCard
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardScreen(vm: BoardViewModel, onOpen: (String) -> Unit, onNew: () -> Unit, onLoggedOut: () -> Unit) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val lastSync by vm.lastSync.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Daily todo")
                        val sync = lastSync?.atZone(ZoneId.systemDefault())?.format(DateTimeFormatter.ofPattern("d/M HH:mm")) ?: "nunca"
                        Text(
                            "Sync $sync" + if (pending > 0) " · $pending en cola" else "",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = vm::syncNow) { Icon(Icons.Filled.Refresh, "Sincronizar") }
                    IconButton(onClick = { vm.logout(onLoggedOut) }) { Icon(Icons.AutoMirrored.Filled.ExitToApp, "Cerrar sesión") }
                },
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = onNew) { Icon(Icons.Filled.Add, "Nueva tarea") } },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Kanban") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Prioridad") })
            }
            val cardActions = CardActions(onOpen, vm::toggleDone, vm::move)
            if (tab == 0) Kanban(tasks, cardActions) else ByPriority(tasks, cardActions)
        }
    }
}

private class CardActions(val open: (String) -> Unit, val toggle: (String) -> Unit, val move: (String, TaskStatus) -> Unit)

@Composable
private fun Card(t: Task, a: CardActions) =
    TaskCard(t, onOpen = { a.open(t.id) }, onToggleDone = { a.toggle(t.id) }, onMove = { s -> a.move(t.id, s) })

@Composable
private fun Kanban(tasks: List<Task>, a: CardActions) {
    LazyRow(contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        items(TaskStatus.entries.toList(), key = { it.name }) { status ->
            val col = tasks.filter { it.status == status }.sortedWith(TaskRules.byPriorityThenTime)
            Surface(
                tonalElevation = 1.dp,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.width(300.dp).fillParentMaxHeight(),
            ) {
                Column {
                    Text("${status.label} · ${col.size}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(12.dp))
                    LazyColumn(contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(col, key = { it.id }) { Card(it, a) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ByPriority(tasks: List<Task>, a: CardActions) {
    val groups = TaskRules.groupByPriority(tasks.filter { it.status != TaskStatus.DONE })
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        groups.forEach { (p, list) ->
            item(key = "h-${p?.name}") {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PriorityChip(p)
                    Text("${p?.label ?: "Sin prioridad"} · ${list.size}", style = MaterialTheme.typography.titleSmall)
                }
            }
            items(list, key = { it.id }) { Card(it, a) }
        }
        if (groups.isEmpty()) item { Text("No hay tareas pendientes", modifier = Modifier.padding(16.dp)) }
    }
}
