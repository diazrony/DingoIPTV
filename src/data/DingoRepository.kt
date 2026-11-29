package com.dingoiptv.tv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import com.dingoiptv.tv.data.db.DingoDatabase
import com.dingoiptv.tv.data.db.ProfileEntity
import com.dingoiptv.tv.data.db.ProgressEntity
import com.dingoiptv.tv.data.db.ProviderEntity
import com.dingoiptv.tv.data.db.SavedEntity
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

enum class Shelf(val key: String) { FAVORITES("favorites"), PLANNED("planned") }

/** Un contenido guardado en un estante. [scheduledAt] es 0 si no tiene horario. */
data class SavedItem(val content: Content, val scheduledAt: Long, val available: Boolean = true) {
    /** "Ya es hora": tenía horario y ya llegó. */
    fun isDue(now: Long): Boolean = scheduledAt in 1..now
}

/** Dónde se quedó una persona en un contenido. */
data class Progress(
    val content: Content,
    val positionMs: Long,
    val finished: Boolean,
    val updatedAt: Long,
    val available: Boolean = true,
)

/**
 * Últimos vistos: lo más reciente primero y cada Serie una sola vez, con su Episodio más reciente.
 * [rows] debe venir ordenado del más reciente al más antiguo.
 */
fun latestPerSeries(rows: List<Progress>): List<Progress> {
    val seen = mutableSetOf<String>()
    return rows.filter { row ->
        val content = row.content
        content.kind != ContentKind.EPISODE || seen.add(content.seriesId)
    }
}

/**
 * Único punto de entrada a los datos locales: Perfiles, Proveedor, estantes y progreso.
 * Todo vive en el dispositivo; la contraseña del Proveedor solo se guarda cifrada.
 */
class DingoRepository(
    private val database: DingoDatabase,
    private val vault: CredentialVault,
    private val preferences: SharedPreferences,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val activeProfileId = MutableStateFlow(preferences.getString(ACTIVE_PROFILE, null))

    // ---- Perfiles ----

    val profiles: Flow<List<ProfileEntity>> = database.profiles().observeAll()

    /** Id del Perfil activo; null hasta que existe alguno. */
    val activeProfile: StateFlow<String?> = activeProfileId

    /** Garantiza que exista al menos un Perfil y que haya uno activo. */
    suspend fun ensureProfile(): String {
        val existing = database.profiles().all()
        val current = activeProfileId.value
        if (current != null && existing.any { it.id == current }) return current
        val id = existing.firstOrNull()?.id ?: newId().also {
            database.profiles().upsert(ProfileEntity(it, DEFAULT_PROFILE_NAME, clock()))
        }
        select(id)
        return id
    }

    /** El Perfil activo, o el primero si el activo ya no existe; null si todavía no hay ninguno. */
    suspend fun existingProfile(): String? {
        val existing = database.profiles().all()
        if (existing.isEmpty()) return null
        val current = activeProfileId.value
        if (current != null && existing.any { it.id == current }) return current
        return existing.first().id.also { select(it) }
    }

    suspend fun addProfile(name: String): String {
        val id = newId()
        database.profiles().upsert(ProfileEntity(id, name.trim().take(MAX_PROFILE_NAME), clock()))
        select(id)
        return id
    }

    suspend fun renameProfile(id: String, name: String) {
        val profile = database.profiles().all().firstOrNull { it.id == id } ?: return
        database.profiles().upsert(profile.copy(name = name.trim().take(MAX_PROFILE_NAME)))
    }

    /** Quita un Perfil con sus datos. Siempre queda al menos uno. */
    suspend fun removeProfile(id: String) {
        if (database.profiles().all().size <= 1) return
        database.profiles().remove(id)
        if (activeProfileId.value == id) select(database.profiles().all().first().id)
    }

    fun select(id: String) {
        preferences.edit().putString(ACTIVE_PROFILE, id).apply()
        activeProfileId.value = id
    }

    // ---- Proveedor ----

    suspend fun provider(): ProviderAccount? {
        val saved = database.providers().current() ?: return null
        return try {
            ProviderAccount.of(saved.server, saved.user, vault.unseal(saved.sealedPassword))
        } catch (e: Exception) {
            null
        }
    }

    suspend fun saveProvider(account: ProviderAccount) {
        database.providers().replace(
            ProviderEntity(account.id, account.server, account.user, vault.seal(account.password)),
        )
    }

    /** Cierra la sesión: olvida al Proveedor (y su contraseña). Perfiles, favoritos e historial se conservan. */
    suspend fun signOut() {
        database.providers().clear()
    }

    // ---- Estantes (Favoritos, Para ver) ----

    fun saved(shelf: Shelf): Flow<List<SavedItem>> = scoped { profile, provider ->
        database.saved().observe(profile, provider, shelf.key).map { rows ->
            rows.map { SavedItem(it.saved.content, it.saved.scheduledAt, it.available) }
        }
    }

    suspend fun isSaved(shelf: Shelf, content: Content): Boolean {
        val (profile, provider) = scope() ?: return false
        return database.saved().find(profile, provider, shelf.key, content.key) != null
    }

    suspend fun save(shelf: Shelf, content: Content, scheduledAt: Long = 0) {
        val (profile, provider) = scope() ?: return
        database.saved().put(
            SavedEntity(profile, provider, shelf.key, content.key, content, scheduledAt, clock()),
        )
    }

    suspend fun unsave(shelf: Shelf, content: Content) {
        val (profile, provider) = scope() ?: return
        database.saved().remove(profile, provider, shelf.key, content.key)
    }

    /** Agrega o quita según estuviera; devuelve si quedó guardado. */
    suspend fun toggleSaved(shelf: Shelf, content: Content, scheduledAt: Long = 0): Boolean {
        if (isSaved(shelf, content)) {
            unsave(shelf, content)
            return false
        }
        save(shelf, content, scheduledAt)
        return true
    }

    // ---- Progreso y Últimos vistos ----

    fun recent(limit: Int = RECENT_LIMIT): Flow<List<Progress>> = scoped { profile, provider ->
        // Se piden de más: varios episodios de una misma Serie se colapsan en uno solo.
        database.progress().observeRecent(profile, provider, limit * RECENT_OVERFETCH).map { rows ->
            latestPerSeries(rows.map { Progress(it.progress.content, it.progress.positionMs, it.progress.finished, it.progress.updatedAt, it.available) })
                .take(limit)
        }
    }

    suspend fun progressOf(content: Content): Progress? {
        val (profile, provider) = scope() ?: return null
        return database.progress().find(profile, provider, content.key)?.let(::toProgress)
    }

    /**
     * Guarda dónde va la persona. Los canales en vivo no tienen posición, pero sí cuentan como visto.
     * Al terminar, la posición vuelve a cero para poder verlo de nuevo desde el inicio.
     */
    suspend fun saveProgress(content: Content, positionMs: Long, finished: Boolean) {
        val (profile, provider) = scope() ?: return
        val stored = if (finished || content.kind == ContentKind.LIVE) 0L else positionMs.coerceAtLeast(0)
        database.progress().put(
            ProgressEntity(profile, provider, content.key, content, stored, finished, clock()),
        )
    }

    /** Avance de cada episodio visto de una Serie. */
    fun episodeProgress(seriesId: String): Flow<List<Progress>> = scoped { profile, provider ->
        database.progress().observeSeries(profile, provider, seriesId).map { rows -> rows.map(::toProgress) }
    }

    private fun toProgress(row: ProgressEntity) =
        Progress(row.content, row.positionMs, row.finished, row.updatedAt)

    // ---- Alcance: Perfil activo + Proveedor actual ----

    private suspend fun scope(): Pair<String, String>? {
        val profile = activeProfileId.value ?: return null
        val provider = database.providers().current()?.id ?: return null
        return profile to provider
    }

    private fun <T> scoped(block: (String, String) -> Flow<List<T>>): Flow<List<T>> =
        activeProfileId.flatMapLatest { profile ->
            if (profile == null) flowOf(emptyList()) else providerIdFlow(profile, block)
        }

    private fun <T> providerIdFlow(profile: String, block: (String, String) -> Flow<List<T>>): Flow<List<T>> =
        providerChanges.flatMapLatest { provider ->
            if (provider == null) flowOf(emptyList()) else block(profile, provider)
        }

    private val providerChanges: Flow<String?> = database.providers().observeCurrentId()

    companion object {
        private const val ACTIVE_PROFILE = "activeProfile"
        const val DEFAULT_PROFILE_NAME = "Principal"
        const val MAX_PROFILE_NAME = 30
        const val RECENT_LIMIT = 20
        private const val RECENT_OVERFETCH = 4

        fun create(context: Context): DingoRepository {
            val app = context.applicationContext
            val database = Room.databaseBuilder(app, DingoDatabase::class.java, "dingo.db").build()
            return DingoRepository(database, KeystoreVault(), app.getSharedPreferences("dingo", Context.MODE_PRIVATE))
        }
    }
}
