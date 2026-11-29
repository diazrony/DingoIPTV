package com.dingoiptv.tv.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * Campo de formulario pensado para el control remoto:
 * - la etiqueta va siempre visible arriba (no flota sobre el campo) y se tiñe al enfocar;
 * - un halo grueso rodea el campo al enfocar, para ver dónde está el foco desde el sofá;
 * - debajo dice qué hacer («OK para escribir»), o cuál es el error de ese campo;
 * - el ejemplo en gris dice qué se espera, y «Siguiente» en el teclado pasa al campo de abajo.
 */
@Composable
fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    step: String? = null,
    example: String = "",
    help: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    secret: Boolean = false,
    showSecret: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    last: Boolean = false,
    onDone: () -> Unit = {},
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    val compact = isCompact()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            if (step != null) Text(step, color = Desierto.Ocre, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 10.dp))
            Text(
                label, style = MaterialTheme.typography.labelLarge,
                color = if (error != null) Desierto.Error else if (focused) Desierto.Ocre else Desierto.Arena,
            )
        }
        OutlinedTextField(
            value = value, onValueChange = onValueChange,
            singleLine = true, enabled = enabled, isError = error != null,
            colors = dingoFieldColors(),
            placeholder = { if (example.isNotEmpty()) androidx.compose.material3.Text(example, color = Desierto.ArenaApagada) },
            visualTransformation = if (secret && !showSecret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (secret) KeyboardType.Password else keyboardType,
                imeAction = if (last) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                onDone = { onDone() },
            ),
            interactionSource = source,
            modifier = modifier.fillMaxWidth().then(
                // Halo grueso alrededor del campo enfocado: se ve desde el sofá.
                if (focused) Modifier.border(4.dp, Desierto.Ocre, RoundedCornerShape(6.dp)) else Modifier,
            ),
        )
        val hint = when {
            error != null -> error
            focused && !compact -> if (last) {
                "Pulsa OK para escribir. En el teclado, «Listo» continúa."
            } else {
                "Pulsa OK para escribir. En el teclado, «Siguiente» pasa al campo de abajo."
            }
            else -> help
        }
        if (hint != null) {
            Text(
                hint, style = MaterialTheme.typography.bodyMedium,
                color = if (error != null) Desierto.Error else Desierto.ArenaApagada,
            )
        }
    }
}
