package com.dingoiptv.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.dingoiptv.tv.data.Content
import com.dingoiptv.tv.data.ContentKind
import java.util.Locale

internal fun clock(milliseconds: Long): String {
    val seconds = (milliseconds.coerceAtLeast(0) / 1000).toInt()
    return if (seconds >= 3600) {
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }
}

/** Detalle de un Canal, Película o Serie, con lo necesario para reproducir o continuar. */
@Composable
fun DetailScreen(vm: AppViewModel, content: Content) {
    val saved by vm.progress.collectAsState()
    val episodes by vm.episodes.collectAsState()
    val available by vm.available.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val planned by vm.planned.collectAsState()
    val context = LocalContext.current
    val isFavorite = favorites.any { it.content.key == content.key }
    val plannedItem = planned.firstOrNull { it.content.key == content.key }
    val first = remember { FocusRequester() }
    var season by remember { mutableIntStateOf(0) }
    LaunchedEffect(content.key) { runCatching { first.requestFocus() } }

    val compact = isCompact()
    val posterBox: @Composable () -> Unit = {
        Box(
            (if (compact) Modifier.fillMaxWidth(if (content.kind == ContentKind.LIVE) 0.8f else 0.5f) else Modifier.width(if (content.kind == ContentKind.LIVE) 280.dp else 190.dp)).aspectRatio(if (content.kind == ContentKind.LIVE) 16f / 9f else 2f / 3f)
                .clip(RoundedCornerShape(16.dp)).background(if (content.kind == ContentKind.LIVE) Desierto.Arena else Desierto.Elevado),
        ) {
            if (content.cover.isNotEmpty()) {
                AsyncImage(
                    model = content.cover, contentDescription = content.title,
                    contentScale = if (content.kind == ContentKind.LIVE) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (content.kind == ContentKind.LIVE) 16.dp else 0.dp),
                )
            }
        }
    }
    val body: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        when (content.kind) {
                            ContentKind.LIVE -> "Canal"
                            ContentKind.MOVIE -> "Película"
                            else -> "Serie"
                        },
                        color = Desierto.Ocre, style = MaterialTheme.typography.labelLarge,
                    )
                    Text(content.title, style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (content.plot.isNotBlank()) {
                        Text(content.plot, color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    if (saved?.finished == true) Text("Visto", color = Desierto.Dorado, style = MaterialTheme.typography.bodyLarge)
                    if (!available) {
                        Text(
                            "Ya no está disponible en tu proveedor. Puedes quitarlo de tus listas.",
                            color = Desierto.Error, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val resumeAt = saved?.takeIf { !it.finished && it.positionMs > 0 }?.positionMs
                        if (content.kind != ContentKind.SERIES) {
                            Button(
                                onClick = { vm.play(content) }, enabled = available, colors = primaryButtonColors(),
                                modifier = Modifier.focusRequester(first),
                            ) {
                                Text(
                                    when {
                                        content.kind == ContentKind.LIVE -> "Ver en vivo"
                                        resumeAt != null -> "Continuar desde ${clock(resumeAt)}"
                                        else -> "Reproducir"
                                    },
                                )
                            }
                            if (resumeAt != null) {
                                Button(onClick = { vm.play(content, fromStart = true) }, enabled = available, colors = quietButtonColors()) { Text("Ver desde el inicio") }
                            }
                        }
                        Button(
                            onClick = vm::back, colors = quietButtonColors(),
                            modifier = if (content.kind == ContentKind.SERIES) Modifier.focusRequester(first) else Modifier,
                        ) { Text("Volver") }
                    }
                    plannedItem?.takeIf { it.scheduledAt > 0 }?.let {
                        Text(
                            if (it.isDue(System.currentTimeMillis())) "Ya es hora · ${whenLabel(it.scheduledAt)}"
                            else "Recordatorio: ${whenLabel(it.scheduledAt)}",
                            color = Desierto.Dorado, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.toggleFavorite(content) }, colors = quietButtonColors()) {
                            Text(if (isFavorite) "Quitar de Favoritos" else "Agregar a Favoritos")
                        }
                        if (plannedItem == null) {
                            Button(onClick = { vm.plan(content) }, colors = quietButtonColors()) { Text("Agregar a Para ver") }
                        } else {
                            Button(onClick = { vm.unplan(content) }, colors = quietButtonColors()) { Text("Quitar de Para ver") }
                        }
                        Button(onClick = { pickReminder(context) { vm.plan(content, it) } }, colors = quietButtonColors()) {
                            Text(if (plannedItem?.scheduledAt?.let { it > 0 } == true) "Cambiar recordatorio" else "Poner recordatorio")
                        }
                    }
                }
            }
            if (content.kind == ContentKind.SERIES) {
                when (val state = episodes) {
                    EpisodesState.Loading -> items(4) { Skeleton(Modifier.fillMaxWidth().padding(vertical = 2.dp).aspectRatio(10f)) }
                    is EpisodesState.Failed -> item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(state.message, color = Desierto.Error, style = MaterialTheme.typography.bodyLarge)
                            Button(onClick = { vm.loadEpisodes(content) }, colors = quietButtonColors()) { Text("Reintentar") }
                        }
                    }
                    is EpisodesState.Ready -> {
                        val numbers = state.seasons.keys.toList()
                        if (numbers.isEmpty()) {
                            item { Text("Esta serie todavía no tiene episodios.", color = Desierto.ArenaApagada) }
                        } else {
                            val current = numbers[season.coerceIn(0, numbers.lastIndex)]
                            item {
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    numbers.forEachIndexed { index, number ->
                                        Button(
                                            onClick = { season = index },
                                            colors = if (numbers[season.coerceIn(0, numbers.lastIndex)] == number) primaryButtonColors() else quietButtonColors(),
                                        ) { Text("Temporada $number") }
                                    }
                                }
                            }
                            items(state.seasons[current].orEmpty(), key = { it.id }) { episode ->
                                Card(
                                    onClick = { vm.play(episode) }, shape = CardDefaults.shape(CardShape),
                                    colors = dingoCardColors(), border = dingoCardBorder(), modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        "E${episode.episode} · ${episode.title.substringAfterLast(" · ")}",
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }
    if (compact) {
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { posterBox() } }
            body()
        }
    } else {
        Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 28.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            posterBox()
            LazyColumn(Modifier.weight(1f).fillMaxSize(), state = rememberLazyListState(), verticalArrangement = Arrangement.spacedBy(16.dp)) { body() }
        }
    }
}

/** Pide fecha y hora con los diálogos del sistema (funcionan con el control remoto) y entrega los milisegundos. */
private fun pickReminder(context: android.content.Context, onPicked: (Long) -> Unit) {
    val now = java.util.Calendar.getInstance()
    android.app.DatePickerDialog(context, { _, year, month, day ->
        android.app.TimePickerDialog(context, { _, hour, minute ->
            val chosen = java.util.Calendar.getInstance().apply {
                set(year, month, day, hour, minute, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            onPicked(chosen.timeInMillis)
        }, now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE), true).show()
    }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH), now.get(java.util.Calendar.DAY_OF_MONTH)).apply {
        datePicker.minDate = System.currentTimeMillis() - 1000
    }.show()
}
