package com.dingoiptv.tv.data.db

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.dingoiptv.tv.data.ContentKind
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
    // ---- Descarga ----

    @Query("SELECT * FROM catalog_runs WHERE providerId = :provider")
    suspend fun run(provider: String): CatalogRunEntity?

    @Query("SELECT * FROM catalog_runs WHERE providerId = :provider")
    fun observeRun(provider: String): Flow<CatalogRunEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putRun(run: CatalogRunEntity)

    @Query("SELECT * FROM catalog_categories WHERE providerId = :provider AND kind = :kind ORDER BY position")
    suspend fun categories(provider: String, kind: ContentKind): List<CatalogCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(categories: List<CatalogCategoryEntity>)

    @Query(
        "UPDATE catalog_categories SET name = :name, position = :position " +
            "WHERE providerId = :provider AND kind = :kind AND id = :id",
    )
    suspend fun updateCategory(provider: String, kind: ContentKind, id: String, name: String, position: Int)

    @Query("DELETE FROM catalog_categories WHERE providerId = :provider AND kind = :kind AND id NOT IN (:keep)")
    suspend fun deleteCategoriesExcept(provider: String, kind: ContentKind, keep: List<String>)

    @Query("DELETE FROM catalog_items WHERE providerId = :provider AND kind = :kind AND categoryId NOT IN (:keep)")
    suspend fun deleteItemsExcept(provider: String, kind: ContentKind, keep: List<String>)

    @Query("DELETE FROM catalog_items WHERE providerId = :provider AND kind = :kind AND categoryId = :category")
    suspend fun deleteItems(provider: String, kind: ContentKind, category: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<CatalogItemEntity>)

    @Query(
        "UPDATE catalog_categories SET syncedGeneration = :generation " +
            "WHERE providerId = :provider AND kind = :kind AND id = :id",
    )
    suspend fun markSynced(provider: String, kind: ContentKind, id: String, generation: Int)

    /** Guarda una categoría completa de una sola vez: nunca queda a medias si la app se cierra. */
    @Transaction
    suspend fun replaceCategoryItems(
        provider: String,
        kind: ContentKind,
        category: String,
        items: List<CatalogItemEntity>,
        generation: Int,
    ) {
        deleteItems(provider, kind, category)
        insertItems(items)
        markSynced(provider, kind, category, generation)
    }

    /** Conserva las categorías que siguen existiendo y quita las demás junto con su contenido. */
    @Transaction
    suspend fun replaceCategories(provider: String, kind: ContentKind, categories: List<CatalogCategoryEntity>) {
        insertCategories(categories)
        categories.forEach { updateCategory(provider, kind, it.id, it.name, it.position) }
        val keep = categories.map { it.id }.ifEmpty { listOf("") }
        deleteItemsExcept(provider, kind, keep)
        deleteCategoriesExcept(provider, kind, keep)
    }

    // ---- Consulta ----

    @Query("SELECT COUNT(*) FROM catalog_items WHERE providerId = :provider AND kind = :kind AND id = :id")
    suspend fun count(provider: String, kind: ContentKind, id: String): Int

    @Query("SELECT * FROM catalog_categories WHERE providerId = :provider AND kind = :kind ORDER BY position")
    fun observeCategories(provider: String, kind: ContentKind): Flow<List<CatalogCategoryEntity>>

    @Query(
        "SELECT * FROM catalog_items WHERE providerId = :provider AND kind = :kind AND categoryId = :category " +
            "ORDER BY name COLLATE NOCASE",
    )
    fun itemsOfCategory(provider: String, kind: ContentKind, category: String): PagingSource<Int, CatalogItemEntity>

    /** "Todos": cada contenido una sola vez aunque esté en varias categorías. */
    @Query(
        "SELECT * FROM catalog_items WHERE providerId = :provider AND kind = :kind " +
            "GROUP BY id ORDER BY name COLLATE NOCASE",
    )
    fun allItems(provider: String, kind: ContentKind): PagingSource<Int, CatalogItemEntity>

    // ---- Búsqueda: [term] ya viene normalizado (minúsculas, sin acentos y sin comodines) ----

    @Query(
        "SELECT * FROM catalog_items WHERE providerId = :provider AND kind = :kind AND searchKey LIKE '%' || :term || '%' " +
            "GROUP BY id ORDER BY (searchKey LIKE :term || '%') DESC, name COLLATE NOCASE LIMIT :limit",
    )
    fun observeSearch(provider: String, kind: ContentKind, term: String, limit: Int): Flow<List<CatalogItemEntity>>

    @Query(
        "SELECT * FROM catalog_items WHERE providerId = :provider AND kind = :kind AND searchKey LIKE '%' || :term || '%' " +
            "GROUP BY id ORDER BY (searchKey LIKE :term || '%') DESC, name COLLATE NOCASE",
    )
    fun search(provider: String, kind: ContentKind, term: String): PagingSource<Int, CatalogItemEntity>

    @Query(
        "SELECT COUNT(DISTINCT id) FROM catalog_items WHERE providerId = :provider AND kind = :kind " +
            "AND searchKey LIKE '%' || :term || '%'",
    )
    fun observeSearchCount(provider: String, kind: ContentKind, term: String): Flow<Int>

    @Query("SELECT COUNT(DISTINCT id) FROM catalog_items WHERE providerId = :provider AND kind = :kind")
    fun observeCount(provider: String, kind: ContentKind): Flow<Int>

    /** Las imágenes más recientes que llegaron; alimentan el mosaico de "Preparando tu TV". */
    @Query(
        "SELECT cover FROM catalog_items WHERE providerId = :provider AND kind = :kind AND cover != '' " +
            "ORDER BY rowid DESC LIMIT :limit",
    )
    fun observeCovers(provider: String, kind: ContentKind, limit: Int): Flow<List<String>>
}
