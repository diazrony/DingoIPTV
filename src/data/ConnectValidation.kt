package com.dingoiptv.tv.data

/** Qué está mal en cada campo del formulario de conexión; null si el campo está bien. */
data class ConnectErrors(val server: String? = null, val user: String? = null, val password: String? = null) {
    val any: Boolean get() = server != null || user != null || password != null
}

/** Revisa el formulario campo por campo y dice con claridad qué corregir, sin esperar a probar la conexión. */
object ConnectValidation {
    /**
     * Deja la dirección lista para usar: sin espacios, y con `https://` si la persona no lo escribió
     * (en un control remoto cada letra cuesta).
     */
    fun normalizeServer(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty() || text.equals("https://", ignoreCase = true)) return ""
        return if (text.contains("://")) text else "https://$text"
    }

    fun check(rawServer: String, user: String, password: String): ConnectErrors {
        val server = normalizeServer(rawServer)
        val serverError = when {
            server.isEmpty() -> "Escribe la dirección del servidor, por ejemplo tv.miproveedor.com:8443."
            server.startsWith("http://", ignoreCase = true) -> "Debe empezar con https://. Las direcciones http:// no se admiten."
            else -> try {
                ProviderAccount.of(server, "u", "p")
                null
            } catch (e: IllegalArgumentException) {
                "La dirección del servidor no es válida. Escribe solo el servidor, sin ? ni #."
            }
        }
        return ConnectErrors(
            server = serverError,
            user = if (user.isBlank()) "Escribe el usuario que te dio tu proveedor." else null,
            password = if (password.isEmpty()) "Escribe la contraseña." else null,
        )
    }
}
