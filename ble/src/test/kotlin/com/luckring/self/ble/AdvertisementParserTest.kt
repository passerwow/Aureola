package com.luckring.self.ble

import com.luckring.self.protocol.ProtocolConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AdvertisementParserTest {

    @Test
    fun `parses standard manufacturer advertisement with model, version, battery, and devType`() {
        val mData = ByteArray(18)
        // modelHex: 0x026A LE -> 6A 02 -> "026A"
        mData[0] = 0x6A
        mData[1] = 0x02
        // versionInfo at [11..13]: "1.2"
        "1.2".toByteArray().copyInto(mData, destinationOffset = 11)
        // devType at [15..16]: "_5" -> 5
        "_5".toByteArray().copyInto(mData, destinationOffset = 15)

        // pid = (status=1 << 8) | (battery=88) = 0x0158
        val ring = parseAdvertisement(
            serviceUuids = listOf(ProtocolConstants.SERVICE_UUID),
            manufacturerEntryCount = 1,
            manufacturerPid = 0x0158,
            manufacturerData = mData,
            rawScanBytes = ByteArray(31),
            address = "AA:BB:CC:DD:EE:FF",
            name = "LuckRing",
            rssi = -55,
        )

        assertNotNull(ring)
        assertEquals("026A", ring!!.modelHex)
        assertEquals("1.2", ring.firmwareHint)
        assertEquals(88, ring.batteryHint)
        assertEquals(1, ring.batteryStatus)
        assertEquals(5, ring.devType)
        assertEquals("LuckRing", ring.name)
    }

    @Test
    fun `falls back to single digit when manufacturerData length is 22`() {
        val mData = ByteArray(22)
        mData[0] = 0x18
        mData[1] = 0x06
        "2.0".toByteArray().copyInto(mData, destinationOffset = 11)
        // Make M[15..16] non-numeric ("7X") so primary fails and len==22 single digit at M[15] ('7') succeeds
        mData[15] = '7'.code.toByte()
        mData[16] = 'X'.code.toByte()

        val ring = parseAdvertisement(
            serviceUuids = listOf(ProtocolConstants.SERVICE_UUID.uppercase()),
            manufacturerEntryCount = 1,
            manufacturerPid = 0x0064,
            manufacturerData = mData,
            rawScanBytes = ByteArray(31),
            address = "11:22:33:44:55:66",
            name = null,
            rssi = -62,
        )

        assertNotNull(ring)
        assertEquals("0618", ring!!.modelHex)
        assertEquals(7, ring.devType)
        assertEquals("0618", ring.name)
    }

    @Test
    fun `falls back to 0x19 marker scan in raw advertisement bytes`() {
        val mData = ByteArray(14)
        mData[0] = 0x01
        mData[1] = 0x00
        "1.0".toByteArray().copyInto(mData, destinationOffset = 11)

        val raw = ByteArray(25)
        raw[16] = 0x19
        raw[17] = 0x04
        raw[18] = 0x00

        val ring = parseAdvertisement(
            serviceUuids = listOf(ProtocolConstants.SERVICE_UUID),
            manufacturerEntryCount = 1,
            manufacturerPid = 0x0050,
            manufacturerData = mData,
            rawScanBytes = raw,
            address = "11:22:33:44:55:66",
            name = "Ring",
            rssi = -70,
        )

        assertNotNull(ring)
        assertEquals(4, ring!!.devType)
    }

    @Test
    fun `rejects wrong service UUID or non-single manufacturer data`() {
        assertNull(
            parseAdvertisement(
                serviceUuids = listOf("0000180d-0000-1000-8000-00805f9b34fb"),
                manufacturerEntryCount = 1,
                manufacturerPid = 1,
                manufacturerData = ByteArray(18),
                rawScanBytes = ByteArray(31),
                address = "AA:BB:CC:DD:EE:FF",
                name = "Other",
                rssi = -50,
            ),
        )
        assertNull(
            parseAdvertisement(
                serviceUuids = listOf(ProtocolConstants.SERVICE_UUID),
                manufacturerEntryCount = 2,
                manufacturerPid = 1,
                manufacturerData = ByteArray(18),
                rawScanBytes = ByteArray(31),
                address = "AA:BB:CC:DD:EE:FF",
                name = "Other",
                rssi = -50,
            ),
        )
    }
}
