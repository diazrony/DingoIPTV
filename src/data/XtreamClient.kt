package com.dingoiptv.tv.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.TreeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Respuesta HTTP mínima; permite probar el cliente sin red. */
class HttpReply(val status: Int, val body: String = "", val location: String? = null)

interface HttpTransport {
    /** Hace un GET sin seguir redirecciones. Lanza [ProviderException] si la respuesta pasa de [maxChars]. */
    fun get(url: String, connectMs: Int, readMs: Int, maxChars: Int, readBody: Boolean): HttpReply
}

class UrlConnectionTransport : HttpTransport {
    override fun get(url: String, connectMs: Int, readMs: Int, maxChars: Int, readBody: Boolean): HttpReply {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = connectMs
        connection.readTimeout = readMs
        try {
            val status = connection.responseCode
            val location = connection.getHeaderField("Location")
            if (!readBody || status != 200) return HttpReply(status, "", location)
            val text = StringBuilder()
            connection.inputStream.reader(Charsets.UTF_8).use { input ->
                val buffer = CharArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    if (text.length + read > maxChars) {
                        throw ProviderException("El catálogo es demasiado grande. Elige una categoría.")
                    }
                    text.appendRange(buffer, 0, read)
                }
            }
            return HttpReply(status, text.toString(), location)
        } finally {
            connection.disconnect()
        }
    }
}

/** Cliente de la API tipo Xtream (`player_api.php`) de un [ProviderAccount]. */
class XtreamClient(
    val account: ProviderAccount,
    private val transport: HttpTransport = UrlConnectionTransport(),
) {
    /** Prueba la conexión y que la cuenta esté activa. */
    suspend fun verify() {
        val info = JSONObject(request()).optJSONObject("user_info")
        val active = info != null && info.optInt("auth") == 1 &&
            "active".equals(info.optString("status", "Active"), ignoreCase = true)
        if (!active) throw ProviderException(REVIEW_ACCOUNT)
    }

    suspend fun categories(kind: ContentKind): List<Category> =
        JSONArray(request("get_${action(kind)}_categories")).objects().mapNotNull {
            val id = it.optString("category_id")
            if (id.isEmpty()) null else Category(id, it.optString("category_name"))
        }

    /** Contenido de una categoría; con [categoryId] vacío trae todo el catálogo. */
    suspend fun contents(kind: ContentKind, categoryId: String = ""): List<Content> {
        val action = if (kind == ContentKind.SERIES) "get_series" else "get_${action(kind)}_streams"
        return JSONArray(request(action, "category_id", categoryId)).objects().mapNotNull { entry ->
            val id = entry.optString(if (kind == ContentKind.SERIES) "series_id" else "stream_id")
            if (!id.matches(DIGITS)) return@mapNotNull null
            Content(
                kind = kind,
                id = id,
                title = entry.optString("name", "Sin título"),
                extension = entry.optString("container_extension"),
                episode = entry.optInt("num"),
                cover = entry.optString(if (kind == ContentKind.SERIES) "cover" else "stream_icon"),
                plot = entry.optString("plot"),
            )
        }
    }

    /** Temporadas ordenadas, con sus episodios ordenados. */
    suspend fun episodes(series: Content): TreeMap<Int, List<Content>> = seriesInfo(series).seasons

    /** Ficha, temporadas y datos de cada episodio de una Serie, en una sola petición. */
    suspend fun seriesInfo(series: Content): SeriesInfo {
        val json = JSONObject(request("get_series_info", "series_id", series.id))
        return SeriesInfo(
            details = parseDetails(json.optJSONObject("info")),
            seasons = parseEpisodes(json.opt("episodes"), series),
            extras = parseEpisodeExtras(json.opt("episodes")),
        )
    }

    /** Ficha de una Película: sinopsis, género, año, nota, duración, reparto y fondo. */
    suspend fun movieDetails(movie: Content): ContentDetails =
        parseDetails(JSONObject(request("get_vod_info", "vod_id", movie.id)).optJSONObject("info"))

    /**
     * Resuelve la dirección real de un Canal. Acepta redirecciones solo a HTTPS o al puerto de video
     * del Proveedor; cualquier otra se rechaza.
     */
    suspend fun resolveLive(content: Content, format: String = ""): String = withContext(Dispatchers.IO) {
        val origin = account.liveUrl(content, format)
        val reply = transport.get(origin, 5000, 5000, 0, readBody = false)
        if (reply.status in 200..299) return@withContext origin
        val location = reply.location
        if (reply.status !in 300..399 || location == null) {
            throw ProviderException("El servidor de video respondió con HTTP ${reply.status}.")
        }
        val target = URI(origin).resolve(location)
        val https = "https".equals(target.scheme, ignoreCase = true)
        val providerVideo = "http".equals(target.scheme, ignoreCase = true) && target.port == PROVIDER_VIDEO_PORT
        if ((!https && !providerVideo) || target.host == null || target.userInfo != null) {
            throw ProviderException("El proveedor devolvió una dirección de video incompatible.")
        }
        target.toString()
    }

    private suspend fun request(action: String = "", field: String = "", value: String = ""): String =
        withContext(Dispatchers.IO) {
            val reply = try {
                transport.get(account.apiUrl(action, field, value), 10_000, 20_000, MAX_CHARS, readBody = true)
            } catch (e: ProviderException) {
                throw e
            } catch (e: IOException) {
                throw ProviderException(GENERIC_FAILURE, e)
            }
            when (reply.status) {
                200 -> reply.body
                401, 403 -> throw ProviderException("El proveedor rechazó el acceso (${reply.status}).")
                else -> throw ProviderException("El servidor respondió con HTTP ${reply.status}.")
            }
        }

    companion object {
        const val REVIEW_ACCOUNT = "Revisa los datos y el estado de tu cuenta con el proveedor."
        const val GENERIC_FAILURE = "No se pudo cargar. Revisa la conexión o consulta al proveedor."
        private const val MAX_CHARS = 25_000_000
        private const val PROVIDER_VIDEO_PORT = 25461
        private val DIGITS = Regex("[0-9]+")

        private fun action(kind: ContentKind) = when (kind) {
            ContentKind.LIVE -> "live"
            ContentKind.MOVIE -> "vod"
            else -> "series"
        }

        private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

        private val YEAR = Regex("(19|20)[0-9]{2}")
        private val CLOCK = Regex("([0-9]{1,2}):([0-9]{2})(:[0-9]{2})?")

        private fun JSONObject.text(vararg names: String): String =
            names.firstNotNullOfOrNull { name -> optString(name).trim().takeIf { it.isNotEmpty() && it != "null" } }.orEmpty()

        /** "02:15:00" o "135" → minutos; 0 si no se entiende. */
        fun minutesOf(raw: String): Int =
            CLOCK.matchEntire(raw.trim())?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
                ?: raw.trim().toIntOrNull() ?: 0

        /** Minutos → "2 h 15 min" o "45 min"; vacío si no hay dato. */
        fun formatDuration(raw: String): String {
            val minutes = minutesOf(raw)
            return when {
                minutes <= 0 -> ""
                minutes < 60 -> "$minutes min"
                minutes % 60 == 0 -> "${minutes / 60} h"
                else -> "${minutes / 60} h ${minutes % 60} min"
            }
        }

        fun parseDetails(info: JSONObject?): ContentDetails {
            if (info == null) return ContentDetails()
            val backdrop = info.optJSONArray("backdrop_path")?.optString(0).orEmpty()
                .ifEmpty { info.optString("backdrop_path") }.takeIf { it.startsWith("http") }.orEmpty()
            val rating = info.text("rating").toDoubleOrNull()?.takeIf { it > 0 }
            return ContentDetails(
                plot = info.text("plot", "description"),
                genre = info.text("genre"),
                year = YEAR.find(info.text("releasedate", "releaseDate", "release_date", "year"))?.value.orEmpty(),
                rating = rating,
                duration = formatDuration(info.text("duration", "episode_run_time")),
                cast = info.text("cast", "actors"),
                director = info.text("director"),
                country = info.text("country"),
                backdrop = backdrop,
            )
        }

        /** Imagen, sinopsis y duración de cada episodio, por id de episodio. */
        fun parseEpisodeExtras(raw: Any?): Map<String, EpisodeExtra> {
            val result = HashMap<String, EpisodeExtra>()
            fun add(list: JSONArray?) {
                if (list == null) return
                for (i in 0 until list.length()) {
                    val value = list.optJSONObject(i) ?: continue
                    val id = value.optString("id")
                    if (!id.matches(DIGITS)) continue
                    val info = value.optJSONObject("info")
                    val seconds = info?.optInt("duration_secs") ?: 0
                    val minutes = if (seconds > 0) (seconds + 30) / 60 else minutesOf(info?.text("duration").orEmpty())
                    result[id] = EpisodeExtra(
                        thumb = info?.text("movie_image").orEmpty().takeIf { it.startsWith("http") }.orEmpty(),
                        plot = info?.text("plot").orEmpty(),
                        minutes = minutes,
                    )
                }
            }
            when (raw) {
                is JSONObject -> raw.keys().forEach { add(raw.optJSONArray(it)) }
                is JSONArray -> for (i in 0 until raw.length()) {
                    when (val entry = raw.opt(i)) {
                        is JSONArray -> add(entry)
                        is JSONObject -> add(JSONArray().put(entry))
                    }
                }
            }
            return result
        }

        /** El Proveedor entrega los episodios como objeto por temporada o como lista; se aceptan ambos. */
        fun parseEpisodes(raw: Any?, series: Content): TreeMap<Int, List<Content>> {
            val groups = TreeMap<Int, MutableList<Content>>()
            fun add(list: JSONArray?, season: Int) {
                if (list == null) return
                for (i in 0 until list.length()) {
                    val value = list.optJSONObject(i) ?: continue
                    val id = value.optString("id")
                    if (!id.matches(DIGITS)) continue
                    val number = value.optInt("episode_num", i + 1)
                    groups.getOrPut(season) { mutableListOf() }.add(
                        Content(
                            kind = ContentKind.EPISODE,
                            id = id,
                            title = "${series.title} · T$season E$number · ${value.optString("title", "Episodio")}",
                            extension = value.optString("container_extension"),
                            seriesId = series.id,
                            seriesTitle = series.title,
                            episode = number,
                            cover = series.cover,
                        ),
                    )
                }
            }
            when (raw) {
                is JSONObject -> raw.keys().forEach { add(raw.optJSONArray(it), it.toIntOrNull() ?: 1) }
                is JSONArray -> for (i in 0 until raw.length()) {
                    when (val entry = raw.opt(i)) {
                        is JSONArray -> add(entry, entry.optJSONObject(0)?.optInt("season", i + 1) ?: (i + 1))
                        is JSONObject -> add(JSONArray().put(entry), entry.optInt("season", 1))
                    }
                }
            }
            return TreeMap<Int, List<Content>>().also { result ->
                groups.forEach { (season, list) -> result[season] = list.sortedBy { it.episode } }
            }
        }
    }
}
