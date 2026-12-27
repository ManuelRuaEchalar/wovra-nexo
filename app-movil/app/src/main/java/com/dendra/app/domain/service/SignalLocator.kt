package com.dendra.app.domain.service

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * ¿Dónde está el equipo buscado, respecto de quien busca? Un filtro de
 * partículas que junta tres datos débiles que por separado no alcanzan:
 *
 *  - la fuerza de la señal: da una distancia aproximada, sin dirección;
 *  - los pasos y el rumbo de quien camina: si al avanzar 5 m al norte la señal
 *    sube, el equipo está hacia el norte;
 *  - el cuerpo de quien busca: tapa parte de la señal cuando le da la espalda.
 *
 * Cada partícula es una hipótesis: una posición del equipo (metros al este y al
 * norte de quien busca), cuánto se oiría a 1 m y qué tan rápido cae la señal en
 * ese lugar. Las hipótesis que explican mal lo medido se descartan. Así no hace
 * falta girar en cada parada: la flecha también se afina caminando.
 *
 * Independiente de Android; el azar se inyecta para poder probarlo.
 */
class SignalLocator(private val random: Random = Random.Default, private val count: Int = 800) {

    /**
     * @param bearing rumbo hacia el equipo (0 = norte), o null si aún no hay certeza.
     * @param spreadDeg margen del rumbo, en grados hacia cada lado.
     * @param meters distancia más probable (mediana de las hipótesis).
     */
    class Fix(val bearing: Float?, val spreadDeg: Float, val meters: Double)

    private val x = DoubleArray(count)
    private val y = DoubleArray(count)
    private val atOneMeter = DoubleArray(count)
    private val decay = DoubleArray(count)
    private val body = DoubleArray(count)
    private val weight = DoubleArray(count)
    private var started = false

    private val bucket = ArrayList<Int>()
    private var bucketAt = 0L
    private var last: Fix? = null

    /** Sectores de 30° hacia los que ya se miró (un bit cada uno) y pasos dados en esta búsqueda. */
    private var looked = 0
    private var steps = 0

    fun reset() {
        started = false
        bucket.clear()
        last = null
        looked = 0
        steps = 0
    }

    /** Quien busca dio un paso hacia [headingDeg]: el equipo queda, relativo a él, ese tanto más atrás. */
    fun onStep(headingDeg: Float) {
        if (!started) return
        steps++
        val heading = Math.toRadians(headingDeg.toDouble())
        for (i in 0 until count) {
            val length = STEP_M * (1 + 0.18 * gauss())
            val angle = heading + 0.17 * gauss()
            x[i] -= length * sin(angle)
            y[i] -= length * cos(angle)
        }
    }

    /**
     * @param headingDeg hacia dónde mira quien busca, o null sin brújula.
     * @param rssiAtOneMeter señal esperada a 1 m, si el aviso dice con qué potencia salió.
     * @return la estimación al día, o null si todavía no hay ninguna.
     */
    fun onSignal(rssiDbm: Int, headingDeg: Float?, rssiAtOneMeter: Int, now: Long): Fix? {
        if (headingDeg != null) looked = looked or (1 shl (((headingDeg % 360 + 360) % 360) / 30).toInt().coerceAtMost(11))
        if (bucket.isEmpty()) bucketAt = now
        bucket.add(rssiDbm)
        if (now - bucketAt < BUCKET_MS) return last
        // Los avisos llegan por tres canales de radio y los rebotes hunden algunos:
        // de cada tanda vale la lectura alta, no el promedio.
        val sorted = bucket.sorted()
        val rssi = sorted[((sorted.size - 1) * 0.7).toInt()].toDouble()
        bucket.clear()
        if (!started) start(rssi, rssiAtOneMeter)
        weigh(rssi, headingDeg)
        last = estimate()
        if (effective() < count * 0.55) resample(rssi, rssiAtOneMeter)
        return last
    }

    private fun start(rssi: Double, rssiAtOneMeter: Int) {
        for (i in 0 until count) {
            place(i, rssi, rssiAtOneMeter)
            weight[i] = 1.0 / count
        }
        started = true
    }

    /** Hipótesis nueva, compatible con la señal actual y en cualquier dirección. */
    private fun place(i: Int, rssi: Double, rssiAtOneMeter: Int) {
        atOneMeter[i] = rssiAtOneMeter + 5 * gauss()
        decay[i] = 2.0 + 1.2 * random.nextDouble()
        // A veces el cuerpo casi no tapa (bolsillo, manga, rebotes): también es una hipótesis.
        body[i] = 9 * random.nextDouble()
        val angle = 2 * PI * random.nextDouble()
        val distance = 10.0.pow((atOneMeter[i] - rssi + 4 * gauss() - body[i] / 2) / (10 * decay[i]))
            .coerceIn(0.3, MAX_M)
        x[i] = distance * sin(angle)
        y[i] = distance * cos(angle)
    }

    private fun weigh(rssi: Double, headingDeg: Float?) {
        val heading = headingDeg?.let { Math.toRadians(it.toDouble()) }
        var total = 0.0
        for (i in 0 until count) {
            // El equipo también puede moverse un poco.
            x[i] += 0.06 * gauss()
            y[i] += 0.06 * gauss()
            val distance = hypot(x[i], y[i]).coerceAtLeast(0.3)
            val blocked = if (heading == null) body[i] / 2
            else body[i] * (1 - cos(atan2(x[i], y[i]) - heading)) / 2
            val expected = atOneMeter[i] - 10 * decay[i] * log10(distance) - blocked
            // t de Student: una lectura disparatada resta poco, no destruye la estimación.
            val error = (rssi - expected) / SIGMA_DB
            weight[i] *= exp(-TEMPER * 2.0 * ln(1 + error * error / 3))
            if (distance > MAX_M * 1.3) weight[i] *= 0.2
            total += weight[i]
        }
        if (total <= 1e-200 || total.isNaN()) weight.fill(1.0 / count)
        else for (i in 0 until count) weight[i] /= total
    }

    private fun effective(): Double = 1.0 / weight.sumOf { it * it }

    private fun resample(rssi: Double, rssiAtOneMeter: Int) {
        val nx = DoubleArray(count); val ny = DoubleArray(count); val np = DoubleArray(count)
        val nd = DoubleArray(count); val nb = DoubleArray(count)
        var pick = random.nextDouble() / count
        var j = 0
        var acc = weight[0]
        for (i in 0 until count) {
            while (acc < pick && j < count - 1) acc += weight[++j]
            val spread = 0.08 + 0.03 * hypot(x[j], y[j])
            nx[i] = x[j] + spread * gauss()
            ny[i] = y[j] + spread * gauss()
            np[i] = atOneMeter[j] + 0.3 * gauss()
            nd[i] = (decay[j] + 0.03 * gauss()).coerceIn(1.7, 3.6)
            nb[i] = (body[j] + 0.3 * gauss()).coerceIn(0.0, 14.0)
            pick += 1.0 / count
        }
        nx.copyInto(x); ny.copyInto(y); np.copyInto(atOneMeter); nd.copyInto(decay); nb.copyInto(body)
        weight.fill(1.0 / count)
        // Unas pocas hipótesis nuevas en cada vuelta, por si todas estaban equivocadas.
        repeat(count / 40) { place(random.nextInt(count), rssi, rssiAtOneMeter) }
    }

    private fun estimate(): Fix {
        var east = 0.0
        var north = 0.0
        val order = (0 until count).map { hypot(x[it], y[it]) to weight[it] }.sortedBy { it.first }
        for (i in 0 until count) {
            val d = hypot(x[i], y[i]).coerceAtLeast(0.01)
            east += weight[i] * x[i] / d
            north += weight[i] * y[i] / d
        }
        var acc = 0.0
        val median = order.first { acc += it.second; acc >= 0.5 }.first
        // Qué tan de acuerdo están las hipótesis: 1 = todas al mismo lado, 0 = repartidas.
        val agreement = hypot(east, north).coerceIn(1e-6, 1.0)
        val spread = Math.toDegrees(if (agreement > 0.5) sqrt(-2 * ln(agreement)) else acos(2 * agreement - 1))
        val bearing = ((Math.toDegrees(atan2(east, north)) + 360) % 360).toFloat()
        // Quieto y mirando a un solo lado, el vaivén de la señal parece una dirección y no lo es.
        val evidence = Integer.bitCount(looked) >= MIN_SECTORS || steps >= MIN_STEPS
        return Fix(bearing.takeIf { evidence && agreement >= MIN_AGREEMENT }, abs(spread).coerceAtMost(180.0).toFloat(), median)
    }

    /** Normal estándar (Box-Muller). */
    private fun gauss(): Double =
        sqrt(-2 * ln(1 - random.nextDouble())) * cos(2 * PI * random.nextDouble())

    private companion object {
        const val STEP_M = 0.68
        const val BUCKET_MS = 350L
        const val SIGMA_DB = 4.5
        /** Cuánto pesa cada tanda de lecturas. Con menos de 0,9 la flecha tarda demasiado en decidirse. */
        const val TEMPER = 1.2
        const val MAX_M = 60.0
        const val MIN_SECTORS = 5
        const val MIN_STEPS = 5
        /** Desde aquí se muestra la flecha; el abanico de la pantalla dice cuán firme es. */
        const val MIN_AGREEMENT = 0.35
    }
}
