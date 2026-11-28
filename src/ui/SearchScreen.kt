package com.dingoiptv.tv.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.dingoiptv.tv.data.Content
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.catalog.CATALOG_KINDS
import com.dingoiptv.tv.data.catalog.searchTerm

private fun kindIcon(kind: ContentKind) = when (kind) {
    ContentKind.LIVE -> Glyph.Live
    ContentKind.MOVIE -> Glyph.Movie
    else -> Glyph.Series
}

/** Busca a la vez en TV en vivo, Películas y Series. Escribiendo o con la voz. */
@Composable
fun SearchScreen(vm: AppViewModel) {
    val query by vm.searchQuery.collectAsState()
    val kind by vm.searchKind.collectAsState()
    val preview by vm.searchPreview.collectAsState()
    val counts by vm.searchCounts.collectAsState()
    val compact = isCompact()
    val focus = remember { FocusRequester() }
    val voice = rememberVoiceSearch { text, _ -> vm.searchQuery.value = text }
    LaunchedEffect(Unit) { if (query.isEmpty()) runCatching { focus.requestFocus() } }
    val searching = searchTerm(query).length >= 2

    Column(
        Modifier.fillMaxSize().padding(horizontal = if (compact) 16.dp else 40.dp).padding(top = if (compact) 8.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SearchBar(
            query = query, onQuery = { vm.searchQuery.value = it }, focus = focus, voice = voice,
            onBack = vm::back,
        )
        if (voice.listening) ListeningNotice()
        voice.message?.let { Text(it, color = Desierto.Error, style = MaterialTheme.typography.bodyMedium) }

        if (!searching) {
            SearchHint()
            return@Column
        }
        // Filtros por sección, con cuántos resultados hay en cada una.
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
            item { FilterChip("Todo", null, kind == null) { vm.searchKind.value = null } }
            items(CATALOG_KINDS) { section ->
                val count = counts[section] ?: 0
                FilterChip(
                    if (count > 0) "${sectionTitle(section)} · $count" else sectionTitle(section),
                    kindIcon(section), kind == section,
                ) { vm.searchKind.value = section }
            }
        }
        val selected = kind
        if (selected == null) {
            AllResults(vm, preview, counts, query, compact)
        } else {
            KindResults(vm, selected, query, compact)
        }
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    focus: FocusRequester,
    voice: VoiceSearch,
    onBack: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(Glyph.Back, "Volver", onBack)
        Row(
            Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(Desierto.Superficie).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Glyph.Search, tint = Desierto.ArenaApagada)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text("Buscar canales, películas y series", color = Desierto.ArenaApagada, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                BasicTextField(
                    value = query, onValueChange = onQuery, singleLine = true,
                    textStyle = TextStyle(color = Desierto.Arena, fontSize = 18.sp),
                    cursorBrush = SolidColor(Desierto.Ocre),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (query.isNotEmpty()) IconButton(Glyph.Close, "Borrar búsqueda", { onQuery("") })
        }
        if (voice.available) {
            IconButton(
                Glyph.Mic, if (voice.listening) "Dejar de escuchar" else "Buscar con la voz", voice.toggle,
                colors = if (voice.listening) primaryButtonColors() else quietButtonColors(),
            )
        }
    }
}

/** Latido suave mientras el micrófono escucha. */
@Composable
private fun ListeningNotice() {
    val pulse = rememberInfiniteTransition(label = "voz")
    val alpha = pulse.animateFloat(0.4f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "latido")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(10.dp).alpha(alpha.value).clip(RoundedCornerShape(50)).background(Desierto.Ocre))
        Text("Te escucho… di el nombre de un canal, película o serie", color = Desierto.Dorado, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SearchHint() {
    Column(
        Modifier.fillMaxSize().padding(bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Glyph(Glyph.Search, size = 56.dp, tint = Desierto.Elevado)
        Text("Busca en todo tu catálogo", style = MaterialTheme.typography.titleMedium)
        Text(
            "TV en vivo, películas y series a la vez. Escribe al menos dos letras o usa el micrófono.",
            color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun FilterChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, selected: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, colors = if (selected) primaryButtonColors() else quietButtonColors()) {
        if (icon != null) {
            Glyph(icon, size = 18.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, maxLines = 1)
    }
}

@Composable
private fun NoResults(query: String) {
    Column(
        Modifier.fillMaxSize().padding(bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Glyph(Glyph.Search, size = 48.dp, tint = Desierto.Elevado)
        Text("Nada para “${query.trim()}”", style = MaterialTheme.typography.titleMedium)
        Text(
            "Revisa cómo está escrito o prueba con menos palabras. Si el catálogo aún se descarga, pueden faltar títulos.",
            color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

/** "Todo": una fila por sección con los mejores resultados y acceso a ver el resto. */
@Composable
private fun AllResults(
    vm: AppViewModel,
    preview: Map<ContentKind, List<Content>>?,
    counts: Map<ContentKind, Int>,
    query: String,
    compact: Boolean,
) {
    val data = preview ?: return
    if (data.values.all { it.isEmpty() }) {
        NoResults(query)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(20.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        CATALOG_KINDS.forEach { kind ->
            val found = data[kind].orEmpty()
            if (found.isNotEmpty()) item(key = kind.name) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Glyph(kindIcon(kind), tint = Desierto.Ocre)
                        Text(sectionTitle(kind), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        val total = counts[kind] ?: found.size
                        if (total > found.size) {
                            Button(onClick = { vm.searchKind.value = kind }, colors = quietButtonColors()) { Text("Ver los $total") }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                        items(found, key = { it.key }) { content ->
                            ShelfCard(
                                title = content.title, subtitle = kindLabel(content.kind), cover = content.cover,
                                live = kind == ContentKind.LIVE,
                            ) { vm.open(content) }
                        }
                    }
                }
            }
        }
    }
}

/** Todos los resultados de una sección, por páginas. */
@Composable
private fun KindResults(vm: AppViewModel, kind: ContentKind, query: String, compact: Boolean) {
    val items = remember(kind) { vm.searchResults(kind) }.collectAsLazyPagingItems()
    val live = kind == ContentKind.LIVE
    if (items.itemCount == 0) {
        if (items.loadState.refresh is androidx.paging.LoadState.NotLoading) NoResults(query)
        return
    }
    LazyVerticalGrid(
        columns = if (compact) GridCells.Adaptive(if (live) 150.dp else 105.dp) else GridCells.Fixed(if (live) 4 else 6),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(4.dp),
    ) {
        items(count = items.itemCount, key = items.itemKey { it.key }) { index ->
            items[index]?.let { content -> ContentCard(content, live) { vm.open(content) } }
        }
    }
}
