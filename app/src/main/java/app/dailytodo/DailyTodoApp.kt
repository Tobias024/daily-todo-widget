package app.dailytodo

import android.app.Application
import android.content.Context
import app.dailytodo.data.SyncStatusStore
import app.dailytodo.data.TaskRepository
import app.dailytodo.data.local.AppDatabase
import app.dailytodo.data.remote.SupabaseFactory
import app.dailytodo.notify.ReminderScheduler
import app.dailytodo.sync.SyncEngine
import app.dailytodo.sync.SyncScheduler

class DailyTodoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderScheduler.createChannel(this)
        SyncScheduler.schedulePeriodic(this)
        SyncScheduler.requestSync(this)
    }
}

/** DI manual: una instancia de cada cosa para toda la app (app, widget y workers). */
class AppContainer(context: Context) {
    val database = AppDatabase.build(context)
    val supabase = SupabaseFactory.create(context)
    val syncStatus = SyncStatusStore(context)
    val reminders = ReminderScheduler(context)
    val repository = TaskRepository(context, database.taskDao(), reminders)
    val syncEngine = SyncEngine(supabase, database.taskDao(), syncStatus, reminders)
}

val Context.container: AppContainer get() = (applicationContext as DailyTodoApp).container
