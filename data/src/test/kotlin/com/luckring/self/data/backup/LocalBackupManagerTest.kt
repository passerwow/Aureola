package com.luckring.self.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class LocalBackupManagerTest {

    @Test
    fun `isValidSqliteHeader accepts SQLite 3 magic and rejects corrupted or short inputs`() {
        val valid = "SQLite format 3\u0000extra".toByteArray(StandardCharsets.US_ASCII)
        assertTrue(LocalBackupManager.isValidSqliteHeader(valid))
        assertFalse(LocalBackupManager.isValidSqliteHeader("SQLite format 2\u0000".toByteArray(StandardCharsets.US_ASCII)))
        assertFalse(LocalBackupManager.isValidSqliteHeader("short".toByteArray(StandardCharsets.US_ASCII)))
        assertFalse(LocalBackupManager.isValidSqliteHeader(ByteArray(0)))
    }

    @Test
    fun `formatCsvRow escapes commas quotes and newlines per RFC 4180`() {
        assertEquals("a,b,123", LocalBackupManager.formatCsvRow(listOf("a", "b", "123")))
        assertEquals("\"a,b\",\"he said \"\"hi\"\"\",\"line1\nline2\"", LocalBackupManager.formatCsvRow(listOf("a,b", "he said \"hi\"", "line1\nline2")))
    }

    @Test
    fun `buildTimeRangeWhereClause handles unbounded half-bounded and full time ranges`() {
        assertEquals("", LocalBackupManager.buildTimeRangeWhereClause("time", null, null))
        assertEquals(" WHERE time >= 1000", LocalBackupManager.buildTimeRangeWhereClause("time", 1000L, null))
        assertEquals(" WHERE date < 2000", LocalBackupManager.buildTimeRangeWhereClause("date", null, 2000L))
        assertEquals(
            " WHERE startTime >= 1000 AND startTime < 2000",
            LocalBackupManager.buildTimeRangeWhereClause("startTime", 1000L, 2000L),
        )
    }

    @Test
    fun `formatSummaryText formats empty and populated backup summaries with exact local timestamps`() {
        val empty = BackupSummary(null, null, 0, 0, 0, 0)
        assertEquals("暂无本地健康记录", LocalBackupManager.formatSummaryText(empty, java.time.ZoneId.of("Asia/Shanghai")))

        val populated = BackupSummary(
            earliestEpochSec = 1797177600L, // 2026-12-14 00:00 CST
            latestEpochSec = 1797290520L, // 2026-12-15 07:22 CST
            totalRows = 250,
            heartRows = 120,
            sleepDays = 2,
            sportRows = 30,
        )
        val text = LocalBackupManager.formatSummaryText(populated, java.time.ZoneId.of("Asia/Shanghai"))
        assertTrue(text.contains("2026-12-14 00:00 ~ 2026-12-15 07:22"))
        assertTrue(text.contains("共 250 条记录"))
    }
}
