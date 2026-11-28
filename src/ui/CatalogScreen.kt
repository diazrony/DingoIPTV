package com.dingoiptv.tv.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.dingoiptv.tv.data.Content
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.catalog.CATALOG_KINDS
import com.dingoiptv.tv.data.catalog.SectionProgress

/** Tercer paso: ver el Catálogo. Se abre en cuanto hay algo que mostrar; el resto llega solo. */
@Composable
fun CatalogScreen(vm: AppViewModel) {
    val sections by vm.sections.collectAsState()
    val recent by vm.recent.collectAsState()
    // 0 = Inicio, 1..3 = TV en vivo, Películas, Series; -1 = todavía sin decidir.
    val tab = vm.catalogTab
    val categoryId = vm.catalogCategory
    val tabFocus = remember { FocusRequester() }
    // Con historial se abre en Inicio (volver a lo que estabas viendo); sin él, directo a TV en vivo.
    LaunchedEffect(recent) {
        val known = recent
        if (vm.catalogTab == -1 && known != null) vm.catalogTab = if (known.isEmpty()) 1 else 0
    }
    LaunchedEffect(tab == -1) { if (tab != -1) runCatching { tabFocus.requestFocus() } }

    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("dingo iptv", style = MaterialTheme.typography.titleLarge, color = Desierto.Ocre)
            Spacer(Modifier.width(20.dp))
            val titles = listOf("Inicio") + CATALOG_KINDS.map(::sectionTitle)
            titles.forEachIndexed { index, title ->
                Button(
                    onClick = { vm.catalogTab = index; vm.catalogCategory = null },
                    colors = if (index == tab) primaryButtonColors() else quietButtonColors(),
                    modifier = if (index == tab) Modifier.focusRequester(tabFocus) else Modifier,
                ) { Text(title) }
            }
            Spacer(Modifier.weight(1f))
            val profiles by vm.profiles.collectAsState()
            val activeId by vm.activeProfile.collectAsState()
            val activeName = profiles.firstOrNull { it.id == activeId }?.name ?: profiles.firstOrNull()?.name.orEmpty()
            Button(onClick = vm::openProfiles, colors = quietButtonColors()) { Text(activeName.ifEmpty { "Perfil" }, maxLines = 1) }
            Button(onClick = vm::refresh, colors = quietButtonColors()) { Text("Actualizar catálogo") }
        }
        DownloadStrip(sections, vm::retry)
        Spacer(Modifier.height(14.dp))
        when {
            tab == -1 -> Unit
            tab == 0 -> HomeScreen(vm)
            else -> {
                val kind = CATALOG_KINDS[tab - 1]
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    CategoryRail(vm, kind, categoryId, onSelect = { vm.catalogCategory = it })
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        val section = sections[kind] ?: SectionProgress(kind)
                        when {
                            section.hasContent -> ContentGrid(vm, kind, categoryId)
                            section.error != null -> SectionError(section.error, vm::retry)
                            section.complete -> Text(
                                "Tu proveedor no tiene ${sectionTitle(kind).lowercase()} en esta cuenta.",
                                color = Desierto.ArenaApagada, style = MaterialTheme.typography.bodyLarge,
                            )
                            else -> SkeletonGrid(kind)
                        }
                    }
                }
            }
        }
    }
}

/** Línea discreta y honesta: qué se está descargando y cuánto falta. Desaparece al terminar. */
@Composable
private fun DownloadStrip(sections: Map<ContentKind, SectionProgress>, onRetry: () -> Unit) {
    val pending = CATALOG_KINDS.mapNotNull { sections[it] }.filter { !it.complete && it.error == null }
    val failed = CATALOG_KINDS.mapNotNull { sections[it] }.firstOrNull { it.error != null }
    AnimatedVisibility(visible = pending.isNotEmpty() || failed != null) {
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val first = pending.firstOrNull()
            if (first != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (first.totalCategories == 0) "Conectando con tu proveedor para traer ${sectionTitle(first.kind)}…"
                        else "Descargando ${sectionTitle(first.kind)}… ${first.doneCategories} de ${first.totalCategories} categorías",
                        style = MaterialTheme.typography.bodyMedium, color = Desierto.ArenaApagada,
                    )
                }
                ProgressBar(first.fraction, height = 4.dp)
            } else if (failed != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(failed.error.orEmpty(), color = Desierto.Error, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onRetry, colors = quietButtonColors()) { Text("Reintentar") }
                }
            }
        }
    }
}

@Composable
private fun CategoryRail(vm: AppViewModel, kind: ContentKind, selected: String?, onSelect: (String?) -> Unit) {
    val categories by remember(kind) { vm.categories(kind) }.collectAsState(emptyList())
    LazyColumn(Modifier.width(220.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            CategoryEntry(if (kind == ContentKind.LIVE) "Todos los canales" else "Ver todo", selected == null) { onSelect(null) }
        }
        items(categories, key = { it.id }) { category ->
            CategoryEntry(category.name, selected == category.id) { onSelect(category.id) }
        }
        if (categories.isEmpty()) {
            items(6) { Skeleton(Modifier.fillMaxWidth().height(44.dp)) }
        }
    }
}

@Composable
private fun CategoryEntry(name: String, selected: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = CardDefaults.shape(RoundedCornerShape(10.dp)),
        colors = CardDefaults.colors(
            containerColor = if (selected) Desierto.OcreOscuro else Desierto.Superficie,
            focusedContainerColor = Desierto.Elevado,
        ),
        border = dingoCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            name, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ContentGrid(vm: AppViewModel, kind: ContentKind, categoryId: String?) {
    val items = remember(kind, categoryId) { vm.items(kind, categoryId) }.collectAsLazyPagingItems()
    val live = kind == ContentKind.LIVE
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (live) 3 else 5),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
    ) {
        items(count = items.itemCount, key = items.itemKey { it.key }) { index ->
            items[index]?.let { content -> ContentCard(content, live) { vm.open(content) } }
        }
    }
}

@Composable
private fun ContentCard(content: Content, live: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick, shape = CardDefaults.shape(CardShape), colors = dingoCardColors(),
        border = dingoCardBorder(), scale = CardDefaults.scale(focusedScale = 1.06f),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(if (live) 16f / 9f else 2f / 3f)
                .background(if (live) Desierto.Arena else Desierto.Elevado),
            contentAlignment = Alignment.Center,
        ) {
            if (content.cover.isNotEmpty()) {
                AsyncImage(
                    model = content.cover, contentDescription = content.title,
                    contentScale = if (live) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (live) 12.dp else 0.dp),
                )
            }
        }
        Text(
            content.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).height(46.dp),
        )
    }
}

/** Tarjetas de relleno: la pantalla ya tiene forma mientras llegan los datos. */
@Composable
private fun SkeletonGrid(kind: ContentKind) {
    val live = kind == ContentKind.LIVE
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (live) 3 else 5),
        modifier = Modifier.fillMaxSize(), userScrollEnabled = false,
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
    ) {
        items(if (live) 12 else 18) {
            Skeleton(Modifier.fillMaxWidth().aspectRatio(if (live) 16f / 9f else 2f / 3f))
        }
    }
}

@Composable
private fun SectionError(message: String, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(message, color = Desierto.Error, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onRetry, colors = primaryButtonColors()) { Text("Reintentar") }
    }
}
