package com.dingoiptv.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.dingoiptv.tv.data.DingoRepository

/** "¿Quién va a ver?": cada persona entra a su espacio, con sus favoritos y lo que ha visto. */
@Composable
fun ProfilePickerScreen(vm: AppViewModel) {
    val profiles by vm.profiles.collectAsState()
    val activeId by vm.activeProfile.collectAsState()
    var adding by rememberSaveable { mutableStateOf(false) }
    var removingFlag by rememberSaveable { mutableStateOf(false) }
    val removing = removingFlag && profiles.size > 1
    var name by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(adding) { if (adding) runCatching { focus.requestFocus() } }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Text("¿Quién va a ver?", style = MaterialTheme.typography.displaySmall)
        if (adding) {
            val create = { vm.addProfile(name); adding = false; name = "" }
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(DingoRepository.MAX_PROFILE_NAME) },
                label = { androidx.compose.material3.Text("Nombre del perfil") }, singleLine = true, colors = dingoFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { create() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { create() }, colors = primaryButtonColors()) { Text("Crear y entrar") }
                Button(onClick = { adding = false }, colors = quietButtonColors()) { Text("Cancelar") }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(profiles, key = { it.id }) { profile ->
                    Button(
                        onClick = { if (removing) vm.removeProfile(profile.id) else vm.chooseProfile(profile.id) },
                        colors = if (!removing && profile.id == activeId) primaryButtonColors() else quietButtonColors(),
                        modifier = Modifier.width(180.dp),
                    ) { Text(if (removing) "Quitar ${profile.name}" else profile.name, maxLines = 1) }
                }
            }
            if (removing) {
                Text(
                    "Quitar un perfil borra sus favoritos y lo que ha visto. No se puede deshacer.",
                    color = Desierto.Error, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { adding = true }, colors = quietButtonColors()) { Text("Agregar perfil") }
                if (profiles.size > 1) {
                    Button(onClick = { removingFlag = !removingFlag }, colors = quietButtonColors()) {
                        Text(if (removing) "Listo" else "Quitar perfil")
                    }
                }
            }
        }
    }
}
