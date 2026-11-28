package com.dingoiptv.tv.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import com.dingoiptv.tv.data.ContentKind

/** Categoría del Catálogo. [syncedGeneration] indica en qué descarga se actualizó por última vez. */
@Entity(tableName = "catalog_categories", primaryKeys = ["providerId", "kind", "id"])
data class CatalogCategoryEntity(
    val providerId: String,
    val kind: ContentKind,
    val id: String,
    val name: String,
    val position: Int,
    val syncedGeneration: Int,
)

/** Un Canal, Película o Serie del Catálogo, dentro de la categoría de la que se descargó. */
@Entity(
    tableName = "catalog_items",
    primaryKeys = ["providerId", "kind", "categoryId", "id"],
    indices = [Index(value = ["providerId", "kind", "name"]), Index(value = ["providerId", "kind", "id"])],
)
data class CatalogItemEntity(
    val providerId: String,
    val kind: ContentKind,
    val categoryId: String,
    val id: String,
    val name: String,
    val cover: String,
    val extension: String,
    val plot: String,
    val num: Int,
    /** Nombre en minúsculas y sin acentos: así "pelicula" encuentra "Película". */
    @ColumnInfo(defaultValue = "''") val searchKey: String = "",
)

/**
 * Estado de la descarga del Catálogo de un Proveedor. [completedAt] es 0 mientras la descarga
 * sigue incompleta; así, si la app se cierra a medias, la siguiente apertura la continúa.
 */
@Entity(tableName = "catalog_runs")
data class CatalogRunEntity(
    @androidx.room.PrimaryKey val providerId: String,
    val generation: Int,
    val startedAt: Long,
    val completedAt: Long,
)
