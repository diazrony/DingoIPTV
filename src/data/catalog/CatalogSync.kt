package com.dingoiptv.tv.data.catalog

import com.dingoiptv.tv.data.Category
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.ProviderException
import com.dingoiptv.tv.data.XtreamClient
import com.dingoiptv.tv.data.db.CatalogCategoryEntity
import com.dingoiptv.tv.data.db.CatalogDao
import com.dingoiptv.tv.data.db.CatalogItemEntity
import com.dingoiptv.tv.data.db.CatalogRunEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Secciones del Catálogo, en el orden en que se descargan: TV en vivo primero. */
val CATALOG_KINDS = listOf(ContentKind.LIVE, ContentKind.MOVIE, ContentKind.SERIES)

/** Lo que solo existe mientras la app está abierta: qué sección falla y por qué. */
data class SectionStatus(val running: Boolean = false, val error: String? = null, val finished: Boolean = false)

class SyncStatus {
    private val state = MutableStateFlow(CATALOG_KINDS.associateWith { SectionStatus() })
    val sections: StateFlow<Map<ContentKind, SectionStatus>> = state

    fun set(kind: ContentKind, status: SectionStatus) = state.update { it + (kind to status) }
    fun reset() = state.update { CATALOG_KINDS.associateWith { SectionStatus() } }
}

/**
 * Descarga el Catálogo de un Proveedor categoría por categoría. Cada categoría se guarda completa al llegar
 * (el contenido aparece poco a poco) y la descarga se puede retomar donde se quedó.
 */
class CatalogSyncer(
    private val dao: CatalogDao,
    val status: SyncStatus,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /**
     * Prepara una descarga. Devuelve null si el Catálogo está al día; continúa la anterior si quedó
     * incompleta; empieza otra si [force] o si el Catálogo ya tiene más de [REFRESH_AFTER_MS].
     */
    suspend fun begin(providerId: String, force: Boolean): CatalogRunEntity? {
        val now = clock()
        val current = dao.run(providerId)
        val next = when {
            current == null -> CatalogRunEntity(providerId, 1, now, 0)
            current.completedAt == 0L -> current
            force || now - current.completedAt > REFRESH_AFTER_MS ->
                CatalogRunEntity(providerId, current.generation + 1, now, 0)
            else -> return null
        }
        if (next != current) dao.putRun(next)
        return next
    }

    /** Devuelve true si todas las secciones quedaron completas. */
    suspend fun sync(client: XtreamClient, run: CatalogRunEntity): Boolean {
        status.reset()
        var complete = true
        // TV en vivo primero: es lo que la persona espera ver al entrar.
        if (!syncKind(client, run, ContentKind.LIVE, parallel = 3)) complete = false
        coroutineScope {
            listOf(ContentKind.MOVIE, ContentKind.SERIES)
                .map { kind -> async { syncKind(client, run, kind, parallel = 2) } }
                .awaitAll()
        }.forEach { if (!it) complete = false }
        if (complete) dao.putRun(run.copy(completedAt = clock()))
        return complete
    }

    private suspend fun syncKind(client: XtreamClient, run: CatalogRunEntity, kind: ContentKind, parallel: Int): Boolean {
        status.set(kind, SectionStatus(running = true))
        val provider = run.providerId
        try {
            val fresh = client.categories(kind)
            dao.replaceCategories(provider, kind, fresh.toEntities(provider, kind))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Si la lista de categorías falla, se sigue con la que ya estaba guardada (si la hay).
            if (dao.categories(provider, kind).isEmpty()) {
                status.set(kind, SectionStatus(error = failure(kind, e)))
                return false
            }
        }
        val pending = dao.categories(provider, kind).filter { it.syncedGeneration != run.generation }
        val gate = Semaphore(parallel)
        val failure = java.util.concurrent.atomic.AtomicReference<String?>(null)
        coroutineScope {
            pending.map { category ->
                async {
                    gate.withPermit {
                        try {
                            val items = client.contents(kind, category.id).map {
                                CatalogItemEntity(provider, kind, category.id, it.id, it.title, it.cover, it.extension, it.plot, it.episode, searchKey(it.title))
                            }
                            dao.replaceCategoryItems(provider, kind, category.id, items, run.generation)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failure.compareAndSet(null, failure(kind, e))
                        }
                    }
                }
            }.awaitAll()
        }
        status.set(kind, SectionStatus(error = failure.get(), finished = failure.get() == null))
        return failure.get() == null
    }

    private fun failure(kind: ContentKind, e: Exception): String {
        val name = when (kind) {
            ContentKind.LIVE -> "TV en vivo"
            ContentKind.MOVIE -> "Películas"
            else -> "Series"
        }
        val reason = (e as? ProviderException)?.message ?: XtreamClient.GENERIC_FAILURE
        return "No pudimos cargar $name. $reason"
    }

    private fun List<Category>.toEntities(provider: String, kind: ContentKind) =
        mapIndexed { index, c -> CatalogCategoryEntity(provider, kind, c.id, c.name, index, 0) }

    companion object {
        const val REFRESH_AFTER_MS = 12L * 60 * 60 * 1000
    }
}
