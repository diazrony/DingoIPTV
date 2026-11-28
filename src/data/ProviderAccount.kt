package com.dingoiptv.tv.data

import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest

/** Los errores que ve la persona; el mensaje ya está en español y listo para mostrar. */
class ProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Datos de acceso a un **Proveedor** (servidor, usuario y contraseña). Solo se admite HTTPS
 * y la dirección no puede traer credenciales, consulta ni fragmento.
 */
class ProviderAccount private constructor(val server: String, val user: String, val password: String) {

    /** Identifica al Proveedor sin exponer la contraseña; separa los datos de cada cuenta. */
    val id: String = MessageDigest.getInstance("SHA-256")
        .digest("$server\n$user".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    fun apiUrl(action: String = "", field: String = "", value: String = ""): String = buildString {
        append(server).append("/player_api.php?username=").append(encode(user))
        append("&password=").append(encode(password))
        if (action.isNotEmpty()) append("&action=").append(encode(action))
        if (value.isNotEmpty()) append('&').append(encode(field)).append('=').append(encode(value))
    }

    /** URL de reproducción de películas, series y episodios. */
    fun streamUrl(content: Content): String {
        val extension = when {
            content.kind == ContentKind.LIVE -> "m3u8"
            content.extension.matches(EXTENSION) -> content.extension
            else -> "mp4"
        }
        return "$server/${content.kind.streamPath}/${segment(user)}/${segment(password)}/${segment(content.id)}.$extension"
    }

    fun liveUrl(content: Content, format: String = ""): String =
        "$server/live/${segment(user)}/${segment(password)}/${segment(content.id)}" +
            if (format.isEmpty()) "" else ".$format"

    companion object {
        private val EXTENSION = Regex("[A-Za-z0-9]{1,8}")

        /** Lanza [IllegalArgumentException] si los datos no sirven; la interfaz muestra un aviso genérico. */
        fun of(server: String, user: String, password: String): ProviderAccount {
            val uri = try {
                URI(server)
            } catch (e: Exception) {
                throw IllegalArgumentException(e)
            }
            require(
                uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
                    uri.rawQuery == null && uri.rawFragment == null && user.isNotEmpty() && password.isNotEmpty(),
            )
            return ProviderAccount(server.trimEnd('/'), user, password)
        }

        private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")
        private fun segment(text: String) = encode(text).replace("+", "%20")
    }
}
