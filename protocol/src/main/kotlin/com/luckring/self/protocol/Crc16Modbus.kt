package com.luckring.self.protocol

/**
 * CRC-16/MODBUS (polynomial 0xA001, initial value 0xFFFF, reflected input/output).
 * Implemented directly in pure Kotlin to avoid pulling any dependency for 10 lines.
 */
fun crc16Modbus(
    data: ByteArray,
    off: Int = 0,
    len: Int = data.size - off,
): Int {
    require(off >= 0 && len >= 0 && off + len <= data.size) {
        "Invalid slice: off=$off, len=$len, size=${data.size}"
    }
    var crc = ProtocolConstants.CRC16_INIT
    for (i in off until off + len) {
        crc = crc xor (data[i].toInt() and ProtocolConstants.BYTE_MASK)
        repeat(8) {
            crc = if ((crc and 1) != 0) {
                (crc ushr 1) xor ProtocolConstants.CRC16_POLY
            } else {
                crc ushr 1
            }
        }
    }
    return crc and 0xFFFF
}
