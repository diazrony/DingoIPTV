package com.dingoiptv.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.dingoiptv.tv.R
import com.dingoiptv.tv.data.ConnectErrors
import com.dingoiptv.tv.data.ConnectValidation

@Composable
fun dingoFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Desierto.Arena,
    unfocusedTextColor = Desierto.Arena,
    focusedBorderColor = Desierto.Ocre,
    unfocusedBorderColor = Desierto.Elevado,
    focusedLabelColor = Desierto.Ocre,
    unfocusedLabelColor = Desierto.ArenaApagada,
    cursorColor = Desierto.Ocre,
    focusedContainerColor = Desierto.Superficie,
    unfocusedContainerColor = Desierto.Superficie,
)

/** Primer paso: conectar el Proveedor. La conexión se prueba antes de guardar nada. */
@Composable
fun ConnectScreen(state: ConnectState, onConnect: (server: String, user: String, password: String) -> Unit) {
    var server by rememberSaveable { mutableStateOf("") }
    var attempted by rememberSaveable { mutableStateOf(false) }
    var user by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val testing = state is ConnectState.Testing
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    val focusManager = LocalFocusManager.current
    val scroll = androidx.compose.foundation.rememberScrollState()
    // Al fallar o probar, se baja hasta el mensaje: en pantallas pequeñas queda fuera de vista.
    LaunchedEffect(state) { if (state !is ConnectState.Idle) scroll.animateScrollTo(scroll.maxValue) }
    val userFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    // Los errores aparecen campo por campo después del primer intento, y se corrigen mientras se escribe.
    val errors = if (attempted) ConnectValidation.check(server, user, password) else ConnectErrors()
    val submit = {
        if (!testing) {
            attempted = true
            val problems = ConnectValidation.check(server, user, password)
            when {
                problems.server != null -> first.requestFocus()
                problems.user != null -> userFocus.requestFocus()
                problems.password != null -> passwordFocus.requestFocus()
                else -> {
                    focusManager.clearFocus() // cierra el teclado para que se vea el resultado
                    onConnect(ConnectValidation.normalizeServer(server), user.trim(), password)
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val compact = maxHeight < 500.dp || maxWidth < 600.dp
    Row(
        Modifier.fillMaxSize().imePadding().padding(horizontal = if (compact) 24.dp else 48.dp, vertical = if (compact) 16.dp else 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!compact) Column(Modifier.weight(1f).padding(end = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Image(painterResource(R.drawable.dingo_logo), contentDescription = "Dingo IPTV", modifier = Modifier.size(120.dp))
            Text("Conecta tu proveedor", style = MaterialTheme.typography.displaySmall)
            Text(
                "Dingo IPTV es un reproductor: no incluye canales ni listas. Escribe los datos que te dio tu proveedor de IPTV.",
                style = MaterialTheme.typography.bodyLarge,
                color = Desierto.ArenaApagada,
            )
            Text(
                "Todo se queda en esta TV. Tu contraseña se guarda cifrada.",
                style = MaterialTheme.typography.bodyMedium,
                color = Desierto.ArenaApagada,
            )
        }
        Column(
            (if (compact) Modifier.weight(1f) else Modifier.width(470.dp)).fillMaxSize().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 12.dp),
        ) {
            if (compact) {
                Image(painterResource(R.drawable.dingo_logo), contentDescription = "Dingo IPTV", modifier = Modifier.size(72.dp))
                Text("Conecta tu proveedor", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Escribe los datos que te dio tu proveedor de IPTV. Todo se queda en tu dispositivo y tu contraseña se guarda cifrada.",
                    style = MaterialTheme.typography.bodyMedium, color = Desierto.ArenaApagada,
                )
            }
            FormField(
                label = "Servidor", step = "1", value = server, onValueChange = { server = it },
                example = "tv.miproveedor.com:8443", enabled = !testing, keyboardType = KeyboardType.Uri,
                help = "La dirección que te dio tu proveedor. Si no escribes https://, se agrega sola.",
                error = errors.server, modifier = Modifier.focusRequester(first),
            )
            FormField(
                label = "Usuario", step = "2", value = user, onValueChange = { user = it },
                example = "tu usuario", enabled = !testing, error = errors.user,
                modifier = Modifier.focusRequester(userFocus),
            )
            FormField(
                label = "Contraseña", step = "3", value = password, onValueChange = { password = it },
                example = "tu contraseña", enabled = !testing, secret = true, showSecret = showPassword,
                last = true, onDone = { submit() }, error = errors.password,
                modifier = Modifier.focusRequester(passwordFocus),
            )
            when (state) {
                is ConnectState.Failed -> Text(
                    state.message, color = Desierto.Error, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { contentDescription = "Error: ${state.message}" },
                )
                ConnectState.Testing -> {
                    Text("Verificando tu cuenta con el proveedor…", color = Desierto.ArenaApagada)
                }
                ConnectState.Idle -> Unit
            }
            val toggle: @Composable () -> Unit = {
                Button(onClick = { showPassword = !showPassword }, colors = quietButtonColors()) {
                    Text(if (showPassword) "Ocultar contraseña" else "Mostrar contraseña")
                }
            }
            val go: @Composable (Modifier) -> Unit = { modifier ->
                Button(onClick = submit, enabled = !testing, colors = primaryButtonColors(), modifier = modifier) {
                    Text(if (testing) "Probando conexión…" else "Probar y continuar")
                }
            }
            if (compact) {
                go(Modifier.fillMaxWidth())
                toggle()
                Spacer(Modifier.height(24.dp))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    toggle()
                    go(Modifier.weight(1f))
                }
            }
        }
    }
    }
}
