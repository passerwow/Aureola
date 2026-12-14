package com.luckring.self.ble

import com.luckring.self.protocol.ProtocolConstants
import com.luckring.self.protocol.u16le
import com.luckring.self.protocol.u8
import java.nio.charset.StandardCharsets

private const val ADV_MODEL_LEN = 2
private const val ADV_VERSION_OFFSET = 11
private const val ADV_VERSION_LEN = 3
private const val ADV_DEVTYPE_OFFSET = 15
private const val ADV_DEVTYPE_LEN = 2
private const val ADV_ALT_MANUFACTURER_LEN = 22
private const val ADV_FALLBACK_SCAN_START = 10
private const val ADV_FALLBACK_MARKER = 0x19
private const val ADV_FALLBACK_DEFAULT_INDEX = 13

/**
 * Parses BLE scan advertisement fields matching `K6ManufacturerInfo.java:23-164` and spec 3.1.3.
 * Pure Kotlin with no Android `ScanRecord` dependency so it is unit-testable on the JVM.
 */
fun parseAdvertisement(
    serviceUuids: List<String>,
    manufacturerEntryCount: Int,
    manufacturerPid: Int?,
    manufacturerData: ByteArray?,
    rawScanBytes: ByteArray,
    address: String,
    name: String?,
    rssi: Int,
): ScannedRing? {
    val firstUuid = serviceUuids.firstOrNull() ?: return null
    if (!firstUuid.equals(ProtocolConstants.SERVICE_UUID, ignoreCase = true)) return null
    if (manufacturerEntryCount != 1 || manufacturerPid == null || manufacturerData == null) return null

    // K6ManufacturerInfo splits pid big-endian: high byte = batteryStatus, low byte = battery
    val battery = manufacturerPid and ProtocolConstants.BYTE_MASK
    val batteryStatus = (manufacturerPid ushr 8) and ProtocolConstants.BYTE_MASK

    val modelHex = if (manufacturerData.size >= ADV_MODEL_LEN) {
        "%04X".format(manufacturerData.u16le(0))
    } else {
        ""
    }

    val versionInfo = if (manufacturerData.size >= ADV_VERSION_OFFSET + ADV_VERSION_LEN) {
        String(manufacturerData, ADV_VERSION_OFFSET, ADV_VERSION_LEN, StandardCharsets.UTF_8)
    } else {
        ""
    }

    val devType = parseDevType(manufacturerData, rawScanBytes)

    return ScannedRing(
        address = address,
        name = name?.takeIf { it.isNotBlank() } ?: modelHex.ifBlank { address },
        rssi = rssi,
        pid = manufacturerPid,
        modelHex = modelHex,
        firmwareHint = versionInfo,
        batteryHint = battery,
        batteryStatus = batteryStatus,
        devType = devType,
    )
}

private fun parseDevType(manufacturerData: ByteArray, rawScanBytes: ByteArray): Int {
    // Primary path: UTF-8 digits at M[15..16] with '_' stripped
    if (manufacturerData.size >= ADV_DEVTYPE_OFFSET + ADV_DEVTYPE_LEN) {
        val raw = String(manufacturerData, ADV_DEVTYPE_OFFSET, ADV_DEVTYPE_LEN, StandardCharsets.UTF_8)
            .replace("_", "")
        raw.toIntOrNull()?.let { return it }
    }
    // Fallback 1: M.size == 22 -> single UTF-8 digit at M[15]
    if (manufacturerData.size == ADV_ALT_MANUFACTURER_LEN) {
        val single = String(manufacturerData, ADV_DEVTYPE_OFFSET, 1, StandardCharsets.UTF_8)
        single.toIntOrNull()?.let { return it }
    }
    // Fallback 2: scan raw advertising bytes from offset 10 for marker 0x19, read u16le after it
    var markerIdx = ADV_FALLBACK_DEFAULT_INDEX
    for (i in ADV_FALLBACK_SCAN_START until rawScanBytes.size) {
        if (rawScanBytes.u8(i) == ADV_FALLBACK_MARKER) {
            markerIdx = i
            break
        }
    }
    return if (markerIdx + 2 < rawScanBytes.size) {
        rawScanBytes.u16le(markerIdx + 1)
    } else {
        0
    }
}
