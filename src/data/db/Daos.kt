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
    @Query(
        "SELECT * FROM saved WHERE profileId = :profile AND providerId = :provider AND shelf = :shelf " +
            "ORDER BY CASE WHEN scheduledAt = 0 THEN 1 ELSE 0 END, scheduledAt, savedAt DESC",
    )
    fun observe(profile: String, provider: String, shelf: String): Flow<List<SavedEntity>>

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
        "SELECT * FROM progress WHERE profileId = :profile AND providerId = :provider " +
            "ORDER BY updatedAt DESC LIMIT :limit",
    )
    fun observeRecent(profile: String, provider: String, limit: Int): Flow<List<ProgressEntity>>

    @Query(
        "SELECT * FROM progress WHERE profileId = :profile AND providerId = :provider AND contentKey = :key",
    )
    suspend fun find(profile: String, provider: String, key: String): ProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: ProgressEntity)
}

@Database(
    entities = [
        ProfileEntity::class, ProviderEntity::class, SavedEntity::class, ProgressEntity::class,
        CatalogCategoryEntity::class, CatalogItemEntity::class, CatalogRunEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class DingoDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileDao
    abstract fun providers(): ProviderDao
    abstract fun saved(): SavedDao
    abstract fun progress(): ProgressDao
    abstract fun catalog(): CatalogDao
}
