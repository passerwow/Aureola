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
}
