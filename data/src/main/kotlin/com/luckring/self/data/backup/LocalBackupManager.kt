package com.luckring.self.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.luckring.self.data.db.RingDatabase
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Strictly offline local backup/restore and CSV export manager for [RingDatabase].
 * Never touches network; all streams come from Android SAF or local files.
 */
object LocalBackupManager {
    private val SQLITE_MAGIC: ByteArray = "SQLite format 3\u0000".toByteArray(StandardCharsets.US_ASCII)
    private val REQUIRED_CORE_TABLES = setOf("heart_data", "dev_sport", "sleep_data")
    private val CSV_EXPORT_TABLES = listOf(
        "heart_data",
        "heart_day_data",
        "heart_rv_data",
        "heart_rv_day_data",
        "blood_oxygen",
        "blood_oxygen_day",
        "sleep_data",
        "sleep_day_data",
        "dev_sport",
        "dev_day_sport",
        "temperature_data",
        "temperature_day_data",
    )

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
    ): Result<Long> = runCatching {
        // Flush WAL frames into main .db file so the exported single file is self-contained.
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        val dbFile = context.getDatabasePath(RingDatabase.DB_NAME)
        require(dbFile.exists()) { "本地数据库文件不存在" }
        dbFile.inputStream().use { input ->
            input.copyTo(out)
        }
        out.flush()
        dbFile.length()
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
            val header = ByteArray(SQLITE_MAGIC.size)
            val read = tempFile.inputStream().use { it.read(header) }
            require(read == SQLITE_MAGIC.size && isValidSqliteHeader(header)) {
                "所选文件不是有效的 SQLite 数据库备份"
            }

            // Validate core schema tables before touching the live database.
            val tables = HashSet<String>()
            SQLiteDatabase.openDatabase(tempFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { checkDb ->
                checkDb.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        tables.add(cursor.getString(0))
                    }
                }
            }
            require(tables.containsAll(REQUIRED_CORE_TABLES)) {
                "备份文件缺少核心健康数据表，已取消恢复"
            }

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
    ): Result<Int> = runCatching {
        val sqLiteDb = database.openHelper.readableDatabase
        var totalRows = 0
        ZipOutputStream(out).use { zip ->
            for (table in CSV_EXPORT_TABLES) {
                zip.putNextEntry(ZipEntry("$table.csv"))
                // UTF-8 BOM for clean Chinese/Excel compatibility
                zip.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                sqLiteDb.query("SELECT * FROM $table").use { cursor ->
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
