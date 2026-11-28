package com.dingoiptv.tv.data

/** Tipos de **Contenido** que ofrece un Proveedor. [wire] es el nombre que usa la API Xtream en la URL. */
enum class ContentKind(val wire: String) {
    LIVE("live"), MOVIE("movie"), SERIES("series"), EPISODE("episode");

    /** Carpeta de la URL de reproducción: los episodios viven bajo `series`. */
    val streamPath: String get() = if (this == EPISODE) "series" else wire
}

/** Cualquier cosa del Proveedor que se puede ver: Canal, Película, Serie o Episodio. */
data class Content(
    val kind: ContentKind,
    val id: String,
    val title: String,
    val extension: String = "",
    val seriesId: String = "",
    val seriesTitle: String = "",
    val episode: Int = 0,
    val cover: String = "",
    val plot: String = "",
) {
    /** Identidad estable dentro de un Proveedor (un id puede repetirse entre tipos). */
    val key: String get() = "${kind.wire}:$id"
}

/** Un **Programa** de la **Guía** de un Canal. */
data class Program(val title: String, val startMillis: Long, val endMillis: Long, val description: String = "")

data class Category(val id: String, val name: String)
