package com.dendra.app.data.ble

/**
 * Ritmo de inicio de escaneos. Android bloquea en silencio a la app que inicia más
 * de 5 en 30 segundos: abrir y cerrar la búsqueda varias veces la dejaría sorda.
 */
class ScanPace(private val max: Int = 4, private val windowMs: Long = 31_000L) {
    private val starts = ArrayDeque<Long>()

    /** Cuánto esperar antes de iniciar otro (0 = ya). Si es 0, lo cuenta como iniciado. */
    @Synchronized
    fun waitBefore(now: Long): Long {
        while (starts.isNotEmpty() && now - starts.first() >= windowMs) starts.removeFirst()
        if (starts.size >= max) return windowMs - (now - starts.first())
        starts.addLast(now)
        return 0
    }
}
