package com.dendra.app.data.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Único punto de acceso a Bluetooth LE. Emite el aviso del equipo (para el
 * guardián, la búsqueda cercana y el relevo entre teléfonos) y escucha los
 * avisos de los demás. Guardián, búsqueda y relevo consumen el mismo flujo de
 * [sightings]: así hay un solo escaneo, de bajo consumo.
 *
 * El aviso es de una sola vía. Para las órdenes sin internet ni SMS (hacer
 * sonar, reportar) el equipo acepta además una conexión corta: quien está
 * cerca se conecta, escribe la orden firmada y se desconecta.
 */
@SuppressLint("MissingPermission")
class BleHub(context: Context, private val scope: CoroutineScope) {

    enum class ScanLevel { OFF, FONDO, GUARDIAN, BUSQUEDA }

    private val appContext = context.applicationContext
    private val manager by lazy { appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager }
    private val adapter by lazy { manager?.adapter }

    private class Seen(val device: BluetoothDevice, val at: Long)

    /** Último contacto Bluetooth con cada equipo: a quién conectarse para darle una orden. */
    private val seen = ConcurrentHashMap<String, Seen>()
    private val orderLock = Mutex()
    private var server: BluetoothGattServer? = null
    private var lastAdvert: Pair<ByteArray, Boolean>? = null

    private val _sightings = MutableSharedFlow<Sighting>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val sightings: SharedFlow<Sighting> = _sightings.asSharedFlow()

    private var scanCallback: ScanCallback? = null
    private var level = ScanLevel.OFF
    private var boost = false
    private var renewJob: Job? = null
    private val scanPace = ScanPace()
    @Volatile private var scanFailures = 0
    private var onOrder: ((ByteArray) -> Unit)? = null

    fun isOn(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    fun canAdvertise(): Boolean = isOn() && has(android.Manifest.permission.BLUETOOTH_ADVERTISE) &&
        runCatching { adapter?.bluetoothLeAdvertiser != null }.getOrDefault(false)

    fun canScan(): Boolean = isOn() && has(android.Manifest.permission.BLUETOOTH_SCAN)

    private val _on = MutableStateFlow(isOn())
    /** Bluetooth encendido ahora mismo. */
    val on: StateFlow<Boolean> = _on.asStateFlow()

    init {
        // Si apagan y vuelven a encender el Bluetooth, Android descarta avisos, escaneos
        // y el receptor de órdenes: hay que volver a montarlos.
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                    BluetoothAdapter.STATE_ON -> onTurnedOn()
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> onTurnedOff()
                }
            }
        }
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(receiver, filter)
        }
    }

    private fun onTurnedOn() {
        _on.value = true
        onOrder?.let(::startServer)
        lastAdvert?.let { (payload, urgent) -> advertise(payload, urgent) }
        restartScan()
    }

    private fun onTurnedOff() {
        _on.value = false
        synchronized(this) {
            near = null
            far = null
            server = null
            scanCallback = null
            seen.clear()
        }
    }

    /** Vuelve a montar todo tras conceder un permiso o si algo quedó sin arrancar. */
    fun refresh() {
        _on.value = isOn()
        if (!isOn()) return
        if (server == null) onOrder?.let(::startServer)
        // Si recién se abrió el receptor de órdenes, el aviso pasa a ser conectable.
        lastAdvert?.let { (payload, urgent) -> advertise(payload, urgent) }
        if (scanCallback == null) restartScan()
    }

    // --- Emisión -------------------------------------------------------------------

    /**
     * Un aviso en el aire. Mientras no cambien la potencia ni el modo, los datos se
     * reemplazan sin cortar la emisión: quien busca no pierde lecturas.
     */
    private inner class Beacon(val urgent: Boolean, val connectable: Boolean, val coded: Boolean) {
        private var set: AdvertisingSet? = null
        private var pending: AdvertiseData? = null
        private var tries = 0

        @Volatile
        var live = false
            private set

        /** No arrancó ni reintentando: el próximo aviso empieza de cero. */
        @Volatile
        var failed = false
            private set

        private val callback = object : AdvertisingSetCallback() {
            override fun onAdvertisingSetStarted(started: AdvertisingSet?, txPower: Int, status: Int) {
                live = status == ADVERTISE_SUCCESS
                set = started.takeIf { live }
                if (live) {
                    pending?.let { data -> runCatching { set?.setAdvertisingData(data) } }
                    pending = null
                } else if (coded || tries++ >= MAX_TRIES) {
                    failed = true
                } else {
                    scope.launch {
                        delay(RETRY_MS)
                        if (near === this@Beacon && isOn()) start(dataOf(lastAdvert?.first ?: return@launch))
                    }
                }
            }
        }

        fun start(data: AdvertiseData): Boolean = runCatching {
            val params = AdvertisingSetParameters.Builder()
                .setLegacyMode(!coded)
                .setConnectable(connectable)
                // Un aviso clásico conectable tiene que ser escaneable; uno extendido no puede serlo.
                .setScannable(!coded && connectable)
                .setInterval(
                    if (urgent) AdvertisingSetParameters.INTERVAL_LOW else AdvertisingSetParameters.INTERVAL_MEDIUM
                )
                .setTxPowerLevel(
                    if (urgent) AdvertisingSetParameters.TX_POWER_HIGH else AdvertisingSetParameters.TX_POWER_MEDIUM
                )
                .apply {
                    if (coded) {
                        setPrimaryPhy(BluetoothDevice.PHY_LE_CODED)
                        setSecondaryPhy(BluetoothDevice.PHY_LE_CODED)
                    }
                }
                .build()
            adapter!!.bluetoothLeAdvertiser!!.startAdvertisingSet(params, data, null, null, null, callback)
        }.onFailure { failed = true }.isSuccess

        fun update(data: AdvertiseData) {
            val current = set
            if (current == null) pending = data
            else runCatching { current.setAdvertisingData(data) }
        }

        /** Algunos equipos dejan de emitir mientras atienden una conexión. */
        fun resume() {
            runCatching { set?.enableAdvertising(true, 0, 0) }
        }

        fun stop() {
            live = false
            runCatching { adapter?.bluetoothLeAdvertiser?.stopAdvertisingSet(callback) }
        }
    }

    /** Aviso clásico: lo oyen todos los teléfonos. */
    private var near: Beacon? = null

    /** Aviso de largo alcance (Bluetooth 5, LE Coded): llega más lejos, pero solo a los que lo soportan. */
    private var far: Beacon? = null

    val advertising: Boolean get() = near?.live == true

    /** ¿Este equipo puede emitir y escuchar a largo alcance? */
    val longRange: Boolean
        // Con el Bluetooth apagado Android responde que no: se pregunta cada vez.
        get() = runCatching {
            adapter?.isLeCodedPhySupported == true && adapter?.isLeExtendedAdvertisingSupported == true
        }.getOrDefault(false)

    private fun dataOf(payload: ByteArray): AdvertiseData = AdvertiseData.Builder()
        .setIncludeDeviceName(false)
        // La potencia de salida viaja en el aviso: quien busca calcula mejor la distancia.
        .setIncludeTxPowerLevel(true)
        .addManufacturerData(BleCodec.MANUFACTURER_ID, payload)
        .build()

    /** Publica (o reemplaza) el aviso del equipo. [urgent] sube potencia y cadencia, y suma el largo alcance. */
    @Synchronized
    fun advertise(payload: ByteArray, urgent: Boolean) {
        lastAdvert = payload to urgent
        if (!canAdvertise()) return
        val data = dataOf(payload)
        // Conectable solo si este equipo puede recibir órdenes por Bluetooth.
        val connectable = server != null
        val current = near
        if (current != null && !current.failed && current.urgent == urgent && current.connectable == connectable) {
            current.update(data)
            far?.update(data)
            return
        }
        stopBeacons()
        near = Beacon(urgent, connectable, coded = false).also { it.start(data) }
        if (urgent && longRange) far = Beacon(true, connectable, coded = true).also { it.start(data) }
    }

    @Synchronized
    fun stopAdvertising() {
        lastAdvert = null
        stopBeacons()
    }

    private fun stopBeacons() {
        near?.stop()
        near = null
        far?.stop()
        far = null
    }

    /** Nivel de escaneo de fondo que pide el servicio del Escudo. */
    fun setLevel(newLevel: ScanLevel) {
        if (level == newLevel && scanCallback != null) return
        level = newLevel
        restartScan()
    }

    /** La pantalla de búsqueda cercana pide el escaneo más rápido mientras está abierta. */
    fun setBoost(on: Boolean) {
        if (boost == on) return
        boost = on
        restartScan()
    }

    private fun stopScan() {
        scanCallback?.let { cb -> runCatching { adapter?.bluetoothLeScanner?.stopScan(cb) } }
        scanCallback = null
    }

    @Synchronized
    private fun restartScan() {
        renewJob?.cancel()
        val effective = if (boost) ScanLevel.BUSQUEDA else level
        if (effective == ScanLevel.OFF || !canScan()) {
            stopScan()
            return
        }
        // Android ignora, sin avisar, a la app que inicia más de 5 escaneos en 30 s.
        // Mientras toca esperar, sigue el escaneo que ya estaba en marcha.
        val wait = scanPace.waitBefore(System.currentTimeMillis())
        if (wait > 0) {
            renewJob = scope.launch {
                delay(wait)
                if (isActive) restartScan()
            }
            return
        }
        stopScan()
        val scanner = adapter?.bluetoothLeScanner ?: return
        val filter = ScanFilter.Builder()
            .setManufacturerData(BleCodec.MANUFACTURER_ID, byteArrayOf(BleCodec.MAGIC), byteArrayOf(0xFF.toByte()))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(
                when (effective) {
                    ScanLevel.BUSQUEDA -> ScanSettings.SCAN_MODE_LOW_LATENCY
                    ScanLevel.GUARDIAN -> ScanSettings.SCAN_MODE_BALANCED
                    else -> ScanSettings.SCAN_MODE_LOW_POWER
                }
            )
            .apply {
                // Al buscar se escucha también el largo alcance. De fondo no: repartir la
                // antena entre dos modos haría perder avisos clásicos.
                if (effective == ScanLevel.BUSQUEDA && longRange) {
                    setLegacy(false)
                    setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
                }
            }
            .build()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val record = result.scanRecord ?: return
                val data = record.getManufacturerSpecificData(BleCodec.MANUFACTURER_ID)
                val txPower = record.txPowerLevel.takeIf { it in -40..20 }
                val far = result.primaryPhy == BluetoothDevice.PHY_LE_CODED
                BleCodec.parse(data, result.rssi, System.currentTimeMillis(), txPower, far)?.let {
                    scanFailures = 0
                    seen[it.deviceId] = Seen(result.device, it.at)
                    _sightings.tryEmit(it)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                if (errorCode == SCAN_FAILED_ALREADY_STARTED) return
                scope.launch {
                    delay(RETRY_MS * (1 shl scanFailures.coerceAtMost(4)))
                    scanFailures++
                    if (isOn()) restartScan()
                }
            }
        }
        scanCallback = callback
        runCatching { scanner.startScan(listOf(filter), settings, callback) }
        // Android degrada los escaneos de más de 30 min: se renueva antes.
        renewJob = scope.launch {
            delay(RENEW_MS)
            if (isActive) restartScan()
        }
    }

    // --- Órdenes por conexión directa --------------------------------------------

    /** ¿Hay señal Bluetooth reciente de ese equipo? (se le puede dar una orden directa) */
    fun isNear(deviceId: String): Boolean =
        seen[deviceId]?.let { System.currentTimeMillis() - it.at < NEAR_MS } == true

    /** Abre el receptor de órdenes de este equipo. [onOrder] recibe los bytes tal cual. */
    @Synchronized
    fun startServer(onOrder: (ByteArray) -> Unit) {
        this.onOrder = onOrder
        if (server != null || !isOn() || !has(android.Manifest.permission.BLUETOOTH_CONNECT)) return
        val callback = object : BluetoothGattServerCallback() {
            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
                preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?
            ) {
                val ok = characteristic.uuid == ORDER_UUID && !preparedWrite && offset == 0 && value != null
                if (responseNeeded) {
                    runCatching {
                        server?.sendResponse(
                            device, requestId,
                            if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_FAILURE, 0, null
                        )
                    }
                }
                if (ok) onOrder(value!!)
            }

            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                // Algunos equipos dejan de emitir mientras atienden una conexión.
                if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    near?.resume()
                    far?.resume()
                }
            }
        }
        val opened = runCatching { manager?.openGattServer(appContext, callback) }.getOrNull() ?: return
        val service = BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                ORDER_UUID, BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE
            )
        )
        runCatching { opened.addService(service) }
        server = opened
    }

    @Synchronized
    fun stopServer() {
        onOrder = null
        runCatching { server?.close() }
        server = null
    }

    /**
     * Entrega [payload] al equipo [deviceId] conectándose a él. Solo funciona
     * con su aviso a la vista (unos metros). true = el otro equipo la recibió.
     */
    suspend fun sendOrder(deviceId: String, payload: ByteArray): Boolean {
        if (!isOn() || !has(android.Manifest.permission.BLUETOOTH_CONNECT)) return false
        return orderLock.withLock {
            repeat(ORDER_TRIES) { attempt ->
                // La dirección Bluetooth del otro equipo cambia: se usa siempre la más reciente.
                val target = seen[deviceId]?.takeIf { System.currentTimeMillis() - it.at < NEAR_MS }
                if (target != null && writeOnce(target.device, payload)) return@withLock true
                if (attempt < ORDER_TRIES - 1) delay(ORDER_RETRY_MS)
            }
            false
        }
    }

    private suspend fun writeOnce(device: BluetoothDevice, payload: ByteArray): Boolean {
        val done = CompletableDeferred<Boolean>()
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> if (!gatt.discoverServices()) done.complete(false)
                    BluetoothProfile.STATE_DISCONNECTED -> done.complete(false)
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val characteristic = gatt.getService(SERVICE_UUID)?.getCharacteristic(ORDER_UUID)
                if (characteristic == null) {
                    done.complete(false)
                    return
                }
                val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeCharacteristic(
                        characteristic, payload, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    ) == android.bluetooth.BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    characteristic.value = payload
                    characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    @Suppress("DEPRECATION")
                    gatt.writeCharacteristic(characteristic)
                }
                if (!started) done.complete(false)
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int
            ) {
                done.complete(status == BluetoothGatt.GATT_SUCCESS)
            }
        }
        val gatt = runCatching {
            device.connectGatt(
                appContext, false, callback, BluetoothDevice.TRANSPORT_LE,
                if (longRange) BluetoothDevice.PHY_LE_1M_MASK or BluetoothDevice.PHY_LE_CODED_MASK
                else BluetoothDevice.PHY_LE_1M_MASK
            )
        }.getOrNull() ?: return false
        val ok = withTimeoutOrNull(ORDER_TIMEOUT_MS) { done.await() } ?: false
        runCatching { gatt.disconnect() }
        runCatching { gatt.close() }
        return ok
    }

    private fun has(permission: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return appContext.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    private companion object {
        const val RENEW_MS = 20 * 60_000L
        const val NEAR_MS = 12_000L
        const val RETRY_MS = 4_000L
        const val MAX_TRIES = 5
        const val ORDER_TRIES = 3
        const val ORDER_RETRY_MS = 1_500L
        const val ORDER_TIMEOUT_MS = 8_000L
        val SERVICE_UUID: UUID = UUID.fromString("7e5c0001-52c1-4e1a-9d0b-6c2a5e0d1c71")
        val ORDER_UUID: UUID = UUID.fromString("7e5c0002-52c1-4e1a-9d0b-6c2a5e0d1c71")
    }
}
