package com.dingoiptv.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.dingoiptv.tv.data.ProfileNames
import com.dingoiptv.tv.data.db.ProfileEntity

private val AvatarColors = listOf(
    Color(0xFFE8833A), Color(0xFFE6BE7E), Color(0xFFE39C86), Color(0xFFC4621F), Color(0xFFA14E14),
)

/** Un solo botón para agregar al final de la fila de perfiles. */
private const val ADD_ID = "+"

/**
 * «¿Quién va a ver?»: todos los perfiles a la vista. Desde aquí se elige perfil, se administran
 * (cambiar el nombre, quitar, agregar) y se cierra la sesión para volver a la pantalla de acceso.
 */
@Composable
fun ProfilePickerScreen(vm: AppViewModel) {
    val profiles by vm.profiles.collectAsState()
    val activeId by vm.activeProfile.collectAsState()
    var manage by rememberSaveable { mutableStateOf(false) }
    var form by rememberSaveable { mutableStateOf<String?>(null) } // null = sin formulario, "+" = nuevo, o el id a editar
    var confirm by rememberSaveable { mutableStateOf<String?>(null) } // "delete" o "logout"
    var name by rememberSaveable { mutableStateOf("") }
    var attempted by rememberSaveable { mutableStateOf(false) }
    val compact = isCompact()
    val nameFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }

    // Atrás sube un nivel: confirmación → formulario → administrar → (la pantalla anterior).
    BackHandler(enabled = confirm != null || form != null || manage) {
        when {
            confirm != null -> confirm = null
            form != null -> form = null
            else -> manage = false
        }
    }
    LaunchedEffect(form) { if (form != null) runCatching { nameFocus.requestFocus() } }
    LaunchedEffect(form == null, confirm) { if (form == null && confirm == null) runCatching { firstFocus.requestFocus() } }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) 24.dp else 48.dp, vertical = if (compact) 24.dp else 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val editing = profiles.firstOrNull { it.id == form }
        if (form != null) {
            // ---- Formulario: nuevo perfil o cambiar nombre ----
            val others = profiles.filter { it.id != form }.map { it.name }
            val error = if (attempted) ProfileNames.check(name, others) else null
            val save = {
                attempted = true
                if (ProfileNames.check(name, others) == null) {
                    if (editing == null) vm.addProfile(name) else vm.renameProfile(editing.id, name)
                    form = null
                }
            }
            Text(if (editing == null) "Nuevo perfil" else "Editar perfil", style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall)
            Avatar(name.ifBlank { editing?.name ?: "?" }, 96.dp)
            Column(Modifier.width(if (compact) 320.dp else 520.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FormField(
                    label = "Nombre del perfil", value = name, onValueChange = { name = it.take(ProfileNames.MAX) },
                    example = "Por ejemplo, tu nombre", last = true, onDone = save,
                    error = error, modifier = Modifier.focusRequester(nameFocus),
                )
                if (confirm == "delete" && editing != null) {
                    Text(
                        "Se borran los favoritos y lo que ha visto «${editing.name}». No se puede deshacer.",
                        color = Desierto.Error, style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { vm.removeProfile(editing.id); confirm = null; form = null }, colors = quietButtonColors()) {
                            Text("Sí, quitar perfil", color = Desierto.Error)
                        }
                        Button(onClick = { confirm = null }, colors = primaryButtonColors()) { Text("No, conservarlo") }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = save, colors = primaryButtonColors()) { Text(if (editing == null) "Crear perfil" else "Guardar") }
                        Button(onClick = { form = null }, colors = quietButtonColors()) { Text("Cancelar") }
                    }
                    if (editing != null && profiles.size > 1) {
                        Button(onClick = { confirm = "delete" }, colors = quietButtonColors()) { Text("Quitar este perfil", color = Desierto.Error) }
                    }
                }
            }
        } else if (confirm == "logout") {
            // ---- Confirmar cierre de sesión ----
            Text("¿Cerrar sesión?", style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall)
            Text(
                "Se borran de esta TV los datos de acceso de tu proveedor y volverás a la pantalla de acceso. Tus perfiles y favoritos se conservan.",
                color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                modifier = Modifier.width(if (compact) 320.dp else 640.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { vm.logout() }, colors = primaryButtonColors(), modifier = Modifier.focusRequester(firstFocus)) { Text("Sí, cerrar sesión") }
                Button(onClick = { confirm = null }, colors = quietButtonColors()) { Text("Cancelar") }
            }
        } else {
            // ---- Lista de perfiles ----
            Text(
                if (manage) "Administrar perfiles" else "¿Quién va a ver?",
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall,
            )
            if (manage) {
                Text("Elige un perfil para cambiarle el nombre o quitarlo.", color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyLarge)
            }
            val entries = profiles + if (profiles.size < MAX_PROFILES) listOf(ProfileEntity(ADD_ID, "Agregar perfil", 0)) else emptyList()
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
            ) {
                items(entries, key = { it.id }) { profile ->
                    val isAdd = profile.id == ADD_ID
                    val isFirst = profile.id == (profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull())?.id
                    ProfileCard(
                        profile = profile, isAdd = isAdd, active = !isAdd && profile.id == activeId, manage = manage,
                        modifier = if (isFirst) Modifier.focusRequester(firstFocus) else Modifier,
                    ) {
                        when {
                            isAdd -> { name = ""; attempted = false; form = ADD_ID }
                            manage -> { name = profile.name; attempted = false; form = profile.id }
                            else -> vm.chooseProfile(profile.id)
                        }
                    }
                }
            }
            val actions: @Composable () -> Unit = {
                Button(onClick = { manage = !manage }, colors = if (manage) primaryButtonColors() else quietButtonColors()) {
                    Text(if (manage) "Listo" else "Administrar perfiles")
                }
                if (!manage) Button(onClick = { confirm = "logout" }, colors = quietButtonColors()) { Text("Cerrar sesión") }
            }
            if (compact) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { actions() }
            else Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { actions() }
        }
    }
}

private const val MAX_PROFILES = 6

@Composable
private fun ProfileCard(
    profile: ProfileEntity,
    isAdd: Boolean,
    active: Boolean,
    manage: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick, modifier = modifier.width(if (isCompact()) 140.dp else 170.dp),
        colors = CardDefaults.colors(containerColor = Desierto.Superficie, focusedContainerColor = Desierto.Cafe),
        scale = CardDefaults.scale(focusedScale = 1.08f),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isAdd) {
                Box(Modifier.size(88.dp).clip(CircleShape).background(Desierto.Elevado), contentAlignment = Alignment.Center) {
                    Glyph(Glyph.Add, size = 40.dp, tint = Desierto.Arena)
                }
            } else {
                Avatar(profile.name, 88.dp, ring = active)
            }
            Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    isAdd -> " "
                    manage -> "Editar"
                    active -> "Perfil actual"
                    else -> " "
                },
                color = if (manage) Desierto.Ocre else Desierto.ArenaApagada, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Avatar(name: String, size: androidx.compose.ui.unit.Dp, ring: Boolean = false) {
    val color = AvatarColors[ProfileNames.colorIndex(name, AvatarColors.size)]
    Box(
        Modifier.size(size).then(if (ring) Modifier.border(4.dp, Desierto.Dorado, CircleShape) else Modifier)
            .clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(ProfileNames.initial(name), style = MaterialTheme.typography.displaySmall, color = Desierto.Fondo)
    }
}
