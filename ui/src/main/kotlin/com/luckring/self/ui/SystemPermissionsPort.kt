package com.luckring.self.ui

import kotlinx.coroutines.flow.StateFlow

data class SystemPermissionSnapshot(
    val bluetoothGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val batteryOptimizationIgnored: Boolean = false,
)

/**
 * Port bridging `:ui` system permission status page to Android runtime permission launchers in `:app`.
 */
interface SystemPermissionsPort {
    val state: StateFlow<SystemPermissionSnapshot>
    fun onRequestBluetooth()
    fun onRequestNotifications()
    fun onOpenBatterySettings()
    fun onOpenAppSettings()
}
