package com.luckring.self.ui

import kotlinx.coroutines.flow.StateFlow

/**
 * Port bridging `:ui` backup/export controls to Android SAF document pickers in `:app`.
 */
interface BackupPort {
    val statusMessage: StateFlow<String>
    val busy: StateFlow<Boolean>
    val localSummaryText: StateFlow<String>
    fun onRefreshLocalSummary()
    fun onExportDatabase(startEpochSec: Long? = null, endEpochSec: Long? = null, rangeTag: String = "all")
    fun onMergeDatabase(startEpochSec: Long? = null, endEpochSec: Long? = null, rangeTag: String = "all")
    fun onImportDatabase()
    fun onExportCsvZip(startEpochSec: Long? = null, endEpochSec: Long? = null, rangeTag: String = "all")
    fun onClearStatus()
}
