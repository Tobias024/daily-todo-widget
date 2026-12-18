package app.dailytodo.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Color
import app.dailytodo.ui.theme.Terminal
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.dailytodo.domain.Priority
import app.dailytodo.domain.TaskSize
import app.dailytodo.domain.TaskStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditScreen(vm: TaskEditViewModel, onClose: () -> Unit) {
    val task by vm.task.collectAsStateWithLifecycle()
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Terminal.appBar),
                title = { Text(if (vm.isNew) "~/nueva-tarea" else "~/editar-tarea") },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
                actions = {
                    if (!vm.isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Borrar") }
                },
            )
        },
    ) { pad ->
        val t = task ?: return@Scaffold
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                value = t.title, onValueChange = { v -> vm.update { it.copy(title = v) } },
                label = { Text("Título") }, modifier = Modifier.fillMaxWidth(),
            )

            Label("Estado")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TaskStatus.entries.forEachIndexed { i, s ->
                    SegmentedButton(
                        selected = t.status == s, onClick = { vm.update { it.copy(status = s) } },
                        shape = SegmentedButtonDefaults.itemShape(i, TaskStatus.entries.size),
                    ) { Text(s.label) }
                }
            }

            Label("Prioridad")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Priority.entries.forEach { p ->
                    FilterChip(
                        selected = t.priority == p,
                        onClick = { vm.update { it.copy(priority = if (it.priority == p) null else p) } },
                        label = { Text(p.label) },
                    )
                }
            }

            Label("Talle")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskSize.entries.forEach { s ->
                    FilterChip(
                        selected = t.size == s,
                        onClick = { vm.update { it.copy(size = if (it.size == s) null else s) } },
                        label = { Text(s.label) },
                    )
                }
            }

            Label("Fecha y hora")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = { showDate = true }, label = { Text(t.dueDate?.format(dateFmt) ?: "Sin fecha") })
                if (t.dueDate != null) {
                    AssistChip(onClick = { showTime = true }, label = { Text(t.dueTime?.toString() ?: "Sin hora") })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.dueTime != null) TextButton(onClick = { vm.update { it.copy(dueTime = null) } }) { Text("Quitar hora") }
                if (t.dueDate != null) TextButton(onClick = { vm.update { it.copy(dueDate = null, dueTime = null) } }) { Text("Quitar fecha") }
            }

            OutlinedTextField(
                value = t.notes, onValueChange = { v -> vm.update { it.copy(notes = v) } },
                label = { Text("Notas") }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
            )

            Button(onClick = { vm.save(onClose) }, enabled = t.title.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text("Guardar")
            }
        }

        if (showDate) {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = (t.dueDate ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            )
            DatePickerDialog(
                onDismissRequest = { showDate = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { ms ->
                            val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            vm.update { it.copy(dueDate = d) }
                        }
                        showDate = false
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancelar") } },
            ) { DatePicker(state) }
        }

        if (showTime) {
            val now = t.dueTime ?: LocalTime.now().withMinute(0)
            val state = rememberTimePickerState(initialHour = now.hour, initialMinute = now.minute, is24Hour = true)
            AlertDialog(
                onDismissRequest = { showTime = false },
                confirmButton = {
                    TextButton(onClick = {
                        vm.update { it.copy(dueTime = LocalTime.of(state.hour, state.minute)) }
                        showTime = false
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancelar") } },
                text = { TimePicker(state) },
            )
        }

        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("¿Borrar la tarea?") },
                confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onClose) }) { Text("Borrar") } },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
            )
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge)
