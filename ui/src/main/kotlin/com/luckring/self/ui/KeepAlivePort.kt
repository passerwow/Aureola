package com.luckring.self.ui

import kotlinx.coroutines.flow.StateFlow

/** Bridge between `:ui` and `:service` foreground keep-alive controls (keeps `:ui` decoupled from `:service`). */
interface KeepAlivePort {
    val running: StateFlow<Boolean>
    val lastBackgroundSync: StateFlow<String>
    val batteryOptimizationIgnored: StateFlow<Boolean>
    fun onToggleKeepAlive(enabled: Boolean)
    fun onOpenBatterySettings()
}
