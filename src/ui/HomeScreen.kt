package com.dingoiptv.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.dingoiptv.tv.data.Content
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.Progress
import com.dingoiptv.tv.data.SavedItem

internal fun whenLabel(millis: Long): String = android.text.format.DateFormat.format("d MMM · HH:mm", millis).toString()

private val EPISODE_TAG = Regex("T(\\d+) E(\\d+)")

/** "T1 E3" si el título del episodio lo trae; si no, solo el número de episodio. */
internal fun episodeTag(content: Content): String =
    EPISODE_TAG.find(content.title)?.let { "T${it.groupValues[1]} E${it.groupValues[2]}" } ?: "Episodio ${content.episode}"

internal fun kindLabel(kind: ContentKind) = when (kind) {
    ContentKind.LIVE -> "Canal"
    ContentKind.MOVIE -> "Película"
    ContentKind.SERIES -> "Serie"
    ContentKind.EPISODE -> "Episodio"
}

/** Lo que dice cada tarjeta de Últimos vistos: dónde se quedó la persona y qué pasa al abrirla. */
internal fun recentSubtitle(entry: Progress): String {
    val content = entry.content
    return when {
        content.kind == ContentKind.LIVE -> "En vivo"
        content.kind == ContentKind.EPISODE && entry.finished -> "${episodeTag(content)}\nSigue el siguiente"
        content.kind == ContentKind.EPISODE && entry.positionMs > 0 -> "${episodeTag(content)}\nContinuar ${clock(entry.positionMs)}"
        content.kind == ContentKind.EPISODE -> episodeTag(content)
        entry.finished -> "Visto"
        entry.positionMs > 0 -> "Continuar ${clock(entry.positionMs)}"
        else -> "Volver a abrir"
    }
}

/** Inicio: volver a lo que estabas viendo va antes que descubrir algo nuevo. */
@Composable
fun HomeScreen(vm: AppViewModel) {
    val recent by vm.recent.collectAsState()
    val planned by vm.planned.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val now = System.currentTimeMillis()
    val compact = isCompact()

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (compact) 28.dp else 22.dp)) {
        item {
            Shelf("Últimos vistos", "Aquí aparecerá lo que veas.", recent.orEmpty().isEmpty()) {
                items(recent.orEmpty(), key = { it.content.key }) { entry ->
                    val content = entry.content
                    val isEpisode = content.kind == ContentKind.EPISODE
                    ShelfCard(
                        title = if (isEpisode) content.seriesTitle else content.title,
                        subtitle = if (entry.available) recentSubtitle(entry) else "Ya no disponible",
                        cover = content.cover, live = content.kind == ContentKind.LIVE,
                        problem = !entry.available,
                    ) { vm.openRecent(entry) }
                }
            }
        }
        item {
            Shelf("Para ver", "Tus recordatorios y títulos guardados aparecerán aquí.", planned.isEmpty()) {
                items(planned, key = { it.content.key }) { saved ->
                    val due = saved.isDue(now)
                    ShelfCard(
                        title = saved.content.title,
                        subtitle = when {
                            !saved.available -> "Ya no disponible"
                            saved.scheduledAt == 0L -> "Guardado para después"
                            due -> "Ya es hora · ${whenLabel(saved.scheduledAt)}"
                            else -> whenLabel(saved.scheduledAt)
                        },
                        cover = saved.content.cover, live = saved.content.kind == ContentKind.LIVE,
                        problem = !saved.available, highlight = due && saved.available,
                    ) { vm.openSaved(saved) }
                }
            }
        }
        item {
            Shelf("Favoritos", "Agrega canales, películas o series a Favoritos desde su detalle.", favorites.isEmpty()) {
                items(favorites, key = { it.content.key }) { saved -> SavedCard(saved) { vm.openSaved(saved) } }
            }
        }
        if (compact) item {
            Button(onClick = vm::refresh, colors = quietButtonColors(), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) { Text("Actualizar catálogo") }
        }
    }
}

@Composable
private fun SavedCard(saved: SavedItem, onClick: () -> Unit) {
    ShelfCard(
        title = saved.content.title,
        subtitle = if (saved.available) kindLabel(saved.content.kind) else "Ya no disponible",
        cover = saved.content.cover, live = saved.content.kind == ContentKind.LIVE,
        problem = !saved.available, onClick = onClick,
    )
}

@Composable
private fun Shelf(title: String, emptyText: String, empty: Boolean, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 4.dp))
        if (empty) {
            Text(emptyText, color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp))
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                content = content,
            )
        }
    }
}

@Composable
internal fun ShelfCard(
    title: String,
    subtitle: String,
    cover: String,
    live: Boolean,
    problem: Boolean = false,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick, shape = CardDefaults.shape(CardShape), colors = dingoCardColors(),
        border = dingoCardBorder(), scale = CardDefaults.scale(focusedScale = 1.06f),
        modifier = Modifier.width(if (isCompact()) (if (live) 160.dp else 120.dp) else if (live) 190.dp else 140.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(if (live) 16f / 9f else 2f / 3f)
                .background(if (live) Desierto.Arena else Desierto.Elevado),
            contentAlignment = Alignment.Center,
        ) {
            if (cover.isNotEmpty()) {
                AsyncImage(
                    model = cover, contentDescription = title,
                    contentScale = if (live) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (live) 10.dp else 0.dp),
                )
            }
            if (problem) Box(Modifier.fillMaxSize().background(Color(0x99000000)))
        }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp).height(if (isCompact()) 64.dp else 82.dp)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(
                subtitle, maxLines = 3, overflow = TextOverflow.Ellipsis,
                color = when {
                    problem -> Desierto.Error
                    highlight -> Desierto.Dorado
                    else -> Desierto.ArenaApagada
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(15f, androidx.compose.ui.unit.TextUnitType.Sp)),
            )
        }
    }
}
