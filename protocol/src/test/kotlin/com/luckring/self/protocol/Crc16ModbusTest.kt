package com.luckring.self.protocol

import org.junit.Assert.assertEquals
import org.junit.Test

class Crc16ModbusTest {

    @Test
    fun `standard MODBUS test vector 123456789 equals 0x4B37`() {
        val vector = "31 32 33 34 35 36 37 38 39".hexToBytes()
        assertEquals(0x4B37, crc16Modbus(vector))
    }

    @Test
    fun `empty payload returns initial value 0xFFFF`() {
        assertEquals(0xFFFF, crc16Modbus(ByteArray(0)))
    }

    @Test
    fun `slice offset and length match full sub-array CRC`() {
        val full = "AA BB 31 32 33 34 35 36 37 38 39 CC".hexToBytes()
        assertEquals(0x4B37, crc16Modbus(full, off = 2, len = 9))
    }
}
