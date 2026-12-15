package com.luckring.self.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.luckring.self.data.db.RingDatabase
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val earliestEpochSec: Long?,
    val latestEpochSec: Long?,
    val totalRows: Int,
    val heartRows: Int,
    val sleepDays: Int,
    val sportRows: Int,
)

/**
 * Strictly offline local backup/restore, time-scoped merge, and CSV export manager for [RingDatabase].
 * Never touches network; all streams come from Android SAF or local files.
 */
object LocalBackupManager {
    private val SQLITE_MAGIC: ByteArray = "SQLite format 3\u0000".toByteArray(StandardCharsets.US_ASCII)
    private val REQUIRED_CORE_TABLES = setOf("heart_data", "dev_sport", "sleep_data")
    private val SUMMARY_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    internal val TABLE_TIME_COLUMNS: LinkedHashMap<String, String> = linkedMapOf(
        "heart_data" to "time",
        "heart_day_data" to "date",
        "heart_rv_data" to "time",
        "heart_rv_day_data" to "date",
        "blood_oxygen" to "time",
        "blood_oxygen_day" to "date",
        "sleep_data" to "startTime",
        "sleep_day_data" to "date",
        "dev_sport" to "startTime",
        "dev_day_sport" to "date",
        "temperature_data" to "time",
        "temperature_day_data" to "date",
    )

    private val CSV_EXPORT_TABLES = TABLE_TIME_COLUMNS.keys.toList()

    fun buildTimeRangeWhereClause(
        timeColumn: String,
        startEpochSec: Long?,
        endEpochSec: Long?,
    ): String {
        val parts = ArrayList<String>(2)
        if (startEpochSec != null) parts.add("$timeColumn >= $startEpochSec")
        if (endEpochSec != null) parts.add("$timeColumn < $endEpochSec")
        return if (parts.isEmpty()) "" else " WHERE " + parts.joinToString(" AND ")
    }

    fun formatSummaryText(summary: BackupSummary, zoneId: ZoneId = ZoneId.systemDefault()): String {
        if (summary.totalRows == 0 || summary.earliestEpochSec == null || summary.latestEpochSec == null) {
            return "暂无本地健康记录"
        }
        val startStr = Instant.ofEpochSecond(summary.earliestEpochSec).atZone(zoneId).format(SUMMARY_TIME_FMT)
        val endStr = Instant.ofEpochSecond(summary.latestEpochSec).atZone(zoneId).format(SUMMARY_TIME_FMT)
        return "时间范围：$startStr ~ $endStr\n共 ${summary.totalRows} 条记录（心率 ${summary.heartRows} · 睡眠 ${summary.sleepDays} 天 · 运动 ${summary.sportRows}）"
    }

    fun inspectDatabase(database: RingDatabase): BackupSummary {
        val db = database.openHelper.readableDatabase
        return inspectSupportDb(db)
    }

    private fun inspectSupportDb(db: SupportSQLiteDatabase): BackupSummary {
        var earliest: Long? = null
        var latest: Long? = null
        var totalRows = 0
        var heartRows = 0
        var sleepDays = 0
        var sportRows = 0

        for ((table, col) in TABLE_TIME_COLUMNS) {
            runCatching {
                db.query("SELECT COUNT(*), MIN($col), MAX($col) FROM $table WHERE $col > 0").use { c ->
                    if (c.moveToFirst()) {
                        val cnt = c.getInt(0)
                        totalRows += cnt
                        if (table == "heart_data") heartRows = cnt
                        if (table == "sleep_day_data") sleepDays = cnt
                        if (table == "dev_sport") sportRows = cnt
                        if (!c.isNull(1)) {
                            val minV = c.getLong(1)
                            if (minV > 0 && (earliest == null || minV < earliest!!)) earliest = minV
                        }
                        if (!c.isNull(2)) {
                            val maxV = c.getLong(2)
                            if (maxV > 0 && (latest == null || maxV > latest!!)) latest = maxV
                        }
                    }
                }
            }
        }
        return BackupSummary(
            earliestEpochSec = earliest,
            latestEpochSec = latest,
            totalRows = totalRows,
            heartRows = heartRows,
            sleepDays = sleepDays,
            sportRows = sportRows,
        )
    }

    fun isValidSqliteHeader(bytes: ByteArray): Boolean {
        if (bytes.size < SQLITE_MAGIC.size) return false
        for (i in SQLITE_MAGIC.indices) {
            if (bytes[i] != SQLITE_MAGIC[i]) return false
        }
        return true
    }

    fun formatCsvRow(values: List<String>): String =
        values.joinToString(",") { raw ->
            if (raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
                "\"" + raw.replace("\"", "\"\"") + "\""
            } else {
                raw
            }
        }

    fun exportDatabaseToStream(
        context: Context,
        database: RingDatabase,
        out: OutputStream,
        startEpochSec: Long? = null,
        endEpochSec: Long? = null,
    ): Result<Long> = runCatching {
        // Flush WAL frames into main .db file so the exported single file is self-contained.
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        val dbFile = context.getDatabasePath(RingDatabase.DB_NAME)
        require(dbFile.exists()) { "本地数据库文件不存在" }

        if (startEpochSec == null && endEpochSec == null) {
            dbFile.inputStream().use { input -> input.copyTo(out) }
            out.flush()
            return@runCatching dbFile.length()
        }

        val tempExport = File(context.cacheDir, "aureola_export_scoped.db")
        if (tempExport.exists()) tempExport.delete()
        try {
            dbFile.inputStream().use { src ->
                tempExport.outputStream().use { dst -> src.copyTo(dst) }
            }
            SQLiteDatabase.openDatabase(tempExport.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { scopedDb ->
                scopedDb.beginTransaction()
                try {
                    for ((table, col) in TABLE_TIME_COLUMNS) {
                        val deleteConds = ArrayList<String>(2)
                        if (startEpochSec != null) deleteConds.add("$col < $startEpochSec")
                        if (endEpochSec != null) deleteConds.add("$col >= $endEpochSec")
                        if (deleteConds.isNotEmpty()) {
                            scopedDb.execSQL("DELETE FROM $table WHERE ${deleteConds.joinToString(" OR ")}")
                        }
                    }
                    scopedDb.setTransactionSuccessful()
                } finally {
                    scopedDb.endTransaction()
                }
                scopedDb.execSQL("VACUUM")
            }
            tempExport.inputStream().use { input -> input.copyTo(out) }
            out.flush()
            tempExport.length()
        } finally {
            tempExport.delete()
        }
    }

    /**
     * Merges health records from a backup .db into the live database without wiping other dates
     * and without requiring a process restart. Optionally restricts import to `[startEpochSec, endEpochSec)`.
     */
    fun mergeDatabaseFromStream(
        context: Context,
        database: RingDatabase,
        input: InputStream,
        startEpochSec: Long? = null,
        endEpochSec: Long? = null,
    ): Result<Pair<Int, BackupSummary>> = runCatching {
        val tempFile = File(context.cacheDir, "aureola_merge_validate.db")
        if (tempFile.exists()) tempFile.delete()
        try {
            tempFile.outputStream().use { out -> input.copyTo(out) }
            val summary = validateAndInspectTempDb(tempFile)
            val writable = database.openHelper.writableDatabase
            val escapedPath = tempFile.absolutePath.replace("'", "''")
            var mergedCount = 0
            writable.execSQL("ATTACH DATABASE '$escapedPath' AS bak")
            try {
                writable.beginTransaction()
                try {
                    for ((table, col) in TABLE_TIME_COLUMNS) {
                        val where = buildTimeRangeWhereClause(col, startEpochSec, endEpochSec)
                        val countQuery = "SELECT COUNT(*) FROM bak.$table$where"
                        writable.query(countQuery).use { c ->
                            if (c.moveToFirst()) mergedCount += c.getInt(0)
                        }
                        writable.execSQL("INSERT OR REPLACE INTO main.$table SELECT * FROM bak.$table$where")
                    }
                    writable.setTransactionSuccessful()
                } finally {
                    writable.endTransaction()
                }
            } finally {
                runCatching { writable.execSQL("DETACH DATABASE bak") }
            }
            database.invalidationTracker.refreshVersionsAsync()
            mergedCount to summary
        } finally {
            tempFile.delete()
        }
    }

    private fun validateAndInspectTempDb(tempFile: File): BackupSummary {
        val header = ByteArray(SQLITE_MAGIC.size)
        val read = tempFile.inputStream().use { it.read(header) }
        require(read == SQLITE_MAGIC.size && isValidSqliteHeader(header)) {
            "所选文件不是有效的 SQLite 数据库备份"
        }

        val tables = HashSet<String>()
        var earliest: Long? = null
        var latest: Long? = null
        var totalRows = 0
        var heartRows = 0
        var sleepDays = 0
        var sportRows = 0

        SQLiteDatabase.openDatabase(tempFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { checkDb ->
            checkDb.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                while (cursor.moveToNext()) {
                    tables.add(cursor.getString(0))
                }
            }
            require(tables.containsAll(REQUIRED_CORE_TABLES)) {
                "备份文件缺少核心健康数据表，已取消操作"
            }
            for ((table, col) in TABLE_TIME_COLUMNS) {
                if (!tables.contains(table)) continue
                checkDb.rawQuery("SELECT COUNT(*), MIN($col), MAX($col) FROM $table WHERE $col > 0", null).use { c ->
                    if (c.moveToFirst()) {
                        val cnt = c.getInt(0)
                        totalRows += cnt
                        if (table == "heart_data") heartRows = cnt
                        if (table == "sleep_day_data") sleepDays = cnt
                        if (table == "dev_sport") sportRows = cnt
                        if (!c.isNull(1)) {
                            val minV = c.getLong(1)
                            if (minV > 0 && (earliest == null || minV < earliest!!)) earliest = minV
                        }
                        if (!c.isNull(2)) {
                            val maxV = c.getLong(2)
                            if (maxV > 0 && (latest == null || maxV > latest!!)) latest = maxV
                        }
                    }
                }
            }
        }
        return BackupSummary(earliest, latest, totalRows, heartRows, sleepDays, sportRows)
    }

    fun restoreDatabaseFromStream(
        context: Context,
        database: RingDatabase,
        input: InputStream,
    ): Result<Unit> = runCatching {
        val tempFile = File(context.cacheDir, "luckring_restore_validate.db")
        if (tempFile.exists()) tempFile.delete()
        try {
            tempFile.outputStream().use { out -> input.copyTo(out) }
            validateAndInspectTempDb(tempFile)

            database.close()
            val liveDb = context.getDatabasePath(RingDatabase.DB_NAME)
            liveDb.parentFile?.mkdirs()
            File(liveDb.absolutePath + "-wal").delete()
            File(liveDb.absolutePath + "-shm").delete()
            tempFile.inputStream().use { src ->
                liveDb.outputStream().use { dst -> src.copyTo(dst) }
            }
        } finally {
            tempFile.delete()
        }
    }

    fun exportCsvZipToStream(
        database: RingDatabase,
        out: OutputStream,
        startEpochSec: Long? = null,
        endEpochSec: Long? = null,
    ): Result<Int> = runCatching {
        val sqLiteDb = database.openHelper.readableDatabase
        var totalRows = 0
        ZipOutputStream(out).use { zip ->
            for (table in CSV_EXPORT_TABLES) {
                val timeCol = TABLE_TIME_COLUMNS[table]
                val where = if (timeCol != null) buildTimeRangeWhereClause(timeCol, startEpochSec, endEpochSec) else ""
                zip.putNextEntry(ZipEntry("$table.csv"))
                // UTF-8 BOM for clean Chinese/Excel compatibility
                zip.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                sqLiteDb.query("SELECT * FROM $table$where").use { cursor ->
                    val cols = cursor.columnNames.toList()
                    zip.write((formatCsvRow(cols) + "\r\n").toByteArray(StandardCharsets.UTF_8))
                    while (cursor.moveToNext()) {
                        val row = List(cols.size) { idx ->
                            if (cursor.isNull(idx)) "" else cursor.getString(idx).orEmpty()
                        }
                        zip.write((formatCsvRow(row) + "\r\n").toByteArray(StandardCharsets.UTF_8))
                        totalRows++
                    }
                }
                zip.closeEntry()
            }
        }
        totalRows
    }
}
