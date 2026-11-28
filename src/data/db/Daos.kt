package com.dingoiptv.tv.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY createdAt")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY createdAt")
    suspend fun all(): List<ProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM saved WHERE profileId = :id")
    suspend fun deleteSaved(id: String)

    @Query("DELETE FROM progress WHERE profileId = :id")
    suspend fun deleteProgress(id: String)

    /** Quitar un Perfil borra también sus datos; no quedan restos de otra persona. */
    @Transaction
    suspend fun remove(id: String) {
        deleteSaved(id)
        deleteProgress(id)
        delete(id)
    }
}

@Dao
interface ProviderDao {
    @Query("SELECT * FROM providers LIMIT 1")
    suspend fun current(): ProviderEntity?

    @Query("SELECT id FROM providers LIMIT 1")
    fun observeCurrentId(): Flow<String?>

    @Query("DELETE FROM providers")
    suspend fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(provider: ProviderEntity)

    /** La app usa un solo Proveedor a la vez: guardar uno reemplaza al anterior. */
    @Transaction
    suspend fun replace(provider: ProviderEntity) {
        clear()
        insert(provider)
    }
}

@Dao
interface SavedDao {
    /** Con horario primero (el más próximo), después los que no lo tienen, por orden de guardado. */
    /**
     * Con horario primero (el más próximo), después los que no lo tienen, por orden de guardado.
     * "available" es falso solo si la descarga del Catálogo terminó y el contenido ya no aparece.
     */
    @Query(
        "SELECT s.*, (EXISTS(SELECT 1 FROM catalog_items c WHERE c.providerId = s.providerId " +
            "AND c.kind = CASE WHEN s.c_kind = 'EPISODE' THEN 'SERIES' ELSE s.c_kind END " +
            "AND c.id = CASE WHEN s.c_kind = 'EPISODE' THEN s.c_seriesId ELSE s.c_id END) " +
            "OR NOT EXISTS(SELECT 1 FROM catalog_runs r WHERE r.providerId = s.providerId AND r.completedAt > 0)) AS available " +
            "FROM saved s WHERE s.profileId = :profile AND s.providerId = :provider AND s.shelf = :shelf " +
            "ORDER BY CASE WHEN s.scheduledAt = 0 THEN 1 ELSE 0 END, s.scheduledAt, s.savedAt DESC",
    )
    fun observe(profile: String, provider: String, shelf: String): Flow<List<SavedRow>>

    @Query(
        "SELECT * FROM saved WHERE profileId = :profile AND providerId = :provider " +
            "AND shelf = :shelf AND contentKey = :key",
    )
    suspend fun find(profile: String, provider: String, shelf: String, key: String): SavedEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: SavedEntity)

    @Query(
        "DELETE FROM saved WHERE profileId = :profile AND providerId = :provider " +
            "AND shelf = :shelf AND contentKey = :key",
    )
    suspend fun remove(profile: String, provider: String, shelf: String, key: String)
}

@Dao
interface ProgressDao {
    @Query(
        "SELECT p.*, (EXISTS(SELECT 1 FROM catalog_items c WHERE c.providerId = p.providerId " +
            "AND c.kind = CASE WHEN p.c_kind = 'EPISODE' THEN 'SERIES' ELSE p.c_kind END " +
            "AND c.id = CASE WHEN p.c_kind = 'EPISODE' THEN p.c_seriesId ELSE p.c_id END) " +
            "OR NOT EXISTS(SELECT 1 FROM catalog_runs r WHERE r.providerId = p.providerId AND r.completedAt > 0)) AS available " +
            "FROM progress p WHERE p.profileId = :profile AND p.providerId = :provider " +
            "ORDER BY p.updatedAt DESC LIMIT :limit",
    )
    fun observeRecent(profile: String, provider: String, limit: Int): Flow<List<ProgressRow>>

    @Query(
        "SELECT * FROM progress WHERE profileId = :profile AND providerId = :provider AND contentKey = :key",
    )
    suspend fun find(profile: String, provider: String, key: String): ProgressEntity?

    /** Lo que la persona lleva visto de una Serie, episodio por episodio. */
    @Query(
        "SELECT * FROM progress WHERE profileId = :profile AND providerId = :provider " +
            "AND c_kind = 'EPISODE' AND c_seriesId = :seriesId",
    )
    fun observeSeries(profile: String, provider: String, seriesId: String): Flow<List<ProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: ProgressEntity)
}

@Database(
    entities = [
        ProfileEntity::class, ProviderEntity::class, SavedEntity::class, ProgressEntity::class,
        CatalogCategoryEntity::class, CatalogItemEntity::class, CatalogRunEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class DingoDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileDao
    abstract fun providers(): ProviderDao
    abstract fun saved(): SavedDao
    abstract fun progress(): ProgressDao
    abstract fun catalog(): CatalogDao
}

/**
 * v1 → v2: el Catálogo gana la columna de búsqueda. El Catálogo se puede volver a bajar, así que se
 * vacía para que se descargue de nuevo con ella; Perfiles, Favoritos, Para ver y Últimos vistos no se tocan.
 */
val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("DELETE FROM catalog_items")
        db.execSQL("DELETE FROM catalog_categories")
        db.execSQL("DELETE FROM catalog_runs")
        db.execSQL("ALTER TABLE catalog_items ADD COLUMN searchKey TEXT NOT NULL DEFAULT ''")
    }
}
