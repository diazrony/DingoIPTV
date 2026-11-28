package com.dingoiptv.tv.data.catalog

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.dingoiptv.tv.data.Category
import com.dingoiptv.tv.data.Content
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.db.CatalogItemEntity
import com.dingoiptv.tv.data.db.DingoDatabase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Avance de una sección del Catálogo, listo para mostrar. */
data class SectionProgress(
    val kind: ContentKind,
    val totalCategories: Int = 0,
    val doneCategories: Int = 0,
    val items: Int = 0,
    val covers: List<String> = emptyList(),
    val error: String? = null,
    val finished: Boolean = false,
) {
    /** Hay algo que mostrar: al menos una categoría ya llegó. */
    val hasContent: Boolean get() = items > 0
    val complete: Boolean get() = finished || (totalCategories > 0 && doneCategories == totalCategories)
    val fraction: Float
        get() = when {
            complete -> 1f
            totalCategories == 0 -> 0f
            else -> doneCategories.toFloat() / totalCategories
        }
}

/** Lectura del Catálogo guardado en el dispositivo. */
@OptIn(ExperimentalCoroutinesApi::class)
class CatalogRepository(private val database: DingoDatabase, private val status: SyncStatus) {
    private val dao get() = database.catalog()
    private val providerId: Flow<String?> = database.providers().observeCurrentId()

    fun categories(kind: ContentKind): Flow<List<Category>> = providerId.flatMapLatest { provider ->
        if (provider == null) flowOf(emptyList())
        else dao.observeCategories(provider, kind).map { rows -> rows.map { Category(it.id, it.name) } }
    }

    /** Contenido de una categoría, o de toda la sección con [categoryId] nulo ("Todos"). */
    fun items(kind: ContentKind, categoryId: String?): Flow<PagingData<Content>> = providerId.flatMapLatest { provider ->
        if (provider == null) return@flatMapLatest flowOf(PagingData.empty())
        Pager(PagingConfig(pageSize = 60, prefetchDistance = 40, enablePlaceholders = false)) {
            if (categoryId == null) dao.allItems(provider, kind) else dao.itemsOfCategory(provider, kind, categoryId)
        }.flow.map { page -> page.map { it.toContent() } }
    }

    /** Primeros resultados de una sección para [term] (ya normalizado con [searchTerm]). */
    fun searchPreview(kind: ContentKind, term: String, limit: Int = PREVIEW_LIMIT): Flow<List<Content>> =
        providerId.flatMapLatest { provider ->
            if (provider == null) flowOf(emptyList())
            else dao.observeSearch(provider, kind, term, limit).map { rows -> rows.map { it.toContent() } }
        }

    fun searchCount(kind: ContentKind, term: String): Flow<Int> = providerId.flatMapLatest { provider ->
        if (provider == null) flowOf(0) else dao.observeSearchCount(provider, kind, term)
    }

    /** Todos los resultados de una sección, por páginas. */
    fun search(kind: ContentKind, term: String): Flow<PagingData<Content>> = providerId.flatMapLatest { provider ->
        if (provider == null) return@flatMapLatest flowOf(PagingData.empty())
        Pager(PagingConfig(pageSize = 60, prefetchDistance = 40, enablePlaceholders = false)) {
            dao.search(provider, kind, term)
        }.flow.map { page -> page.map { it.toContent() } }
    }

    /** Avance real de cada sección: categorías listas, contenido y últimas imágenes recibidas. */
    fun progress(): Flow<Map<ContentKind, SectionProgress>> = providerId.flatMapLatest { provider ->
        if (provider == null) return@flatMapLatest flowOf(CATALOG_KINDS.associateWith { SectionProgress(it) })
        val sections = CATALOG_KINDS.map { kind -> section(provider, kind) }
        combine(sections) { list -> list.associateBy { it.kind } }
    }

    private fun section(provider: String, kind: ContentKind): Flow<SectionProgress> = combine(
        dao.observeCategories(provider, kind),
        dao.observeRun(provider),
        dao.observeCount(provider, kind),
        dao.observeCovers(provider, kind, COVER_PREVIEW),
        status.sections,
    ) { categories, run, count, covers, live ->
        val generation = run?.generation ?: 0
        val state = live[kind]
        SectionProgress(
            kind = kind,
            totalCategories = categories.size,
            doneCategories = categories.count { it.syncedGeneration == generation && generation > 0 },
            items = count,
            covers = covers,
            error = state?.error,
            finished = state?.finished == true,
        )
    }

    /**
     * Si el contenido sigue en el Catálogo. Mientras la descarga no haya terminado se asume que sí,
     * para no marcar como perdido algo que solo todavía no llegó. Un Episodio depende de su Serie.
     */
    suspend fun isAvailable(content: Content): Boolean {
        val provider = database.providers().current()?.id ?: return true
        if ((dao.run(provider)?.completedAt ?: 0L) == 0L) return true
        val kind = if (content.kind == ContentKind.EPISODE) ContentKind.SERIES else content.kind
        val id = if (content.kind == ContentKind.EPISODE) content.seriesId else content.id
        return dao.count(provider, kind, id) > 0
    }

    private fun CatalogItemEntity.toContent() =
        Content(kind, id, name, extension = extension, episode = num, cover = cover, plot = plot)

    companion object {
        const val COVER_PREVIEW = 14
        const val PREVIEW_LIMIT = 24
    }
}
