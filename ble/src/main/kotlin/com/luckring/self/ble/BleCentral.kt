package com.luckring.self.ble

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Public BLE transport boundary for the `:ble` module.
 * Third-party BLE library types stay strictly internal behind this interface.
 */
interface BleCentral {
    val connectionState: StateFlow<BleConnectionState>
    val scannedDevices: StateFlow<List<ScannedRing>>
    val incomingPackets: SharedFlow<ByteArray>

    fun startScan()
    fun stopScan()
    fun connect(mac: String, autoConnect: Boolean = false)
    fun disconnect()
    suspend fun writePacket(packet: ByteArray): Boolean
}
