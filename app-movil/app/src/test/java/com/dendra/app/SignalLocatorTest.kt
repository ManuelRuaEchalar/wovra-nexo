package com.dendra.app

import com.dendra.app.domain.model.GeoPoint
import com.dendra.app.domain.model.LocationSource
import com.dendra.app.domain.service.DirectionFinder
import com.dendra.app.domain.service.FixPolicy
import com.dendra.app.domain.service.Geo
import com.dendra.app.domain.service.SignalLocator
import com.dendra.app.domain.service.StepDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.stream.IntStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin
import kotlin.random.Random

/**
 * La búsqueda se prueba con una caminata simulada: señal que cae con la distancia,
 * cuerpo que tapa, zonas con más o menos señal (rebotes) y lecturas hundidas.
 */
class SignalLocatorTest {

    private class World(seed: Int, weakBody: Boolean = false) {
        val rnd = java.util.Random(seed.toLong())
        val angle = rnd.nextDouble() * 2 * PI
        val dist = 8 + rnd.nextDouble() * 12
        val tx = dist * sin(angle)
        val ty = dist * cos(angle)
        val decay = 2.2 + rnd.nextDouble() * 0.8
        val p0 = -59 + 4 * rnd.nextGaussian()
        val body = (if (weakBody) 1.0 else 5.0) + rnd.nextDouble() * (if (weakBody) 2 else 5)
        val waves = List(6) { doubleArrayOf(rnd.nextGaussian() * 1.4, rnd.nextGaussian() * 1.4, rnd.nextDouble() * 2 * PI) }
        var x = 0.0
        var y = 0.0
        var heading = rnd.nextDouble() * 360

        fun remaining() = hypot(tx - x, ty - y)
        fun trueBearing() = (Math.toDegrees(atan2(tx - x, ty - y)) + 360) % 360
        fun rssi(): Int {
            val d = remaining().coerceAtLeast(0.3)
            val off = Math.toRadians(trueBearing() - heading)
            val shadow = waves.sumOf { 1.6 * sin(it[0] * x + it[1] * y + it[2]) }
            val dip = if (rnd.nextDouble() < 0.25) -10 * rnd.nextDouble() else 0.0
            return (p0 - 10 * decay * log10(d) - body * (1 - cos(off)) / 2 + shadow + dip + 2.5 * rnd.nextGaussian()).toInt()
        }
        fun step() {
            x += 0.68 * sin(Math.toRadians(heading)) * (1 + 0.1 * rnd.nextGaussian())
            y += 0.68 * cos(Math.toRadians(heading)) * (1 + 0.1 * rnd.nextGaussian())
        }
    }

    /** Busca durante [seconds]; [arrow] da la flecha tras cada lectura. Devuelve la distancia final. */
    private fun search(
        world: World, seconds: Int, onStep: (Float) -> Unit, arrow: (Int, Float, Long) -> Float?
    ): Double {
        var turning = 60   // empieza con una vuelta completa (12 s a 5 lecturas por segundo)
        var walked = 0
        var bearing: Float?
        for (tick in 0 until seconds * 5) {
            val now = tick * 200L
            // La brújula real también se equivoca un poco.
            val read = ((world.heading + 6 * world.rnd.nextGaussian() + 360) % 360).toFloat()
            bearing = arrow(world.rssi(), read, now)
            if (turning > 0) {
                turning--
                world.heading = (world.heading + 6) % 360
                continue
            }
            bearing?.let { world.heading = it.toDouble() }
            if (tick % 3 == 0) {
                world.step()
                onStep(read)
                if (++walked % 16 == 0) turning = 60   // se detiene a girar otra vez
            }
            if (world.remaining() < 1.2) break
        }
        return world.remaining()
    }

    private fun withLocator(seed: Int, seconds: Int, weakBody: Boolean = false): Double {
        val locator = SignalLocator(Random(seed))
        return search(World(seed, weakBody), seconds, locator::onStep) { rssi, h, now -> locator.onSignal(rssi, h, -59, now)?.bearing }
    }

    private fun withSweep(seed: Int, seconds: Int, weakBody: Boolean = false): Double {
        val finder = DirectionFinder()
        return search(World(seed, weakBody), seconds, {}) { rssi, h, now -> finder.onReading(h, rssi, now).bearing }
    }

    /** Porcentaje de 200 búsquedas que terminan a menos de 3 m. */
    private fun arrive(seconds: Int, weakBody: Boolean, run: (Int, Int, Boolean) -> Double): Int =
        IntStream.range(5_000, 5_200).parallel().filter { run(it, seconds, weakBody) < 3 }.count().toInt() / 2

    /** Semillas distintas de las que se usaron para elegir los parámetros del filtro (1 a 150). */
    @Test
    fun `caminando y girando encuentra mas veces que solo girando`() {
        for ((seconds, weak) in listOf(45 to false, 90 to false, 45 to true, 90 to true)) {
            val fused = arrive(seconds, weak, ::withLocator)
            val sweep = arrive(seconds, weak, ::withSweep)
            println("$seconds s, ${if (weak) "cuerpo que casi no tapa" else "cuerpo normal"}: filtro $fused %, solo giro $sweep %")
            assertTrue("$seconds s: $fused contra $sweep", fused > sweep)
        }
    }

    @Test
    fun `cuando muestra la flecha acierta el lado`() {
        val errors = ArrayList<Double>()
        for (seed in 200..280) {
            val world = World(seed)
            val locator = SignalLocator(Random(seed))
            search(world, 30, locator::onStep) { rssi, h, now ->
                locator.onSignal(rssi, h, -59, now)?.bearing?.also {
                    if (world.remaining() > 3) errors += abs((it - world.trueBearing() + 540) % 360 - 180)
                }
            }
        }
        errors.sort()
        println("error de la flecha: mediana %.0f°, p80 %.0f° (%d lecturas)".format(errors[errors.size / 2], errors[errors.size * 8 / 10], errors.size))
        assertTrue(errors[errors.size / 2] < 35)
    }

    @Test
    fun `quieto y sin brujula no inventa direccion`() {
        val locator = SignalLocator(Random(1))
        var fix: SignalLocator.Fix? = null
        repeat(100) { fix = locator.onSignal(-75 + it % 3, null, -59, it * 200L) }
        assertEquals(null, fix!!.bearing)
        assertTrue(fix!!.meters in 1.0..15.0)
    }

    /** Caso visto en un celular real: apoyado en una mesa mostraba una flecha. */
    @Test
    fun `quieto mirando a un solo lado no muestra flecha aunque la senal varie`() {
        val rnd = java.util.Random(5)
        for (seed in 1..30) {
            val locator = SignalLocator(Random(seed))
            var drift = 0.0
            repeat(300) {
                drift = 0.97 * drift + 1.2 * rnd.nextGaussian()
                val fix = locator.onSignal((-74 + drift + 3 * rnd.nextGaussian()).toInt(), 29f + it % 3, -59, it * 100L)
                assertEquals(null, fix?.bearing)
            }
        }
    }

    @Test
    fun `cuenta pasos y no se deja llevar por el temblor de la mano`() {
        val walk = StepDetector()
        // 20 s a 50 Hz caminando a 1,8 pasos por segundo.
        val steps = (0 until 1000).count { walk.onSample(0.3f, 0.2f, (9.81 + 2.2 * sin(2 * PI * 1.8 * it / 50)).toFloat(), it * 20L) }
        assertTrue("pasos $steps", steps in 33..38)
        val still = StepDetector()
        val noise = java.util.Random(3)
        val false1 = (0 until 1000).count { still.onSample(0f, 0f, (9.81 + 0.25 * noise.nextGaussian()).toFloat(), it * 20L) }
        assertEquals(0, false1)
    }

    private fun point(lat: Double, lng: Double, acc: Float = 10f, at: Long = 0) =
        GeoPoint(lat, lng, acc, LocationSource.GPS, capturedAt = at)

    @Test
    fun `distancia y rumbo en el mapa`() {
        val plaza = point(-19.0478, -65.2596)
        val norte = point(-19.0388, -65.2596)
        val este = point(-19.0478, -65.2501)
        assertEquals(1000.0, Geo.meters(plaza, norte), 5.0)
        assertEquals(0f, Geo.bearing(plaza, norte), 1f)
        assertEquals(1000.0, Geo.meters(plaza, este), 5.0)
        assertEquals(90f, Geo.bearing(plaza, este), 1f)
    }

    @Test
    fun `se queda con la lectura precisa y no repite puntos viejos`() {
        val antena = point(0.0, 0.0, 800f, at = 1_000)
        val gps = point(0.0, 0.0, 9f, at = 4_000)
        assertEquals(gps, FixPolicy.better(antena, gps))
        assertEquals(gps, FixPolicy.better(gps, antena))
        assertFalse(FixPolicy.enough(antena, inAlert = true, waitedMs = 1_000))
        assertTrue(FixPolicy.enough(antena, inAlert = true, waitedMs = 10_000))
        assertTrue(FixPolicy.enough(gps, inAlert = true, waitedMs = 0))
        assertFalse(FixPolicy.isNew(antena, gps, now = 5_000))
        assertFalse(FixPolicy.isNew(gps, gps, now = 5_000))
    }
}
