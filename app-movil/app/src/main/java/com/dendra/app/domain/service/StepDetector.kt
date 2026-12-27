package com.dendra.app.domain.service

import kotlin.math.sqrt

/**
 * Cuenta pasos con el acelerómetro. Android tiene un contador propio, pero pide
 * el permiso de actividad física y avisa con segundos de demora; aquí hace falta
 * saberlo al momento, para corregir la flecha mientras se camina.
 *
 * Un paso es un pico de aceleración sobre la gravedad, seguido de una bajada, a
 * un ritmo humano. Independiente de Android.
 */
class StepDetector {
    private var gravity = 0.0
    private var smooth = 0.0
    private var armed = true
    private var lastStepAt = 0L

    /** @return true si esta muestra (m/s², tiempo en ms) completa un paso. */
    fun onSample(ax: Float, ay: Float, az: Float, now: Long): Boolean {
        val magnitude = sqrt((ax * ax + ay * ay + az * az).toDouble())
        if (gravity == 0.0) gravity = magnitude
        gravity += 0.02 * (magnitude - gravity)
        smooth += 0.35 * (magnitude - gravity - smooth)
        if (smooth < LOW) armed = true
        if (!armed || smooth < HIGH || now - lastStepAt < MIN_GAP_MS) return false
        armed = false
        lastStepAt = now
        return true
    }

    private companion object {
        const val HIGH = 0.9
        const val LOW = 0.1
        const val MIN_GAP_MS = 300L
    }
}
