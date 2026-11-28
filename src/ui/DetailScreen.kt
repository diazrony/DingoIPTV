package com.dingoiptv.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.dingoiptv.tv.data.Content
import com.dingoiptv.tv.data.ContentDetails
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.EpisodeExtra
import com.dingoiptv.tv.data.Progress
import java.util.Locale

internal fun clock(milliseconds: Long): String {
    val seconds = (milliseconds.coerceAtLeast(0) / 1000).toInt()
    return if (seconds >= 3600) {
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }
}

private fun kindName(kind: ContentKind) = when (kind) {
    ContentKind.LIVE -> "CANAL"
    ContentKind.MOVIE -> "PELÍCULA"
    else -> "SERIE"
}

private fun kindGlyph(kind: ContentKind) = when (kind) {
    ContentKind.LIVE -> Glyph.Live
    ContentKind.MOVIE -> Glyph.Movie
    else -> Glyph.Series
}

/** Qué episodio reproduce el botón principal de una Serie y cómo se llama ese botón. */
private class SeriesTarget(val episode: Content, val label: String)

private fun seriesTarget(all: List<Content>, progress: List<Progress>): SeriesTarget? {
    val first = all.firstOrNull() ?: return null
    val last = progress.maxByOrNull { it.updatedAt }
        ?: return SeriesTarget(first, "Reproducir ${episodeTag(first)}")
    val current = all.firstOrNull { it.id == last.content.id } ?: last.content
    if (!last.finished) {
        val where = if (last.positionMs > 0) " · ${clock(last.positionMs)}" else ""
        return SeriesTarget(current, "Continuar ${episodeTag(current)}$where")
    }
    val next = all.getOrNull(all.indexOfFirst { it.id == last.content.id } + 1)
    return if (next != null) SeriesTarget(next, "Siguiente · ${episodeTag(next)}")
    else SeriesTarget(first, "Volver a ver ${episodeTag(first)}")
}

/** Detalle de un Canal, Película o Serie: portada grande, datos reales del Proveedor y acciones a mano. */
@Composable
fun DetailScreen(vm: AppViewModel, content: Content) {
    val saved by vm.progress.collectAsState()
    val episodes by vm.episodes.collectAsState()
    val details by vm.details.collectAsState()
    val extras by vm.extras.collectAsState()
    val seriesProgress by vm.seriesProgress.collectAsState()
    val available by vm.available.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val planned by vm.planned.collectAsState()
    val context = LocalContext.current
    val compact = isCompact()
    val isFavorite = favorites.any { it.content.key == content.key }
    val plannedItem = planned.firstOrNull { it.content.key == content.key }
    val first = remember { FocusRequester() }
    var season by rememberSaveable(content.key) { mutableIntStateOf(0) }
    LaunchedEffect(content.key) { if (!compact) runCatching { first.requestFocus() } }

    val isSeries = content.kind == ContentKind.SERIES
    val seasons = (episodes as? EpisodesState.Ready)?.seasons
    val allEpisodes = remember(seasons) { seasons?.values?.flatten().orEmpty() }
    val target = remember(allEpisodes, seriesProgress) { seriesTarget(allEpisodes, seriesProgress) }
    val resumeAt = saved?.takeIf { !it.finished && it.positionMs > 0 }?.positionMs
    val padding = if (compact) 20.dp else 48.dp

    val playLabel = when {
        content.kind == ContentKind.LIVE -> "Ver en vivo"
        isSeries -> target?.label ?: "Cargando episodios…"
        resumeAt != null -> "Continuar · ${clock(resumeAt)}"
        else -> "Reproducir"
    }
    val onPlay = {
        if (isSeries) target?.let { vm.play(it.episode) } else vm.play(content)
    }
    val canPlay = available && (!isSeries || target != null)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "hero") { Hero(content, details, compact, padding, onBack = vm::back) }

        item(key = "actions") {
            val buttons: @Composable (Modifier) -> Unit = { modifier ->
                Button(
                    onClick = { onPlay() }, enabled = canPlay, colors = primaryButtonColors(),
                    modifier = modifier.focusRequester(first),
                ) {
                    Glyph(Glyph.Play)
                    Spacer(Modifier.width(8.dp))
                    Text(playLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val reminderSet = plannedItem?.scheduledAt?.let { it > 0 } == true
            val secondary: @Composable () -> Unit = {
                LabeledIcon(
                    if (isFavorite) Glyph.Heart else Glyph.HeartOutline,
                    if (isFavorite) "En favoritos" else "Favoritos", isFavorite,
                ) { vm.toggleFavorite(content) }
                LabeledIcon(
                    if (plannedItem != null) Glyph.Bookmark else Glyph.BookmarkOutline,
                    if (plannedItem != null) "Guardado" else "Para ver", plannedItem != null,
                ) { if (plannedItem != null) vm.unplan(content) else vm.plan(content) }
                LabeledIcon(Glyph.Bell, if (reminderSet) "Recordatorio" else "Avisarme", reminderSet) {
                    pickReminder(context) { vm.plan(content, it) }
                }
                if (!isSeries && content.kind != ContentKind.LIVE && resumeAt != null) {
                    LabeledIcon(Glyph.Replay, "Desde el inicio", false) { vm.play(content, fromStart = true) }
                }
            }
            if (compact) {
                Column(Modifier.padding(horizontal = padding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    buttons(Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { secondary() }
                }
            } else {
                Row(Modifier.padding(horizontal = padding), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Top) {
                    buttons(Modifier)
                    secondary()
                }
            }
        }

        item(key = "info") {
            Column(Modifier.padding(horizontal = padding), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!available) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Glyph(Glyph.Info, tint = Desierto.Error)
                        Text(
                            "Ya no está disponible en tu proveedor. Puedes quitarlo de tus listas.",
                            color = Desierto.Error, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                plannedItem?.takeIf { it.scheduledAt > 0 }?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Glyph(Glyph.Bell, size = 20.dp, tint = Desierto.Dorado)
                        Text(
                            if (it.isDue(System.currentTimeMillis())) "Ya es hora · ${whenLabel(it.scheduledAt)}"
                            else "Recordatorio: ${whenLabel(it.scheduledAt)}",
                            color = Desierto.Dorado, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (saved?.finished == true && !isSeries) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Glyph(Glyph.Check, size = 20.dp, tint = Desierto.Dorado)
                        Text("Ya lo viste", color = Desierto.Dorado, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val plot = details?.plot.orEmpty().ifBlank { content.plot }
                if (plot.isNotBlank()) ExpandableText(plot, content.key)
                details?.let { Facts(it) }
            }
        }

        if (isSeries) episodesSection(
            state = episodes, extras = extras, progress = seriesProgress, season = season, compact = compact, padding = padding,
            fallbackCover = content.cover, onSeason = { season = it },
            onRetry = { vm.loadEpisodes(content) }, onPlay = { vm.play(it) },
        )
    }
}

// ---------------------------------------------------------------- Portada

@Composable
private fun Hero(content: Content, details: ContentDetails?, compact: Boolean, padding: Dp, onBack: () -> Unit) {
    val live = content.kind == ContentKind.LIVE
    val backdrop = details?.backdrop.orEmpty().ifEmpty { content.cover }
    Box(Modifier.fillMaxWidth().height(if (compact) 340.dp else 400.dp).background(Desierto.Superficie)) {
        if (live) {
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = if (compact) 56.dp else 40.dp)
                    .width(if (compact) 220.dp else 300.dp).aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp)).background(Desierto.Arena),
            ) {
                if (content.cover.isNotEmpty()) {
                    AsyncImage(content.cover, content.title, Modifier.fillMaxSize().padding(14.dp), contentScale = ContentScale.Fit)
                }
            }
        } else if (backdrop.isNotEmpty()) {
            AsyncImage(backdrop, content.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        }
        // Velos: arriba para que el botón de volver se lea, abajo para que el título se lea.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x80000000), Color.Transparent), endY = 260f)))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.30f to Color.Transparent, 0.75f to Desierto.Fondo.copy(alpha = 0.92f), 1f to Desierto.Fondo,
                ),
            ),
        )
        IconButton(
            Glyph.Back, "Volver", onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(start = if (compact) 12.dp else 32.dp, top = 12.dp),
            colors = DingoColors(Color(0x99000000), Desierto.Arena, Desierto.Arena, Desierto.Fondo, Desierto.OcreOscuro),
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(horizontal = padding)
                .then(if (compact) Modifier.fillMaxWidth() else Modifier.fillMaxWidth(0.7f)),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Glyph(kindGlyph(content.kind), size = 16.dp, tint = Desierto.Ocre)
                Text(
                    kindName(content.kind), color = Desierto.Ocre,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, letterSpacing = 1.sp),
                )
            }
            Text(
                content.title, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.displaySmall,
            )
            details?.let { MetaLine(it) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaLine(details: ContentDetails) {
    val genres = details.genre.split(',', '/').map { it.trim() }.filter { it.isNotEmpty() }.take(2).joinToString(" · ")
    val items = listOf(details.year, details.duration, genres).filter { it.isNotEmpty() }
    if (items.isEmpty() && details.rating == null) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        details.rating?.let { rating ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Glyph(Glyph.Star, size = 16.dp, tint = Desierto.Dorado)
                Text(String.format(Locale.ROOT, "%.1f", rating), color = Desierto.Dorado, style = MaterialTheme.typography.bodyMedium)
            }
        }
        items.forEach { Text(it, color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyMedium) }
    }
}

// ---------------------------------------------------------------- Acciones e información

@Composable
private fun LabeledIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        IconButton(icon, label, onClick, active = active)
        Text(
            label, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            color = if (active) Desierto.Ocre else Desierto.ArenaApagada,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
        )
    }
}

@Composable
private fun ExpandableText(text: String, key: String) {
    var expanded by rememberSaveable(key) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text, color = Desierto.Arena.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp),
            maxLines = if (expanded) 40 else 4, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { expanded = !expanded },
        )
        if (text.length > 160) {
            Text(
                if (expanded) "Ver menos" else "Ver más", color = Desierto.Ocre,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun Facts(details: ContentDetails) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("Reparto" to details.cast, "Director" to details.director, "País" to details.country).forEach { (label, value) ->
            if (value.isNotBlank()) {
                Column {
                    Text(label, color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp))
                    Text(value, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Episodios

private fun androidx.compose.foundation.lazy.LazyListScope.episodesSection(
    state: EpisodesState,
    extras: Map<String, EpisodeExtra>,
    progress: List<Progress>,
    season: Int,
    compact: Boolean,
    padding: Dp,
    fallbackCover: String,
    onSeason: (Int) -> Unit,
    onRetry: () -> Unit,
    onPlay: (Content) -> Unit,
) {
    when (state) {
        EpisodesState.Loading -> {
            item(key = "episodes-title") { SectionTitle("Episodios", padding) }
            items(4) { Skeleton(Modifier.fillMaxWidth().padding(horizontal = padding).height(if (compact) 76.dp else 110.dp)) }
        }
        is EpisodesState.Failed -> item(key = "episodes-error") {
            Column(Modifier.padding(horizontal = padding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(state.message, color = Desierto.Error, style = MaterialTheme.typography.bodyLarge)
                Button(onClick = onRetry, colors = quietButtonColors()) {
                    Glyph(Glyph.Refresh, size = 20.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Reintentar")
                }
            }
        }
        is EpisodesState.Ready -> {
            val numbers = state.seasons.keys.toList()
            if (numbers.isEmpty()) {
                item(key = "episodes-empty") {
                    Text("Esta serie todavía no tiene episodios.", color = Desierto.ArenaApagada, modifier = Modifier.padding(horizontal = padding))
                }
                return
            }
            val index = season.coerceIn(0, numbers.lastIndex)
            val list = state.seasons[numbers[index]].orEmpty()
            item(key = "episodes-title") { SectionTitle("Episodios", padding) }
            if (numbers.size > 1) {
                item(key = "seasons") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = padding),
                    ) {
                        items(numbers.size) { i ->
                            Button(onClick = { onSeason(i) }, colors = if (i == index) primaryButtonColors() else quietButtonColors()) {
                                Text("Temporada ${numbers[i]}", maxLines = 1)
                            }
                        }
                    }
                }
            }
            val byId = progress.associateBy { it.content.id }
            items(list, key = { it.id }) { episode ->
                EpisodeRow(episode, extras[episode.id], byId[episode.id], compact, padding, fallbackCover) { onPlay(episode) }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, padding: Dp) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = padding))
}

@Composable
private fun EpisodeRow(
    episode: Content,
    extra: EpisodeExtra?,
    progress: Progress?,
    compact: Boolean,
    padding: Dp,
    fallbackCover: String,
    onClick: () -> Unit,
) {
    val finished = progress?.finished == true
    val minutes = extra?.minutes ?: 0
    val fraction = when {
        finished -> 1f
        progress != null && minutes > 0 -> (progress.positionMs / (minutes * 60_000f)).coerceIn(0f, 1f)
        else -> 0f
    }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = padding - 8.dp),
        shape = RoundedCornerShape(14.dp),
        colors = DingoColors(Color.Transparent, Desierto.Arena, Desierto.Superficie, Desierto.Arena, Desierto.Cafe),
    ) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.width(if (compact) 132.dp else 220.dp).aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp)).background(Desierto.Cafe),
            ) {
                val image = extra?.thumb.orEmpty().ifEmpty { fallbackCover }
                if (image.isNotEmpty()) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(
                    Modifier.align(Alignment.Center).size(if (compact) 34.dp else 44.dp).clip(CircleShape).background(Color(0x99000000)),
                    contentAlignment = Alignment.Center,
                ) { Glyph(Glyph.Play, size = if (compact) 20.dp else 26.dp, tint = Color.White) }
                if (fraction > 0f) ProgressBar(fraction, Modifier.align(Alignment.BottomCenter), height = 4.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${episode.episode}. ${episode.title.substringAfterLast(" · ")}", maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = if (compact) 16.sp else 18.sp), modifier = Modifier.weight(1f),
                    )
                    if (finished) Glyph(Glyph.Check, size = 18.dp, tint = Desierto.Dorado)
                }
                if (minutes > 0) Text("$minutes min", color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp))
                val plot = extra?.plot.orEmpty()
                if (plot.isNotBlank()) {
                    Text(
                        plot, color = Desierto.ArenaApagada, maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    )
                }
            }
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
