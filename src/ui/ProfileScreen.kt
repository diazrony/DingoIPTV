package com.dingoiptv.tv.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.DingoRepository
import com.dingoiptv.tv.data.catalog.CATALOG_KINDS
import com.dingoiptv.tv.data.catalog.SectionProgress

internal fun sectionTitle(kind: ContentKind) = when (kind) {
    ContentKind.LIVE -> "TV en vivo"
    ContentKind.MOVIE -> "Películas"
    else -> "Series"
}

private fun unitFor(kind: ContentKind) = when (kind) {
    ContentKind.LIVE -> "canales"
    ContentKind.MOVIE -> "películas"
    else -> "series"
}

/**
 * Segundo paso: el primer Perfil. Mientras la persona escribe su nombre, el Catálogo ya se está
 * descargando y aquí se ve cómo avanza, sin impedir que siga adelante.
 */
@Composable
fun ProfileScreen(sections: Map<ContentKind, SectionProgress>, onContinue: (String) -> Unit, onRetry: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(DingoRepository.DEFAULT_PROFILE_NAME) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val compact = isCompact()
    val form: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
            Text("¿Quién va a ver?", style = MaterialTheme.typography.displaySmall)
            Text(
                "Crea tu perfil. Tus favoritos y lo que vas viendo se guardan aparte para cada persona.",
                style = MaterialTheme.typography.bodyLarge, color = Desierto.ArenaApagada,
            )
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(DingoRepository.MAX_PROFILE_NAME) },
                label = { androidx.compose.material3.Text("Nombre del perfil") }, singleLine = true, colors = dingoFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onContinue(name) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            Button(onClick = { onContinue(name) }, colors = primaryButtonColors()) { Text("Continuar") }
            Text(
                "Puedes continuar ya: tu catálogo sigue descargándose y aparece solo.",
                style = MaterialTheme.typography.bodyMedium, color = Desierto.ArenaApagada,
            )
    }
    if (compact) {
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            form()
            PreparingPanel(sections, onRetry, Modifier.fillMaxWidth(), scrollable = false)
        }
    } else {
        Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 40.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) { form() }
            PreparingPanel(sections, onRetry, Modifier.width(460.dp))
        }
    }
}

/** "Preparando tu TV": una fila por sección, con avance real, contador y las imágenes que van llegando. */
@Composable
fun PreparingPanel(sections: Map<ContentKind, SectionProgress>, onRetry: () -> Unit, modifier: Modifier = Modifier, scrollable: Boolean = true) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Desierto.Superficie)
            .then(if (scrollable) Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()) else Modifier)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Preparando tu TV", style = MaterialTheme.typography.titleLarge)
        CATALOG_KINDS.forEach { kind ->
            SectionRow(sections[kind] ?: SectionProgress(kind), onRetry)
        }
    }
}

@Composable
private fun SectionRow(section: SectionProgress, onRetry: () -> Unit) {
    val fraction by animateFloatAsState(section.fraction, tween(500), label = "avance")
    val count by animateIntAsState(section.items, tween(500), label = "contador")
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sectionTitle(section.kind), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            val status = when {
                section.error != null -> "Sin terminar"
                section.complete -> "Listo ✓"
                section.totalCategories == 0 -> "En espera…"
                else -> "${section.doneCategories} de ${section.totalCategories} categorías"
            }
            Text(status, color = if (section.complete) Desierto.Dorado else Desierto.ArenaApagada, style = MaterialTheme.typography.bodyMedium)
        }
        if (section.error != null) {
            Text(section.error, color = Desierto.Error, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onRetry, colors = quietButtonColors()) { Text("Reintentar") }
        }
        ProgressBar(fraction)
        // Contador y mosaico comparten línea: cada imagen que llega aparece con una entrada suave.
        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (count > 0) "%,d %s".format(count, unitFor(section.kind)) else "",
                style = MaterialTheme.typography.bodyMedium, color = Desierto.ArenaApagada,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                section.covers.take(6).forEach { url ->
                    AnimatedVisibility(visible = true, enter = fadeIn(tween(400)) + scaleIn(tween(400), initialScale = 0.8f)) {
                        Box(
                            Modifier.height(34.dp).aspectRatio(if (section.kind == ContentKind.LIVE) 1.6f else 0.7f)
                                .clip(RoundedCornerShape(6.dp)).background(Desierto.Cafe),
                        ) {
                            AsyncImage(
                                model = url, contentDescription = null,
                                contentScale = if (section.kind == ContentKind.LIVE) ContentScale.Fit else ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}
