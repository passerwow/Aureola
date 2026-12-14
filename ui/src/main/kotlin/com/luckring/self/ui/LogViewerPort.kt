package com.luckring.self.ui

import kotlinx.coroutines.flow.StateFlow

/** Keeps `:ui` decoupled from `:app`'s FileProvider/DiagnosticLogStore implementation. */
interface LogViewerPort {
    val lines: StateFlow<List<String>>
    fun onExport()
    fun onCopy()
    fun onClear()
}
