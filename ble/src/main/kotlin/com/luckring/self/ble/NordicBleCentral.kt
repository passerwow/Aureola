package com.luckring.self.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.luckring.self.protocol.ProtocolConstants
import com.luckring.self.protocol.toHexString
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import no.nordicsemi.android.ble.BleManager
import no.nordicsemi.android.ble.ktx.suspend
import no.nordicsemi.android.ble.observer.ConnectionObserver
import timber.log.Timber

/** Factory exposing [BleCentral] without leaking Nordic implementation types outside `:ble`. */
fun createBleCentral(
    context: Context,
    logger: BleLogger = BleLogger.NO_OP,
): BleCentral = NordicBleCentral(context.applicationContext, logger)

@SuppressLint("MissingPermission")
internal class NordicBleCentral(
    context: Context,
    private val logger: BleLogger = BleLogger.NO_OP,
) : BleCentral {
    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager.adapter

    private val _connectionState = MutableStateFlow(BleConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val discoveredMap = ConcurrentHashMap<String, ScannedRing>()
    private val loggedUnmatchedMacs = ConcurrentHashMap.newKeySet<String>()
    private val _scannedDevices = MutableStateFlow<List<ScannedRing>>(emptyList())
    override val scannedDevices: StateFlow<List<ScannedRing>> = _scannedDevices.asStateFlow()

    private val _incomingPackets = MutableSharedFlow<ByteArray>(extraBufferCapacity = 128)
    override val incomingPackets: SharedFlow<ByteArray> = _incomingPackets.asSharedFlow()

    private val gattManager = RingGattManager(appContext)
    private var isScanning = false

    private fun log(tag: String, msg: String) {
        Timber.tag(tag).d(msg)
        logger.log(tag, msg)
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val record = result.scanRecord ?: return
            val uuids = record.serviceUuids?.map { it.uuid.toString() }.orEmpty()
            val msd = record.manufacturerSpecificData
            val entryCount = msd?.size() ?: 0
            val pid = if (entryCount == 1) msd.keyAt(0) else null
            val mData = if (entryCount == 1 && pid != null) msd.get(pid) else null
            val devName = record.deviceName ?: result.device.name
            val parsed = parseAdvertisement(
                serviceUuids = uuids,
                manufacturerEntryCount = entryCount,
                manufacturerPid = pid,
                manufacturerData = mData,
                rawScanBytes = record.bytes ?: ByteArray(0),
                address = result.device.address,
                name = devName,
                rssi = result.rssi,
            )
            if (parsed == null) {
                if ((devName != null || uuids.isNotEmpty()) && loggedUnmatchedMacs.add(result.device.address)) {
                    log(
                        "SCAN",
                        "skip mac=${result.device.address} name=$devName rssi=${result.rssi} uuids=$uuids msdCount=$entryCount",
                    )
                }
                return
            }
            val isNew = !discoveredMap.containsKey(parsed.address)
            discoveredMap[parsed.address] = parsed
            _scannedDevices.value = discoveredMap.values.sortedByDescending { it.rssi }
            if (isNew) {
                log(
                    "SCAN",
                    "HIT mac=${parsed.address} name=${parsed.name} rssi=${parsed.rssi} model=${parsed.modelHex} fw=${parsed.firmwareHint} devType=${parsed.devType} batHint=${parsed.batteryHint}",
                )
            }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            log("SCAN", "scanFailed errorCode=$errorCode")
        }
    }

    init {
        gattManager.connectionObserver = object : ConnectionObserver {
            override fun onDeviceConnecting(device: BluetoothDevice) {
                log("CONN", "connecting mac=${device.address}")
                _connectionState.value = BleConnectionState.CONNECTING
            }

            override fun onDeviceConnected(device: BluetoothDevice) {
                log("CONN", "connected mac=${device.address} (discovering services)")
                _connectionState.value = BleConnectionState.CONNECTING
            }

            override fun onDeviceFailedToConnect(device: BluetoothDevice, reason: Int) {
                log("CONN", "failedToConnect mac=${device.address} reason=$reason")
                _connectionState.value = BleConnectionState.DISCONNECTED
            }

            override fun onDeviceReady(device: BluetoothDevice) {
                log("CONN", "ready mac=${device.address} -> FAKE_CONNECTING (start DEVINFO handshake)")
                _connectionState.value = BleConnectionState.FAKE_CONNECTING
            }

            override fun onDeviceDisconnecting(device: BluetoothDevice) {
                log("CONN", "disconnecting mac=${device.address}")
                _connectionState.value = BleConnectionState.DISCONNECTED
            }

            override fun onDeviceDisconnected(device: BluetoothDevice, reason: Int) {
                log("CONN", "disconnected mac=${device.address} reason=$reason")
                _connectionState.value = BleConnectionState.DISCONNECTED
            }
        }
    }

    override fun startScan() {
        val scanner = adapter?.bluetoothLeScanner ?: run {
            log("SCAN", "BluetoothLeScanner unavailable (adapter=${adapter != null}, enabled=${adapter?.isEnabled})")
            return
        }
        if (isScanning) return
        discoveredMap.clear()
        loggedUnmatchedMacs.clear()
        _scannedDevices.value = emptyList()

        // Matches original LuckRing APK (CEScanDev_4_Android5.java:205,217): pass empty filter list
        // and filter in software inside onScanResult so OEM hardware UUID filters do not drop the ring.
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .build()
        scanner.startScan(emptyList(), settings, scanCallback)
        isScanning = true
        log("SCAN", "startScan(unfiltered, LOW_LATENCY)")
    }

    override fun stopScan() {
        if (!isScanning) return
        adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        isScanning = false
        log("SCAN", "stopScan (found=${discoveredMap.size})")
    }

    override fun connect(mac: String, autoConnect: Boolean) {
        val device = adapter?.getRemoteDevice(mac) ?: run {
            log("CONN", "BluetoothAdapter unavailable for connect($mac)")
            return
        }
        log("CONN", "connect($mac, autoConnect=$autoConnect) bondState=${device.bondState}")
        val req = gattManager.connect(device).useAutoConnect(autoConnect)
        if (!autoConnect) {
            req.retry(2, 200)
        }
        req.enqueue()
    }

    override fun disconnect() {
        log("CONN", "disconnect()")
        gattManager.disconnect().enqueue()
    }

    override suspend fun writePacket(packet: ByteArray): Boolean = gattManager.writeRaw(packet)

    private inner class RingGattManager(context: Context) : BleManager(context) {
        private val serviceUuid = UUID.fromString(ProtocolConstants.SERVICE_UUID)
        private val notifyCharacteristics = ArrayList<BluetoothGattCharacteristic>()
        private val writeCharacteristics = ArrayList<BluetoothGattCharacteristic>()

        override fun isRequiredServiceSupported(gatt: BluetoothGatt): Boolean {
            notifyCharacteristics.clear()
            writeCharacteristics.clear()
            val service = gatt.getService(serviceUuid)
            if (service == null) {
                log("CHAN", "service $serviceUuid NOT FOUND; available=${gatt.services.map { it.uuid }}")
                return false
            }
            // Q2 ruling: discover TX/RX dynamically by properties instead of hardcoding characteristic UUIDs
            for (characteristic in service.characteristics) {
                val props = characteristic.properties
                if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                    notifyCharacteristics.add(characteristic)
                    log("CHAN", "RX(notify) uuid=${characteristic.uuid} props=0x${props.toString(16)}")
                } else if (!writeCharacteristics.contains(characteristic)) {
                    writeCharacteristics.add(characteristic)
                    log("CHAN", "TX(write)  uuid=${characteristic.uuid} props=0x${props.toString(16)}")
                }
            }
            return notifyCharacteristics.isNotEmpty() && writeCharacteristics.isNotEmpty()
        }

        override fun initialize() {
            for (notifyChar in notifyCharacteristics) {
                setNotificationCallback(notifyChar).with { _, data ->
                    val bytes = data.value
                    if (bytes != null) {
                        log("RX", "<< (${bytes.size}B) ${bytes.toHexString()}")
                        _incomingPackets.tryEmit(bytes)
                    }
                }
                enableNotifications(notifyChar).enqueue()
            }
        }

        override fun onServicesInvalidated() {
            notifyCharacteristics.clear()
            writeCharacteristics.clear()
        }

        suspend fun writeRaw(packet: ByteArray): Boolean {
            val target = writeCharacteristics.firstOrNull() ?: run {
                log("TX", "FAIL no write channel for ${packet.toHexString()}")
                return false
            }
            val writeType = if ((target.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }
            return try {
                log("TX", ">> (${packet.size}B, wt=$writeType) ${packet.toHexString()}")
                writeCharacteristic(target, packet, writeType).suspend()
                true
            } catch (t: Throwable) {
                log("TX", "ERR ${t.javaClass.simpleName}: ${t.message}")
                false
            }
        }
    }
}
