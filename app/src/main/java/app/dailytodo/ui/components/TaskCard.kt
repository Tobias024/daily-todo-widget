package app.dailytodo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailytodo.domain.Priority
import app.dailytodo.domain.Task
import app.dailytodo.domain.TaskRules
import app.dailytodo.domain.TaskStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dateFmt = DateTimeFormatter.ofPattern("EEE d/M")
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun PriorityChip(p: Priority?) {
    SmallChip(p?.label ?: "—", Palette.priority(p), Palette.onPriority(p))
}

@Composable
fun SmallChip(text: String, bg: Color, fg: Color) {
    Box(Modifier.background(bg, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 1.dp)) {
        Text(text, color = fg, fontSize = 11.sp)
    }
}

@Composable
fun TaskCard(
    task: Task,
    onOpen: () -> Unit,
    onToggleDone: () -> Unit,
    onMove: (TaskStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val done = task.status == TaskStatus.DONE
    val today = LocalDate.now()
    Card(
        modifier.fillMaxWidth().clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(start = 4.dp, end = 0.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = done,
                onCheckedChange = { onToggleDone() },
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.secondary,
                    uncheckedColor = MaterialTheme.colorScheme.outline,
                ),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (task.priority != null) PriorityChip(task.priority)
                    task.size?.let {
                        SmallChip(it.label, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    val whenText = listOfNotNull(task.dueDate?.format(dateFmt), task.dueTime?.format(timeFmt)).joinToString(" ")
                    if (whenText.isNotEmpty()) {
                        Text(
                            whenText,
                            fontSize = 12.sp,
                            color = if (TaskRules.isOverdue(task, today)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Mover") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    TaskStatus.entries.filter { it != task.status }.forEach { s ->
                        DropdownMenuItem(text = { Text("Mover a ${s.label}") }, onClick = { menu = false; onMove(s) })
                    }
                }
            }
        }
    }
}
