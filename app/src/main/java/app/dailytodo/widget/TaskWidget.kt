package app.dailytodo.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.Image
import androidx.glance.unit.ColorProvider
import androidx.glance.text.FontFamily
import app.dailytodo.ui.theme.Terminal
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import app.dailytodo.MainActivity
import app.dailytodo.R
import app.dailytodo.container
import app.dailytodo.domain.Task
import app.dailytodo.domain.TaskRules
import app.dailytodo.domain.TaskStatus
import app.dailytodo.ui.components.Palette
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private sealed interface WidgetRow {
    val key: Long
    data class Header(val status: TaskStatus, val count: Int) : WidgetRow { override val key = -(status.ordinal + 1L) }
    data class Item(val task: Task) : WidgetRow { override val key = task.id.hashCode().toLong() shl 1 }
}

private data class WidgetState(val rows: List<WidgetRow>, val lastSync: Instant?, val today: LocalDate)

class TaskWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = context.container
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        // Flow de Room: mientras la sesión de Glance vive, cada cambio en la base recompone el widget.
        val state = combine(c.repository.observeWidgetCandidates(today), c.syncStatus.lastSync) { tasks, sync ->
            val rows = TaskRules.groupByStatus(TaskRules.widgetTasks(tasks, today, zone)).flatMap { (s, list) ->
                listOf<WidgetRow>(WidgetRow.Header(s, list.size)) + list.map { WidgetRow.Item(it) }
            }
            WidgetState(rows, sync, today)
        }
        val initial = state.first()
        provideContent {
            val s by state.collectAsState(initial)
            GlanceTheme(colors = WidgetColors.scheme) { Content(context, s) }
        }
    }

    companion object {
        suspend fun refreshAll(context: Context) = TaskWidget().updateAll(context)
    }
}

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val dayFmt = DateTimeFormatter.ofPattern("d/M")

@Composable
private fun Content(context: Context, s: WidgetState) {
    Column(
        modifier = GlanceModifier.fillMaxSize().background(ColorProvider(Terminal.windowScrim)).cornerRadius(10.dp).padding(10.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    "~/hoy",
                    style = TextStyle(fontFamily = FontFamily.Monospace, color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp),
                    modifier = GlanceModifier.clickable(actionStartActivity(MainActivity.openBoardIntent(context))),
                )
                Text(
                    "sync " + (s.lastSync?.atZone(ZoneId.systemDefault())?.let { ts ->
                        if (ts.toLocalDate() == s.today) ts.format(timeFmt) else ts.format(dayFmt) + " " + ts.format(timeFmt)
                    } ?: "nunca"),
                    style = TextStyle(fontFamily = FontFamily.Monospace, color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                )
            }
            Image(
                provider = ImageProvider(R.drawable.ic_sync),
                contentDescription = "Sincronizar",
                modifier = GlanceModifier.size(32.dp).padding(4.dp).clickable(actionRunCallback<SyncNowAction>()),
            )
            Spacer(GlanceModifier.width(4.dp))
            Image(
                provider = ImageProvider(R.drawable.ic_add),
                contentDescription = "Nueva tarea",
                modifier = GlanceModifier.size(32.dp).padding(4.dp).clickable(actionStartActivity(MainActivity.newTaskIntent(context))),
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        if (s.rows.isEmpty()) {
            Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nada pendiente para hoy", style = TextStyle(fontFamily = FontFamily.Monospace, color = GlanceTheme.colors.onSurfaceVariant))
            }
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(s.rows, itemId = { it.key }) { row ->
                    when (row) {
                        is WidgetRow.Header -> Header(row)
                        is WidgetRow.Item -> TaskRow(context, row.task, s.today)
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(h: WidgetRow.Header) {
    Text(
        "${h.status.label} [${h.count}]",
        style = TextStyle(fontFamily = FontFamily.Monospace, color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp),
        modifier = GlanceModifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun TaskRow(context: Context, t: Task, today: LocalDate) {
    val done = t.status == TaskStatus.DONE
    Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        CheckBox(
            checked = done,
            onCheckedChange = actionRunCallback<ToggleDoneAction>(actionParametersOf(ToggleDoneAction.TaskId to t.id)),
        )
        Column(
            modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(MainActivity.openTaskIntent(context, t.id))),
        ) {
            Text(
                t.title,
                maxLines = 2,
                style = TextStyle(fontFamily = FontFamily.Monospace, 
                    color = if (done) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
                    fontSize = 14.sp,
                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                ),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                t.priority?.let { p ->
                    Chip(p.label, ColorProvider(Palette.priority(p)), ColorProvider(Palette.onPriority(p)))
                    Spacer(GlanceModifier.width(4.dp))
                }
                t.size?.let {
                    Chip(it.label, GlanceTheme.colors.secondaryContainer, GlanceTheme.colors.onSecondaryContainer)
                    Spacer(GlanceModifier.width(4.dp))
                }
                val overdue = TaskRules.isOverdue(t, today)
                val whenText = listOfNotNull(
                    if (overdue) t.dueDate?.format(dayFmt) else null,
                    t.dueTime?.format(timeFmt),
                ).joinToString(" ")
                if (whenText.isNotEmpty()) {
                    Text(
                        whenText,
                        style = TextStyle(fontFamily = FontFamily.Monospace, 
                            color = if (overdue) ColorProvider(Palette.overdue) else GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun Chip(
    text: String,
    bg: ColorProvider,
    fg: ColorProvider = GlanceTheme.colors.onSurface,
) {
    Box(modifier = GlanceModifier.background(bg).cornerRadius(3.dp).padding(horizontal = 6.dp, vertical = 1.dp)) {
        Text(text, style = TextStyle(fontFamily = FontFamily.Monospace, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Medium))
    }
}
