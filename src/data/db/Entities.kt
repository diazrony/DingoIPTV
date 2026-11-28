package com.dingoiptv.tv.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.dingoiptv.tv.data.Content

/** Una persona del hogar. Sus Favoritos, Para ver y Últimos vistos son solo suyos. */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
)

/** El Proveedor activo. La contraseña se guarda siempre cifrada. */
@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey val id: String,
    val server: String,
    val user: String,
    val sealedPassword: String,
)

/** Contenido guardado en un estante ("favorites" o "planned"); [scheduledAt] es 0 si no tiene horario. */
@Entity(tableName = "saved", primaryKeys = ["profileId", "providerId", "shelf", "contentKey"])
data class SavedEntity(
    val profileId: String,
    val providerId: String,
    val shelf: String,
    val contentKey: String,
    @Embedded(prefix = "c_") val content: Content,
    val scheduledAt: Long,
    val savedAt: Long,
)

/** Dónde se quedó una persona en un contenido; alimenta "Continuar" y "Últimos vistos". */
@Entity(tableName = "progress", primaryKeys = ["profileId", "providerId", "contentKey"])
data class ProgressEntity(
    val profileId: String,
    val providerId: String,
    val contentKey: String,
    @Embedded(prefix = "c_") val content: Content,
    val positionMs: Long,
    val finished: Boolean,
    val updatedAt: Long,
)

/** Un guardado con su disponibilidad: si ya no está en el Catálogo se marca, nunca se borra solo. */
data class SavedRow(@Embedded val saved: SavedEntity, val available: Boolean)

data class ProgressRow(@Embedded val progress: ProgressEntity, val available: Boolean)
