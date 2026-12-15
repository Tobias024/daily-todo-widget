package app.dailytodo.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.dailytodo.container
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Las alarmas se pierden al reiniciar o actualizar la app: se reprograman todas. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val c = context.container
                c.database.taskDao().withReminders().forEach(c.reminders::schedule)
            } finally {
                pending.finish()
            }
        }
    }
}
