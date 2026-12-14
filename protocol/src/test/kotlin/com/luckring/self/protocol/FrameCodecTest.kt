package com.luckring.self.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FrameCodecTest {

    @Test
    fun `dataLen 0 produces single packet with totalPage 0 and round-trips`() {
        assertEquals(0, pageCount(0, DataType.DEVINFO))
        val packets = encode(devType = 1, cmd = Cmd.SEND_NO_ACK, dataType = DataType.DEVINFO, payload = ByteArray(0))
        assertEquals(1, packets.size)
        assertEquals(
            "00 01 00 00 03 02 00 00 00 00 00 00 00 00 00 00 00 00 00 00",
            packets[0].toHexString(),
        )

        val decoded = decodeAll(packets)
        assertEquals(1, decoded.size)
        assertEquals(DataType.DEVINFO, decoded[0].dataType)
        assertEquals(0, decoded[0].dataLen)
        assertEquals(0, decoded[0].data.size)
        assertEquals(Cmd.APP_ACK, decoded[0].cmd)
    }

    @Test
    fun `single heart rate packet matches exact little-endian header fixture`() {
        val raw = "00 02 00 05 02 07 00 00 01 00 48 00 00 00 00 00 00 00 00 00".hexToBytes()
        val decoded = decodeAll(listOf(raw))
        assertEquals(1, decoded.size)
        val f = decoded[0]
        assertEquals(2, f.devType)
        assertEquals(0, f.totalPages)
        assertEquals(5, f.n)
        assertEquals(DataType.REAL_HEART, f.dataType)
        assertEquals(1, f.dataLen)
        assertEquals(72, f.data.u8(0))
        assertTrue(f.requiresAckReply)
    }

    @Test
    fun `dataLen 10 boundary stays single packet with totalPage 0`() {
        val payload = "01 02 03 04 05 06 07 08 09 0A".hexToBytes()
        assertEquals(0, pageCount(10, DataType.HISTORY_HEART))

        val packets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.HISTORY_HEART, payload = payload)
        assertEquals(1, packets.size)
        assertEquals(0, packets[0].u8(0))
        assertEquals(0, packets[0].u8(2))
        assertEquals(10, packets[0].u16le(8))

        val decoded = decodeAll(packets)
        assertEquals(1, decoded.size)
        assertArrayEquals(payload, decoded[0].data)
    }

    @Test
    fun `dataLen 11 splits into head plus 1 continuation packet with offset starting at 10`() {
        val payload = "00 01 02 03 04 05 06 07 08 09 AA".hexToBytes()
        assertEquals(1, pageCount(11, DataType.HISTORY_HEART))

        val packets = encode(devType = 3, cmd = Cmd.SEND, dataType = DataType.HISTORY_HEART, payload = payload)
        assertEquals(2, packets.size)
        // Head packet: [0]=0, [1]=devType(3), [2]=totalPage(1), [8..9]=11 LE (0B 00)
        assertEquals(0, packets[0].u8(0))
        assertEquals(3, packets[0].u8(1))
        assertEquals(1, packets[0].u8(2))
        assertEquals(0x0B, packets[0].u8(8))
        assertEquals(0x00, packets[0].u8(9))
        // Continuation packet: [0]=seq(1), [1]=payload[10]=0xAA (no 10-byte header)
        assertEquals(1, packets[1].u8(0))
        assertEquals(0xAA, packets[1].u8(1))

        val decoded = decodeAll(packets)
        assertEquals(1, decoded.size)
        assertArrayEquals(payload, decoded[0].data)
    }

    @Test
    fun `dataLen 30 produces totalPage 2 and round-trips`() {
        val payload = ByteArray(30) { (it * 3 + 1).toByte() }
        assertEquals(2, pageCount(30, DataType.HISTORY_SPORT))
        val packets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.HISTORY_SPORT, payload = payload)
        assertEquals(3, packets.size)
        assertEquals(2, packets[0].u8(2))

        val decoded = decodeAll(packets)
        assertEquals(1, decoded.size)
        assertArrayEquals(payload, decoded[0].data)
    }

    @Test
    fun `dataLen 100 produces 6 packets totalPage 5 and round-trips`() {
        val payload = ByteArray(100) { it.toByte() }
        assertEquals(5, pageCount(100, DataType.HISTORY_HEART))
        val packets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.HISTORY_HEART, payload = payload)
        assertEquals(6, packets.size)

        val decoded = decodeAll(packets)
        assertEquals(1, decoded.size)
        assertArrayEquals(payload, decoded[0].data)
    }

    @Test
    fun `dataLen 181 produces 10 packets totalPage 9 and round-trips`() {
        // 10 + 9 * 19 = 181
        val payload = ByteArray(181) { (it xor 0x5A).toByte() }
        assertEquals(9, pageCount(181, DataType.SLEEP))
        val packets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.SLEEP, payload = payload)
        assertEquals(10, packets.size)

        val decoded = decodeAll(packets)
        assertEquals(1, decoded.size)
        assertArrayEquals(payload, decoded[0].data)
    }

    @Test
    fun `dataLen 300 produces totalPage 16 and round-trips byte for byte`() {
        // 10 + 15 * 19 + 5 = 300 -> 16 continuation pages, 17 packets total
        val payload = ByteArray(300) { ((it * 7 + 13) and 0xFF).toByte() }
        assertEquals(16, pageCount(300, DataType.HISTORY_HEART))
        val packets = encode(devType = 4, cmd = Cmd.SEND, dataType = DataType.HISTORY_HEART, payload = payload)
        assertEquals(17, packets.size)
        assertEquals(16, packets[0].u8(2))
        assertEquals(300, packets[0].u16le(8))

        val decoded = decodeAll(packets)
        assertEquals(1, decoded.size)
        assertArrayEquals(payload, decoded[0].data)
    }

    @Test
    fun `sequence jump triggers error and decoder recovers on next head packet`() {
        val payload = ByteArray(100) { it.toByte() }
        val packets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.HISTORY_HEART, payload = payload)
        val frames = ArrayList<Frame>()
        val errors = ArrayList<String>()
        val decoder = FrameDecoder(onFrame = { frames.add(it) }, onError = { errors.add(it) })

        decoder.feed(packets[0])
        decoder.feed(packets[2]) // Skip continuation 1
        assertEquals(0, frames.size)
        assertEquals(1, errors.size)

        // Recovery: a subsequent valid single packet still decodes cleanly
        val okPackets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.REAL_HEART, payload = byteArrayOf(68))
        decoder.feed(okPackets[0])
        assertEquals(1, frames.size)
        assertEquals(68, frames[0].data.u8(0))
    }

    @Test
    fun `missing head packet triggers error`() {
        val orphanCont = "01 11 22 33 44 55 66 77 88 99 AA BB CC DD EE FF 00 11 22 33".hexToBytes()
        var err: String? = null
        val decoder = FrameDecoder(onFrame = { fail("Should not emit frame") }, onError = { err = it })
        decoder.feed(orphanCont)
        assertNotNull(err)
    }

    @Test
    fun `malformed headers and short packets trigger error without crashing`() {
        val errors = ArrayList<String>()
        val decoder = FrameDecoder(onFrame = { fail("Should not emit frame") }, onError = { errors.add(it) })

        decoder.feed(ByteArray(0))
        decoder.feed("00 01 00".hexToBytes()) // head < 10 bytes
        // totalPage=0 but dataLen=20 (>10)
        decoder.feed("00 01 00 00 02 08 00 00 14 00 00 00 00 00 00 00 00 00 00 00".hexToBytes())
        // totalPage=2 but dataLen=5 (<=10)
        decoder.feed("00 01 02 00 02 08 00 00 05 00 01 02 03 04 05 00 00 00 00 00".hexToBytes())

        assertEquals(4, errors.size)
    }

    @Test
    fun `large watchface dataType 131 over 255 pages uses 0xFE and 0xFF and round-trips`() {
        // 5000 bytes: (5000 - 10) / 19 = 262.63 -> 263 continuation pages (> 255)
        val payload = ByteArray(5000) { ((it * 13 + 5) and 0xFF).toByte() }
        val expectedPages = pageCount(5000, DataType.WATCH_FACE_SYNC)
        assertEquals(263, expectedPages)

        val packets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.WATCH_FACE_SYNC, payload = payload)
        assertEquals(264, packets.size)
        assertEquals(0xFF, packets[0].u8(2))
        assertEquals(1, packets[1].u8(0))
        assertEquals(253, packets[253].u8(0))
        assertEquals(0xFE, packets[254].u8(0))
        assertEquals(0xFE, packets[262].u8(0))
        assertEquals(0xFF, packets[263].u8(0))

        val decoded = decodeAll(packets)
        assertEquals(1, decoded.size)
        assertEquals(DataType.WATCH_FACE_SYNC, decoded[0].dataType)
        assertArrayEquals(payload, decoded[0].data)
    }

    @Test
    fun `outgoing encodeAck uses cmd 4 with little-endian dataLen 1 and status byte`() {
        val ackOk = encodeAck(devType = 2, dataType = DataType.HISTORY_HEART, n = 7, crcOk = true)
        assertEquals(
            "00 02 00 07 04 08 00 00 01 00 01 00 00 00 00 00 00 00 00 00",
            ackOk.toHexString(),
        )

        val ackBadCrc = encodeAck(devType = 2, dataType = DataType.HISTORY_HEART, n = 7, crcOk = false)
        assertEquals(AckCode.WIRE_CRC_WRONG, ackBadCrc[10])
    }

    @Test
    fun `incoming ACK decodes to cmd -99 with all status code mappings`() {
        val cases = listOf(
            AckCode.WIRE_SUCCESS to AckCode.SUCCESS,
            AckCode.WIRE_WRONG to AckCode.WRONG,
            AckCode.WIRE_CRC_WRONG to AckCode.CRC_WRONG,
            AckCode.WIRE_OVER to AckCode.OVER,
            99.toByte() to AckCode.NULL,
        )
        for ((wire, expectedInternal) in cases) {
            val pkt = encodeAck(devType = 1, dataType = DataType.TIME, n = 3, crcOk = true)
            pkt[10] = wire
            val decoded = decodeAll(listOf(pkt))
            assertEquals(1, decoded.size)
            assertTrue(decoded[0].isIncomingAck)
            assertEquals(Cmd.INTERNAL_ACK, decoded[0].cmd)
            assertEquals(DataType.TIME, decoded[0].dataType)
            assertEquals(expectedInternal, decoded[0].data[0])
        }
    }

    @Test
    fun `MOTION_DATA 144 decodes with APP_NO_ACK instead of APP_ACK`() {
        val packets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.MOTION_DATA, payload = "01 02 03".hexToBytes())
        val decoded = decodeAll(packets)
        assertEquals(1, decoded.size)
        assertEquals(Cmd.APP_NO_ACK, decoded[0].cmd)
        assertFalse(decoded[0].requiresAckReply)
    }

    @Test
    fun `heartbeat and devInfo request match Q3 and Q4 exact wire frames`() {
        val hb = encodeHeartbeat(devType = 1)
        assertEquals(1, hb.size)
        assertEquals(
            "00 01 00 00 03 06 00 00 00 00 00 00 00 00 00 00 00 00 00 00",
            hb[0].toHexString(),
        )

        val devReq = encodeDevInfoRequest(devType = 1)
        assertEquals(1, devReq.size)
        assertEquals(
            "00 01 00 00 03 02 00 00 00 00 00 00 00 00 00 00 00 00 00 00",
            devReq[0].toHexString(),
        )

        val devSync = encodeDevSyncRequest(devType = 1)
        assertEquals(1, devSync.size)
        assertEquals(
            "00 01 00 00 03 09 00 00 00 00 00 00 00 00 00 00 00 00 00 00",
            devSync[0].toHexString(),
        )
    }

    @Test
    fun `CRC is disabled by default and enforced when ProtocolConfig checkCrc is true`() {
        val payload = "31 32 33 34 35 36 37 38 39".hexToBytes()

        // Default config: CRC bytes are 0 and tampered CRC is ignored
        val defaultPackets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.REAL_HEART, payload = payload)
        assertEquals(0, defaultPackets[0].u16le(6))
        defaultPackets[0][6] = 0xDE.toByte()
        assertEquals(1, decodeAll(defaultPackets, ProtocolConfig(checkCrc = false)).size)

        // Enabled config: CRC written little-endian (0x4B37 -> 37 4B) and tampered CRC rejected
        val strictConfig = ProtocolConfig(checkCrc = true)
        val crcPackets = encode(devType = 1, cmd = Cmd.SEND, dataType = DataType.REAL_HEART, payload = payload, config = strictConfig)
        assertEquals(0x37, crcPackets[0].u8(6))
        assertEquals(0x4B, crcPackets[0].u8(7))
        assertEquals(1, decodeAll(crcPackets, strictConfig).size)

        crcPackets[0][6] = (crcPackets[0][6].toInt() xor 0xFF).toByte()
        var crcErr: String? = null
        val strictDecoder = FrameDecoder(
            config = strictConfig,
            onFrame = { fail("Tampered CRC should be rejected") },
            onError = { crcErr = it },
        )
        strictDecoder.feed(crcPackets[0])
        assertNotNull(crcErr)
    }

    private fun decodeAll(
        packets: List<ByteArray>,
        config: ProtocolConfig = ProtocolConfig(),
    ): List<Frame> {
        val out = ArrayList<Frame>()
        val decoder = FrameDecoder(
            config = config,
            onFrame = { out.add(it) },
            onError = { fail("Unexpected decode error: $it") },
        )
        packets.forEach { decoder.feed(it) }
        return out
    }
}
