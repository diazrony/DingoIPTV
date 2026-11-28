package com.dingoiptv.tv.data.catalog

import androidx.paging.PagingSource
import com.dingoiptv.tv.data.ContentKind
import com.dingoiptv.tv.data.HttpReply
import com.dingoiptv.tv.data.HttpTransport
import com.dingoiptv.tv.data.ProviderAccount
import com.dingoiptv.tv.data.XtreamClient
import com.dingoiptv.tv.data.db.CatalogCategoryEntity
import com.dingoiptv.tv.data.db.CatalogDao
import com.dingoiptv.tv.data.db.CatalogItemEntity
import com.dingoiptv.tv.data.db.CatalogRunEntity
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** DAO en memoria: reproduce lo que hace Room sin necesitar un dispositivo. */
private class MemoryCatalogDao : CatalogDao {
    var run: CatalogRunEntity? = null
    val categories = mutableListOf<CatalogCategoryEntity>()
    val items = mutableListOf<CatalogItemEntity>()

    override suspend fun run(provider: String) = run
    override fun observeRun(provider: String): Flow<CatalogRunEntity?> = error("no usado")
    override suspend fun putRun(run: CatalogRunEntity) { this.run = run }
    override suspend fun categories(provider: String, kind: ContentKind) =
        categories.filter { it.kind == kind }.sortedBy { it.position }

    override suspend fun insertCategories(categories: List<CatalogCategoryEntity>) {
        categories.forEach { new ->
            if (this.categories.none { it.kind == new.kind && it.id == new.id }) this.categories += new
        }
    }

    override suspend fun updateCategory(provider: String, kind: ContentKind, id: String, name: String, position: Int) {
        val index = categories.indexOfFirst { it.kind == kind && it.id == id }
        categories[index] = categories[index].copy(name = name, position = position)
    }

    override suspend fun deleteCategoriesExcept(provider: String, kind: ContentKind, keep: List<String>) {
        categories.removeAll { it.kind == kind && it.id !in keep }
    }

    override suspend fun deleteItemsExcept(provider: String, kind: ContentKind, keep: List<String>) {
        items.removeAll { it.kind == kind && it.categoryId !in keep }
    }

    override suspend fun deleteItems(provider: String, kind: ContentKind, category: String) {
        items.removeAll { it.kind == kind && it.categoryId == category }
    }

    override suspend fun insertItems(items: List<CatalogItemEntity>) { this.items += items }

    override suspend fun markSynced(provider: String, kind: ContentKind, id: String, generation: Int) {
        val index = categories.indexOfFirst { it.kind == kind && it.id == id }
        categories[index] = categories[index].copy(syncedGeneration = generation)
    }

    override suspend fun count(provider: String, kind: ContentKind, id: String) =
        items.count { it.kind == kind && it.id == id }

    override fun observeCategories(provider: String, kind: ContentKind): Flow<List<CatalogCategoryEntity>> = error("no usado")
    override fun itemsOfCategory(provider: String, kind: ContentKind, category: String): PagingSource<Int, CatalogItemEntity> = error("no usado")
    override fun allItems(provider: String, kind: ContentKind): PagingSource<Int, CatalogItemEntity> = error("no usado")
    override fun observeSearch(provider: String, kind: ContentKind, term: String, limit: Int): Flow<List<CatalogItemEntity>> = error("no usado")
    override fun search(provider: String, kind: ContentKind, term: String): PagingSource<Int, CatalogItemEntity> = error("no usado")
    override fun observeSearchCount(provider: String, kind: ContentKind, term: String): Flow<Int> = error("no usado")
    override fun observeCount(provider: String, kind: ContentKind): Flow<Int> = error("no usado")
    override fun observeCovers(provider: String, kind: ContentKind, limit: Int): Flow<List<String>> = error("no usado")
}

/** Proveedor simulado: dos categorías por sección y un par de contenidos en cada una. */
private class FakeProvider(val failingCategory: String? = null) : HttpTransport {
    val contentRequests = mutableListOf<String>()

    override fun get(url: String, connectMs: Int, readMs: Int, maxChars: Int, readBody: Boolean): HttpReply {
        val action = Regex("action=([a-z_]+)").find(url)?.groupValues?.get(1).orEmpty()
        val category = Regex("category_id=([0-9]+)").find(url)?.groupValues?.get(1).orEmpty()
        return when {
            action.endsWith("_categories") ->
                HttpReply(200, """[{"category_id":"1","category_name":"Uno"},{"category_id":"2","category_name":"Dos"}]""")
            else -> {
                contentRequests += "$action:$category"
                if (category == failingCategory) throw IOException("sin señal")
                val idKey = if (action == "get_series") "series_id" else "stream_id"
                HttpReply(200, """[{"$idKey":"${category}1","name":"A$category"},{"$idKey":"${category}2","name":"B$category"}]""")
            }
        }
    }
}

class CatalogSyncerTest {
    private val account = ProviderAccount.of("https://tv.example.com", "u", "p")
    private val dao = MemoryCatalogDao()
    private var now = 1_000_000L
    private val syncer = CatalogSyncer(dao, SyncStatus()) { now }

    private fun client(provider: FakeProvider) = XtreamClient(account, provider)

    @Test fun firstSyncDownloadsEverySectionAndCompletesTheRun() = runBlocking {
        val provider = FakeProvider()
        val run = syncer.begin(account.id, force = false)!!
        assertTrue(syncer.sync(client(provider), run))

        assertEquals(12, dao.items.size) // 3 secciones x 2 categorías x 2 contenidos
        assertTrue(dao.categories.all { it.syncedGeneration == run.generation })
        assertEquals(now, dao.run!!.completedAt)
        assertTrue(syncer.status.sections.value.values.all { it.finished })
    }

    @Test fun anIncompleteRunIsResumedAndOnlyFetchesWhatIsMissing() = runBlocking {
        val first = FakeProvider(failingCategory = "2")
        val run = syncer.begin(account.id, force = false)!!
        assertFalse(syncer.sync(client(first), run))
        assertEquals(0L, dao.run!!.completedAt) // sigue incompleta
        assertEquals(6, dao.items.size) // la categoría 1 de cada sección sí quedó guardada
        assertNotNull(syncer.status.sections.value[ContentKind.LIVE]!!.error)

        val retry = FakeProvider()
        val resumed = syncer.begin(account.id, force = false)!!
        assertEquals(run.generation, resumed.generation) // continúa la misma descarga
        assertTrue(syncer.sync(client(retry), resumed))
        assertTrue(retry.contentRequests.all { it.endsWith(":2") }) // no repite la categoría 1
        assertEquals(12, dao.items.size)
    }

    @Test fun anUpToDateCatalogIsNotDownloadedAgain() = runBlocking {
        val run = syncer.begin(account.id, force = false)!!
        syncer.sync(client(FakeProvider()), run)
        now += 60_000
        assertNull(syncer.begin(account.id, force = false))
    }

    @Test fun anOldOrForcedCatalogStartsANewGeneration() = runBlocking {
        val run = syncer.begin(account.id, force = false)!!
        syncer.sync(client(FakeProvider()), run)

        now += CatalogSyncer.REFRESH_AFTER_MS + 1
        val stale = syncer.begin(account.id, force = false)!!
        assertEquals(run.generation + 1, stale.generation)
        syncer.sync(client(FakeProvider()), stale)

        now += 1000
        val forced = syncer.begin(account.id, force = true)!!
        assertEquals(stale.generation + 1, forced.generation)
    }

    @Test fun categoriesThatDisappearAreRemovedWithTheirContent() = runBlocking {
        val run = syncer.begin(account.id, force = false)!!
        syncer.sync(client(FakeProvider()), run)
        val only = CatalogCategoryEntity(account.id, ContentKind.MOVIE, "1", "Uno", 0, run.generation)
        dao.replaceCategories(account.id, ContentKind.MOVIE, listOf(only))
        assertEquals(listOf("1"), dao.categories.filter { it.kind == ContentKind.MOVIE }.map { it.id })
        assertTrue(dao.items.filter { it.kind == ContentKind.MOVIE }.all { it.categoryId == "1" })
    }

    @Test fun refreshKeepsWhatIsAlreadyShownUntilEachCategoryIsReplaced() = runBlocking {
        val run = syncer.begin(account.id, force = false)!!
        syncer.sync(client(FakeProvider()), run)
        val before = dao.items.size

        // Actualización que falla del todo: el Catálogo guardado sigue ahí.
        val forced = syncer.begin(account.id, force = true)!!
        val offline = object : HttpTransport {
            override fun get(url: String, connectMs: Int, readMs: Int, maxChars: Int, readBody: Boolean): HttpReply =
                throw IOException("sin red")
        }
        assertFalse(syncer.sync(XtreamClient(account, offline), forced))
        assertEquals(before, dao.items.size)
    }
}
