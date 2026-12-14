package com.luckring.self

import android.content.Context
import android.os.Build
import com.luckring.self.ble.BleLogger
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val MAX_UI_LINES = 500
private const val MAX_LOG_FILE_BYTES = 2L * 1024L * 1024L

/**
 * Records timestamped BLE/protocol diagnostics both in memory (for live on-screen viewing)
 * and on disk (`filesDir/logs/session.log`) for one-tap `.txt` export via FileProvider.
 */
class DiagnosticLogStore(context: Context) : BleLogger {
    private val logsDir = File(context.applicationContext.filesDir, "logs").apply { mkdirs() }
    private val sessionFile = File(logsDir, "session.log")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    private val fileStampFmt = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    private val lock = Any()
    private val ringBuffer = ArrayDeque<String>(MAX_UI_LINES)

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    override fun log(tag: String, message: String) {
        val line = "${LocalTime.now().format(timeFmt)} [$tag] $message"
        synchronized(lock) {
            if (ringBuffer.size >= MAX_UI_LINES) {
                ringBuffer.removeFirst()
            }
            ringBuffer.addLast(line)
            _lines.value = ringBuffer.toList()
            appendToDisk(line)
        }
    }

    fun clear() {
        synchronized(lock) {
            ringBuffer.clear()
            _lines.value = emptyList()
            if (sessionFile.exists()) {
                sessionFile.writeText("")
            }
        }
    }

    fun copyText(): String = synchronized(lock) {
        buildHeader() + ringBuffer.joinToString("\n")
    }

    fun exportToShareFile(): File = synchronized(lock) {
        val stamp = LocalDateTime.now().format(fileStampFmt)
        val outFile = File(logsDir, "luckring_log_$stamp.txt")
        outFile.bufferedWriter().use { writer ->
            writer.write(buildHeader())
            if (sessionFile.exists() && sessionFile.length() > 0L) {
                sessionFile.bufferedReader().use { reader ->
                    reader.copyTo(writer)
                }
            } else {
                writer.write(ringBuffer.joinToString("\n"))
                writer.newLine()
            }
        }
        outFile
    }

    private fun appendToDisk(line: String) {
        runCatching {
            if (sessionFile.exists() && sessionFile.length() > MAX_LOG_FILE_BYTES) {
                val backup = File(logsDir, "session.prev.log")
                if (backup.exists()) backup.delete()
                sessionFile.renameTo(backup)
            }
            sessionFile.appendText("$line\n")
        }
    }

    private fun buildHeader(): String = buildString {
        appendLine("=== LuckRing Self Diagnostic Log ===")
        appendLine("App: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
        appendLine("Time: ${LocalDateTime.now()}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
        appendLine("====================================")
    }
}
