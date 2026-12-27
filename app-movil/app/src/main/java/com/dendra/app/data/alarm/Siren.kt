package com.dendra.app.data.alarm

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Sonido de la sirena, generado por la app. El tono de alarma que eligió el
 * dueño puede ser suave o empezar bajito; este está hecho para encontrar:
 *
 *  - barridos entre 1,8 y 4 kHz, donde el oído es más sensible y donde mejor
 *    rinde el parlante de un celular;
 *  - golpes de ruido de banda ancha entre barrido y barrido: un tono puro se oye
 *    lejos pero cuesta decir de dónde viene; el ruido sí se ubica.
 */
object Siren {
    const val RATE = 44_100

    /** Una vuelta completa (se repite sin corte). */
    fun loop(): ShortArray {
        val out = ArrayList<Short>(RATE * 2)
        val noise = Random(7)
        var phase = 0.0
        repeat(4) {
            // Barrido ascendente de 0,3 s, casi cuadrado: más energía al mismo volumen máximo.
            tone(0.3) { t, n ->
                phase += 2 * PI * (LOW_HZ + (HIGH_HZ - LOW_HZ) * t / 0.3) / RATE
                edge(n, (0.3 * RATE).toInt()) * tanh(3 * sin(phase)) / tanh(3.0)
            }.forEach(out::add)
            repeat(2) {
                tone(0.05) { _, n -> edge(n, (0.05 * RATE).toInt()) * (noise.nextDouble() * 2 - 1) }.forEach(out::add)
                tone(0.03) { _, _ -> 0.0 }.forEach(out::add)
            }
        }
        return out.toShortArray()
    }

    private fun tone(seconds: Double, sample: (Double, Int) -> Double): List<Short> =
        List((seconds * RATE).toInt()) { n -> (sample(n.toDouble() / RATE, n) * 0.98 * Short.MAX_VALUE).toInt().toShort() }

    /** Entrada y salida de 3 ms: evita chasquidos en los cortes. */
    private fun edge(n: Int, total: Int): Double = min(1.0, min(n, total - 1 - n) / (0.003 * RATE))

    const val LOW_HZ = 1_800.0
    const val HIGH_HZ = 4_000.0
}
