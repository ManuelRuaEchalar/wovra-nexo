package com.dendra.app.data.finder

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import com.dendra.app.domain.model.GeoPoint
import com.dendra.app.domain.service.StepDetector
import com.google.android.gms.location.DeviceOrientationListener
import com.google.android.gms.location.DeviceOrientationRequest
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Hacia dónde mira quien sostiene el teléfono.
 *
 * @param degrees rumbo desde el norte verdadero, en sentido horario.
 * @param errorDeg margen estimado (null = desconocido).
 */
class Heading(val degrees: Float, val errorDeg: Float?)

/**
 * Brújula y pasos de quien busca.
 *
 * Usa el Fused Orientation Provider de Google Play: junta magnetómetro,
 * giroscopio y acelerómetro con la misma calidad en todas las marcas, corrige
 * la diferencia entre el norte magnético y el verdadero, y dice cuánto se puede
 * equivocar. Si no responde (sin Play Services), usa el sensor de rotación del
 * equipo y corrige el norte con el modelo magnético de Android.
 *
 * Sirve con el teléfono acostado o de pie frente al pecho: toma el eje del
 * equipo que esté más horizontal (la punta si está acostado, el dorso si
 * está de pie).
 */
class Compass(context: Context) {

    private val app = context.applicationContext
    private val sensors = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotation: Sensor? =
        sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensors.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)

    /** @param where última posición conocida de este teléfono (para corregir el norte sin Play Services). */
    fun headings(where: () -> GeoPoint?): Flow<Heading> = callbackFlow {
        val matrix = FloatArray(9)
        val main = Handler(Looper.getMainLooper())
        var fusedAt = 0L

        // Plan B: sensor de rotación. Solo habla mientras el proveedor de Google calla.
        val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (System.currentTimeMillis() - fusedAt < FUSED_SILENCE_MS) return
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                val declination = where()?.let {
                    GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
                } ?: 0f
                val error = event.values.getOrNull(4)?.takeIf { it >= 0 }
                    ?.let { Math.toDegrees(it.toDouble()).toFloat() }
                trySend(Heading((facing(matrix) + declination + 360f) % 360f, error))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        rotation?.let { sensors.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI, main) }

        val fused = runCatching { LocationServices.getFusedOrientationProviderClient(app) }.getOrNull()
        val fusedListener = DeviceOrientationListener { orientation ->
            fusedAt = System.currentTimeMillis()
            // El cuaternión ya viene referido al norte verdadero.
            SensorManager.getRotationMatrixFromVector(matrix, orientation.attitude)
            trySend(Heading(facing(matrix), orientation.headingErrorDegrees))
        }
        runCatching {
            fused?.requestOrientationUpdates(
                DeviceOrientationRequest.Builder(DeviceOrientationRequest.OUTPUT_PERIOD_MEDIUM).build(),
                { main.post(it) }, fusedListener
            )
        }
        awaitClose {
            sensors.unregisterListener(sensorListener)
            runCatching { fused?.removeOrientationUpdates(fusedListener) }
        }
    }

    /** Emite cada paso de quien camina con el teléfono en la mano. */
    fun steps(): Flow<Unit> = callbackFlow {
        val detector = StepDetector()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (detector.onSample(event.values[0], event.values[1], event.values[2], event.timestamp / 1_000_000)) {
                    trySend(Unit)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensors.registerListener(listener, it, SAMPLE_US, Handler(Looper.getMainLooper()))
        }
        awaitClose { sensors.unregisterListener(listener) }
    }

    /** Columnas de la matriz = ejes del equipo en el mundo (x este, y norte). */
    private fun facing(matrix: FloatArray): Float {
        val topEast = matrix[1]
        val topNorth = matrix[4]
        val backEast = -matrix[2]
        val backNorth = -matrix[5]
        val flat = hypot(topEast, topNorth) >= hypot(backEast, backNorth)
        val east = if (flat) topEast else backEast
        val north = if (flat) topNorth else backNorth
        return (Math.toDegrees(atan2(east.toDouble(), north.toDouble())).toFloat() + 360f) % 360f
    }

    private companion object {
        const val FUSED_SILENCE_MS = 1_500L
        const val SAMPLE_US = 20_000
    }
}
