package com.dendra.app.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dendra.app.data.ble.TagLink
import com.dendra.app.data.finder.Heading
import com.dendra.app.data.circle.Card
import com.dendra.app.data.shutdown.FakeShutdownService
import com.dendra.app.data.shutdown.SignalBus
import com.dendra.app.domain.model.AlertReason
import com.dendra.app.domain.model.CircleMember
import com.dendra.app.domain.model.CommChannel
import com.dendra.app.domain.model.EventEntry
import com.dendra.app.domain.model.GeoPoint
import com.dendra.app.domain.model.Presence
import com.dendra.app.domain.model.ProximityReading
import com.dendra.app.domain.model.RemoteCommand
import com.dendra.app.domain.model.RemoteState
import com.dendra.app.domain.model.ShieldState
import com.dendra.app.domain.model.SystemSignal
import com.dendra.app.domain.service.DirectionFinder
import com.dendra.app.domain.service.Geo
import com.dendra.app.domain.service.ProximityEstimator
import com.dendra.app.domain.service.SignalLocator
import com.dendra.app.service.EscudoService
import com.dendra.app.service.ServiceLocator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * ViewModel de la app. Expone a la UI el estado del Escudo, el círculo y lo
 * que se sabe de cada equipo, y traduce los gestos del usuario en llamadas a
 * los servicios compartidos. No contiene lógica de decisión: solo adapta.
 */
class EscudoViewModel(app: Application) : AndroidViewModel(app) {

    private val locator = ServiceLocator.from(app)
    private val coordinator = locator.coordinator
    val config = locator.config

    val shield: StateFlow<ShieldState> = coordinator.state
    val members: StateFlow<List<CircleMember>> = locator.circle.members
    val remote: StateFlow<Map<String, RemoteState>> = locator.sync.remote
    val presence: StateFlow<Map<String, Presence>> = locator.guardian.presence
    val tagState: StateFlow<TagLink.State> = locator.tag.state
    val events: StateFlow<List<EventEntry>> = locator.events.entries

    private val _points = MutableStateFlow<List<GeoPoint>>(emptyList())
    val points: StateFlow<List<GeoPoint>> = _points.asStateFlow()

    private val _proximity = MutableStateFlow<ProximityReading?>(null)
    val proximity: StateFlow<ProximityReading?> = _proximity.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Mensajes breves para el usuario (resultado de una acción). */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        locator.sync.start()
        if (config.shieldEnabled && config.onboarded) EscudoService.start(app)
        // Refresca la bitácora propia para la pantalla de registro.
        viewModelScope.launch {
            while (isActive) {
                _points.value = locator.locationLog.recent(300)
                delay(4_000)
            }
        }
    }

    fun say(text: String) {
        _messages.tryEmit(text)
    }

    // --- Panel web (cuenta de rescate) ---------------------------------------

    private val _rescueEmail = MutableStateFlow(locator.rescue.email)
    val rescueEmail: StateFlow<String?> = _rescueEmail.asStateFlow()
    private val _rescueWorking = MutableStateFlow(false)
    val rescueWorking: StateFlow<Boolean> = _rescueWorking.asStateFlow()

    fun setUpRescue(email: String, password: String, done: () -> Unit) {
        if (_rescueWorking.value) return
        _rescueWorking.value = true
        viewModelScope.launch {
            runCatching { locator.rescue.setUp(email, password) }
                .onSuccess {
                    _rescueEmail.value = locator.rescue.email
                    say("Listo: entra al panel web con ${locator.rescue.email}.")
                    done()
                }
                .onFailure { say(it.message ?: "No se pudo guardar la cuenta del panel") }
            _rescueWorking.value = false
        }
    }

    fun removeRescue() {
        if (_rescueWorking.value) return
        _rescueWorking.value = true
        viewModelScope.launch {
            runCatching { locator.rescue.remove() }
                .onSuccess { _rescueEmail.value = null; say("Cuenta del panel web eliminada.") }
                .onFailure { say(it.message ?: "No se pudo eliminar la cuenta") }
            _rescueWorking.value = false
        }
    }

    // --- Escudo ------------------------------------------------------------

    fun startShield() {
        config.shieldEnabled = true
        EscudoService.start(getApplication())
    }

    fun stopShield() {
        config.shieldEnabled = false
        EscudoService.stop(getApplication())
    }

    fun standDown() = coordinator.standDown()

    /** Canal que usaría la cascada ahora mismo. */
    fun currentChannel(): CommChannel = when {
        locator.relay.hasInternet() -> CommChannel.INTERNET
        locator.smsAvailable() && members.value.any { !it.phone.isNullOrBlank() } -> CommChannel.SMS
        locator.ble.advertising -> CommChannel.BLUETOOTH
        else -> CommChannel.LOCAL
    }

    // --- Pruebas (Ajustes) ---------------------------------------------------

    fun simulateTheft() {
        if (requireShield()) coordinator.reportStolen(AlertReason.REPORTE_MANUAL)
    }

    fun simulateLost() {
        if (requireShield()) coordinator.reportLost()
    }

    fun simulateSignal(signal: SystemSignal) {
        if (requireShield()) SignalBus.publish(signal)
    }

    /** Prueba "hacer sonar": sirena, linterna y pantalla blanca durante unos segundos. */
    fun testRing() {
        val app = getApplication<Application>()
        com.dendra.app.data.alarm.Alarm.ring(app, TEST_RING_SECONDS, flash = true)
        app.startActivity(
            Intent(app, com.dendra.app.ui.SonandoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Muestra el apagado simulado ahora, sin esperar al botón de encendido. */
    fun testFakeShutdown() {
        val service = FakeShutdownService.instance
        if (service != null) {
            service.show()
        } else {
            getApplication<Application>().startActivity(
                Intent(getApplication(), FakeShutdownActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun fakeShutdownReady(): Boolean = FakeShutdownService.isEnabled(getApplication())

    private fun requireShield(): Boolean {
        val armed = shield.value.status != com.dendra.app.domain.model.ShieldStatus.INACTIVO
        if (!armed) say("Primero activa el Escudo")
        return armed
    }

    // --- Círculo -------------------------------------------------------------

    /** Agrega a alguien a partir del texto de su QR o de su invitación. */
    fun addFromText(text: String): CircleMember? {
        val member = Card.decode(text)
        when {
            member == null -> say("No encontré una invitación válida")
            member.id == config.deviceId -> say("Ese es tu propio código")
            !locator.circle.upsert(member) -> say("Tu círculo ya tiene 5 personas")
            else -> {
                say("${member.name} ya está en tu círculo")
                // Con internet, el otro teléfono me agrega solo.
                viewModelScope.launch {
                    if (!locator.sync.sendHello(member)) {
                        say("Sin internet: pídele a ${member.name} que escanee también tu código")
                    }
                }
                return member
            }
        }
        return null
    }

    fun removeMember(id: String) {
        locator.circle.remove(id)
        locator.sync.forget(id)
    }

    fun setPhone(id: String, phone: String) =
        locator.circle.update(id) { it.copy(phone = phone.trim().ifBlank { null }) }

    /** Elige (o quita) a alguien del círculo como mi guardián. */
    fun setGuardian(member: CircleMember, on: Boolean) {
        members.value.filter { it.isGuardian && it.id != member.id }.forEach { other ->
            locator.circle.update(other.id) { it.copy(isGuardian = false) }
            viewModelScope.launch { locator.sync.sendCommand(other, RemoteCommand.GUARDIAN_OFF) }
        }
        locator.circle.update(member.id) { it.copy(isGuardian = on) }
        viewModelScope.launch {
            val told = locator.sync.sendCommand(member, if (on) RemoteCommand.GUARDIAN_ON else RemoteCommand.GUARDIAN_OFF)
            if (on && !told) say("Sin internet: pídele a ${member.name} que active \"Soy su guardián\" en su app")
        }
    }

    fun setWatch(member: CircleMember, on: Boolean) =
        locator.circle.update(member.id) { it.copy(iWatch = on) }

    /** Reporta el celular de alguien del círculo (robo o pérdida). */
    fun report(member: CircleMember, stolen: Boolean) = command(
        member, if (stolen) RemoteCommand.ROBO else RemoteCommand.PERDIDA
    )

    fun command(member: CircleMember, command: RemoteCommand) {
        viewModelScope.launch {
            val result = locator.sendCommand(member, command)
            say(
                when (result.channel) {
                    CommChannel.INTERNET -> "Enviado por internet al celular de ${member.name}"
                    CommChannel.SMS -> "Enviado por SMS al celular de ${member.name}"
                    CommChannel.BLUETOOTH -> "Recibido por Bluetooth en el celular de ${member.name}"
                    else -> if (member.phone.isNullOrBlank()) {
                        "No se pudo enviar: sin internet y ${member.name} no tiene número guardado"
                    } else {
                        "No se pudo enviar: sin internet ni SMS disponibles"
                    }
                }
            )
        }
    }

    // --- Guardián: llavero -----------------------------------------------------

    fun discoverTags(): Flow<List<TagLink.Found>> = locator.tag.discover()

    fun linkTag(found: TagLink.Found) {
        config.tagAddress = found.address
        config.tagName = found.name
        locator.tag.connect(found.address)
        say("Llavero vinculado")
    }

    fun unlinkTag() {
        config.tagAddress = null
        config.tagName = null
        locator.tag.disconnect()
    }

    // --- Búsqueda cercana por Bluetooth ----------------------------------------

    private var seekJob: Job? = null

    private val _heading = MutableStateFlow<Heading?>(null)
    /** Hacia dónde mira quien busca (null = sin brújula). */
    val heading: StateFlow<Heading?> = _heading.asStateFlow()

    private val _sweep = MutableStateFlow<DirectionFinder.Sweep?>(null)
    /** Fuerza de la señal por dirección, mientras se gira buscando. */
    val sweep: StateFlow<DirectionFinder.Sweep?> = _sweep.asStateFlow()

    /**
     * Hacia dónde caminar.
     *
     * @param bearing rumbo desde el norte, o null si aún no se sabe.
     * @param spreadDeg margen del rumbo hacia cada lado.
     * @param byMap true = no hay señal Bluetooth y se guía hacia la última ubicación conocida.
     * @param inArea ya se llegó al círculo de error de esa ubicación.
     */
    class Guide(
        val bearing: Float?, val spreadDeg: Float, val meters: Double,
        val byMap: Boolean = false, val seenAt: Long = 0, val inArea: Boolean = false
    )

    private val _guide = MutableStateFlow<Guide?>(null)
    val guide: StateFlow<Guide?> = _guide.asStateFlow()

    /** Empieza a medir qué tan cerca, y hacia dónde, está el celular de [memberId]. */
    fun startSeeking(memberId: String) {
        stopSeeking()
        val estimator = ProximityEstimator()
        val finder = DirectionFinder()
        val signalLocator = SignalLocator()
        locator.ble.refresh()
        locator.ble.setBoost(true)
        seekJob = viewModelScope.launch {
            var lastAt = 0L
            var here: GeoPoint? = shield.value.lastPoint

            // Lejos del alcance Bluetooth: flecha y metros hacia la última ubicación recibida.
            fun guideByMap() {
                val target = remote.value[memberId]?.last?.point
                val from = here
                if (_proximity.value != null || target == null || from == null) return
                val meters = Geo.meters(from, target)
                val margin = (from.accuracyMeters + target.accuracyMeters).coerceIn(15f, 150f)
                _guide.value = Guide(
                    bearing = Geo.bearing(from, target).takeIf { meters > margin },
                    spreadDeg = Math.toDegrees(kotlin.math.atan2(margin.toDouble(), meters)).toFloat(),
                    meters = meters, byMap = true, seenAt = target.capturedAt, inArea = meters <= margin
                )
            }

            launch { locator.compass.headings { here }.collect { _heading.value = it } }
            launch { locator.compass.steps().collect { _heading.value?.let { signalLocator.onStep(it.degrees) } } }
            if (Permisos.ubicacion(getApplication())) launch {
                runCatching {
                    locator.tracker.stream(OWN_FIX_MS).collect {
                        here = it
                        guideByMap()
                    }
                }
            }
            launch { remote.collect { guideByMap() } }
            launch {
                locator.ble.sightings.collect { sighting ->
                    if (sighting.deviceId != memberId) return@collect
                    val atOneMeter = ProximityEstimator.atOneMeter(sighting.txPower)
                    val reading = estimator.onRssi(sighting.rssi, sighting.at, atOneMeter)
                    lastAt = sighting.at
                    _proximity.value = reading
                    val facing = _heading.value?.degrees
                    if (facing != null) _sweep.value = finder.onReading(facing, sighting.rssi, sighting.at)
                    val fix = signalLocator.onSignal(sighting.rssi, facing, atOneMeter, sighting.at)
                    _guide.value = Guide(
                        bearing = fix?.bearing, spreadDeg = fix?.spreadDeg ?: 180f,
                        meters = fix?.meters ?: reading.estimatedMeters
                    )
                    val (interval, solid) = ProximityEstimator.feedbackFor(reading.rssiDbm)
                    locator.feedback.pulse(interval, solid)
                }
            }
            // Le pide al otro equipo que emita al máximo mientras dure la búsqueda.
            launch {
                while (isActive) {
                    val member = members.value.firstOrNull { it.id == memberId } ?: break
                    delay(if (locator.requestSeek(member)) SEEK_RENEW_MS else SEEK_RETRY_MS)
                }
            }
            // Sin avisos por unos segundos = fuera de alcance.
            while (isActive) {
                delay(2_000)
                if (_proximity.value != null && System.currentTimeMillis() - lastAt > SIGNAL_LOST_MS) {
                    _proximity.value = null
                    _sweep.value = null
                    _guide.value = null
                    estimator.reset()
                    finder.reset()
                    signalLocator.reset()
                    locator.feedback.stop()
                    guideByMap()
                }
            }
        }
    }

    fun stopSeeking() {
        seekJob?.cancel()
        seekJob = null
        locator.ble.setBoost(false)
        locator.feedback.stop()
        _proximity.value = null
        _sweep.value = null
        _guide.value = null
        _heading.value = null
    }

    val bluetoothOn: StateFlow<Boolean> = locator.ble.on

    fun bluetoothReady(): Boolean = locator.ble.canScan()

    /** Vuelve a montar aviso y escaneo tras conceder permisos o volver a la app. */
    fun refreshRadio() = locator.ble.refresh()

    override fun onCleared() {
        stopSeeking()
        super.onCleared()
    }

    private companion object {
        const val SIGNAL_LOST_MS = 7_000L
        const val SEEK_RENEW_MS = 150_000L
        const val SEEK_RETRY_MS = 5_000L
        const val OWN_FIX_MS = 2_000L
    }
}

private const val TEST_RING_SECONDS = 6
