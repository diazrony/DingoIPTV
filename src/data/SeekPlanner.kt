package com.dingoiptv.tv.data

/**
 * Cómo se salta en el reproductor, al estilo de las apps de streaming grandes: cada toque de ← o →
 * salta 10 s, y mantener la tecla acelera poco a poco (10 s, luego 30 s, luego 60 s). Los saltos se
 * suman y se aplican de una vez cuando la persona deja de pulsar, para que no haya una carga por
 * cada salto ni el video se desborde.
 */
class SeekPlanner {
    /** Salto acumulado que aún no se aplica; negativo es retroceder. */
    var pendingMs: Long = 0
        private set
    private var heldSince = 0L
    private var lastStepAt = 0L

    /**
     * Registra una pulsación. [direction] es -1 (atrás) o 1 (adelante); [isRepeat] es true cuando la
     * tecla se mantiene pulsada. Devuelve true si sumó un salto.
     */
    fun press(direction: Int, isRepeat: Boolean, nowMs: Long): Boolean {
        if (!isRepeat) {
            heldSince = nowMs
            lastStepAt = nowMs
            pendingMs += direction * STEP_MS
            return true
        }
        // Mantener pulsado repite la tecla decenas de veces por segundo: se limita el ritmo.
        if (nowMs - lastStepAt < REPEAT_GAP_MS) return false
        lastStepAt = nowMs
        pendingMs += direction * stepFor(nowMs - heldSince)
        return true
    }

    /** Posición a la que hay que ir con lo acumulado, o null si no hay nada pendiente. */
    fun commit(positionMs: Long, durationMs: Long): Long? {
        if (pendingMs == 0L) return null
        val target = preview(positionMs, durationMs)
        pendingMs = 0
        return target
    }

    /** Posición a la que se llegaría ahora, para mostrarla en la barra mientras se pulsa. */
    fun preview(positionMs: Long, durationMs: Long): Long = target(positionMs, pendingMs, durationMs)

    fun cancel() {
        pendingMs = 0
    }

    companion object {
        const val STEP_MS = 10_000L
        const val REPEAT_GAP_MS = 350L
        const val COMMIT_DELAY_MS = 600L

        /** Tamaño del salto según cuánto lleva pulsada la tecla. */
        fun stepFor(heldMs: Long): Long = when {
            heldMs < 1_500 -> 10_000
            heldMs < 4_000 -> 30_000
            else -> 60_000
        }

        /** Destino dentro del video: nunca antes del inicio ni pasado el final. */
        fun target(positionMs: Long, deltaMs: Long, durationMs: Long): Long {
            val last = if (durationMs > 0) (durationMs - 1_000).coerceAtLeast(0) else Long.MAX_VALUE
            return (positionMs + deltaMs).coerceIn(0, last)
        }
    }
}

/** Qué hace «Atrás» en el reproductor: primero oculta los controles y, si ya están ocultos, sale. */
enum class BackAction { HIDE_CONTROLS, EXIT }

fun backAction(controlsVisible: Boolean, seeking: Boolean): BackAction =
    if (controlsVisible || seeking) BackAction.HIDE_CONTROLS else BackAction.EXIT
