package com.luckring.self.protocol

/**
 * Computes continuation packet count for a payload of [dataLen] bytes.
 * Head packet carries up to 10 bytes; each continuation packet carries up to 19 bytes.
 * Matches `CEProtocolB.getPageNumber`.
 */
fun pageCount(dataLen: Int, dataType: Int): Int {
    require(dataLen >= 0) { "dataLen must be non-negative: $dataLen" }
    if (dataLen <= ProtocolConstants.FIRST_PAYLOAD_CAPACITY) return 0
    val rest = dataLen - ProtocolConstants.FIRST_PAYLOAD_CAPACITY
    var pages = rest / ProtocolConstants.CONT_PAYLOAD_CAPACITY
    if (rest % ProtocolConstants.CONT_PAYLOAD_CAPACITY > 0) pages++
    return if (dataType == DataType.WATCH_FACE_SYNC || pages <= ProtocolConstants.MAX_NORMAL_PAGES) {
        pages
    } else {
        ProtocolConstants.MAX_NORMAL_PAGES
    }
}

/**
 * Encodes a payload into one or more 20-byte packets using exact `CEProtocolB` wire layout:
 * - Head packet: `[0]=0, [1]=devType, [2]=min(pages,255), [3]=n, [4]=cmd, [5]=dataType, [6..7]=crc LE, [8..9]=dataLen LE, [10..19]=payload[0..9]`
 * - Continuation packet `i` (`1..pages`): `[0]=seq (or 0xFE/0xFF for large 131), [1..19]=payload[10+(i-1)*19 .. +19)`
 */
fun encode(
    devType: Int,
    cmd: Int,
    dataType: Int,
    payload: ByteArray = ByteArray(0),
    n: Int = 0,
    config: ProtocolConfig = ProtocolConfig(),
): List<ByteArray> {
    val dataLen = payload.size
    require(dataLen <= ProtocolConstants.MAX_DATA_LEN) {
        "Payload exceeds 16-bit dataLen limit: $dataLen"
    }
    val pages = pageCount(dataLen, dataType)
    val crc = if (config.checkCrc) crc16Modbus(payload) else 0
    val packets = ArrayList<ByteArray>(pages + 1)

    val head = ByteArray(ProtocolConstants.PACKET_SIZE)
    head[0] = ProtocolConstants.HEAD_PACKET_MARKER.toByte()
    head[1] = (devType and ProtocolConstants.BYTE_MASK).toByte()
    head[2] = (if (pages > ProtocolConstants.MAX_NORMAL_PAGES) ProtocolConstants.MAX_NORMAL_PAGES else pages).toByte()
    head[3] = (n and ProtocolConstants.BYTE_MASK).toByte()
    head[4] = (cmd and ProtocolConstants.BYTE_MASK).toByte()
    head[5] = (dataType and ProtocolConstants.BYTE_MASK).toByte()
    head.putU16le(6, crc)
    head.putU16le(8, dataLen)
    val firstCopy = minOf(ProtocolConstants.FIRST_PAYLOAD_CAPACITY, dataLen)
    if (firstCopy > 0) {
        payload.copyInto(head, destinationOffset = ProtocolConstants.HEAD_LEN, startIndex = 0, endIndex = firstCopy)
    }
    packets.add(head)

    val isLargeWatchFace = dataType == DataType.WATCH_FACE_SYNC && pages > ProtocolConstants.MAX_NORMAL_PAGES
    for (i in 1..pages) {
        val cont = ByteArray(ProtocolConstants.PACKET_SIZE)
        cont[0] = when {
            !isLargeWatchFace -> i.toByte()
            i >= pages -> ProtocolConstants.LARGE_CONT_INDEX_LAST.toByte()
            i >= ProtocolConstants.LARGE_CONT_INDEX_THRESHOLD -> ProtocolConstants.LARGE_CONT_INDEX_MID.toByte()
            else -> i.toByte()
        }
        val srcOff = ProtocolConstants.FIRST_PAYLOAD_CAPACITY + (i - 1) * ProtocolConstants.CONT_PAYLOAD_CAPACITY
        val copyLen = minOf(ProtocolConstants.CONT_PAYLOAD_CAPACITY, dataLen - srcOff)
        if (copyLen > 0) {
            payload.copyInto(
                destination = cont,
                destinationOffset = ProtocolConstants.CONT_HEADER_LEN,
                startIndex = srcOff,
                endIndex = srcOff + copyLen,
            )
        }
        packets.add(cont)
    }
    return packets
}

/**
 * Encodes an App→Ring ACK packet (E4, CEProtocolB:166-182).
 * Wire cmd is 4 (REQUEST), dataLen=1 (little-endian), payload[0]=1 (ok) or 3 (CRC mismatch).
 */
fun encodeAck(
    devType: Int,
    dataType: Int,
    n: Int = 0,
    crcOk: Boolean = true,
): ByteArray {
    val packet = ByteArray(ProtocolConstants.PACKET_SIZE)
    packet[0] = ProtocolConstants.HEAD_PACKET_MARKER.toByte()
    packet[1] = (devType and ProtocolConstants.BYTE_MASK).toByte()
    packet[2] = 0
    packet[3] = (n and ProtocolConstants.BYTE_MASK).toByte()
    packet[4] = Cmd.ACK_WIRE.toByte()
    packet[5] = (dataType and ProtocolConstants.BYTE_MASK).toByte()
    packet.putU16le(6, 0)
    packet.putU16le(8, 1)
    packet[10] = if (crcOk) AckCode.WIRE_SUCCESS else AckCode.WIRE_CRC_WRONG
    return packet
}

/** Q3: Heartbeat is SEND_NO_ACK (3) + SLEEP (6) with empty payload. */
fun encodeHeartbeat(devType: Int, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.SLEEP, payload = ByteArray(0), n = n)

/** Q4: DEVINFO request is SEND_NO_ACK (3) + DEVINFO (2) with empty payload. */
fun encodeDevInfoRequest(devType: Int, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.DEVINFO, payload = ByteArray(0), n = n)

/** Post-connect sync request (`K6SendDataManager.sendDATA_TYPE_DEV_SYNC`): SEND_NO_ACK (3) + DEV_SYNC (9). */
fun encodeDevSyncRequest(devType: Int, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.DEV_SYNC, payload = ByteArray(0), n = n)

/** Sport sync request (`K6SendDataManager.sendDATA_TYPE_SPORT_SYNC`): SEND_NO_ACK (3) + REAL_SPORT (4). */
fun encodeSportSyncRequest(devType: Int = 1, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.REAL_SPORT, payload = ByteArray(0), n = n)

/** History sport request: SEND_NO_ACK (3) + HISTORY_SPORT (5). */
fun encodeHistorySportRequest(devType: Int = 1, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.HISTORY_SPORT, payload = ByteArray(0), n = n)

/** History heart rate request: SEND_NO_ACK (3) + HISTORY_HEART (8). */
fun encodeHistoryHeartRequest(devType: Int = 1, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.HISTORY_HEART, payload = ByteArray(0), n = n)

/** History SpO2 request: SEND_NO_ACK (3) + HISTORY_O2 (40). */
fun encodeHistorySpo2Request(devType: Int = 1, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.HISTORY_O2, payload = ByteArray(0), n = n)

/** Alarm list read-back request (`K6SendDataManager.reqDATA_TYPE_ALARM`): SEND_NO_ACK (3) + ALARM (106). */
fun encodeAlarmListRequest(devType: Int = 1, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.ALARM, payload = ByteArray(0), n = n)

/** History temperature request: SEND_NO_ACK (3) + HISTORY_TEMP (47). */
fun encodeHistoryTempRequest(devType: Int = 1, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.HISTORY_TEMP, payload = ByteArray(0), n = n)

/** History HRV request: SEND_NO_ACK (3) + HISTORY_HRV (42). */
fun encodeHistoryHrvRequest(devType: Int = 1, n: Int = 0): List<ByteArray> =
    encode(devType = devType, cmd = Cmd.SEND_NO_ACK, dataType = DataType.HISTORY_HRV, payload = ByteArray(0), n = n)

/**
 * Stateful decoder matching `CEProtocolB.Analysis` semantics.
 * Feeds raw 20-byte BLE notification packets and emits complete frames or error messages.
 */
class FrameDecoder(
    private val config: ProtocolConfig = ProtocolConfig(),
    private val onFrame: (Frame) -> Unit,
    private val onError: (String) -> Unit,
) {
    private var pending: Frame? = null
    private var receivedPages: Int = 0

    fun reset() {
        pending = null
        receivedPages = 0
    }

    fun feed(packet: ByteArray) {
        if (packet.isEmpty()) {
            onError("Empty packet")
            return
        }
        if (packet.u8(0) == ProtocolConstants.HEAD_PACKET_MARKER) {
            handleHeadPacket(packet)
        } else {
            handleContinuationPacket(packet)
        }
    }

    private fun handleHeadPacket(packet: ByteArray) {
        if (packet.size < ProtocolConstants.HEAD_LEN) {
            onError("Head packet too short: ${packet.size}")
            return
        }
        val devType = packet.u8(1)
        val totalPages = packet.u8(2)
        val n = packet.u8(3)
        val cmdLow = packet.u8(4) and ProtocolConstants.CMD_LOW_NIBBLE_MASK
        val dataType = packet.u8(5)

        // Incoming ACK from device (E4, CEProtocolB:66-74)
        if (cmdLow == Cmd.REQUEST) {
            if (packet.size <= ProtocolConstants.HEAD_LEN) {
                onError("ACK packet missing status byte")
                return
            }
            val mappedStatus = convertAckWire(packet[ProtocolConstants.HEAD_LEN])
            onFrame(
                Frame(
                    devType = devType,
                    totalPages = 0,
                    n = n,
                    cmd = Cmd.INTERNAL_ACK,
                    dataType = dataType,
                    crc = 0,
                    dataLen = 1,
                    data = byteArrayOf(mappedStatus),
                ),
            )
            return
        }

        val crc = if (config.checkCrc) packet.u16le(6) else 0
        val dataLen = packet.u16le(8)

        if (totalPages == 0) {
            if (dataLen > ProtocolConstants.FIRST_PAYLOAD_CAPACITY) {
                onError("Malformed single packet: totalPages=0 but dataLen=$dataLen")
                reset()
                return
            }
            if (packet.size < ProtocolConstants.HEAD_LEN + dataLen) {
                onError("Single packet truncated: size=${packet.size}, dataLen=$dataLen")
                reset()
                return
            }
            val data = packet.copyOfRange(ProtocolConstants.HEAD_LEN, ProtocolConstants.HEAD_LEN + dataLen)
            val frame = Frame(
                devType = devType,
                totalPages = 0,
                n = n,
                cmd = resolvedAppCmd(dataType),
                dataType = dataType,
                crc = crc,
                dataLen = dataLen,
                data = data,
            )
            reset()
            emitWithOptionalCrcCheck(frame)
            return
        }

        if (dataLen <= ProtocolConstants.FIRST_PAYLOAD_CAPACITY) {
            onError("Malformed multi-packet head: totalPages=$totalPages but dataLen=$dataLen")
            reset()
            return
        }
        if (packet.size < ProtocolConstants.PACKET_SIZE) {
            onError("Multi-packet head truncated: size=${packet.size}")
            reset()
            return
        }

        val buf = ByteArray(dataLen)
        packet.copyInto(
            destination = buf,
            destinationOffset = 0,
            startIndex = ProtocolConstants.HEAD_LEN,
            endIndex = ProtocolConstants.PACKET_SIZE,
        )
        pending = Frame(
            devType = devType,
            totalPages = totalPages,
            n = n,
            cmd = cmdLow,
            dataType = dataType,
            crc = crc,
            dataLen = dataLen,
            data = buf,
        )
        receivedPages = 0
    }

    private fun handleContinuationPacket(packet: ByteArray) {
        val current = pending
        if (current == null) {
            onError("Missing head packet; received continuation seq=${packet.u8(0)}")
            return
        }
        if (packet.size <= ProtocolConstants.CONT_HEADER_LEN) {
            onError("Continuation packet too short: ${packet.size}")
            reset()
            return
        }

        val seq = packet.u8(0)
        val isLargeWatchFace = current.dataType == DataType.WATCH_FACE_SYNC &&
            current.totalPages == ProtocolConstants.MAX_NORMAL_PAGES
        val expectedNext = receivedPages + 1

        val isFinalChunk: Boolean
        if (isLargeWatchFace && receivedPages >= ProtocolConstants.LARGE_CONT_INDEX_THRESHOLD - 1) {
            when (seq) {
                ProtocolConstants.LARGE_CONT_INDEX_MID -> isFinalChunk = false
                ProtocolConstants.LARGE_CONT_INDEX_LAST -> isFinalChunk = true
                else -> {
                    onError("Large packet unexpected marker: $seq")
                    reset()
                    return
                }
            }
        } else {
            if (seq != expectedNext) {
                onError("Sequence jump: expected=$expectedNext, actual=$seq")
                reset()
                return
            }
            isFinalChunk = !isLargeWatchFace && expectedNext >= current.totalPages
        }

        val dstOff = ProtocolConstants.FIRST_PAYLOAD_CAPACITY + receivedPages * ProtocolConstants.CONT_PAYLOAD_CAPACITY
        val remaining = current.dataLen - dstOff
        if (remaining <= 0) {
            onError("Continuation overflow: dstOff=$dstOff, dataLen=${current.dataLen}")
            reset()
            return
        }
        val copyLen = minOf(ProtocolConstants.CONT_PAYLOAD_CAPACITY, remaining)
        if (packet.size < ProtocolConstants.CONT_HEADER_LEN + copyLen) {
            onError("Continuation packet truncated: size=${packet.size}, need=${copyLen + 1}")
            reset()
            return
        }
        packet.copyInto(
            destination = current.data,
            destinationOffset = dstOff,
            startIndex = ProtocolConstants.CONT_HEADER_LEN,
            endIndex = ProtocolConstants.CONT_HEADER_LEN + copyLen,
        )
        receivedPages++

        val completed = isFinalChunk || (isLargeWatchFace && dstOff + copyLen >= current.dataLen)
        if (completed) {
            val finished = current.copy(cmd = resolvedAppCmd(current.dataType))
            reset()
            emitWithOptionalCrcCheck(finished)
        }
    }

    private fun resolvedAppCmd(dataType: Int): Int =
        if (dataType == DataType.MOTION_DATA) Cmd.APP_NO_ACK else Cmd.APP_ACK

    private fun emitWithOptionalCrcCheck(frame: Frame) {
        if (config.checkCrc) {
            val expected = crc16Modbus(frame.data)
            if (expected != frame.crc) {
                onError("CRC mismatch: expected=0x${expected.toString(16)}, actual=0x${frame.crc.toString(16)}")
                return
            }
        }
        onFrame(frame)
    }
}
