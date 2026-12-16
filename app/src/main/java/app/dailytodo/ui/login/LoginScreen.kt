package app.dailytodo.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.dailytodo.data.remote.SupabaseFactory
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.launch

/** Inicio de sesión o registro con email y contraseña (Supabase Auth). */
@Composable
fun LoginScreen(supabase: SupabaseClient, onLoggedIn: () -> Unit) {
    var signUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text("Daily todo", style = MaterialTheme.typography.headlineMedium)
        Text(if (signUp) "Crear cuenta" else "Iniciar sesión", style = MaterialTheme.typography.titleMedium)
        if (!SupabaseFactory.isConfigured) {
            Text(
                "Faltan SUPABASE_URL y SUPABASE_ANON_KEY en local.properties. Ver README.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        OutlinedTextField(
            email, { email = it.trim() }, label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            password, { password = it }, label = { Text(if (signUp) "Contraseña (mínimo 6 caracteres)" else "Contraseña") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Button(
            enabled = !loading && email.isNotBlank() && password.length >= (if (signUp) 6 else 1),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                loading = true; error = null; info = null
                scope.launch {
                    runCatching {
                        if (signUp) {
                            supabase.auth.signUpWith(Email) {
                                this.email = email
                                this.password = password
                            }
                        } else {
                            supabase.auth.signInWith(Email) {
                                this.email = email
                                this.password = password
                            }
                        }
                    }.onSuccess {
                        when {
                            supabase.auth.currentSessionOrNull() != null -> onLoggedIn()
                            // Proyecto con confirmación de email activada: no hay sesión hasta confirmar.
                            signUp -> {
                                info = "Cuenta creada. Abrí el mail de confirmación que te llegó, tocá el link y después iniciá sesión acá."
                                signUp = false
                            }
                        }
                    }.onFailure {
                        val action = if (signUp) "crear la cuenta" else "iniciar sesión"
                        error = "No se pudo $action: ${it.message?.lineSequence()?.firstOrNull()?.take(120)}"
                    }
                    loading = false
                }
            },
        ) { Text(if (loading) "Un momento…" else if (signUp) "Crear cuenta" else "Entrar") }
        TextButton(onClick = { signUp = !signUp; error = null; info = null }, modifier = Modifier.fillMaxWidth()) {
            Text(if (signUp) "Ya tengo cuenta: iniciar sesión" else "¿No tenés cuenta? Crear una")
        }
    }
}
