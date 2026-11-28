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

/** Ficha de una Película o Serie tal como la da el Proveedor; todo es opcional. */
data class ContentDetails(
    val plot: String = "",
    val genre: String = "",
    val year: String = "",
    val rating: Double? = null,
    val duration: String = "",
    val cast: String = "",
    val director: String = "",
    val country: String = "",
    val backdrop: String = "",
)

/** Lo que el Proveedor cuenta de un Episodio: imagen, sinopsis y duración. */
data class EpisodeExtra(val thumb: String = "", val plot: String = "", val minutes: Int = 0)

/** Una Serie completa: su ficha, sus temporadas y los datos de cada episodio. */
data class SeriesInfo(
    val details: ContentDetails,
    val seasons: java.util.TreeMap<Int, List<Content>>,
    val extras: Map<String, EpisodeExtra>,
)
