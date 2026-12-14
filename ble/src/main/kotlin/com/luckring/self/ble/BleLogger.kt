package com.luckring.self.ble

/** Lightweight diagnostic logging hook so `:ble` stays decoupled from app file/UI storage. */
fun interface BleLogger {
    fun log(tag: String, message: String)

    companion object {
        val NO_OP: BleLogger = BleLogger { _, _ -> }
    }
}
