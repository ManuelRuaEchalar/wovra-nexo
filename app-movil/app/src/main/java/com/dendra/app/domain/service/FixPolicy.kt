package com.dendra.app.domain.service

import com.dendra.app.domain.model.GeoPoint

/**
 * Con qué lectura de ubicación quedarse. La primera que entrega el sistema suele
 * ser la peor (antena o WiFi, cientos de metros); el GPS la mejora en segundos.
 */
object FixPolicy {
    /** La mejor de dos lecturas de una misma tanda: la más precisa; a igual precisión, la nueva. */
    fun better(current: GeoPoint?, next: GeoPoint): GeoPoint =
        if (current == null || next.accuracyMeters <= current.accuracyMeters) next else current

    /** ¿Ya sirve, o vale la pena esperar una mejor? */
    fun enough(point: GeoPoint, inAlert: Boolean, waitedMs: Long): Boolean =
        point.accuracyMeters <= (if (inAlert) 15f else 40f) || waitedMs >= (if (inAlert) 10_000L else 5_000L)

    /** Un punto repetido o más viejo que el último no entra en la ruta. */
    fun isNew(point: GeoPoint, last: GeoPoint?, now: Long): Boolean =
        last == null || point.capturedAt > last.capturedAt ||
            last.capturedAt > now   // el reloj del equipo se atrasó
}
