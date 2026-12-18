package app.dailytodo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.dailytodo.sync.SyncScheduler
import app.dailytodo.ui.board.BoardScreen
import app.dailytodo.ui.board.BoardViewModel
import app.dailytodo.ui.edit.TaskEditScreen
import app.dailytodo.ui.edit.TaskEditViewModel
import app.dailytodo.ui.login.LoginScreen
import app.dailytodo.ui.theme.DailyTodoTheme
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus

class MainActivity : ComponentActivity() {
    /** Ruta pedida por el widget / notificación ("task/<id>", "new" o "board"). */
    private var pendingRoute by mutableStateOf<String?>(null)

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingRoute = routeFrom(intent)
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent { DailyTodoTheme { Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) { App() } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingRoute = routeFrom(intent)
    }

    @Composable
    private fun App() {
        val c = container
        val status by c.supabase.auth.sessionStatus.collectAsStateWithLifecycle()
        when (status) {
            is SessionStatus.Initializing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is SessionStatus.NotAuthenticated -> LoginScreen(c.supabase) { SyncScheduler.requestSync(this) }
            // RefreshFailure = sin red con sesión guardada: offline-first, se sigue usando.
            is SessionStatus.Authenticated, is SessionStatus.RefreshFailure -> Main()
        }
    }

    @Composable
    private fun Main() {
        val nav = rememberNavController()
        val route = pendingRoute
        LaunchedEffect(route) {
            if (route != null) {
                if (route != "board") nav.navigate(route) { launchSingleTop = true } else nav.popBackStack("board", false)
                pendingRoute = null
            }
        }
        NavHost(nav, startDestination = "board") {
            composable("board") {
                val vm = viewModel { BoardViewModel(container) { SyncScheduler.requestSync(this@MainActivity) } }
                BoardScreen(vm, onOpen = { nav.navigate("task/$it") }, onNew = { nav.navigate("new") }, onLoggedOut = {})
            }
            composable("new") {
                val vm = viewModel { TaskEditViewModel(container.repository, null) }
                TaskEditScreen(vm) { if (!nav.popBackStack()) nav.navigate("board") }
            }
            composable("task/{id}") { entry ->
                val id = entry.arguments?.getString("id")!!
                val vm = viewModel(key = id) { TaskEditViewModel(container.repository, id) }
                TaskEditScreen(vm) { if (!nav.popBackStack()) nav.navigate("board") }
            }
        }
    }

    companion object {
        private fun intent(context: Context, uri: String) =
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse(uri))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun openTaskIntent(context: Context, id: String) = intent(context, "dailytodo://task/$id")
        fun newTaskIntent(context: Context) = intent(context, "dailytodo://new")
        fun openBoardIntent(context: Context) = intent(context, "dailytodo://board")

        private fun routeFrom(intent: Intent?): String? {
            val uri = intent?.data ?: return null
            if (uri.scheme != "dailytodo") return null
            return when (uri.host) {
                "task" -> uri.lastPathSegment?.let { "task/$it" }
                "new" -> "new"
                "board" -> "board"
                else -> null
            }
        }
    }
}
