package com.dendra.app.data.alarm

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Sirena del equipo ([Siren]): suena por el canal de alarma a todo volumen y por el
 * parlante propio, aunque el teléfono esté en silencio o con audífonos. La usan
 * "hacer sonar" (para hallarlo de cerca) y el aviso del guardián cuando el celular
 * protegido se aleja. Con [ring] y flash además parpadea la linterna, para delatar
 * al equipo en un lugar oscuro o dentro de un bolso.
 */
object Alarm {
    /** true mientras suena; la pantalla blanca se cierra sola cuando vuelve a false. */
    val sonando = MutableStateFlow(false)

    private var track: AudioTrack? = null
    private var player: MediaPlayer? = null
    private var wake: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var previousVolume: Int? = null

    /** Si ya estaba sonando, empieza de nuevo el conteo. */
    @Synchronized
    fun ring(context: Context, seconds: Int, flash: Boolean = false) {
        // Si ya sonaba, el volumen de ahora es el de la sirena: se conserva el que tenía la persona.
        val original = previousVolume
        stop(context)
        sonando.value = true
        val app = context.applicationContext
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        // Con la pantalla apagada el procesador se dormiría a mitad de la sirena.
        wake = runCatching {
            (app.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dendra:sirena")
                .apply { setReferenceCounted(false); acquire((seconds + 2) * 1000L) }
        }.getOrNull()
        previousVolume = original ?: runCatching { audio.getStreamVolume(AudioManager.STREAM_ALARM) }.getOrNull()
        // Quien tenga el celular puede bajar el volumen con los botones: se repone cada segundo.
        val keepLoud = object : Runnable {
            override fun run() {
                runCatching {
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                    if (audio.getStreamVolume(AudioManager.STREAM_ALARM) < max) {
                        audio.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
                    }
                }
                handler.postDelayed(this, KEEP_LOUD_MS)
            }
        }
        keepLoud.run()
        track = runCatching { siren(audio) }.getOrNull()
        if (track == null) player = ringtone(app)
        vibrate(app, seconds * 1000L)
        if (flash) strobe(app)
        handler.postDelayed({ stop(app) }, seconds * 1000L)
    }

    private val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun siren(audio: AudioManager): AudioTrack {
        val samples = Siren.loop()
        val out = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(Siren.RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            check(out.write(samples, 0, samples.size) == samples.size)
            out.setLoopPoints(0, samples.size, -1)
            // Aunque haya audífonos o un parlante Bluetooth conectados, suena por el propio celular.
            audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                ?.let { out.preferredDevice = it }
            out.play()
            return out
        } catch (e: Exception) {
            out.release()
            throw e
        }
    }

    /** Respaldo si el equipo no deja reproducir la sirena propia: el tono de alarma del sistema. */
    private fun ringtone(app: Context): MediaPlayer? = runCatching {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        MediaPlayer().apply {
            setAudioAttributes(attributes)
            setDataSource(app, uri)
            isLooping = true
            prepare()
            start()
        }
    }.getOrNull()

    @Synchronized
    fun stop(context: Context) {
        handler.removeCallbacksAndMessages(null)
        track?.let { runCatching { it.pause(); it.flush() }; runCatching { it.release() } }
        track = null
        player?.let { runCatching { it.stop() }; runCatching { it.release() } }
        player = null
        val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        previousVolume?.let { runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, it, 0) } }
        previousVolume = null
        runCatching { vibrator(context.applicationContext).cancel() }
        torch(context.applicationContext, false)
        torchCamera = null
        wake?.let { runCatching { it.release() } }
        wake = null
        sonando.value = false
    }

    // --- Linterna --------------------------------------------------------------

    private var torchCamera: String? = null
    private var torchOn = false
    private var torchLevel = 1

    /** Parpadeo de la linterna; lo corta [stop] al limpiar el handler. */
    private fun strobe(context: Context) {
        val cameras = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        torchCamera = runCatching {
            cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull() ?: return
        // Desde Android 13 algunos equipos dejan subir la linterna más que en los ajustes rápidos.
        torchLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                cameras.getCameraCharacteristics(torchCamera!!).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL)
            }.getOrNull() ?: 1
        } else 1
        val blink = object : Runnable {
            override fun run() {
                torch(context, !torchOn)
                handler.postDelayed(this, STROBE_MS)
            }
        }
        handler.post(blink)
    }

    private fun torch(context: Context, on: Boolean) {
        val id = torchCamera ?: return
        val cameras = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
        // No pide permiso de cámara; falla si otra app la está usando.
        runCatching {
            if (on && torchLevel > 1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cameras.turnOnTorchWithStrengthLevel(id, torchLevel)
            } else {
                cameras.setTorchMode(id, on)
            }
        }
        torchOn = on
    }

    private const val STROBE_MS = 180L
    private const val KEEP_LOUD_MS = 1_000L

    private fun vibrate(context: Context, millis: Long) = runCatching {
        val pattern = longArrayOf(0, 400, 250)
        vibrator(context).vibrate(VibrationEffect.createWaveform(pattern, 0))
        handler.postDelayed({ runCatching { vibrator(context).cancel() } }, millis)
    }

    @Suppress("DEPRECATION")
    private fun vibrator(context: Context): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
}
