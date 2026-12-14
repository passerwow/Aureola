package com.luckring.self.protocol

fun ByteArray.u8(off: Int): Int = this[off].toInt() and ProtocolConstants.BYTE_MASK

fun ByteArray.u16le(off: Int): Int =
    (this[off].toInt() and ProtocolConstants.BYTE_MASK) or
        ((this[off + 1].toInt() and ProtocolConstants.BYTE_MASK) shl 8)

fun ByteArray.s16le(off: Int): Int = u16le(off).toShort().toInt()

fun ByteArray.u24le(off: Int): Int =
    (this[off].toInt() and ProtocolConstants.BYTE_MASK) or
        ((this[off + 1].toInt() and ProtocolConstants.BYTE_MASK) shl 8) or
        ((this[off + 2].toInt() and ProtocolConstants.BYTE_MASK) shl 16)

fun ByteArray.u32le(off: Int): Long =
    (this[off].toLong() and 0xFFL) or
        ((this[off + 1].toLong() and 0xFFL) shl 8) or
        ((this[off + 2].toLong() and 0xFFL) shl 16) or
        ((this[off + 3].toLong() and 0xFFL) shl 24)

fun ByteArray.u16be(off: Int): Int =
    ((this[off].toInt() and ProtocolConstants.BYTE_MASK) shl 8) or
        (this[off + 1].toInt() and ProtocolConstants.BYTE_MASK)

fun ByteArray.putU16le(off: Int, value: Int) {
    this[off] = (value and ProtocolConstants.BYTE_MASK).toByte()
    this[off + 1] = ((value ushr 8) and ProtocolConstants.BYTE_MASK).toByte()
}

fun ByteArray.putU32le(off: Int, value: Long) {
    this[off] = (value and 0xFFL).toByte()
    this[off + 1] = ((value ushr 8) and 0xFFL).toByte()
    this[off + 2] = ((value ushr 16) and 0xFFL).toByte()
    this[off + 3] = ((value ushr 24) and 0xFFL).toByte()
}

/** Parses a hex string (spaces/underscores/colons ignored) into raw bytes for fixtures and diagnostics. */
fun String.hexToBytes(): ByteArray {
    val clean = buildString(length) {
        for (ch in this@hexToBytes) {
            if (ch != ' ' && ch != '_' && ch != ':' && ch != '\n' && ch != '\r' && ch != '\t') {
                append(ch)
            }
        }
    }
    require(clean.length % 2 == 0) { "Hex string must have even length: ${clean.length}" }
    return ByteArray(clean.length / 2) { idx ->
        clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
    }
}

fun ByteArray.toHexString(separator: String = " "): String =
    joinToString(separator) { "%02X".format(it.toInt() and ProtocolConstants.BYTE_MASK) }
