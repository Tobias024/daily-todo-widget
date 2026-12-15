package app.dailytodo.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import app.dailytodo.container
import app.dailytodo.sync.SyncScheduler

/** Toque en el check: pasa a Done, o de Done vuelve a To do. */
class ToggleDoneAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskId] ?: return
        context.container.repository.toggleDone(id) // también refresca el widget y encola la sync
    }

    companion object {
        val TaskId = ActionParameters.Key<String>("task_id")
    }
}

class SyncNowAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        SyncScheduler.requestSync(context)
    }
}
