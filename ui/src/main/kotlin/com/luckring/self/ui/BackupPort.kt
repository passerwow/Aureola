package com.luckring.self.ui

import kotlinx.coroutines.flow.StateFlow

/**
 * Port bridging `:ui` backup/export controls to Android SAF document pickers in `:app`.
 */
interface BackupPort {
    val statusMessage: StateFlow<String>
    val busy: StateFlow<Boolean>
    fun onExportDatabase()
    fun onImportDatabase()
    fun onExportCsvZip()
    fun onClearStatus()
}
