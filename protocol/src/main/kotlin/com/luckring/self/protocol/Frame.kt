package com.luckring.self.protocol

/**
 * Runtime protocol toggles.
 *
 * [checkCrc] defaults to false to match the original LuckRing 2.0.2 app, where
 * `CEDevData.figureCrc16()` always returns 0 and `CEProtocolB` never checks incoming CRC.
 */
data class ProtocolConfig(
    val checkCrc: Boolean = false,
)

enum class AckStatus(val internalCode: Byte) {
    SUCCESS(AckCode.SUCCESS),
    WRONG(AckCode.WRONG),
    CRC_WRONG(AckCode.CRC_WRONG),
    OVER(AckCode.OVER),
    UNKNOWN(AckCode.NULL);

    companion object {
        fun fromInternalCode(code: Byte): AckStatus = when (code) {
            AckCode.SUCCESS -> SUCCESS
            AckCode.WRONG -> WRONG
            AckCode.CRC_WRONG -> CRC_WRONG
            AckCode.OVER -> OVER
            else -> UNKNOWN
        }
    }
}

fun convertAckWire(wireByte: Byte): Byte = when (wireByte) {
    AckCode.WIRE_SUCCESS -> AckCode.SUCCESS
    AckCode.WIRE_WRONG -> AckCode.WRONG
    AckCode.WIRE_CRC_WRONG -> AckCode.CRC_WRONG
    AckCode.WIRE_OVER -> AckCode.OVER
    else -> AckCode.NULL
}

data class Frame(
    val devType: Int,
    val totalPages: Int,
    val n: Int,
    val cmd: Int,
    val dataType: Int,
    val crc: Int,
    val dataLen: Int,
    val data: ByteArray,
) {
    val isIncomingAck: Boolean get() = cmd == Cmd.INTERNAL_ACK
    val requiresAckReply: Boolean get() = cmd == Cmd.APP_ACK

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Frame) return false
        return devType == other.devType &&
            totalPages == other.totalPages &&
            n == other.n &&
            cmd == other.cmd &&
            dataType == other.dataType &&
            crc == other.crc &&
            dataLen == other.dataLen &&
            data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = devType
        result = 31 * result + totalPages
        result = 31 * result + n
        result = 31 * result + cmd
        result = 31 * result + dataType
        result = 31 * result + crc
        result = 31 * result + dataLen
        result = 31 * result + data.contentHashCode()
        return result
    }
}
