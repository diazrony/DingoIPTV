package com.dingoiptv.tv.data

/** Reglas de los nombres de Perfil, iguales al crear y al renombrar. */
object ProfileNames {
    const val MAX = DingoRepository.MAX_PROFILE_NAME

    private val SPACES = Regex("\\s+")

    /** Sin espacios de más y con el largo permitido. */
    fun clean(raw: String): String = raw.trim().replace(SPACES, " ").take(MAX)

    /**
     * Qué corregir en el nombre, o null si está bien. [others] son los nombres de los demás Perfiles
     * (no incluyas el que se está renombrando).
     */
    fun check(raw: String, others: List<String>): String? {
        val name = clean(raw)
        return when {
            name.isEmpty() -> "Escribe un nombre para el perfil."
            others.any { it.equals(name, ignoreCase = true) } -> "Ya hay un perfil con ese nombre. Elige otro."
            else -> null
        }
    }

    /** Letra del avatar. */
    fun initial(name: String): String = clean(name).firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    /** Índice estable de color (0 hasta [count]-1) para el avatar de ese nombre. */
    fun colorIndex(name: String, count: Int): Int = (clean(name).lowercase().sumOf { it.code } % count)
}
