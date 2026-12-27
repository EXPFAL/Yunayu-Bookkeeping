package com.expfal.yunayu.domain.backup

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutoBackupRetentionTest {

    @Test
    fun `deletes only oldest auto backup files beyond keep limit`() {
        val entries = listOf(
            AutoBackupEntry("1", "yunayu-auto-backup-20261201-100000.json", 1L),
            AutoBackupEntry("2", "yunayu-auto-backup-20261208-100000.json", 2L),
            AutoBackupEntry("3", "yunayu-auto-backup-20261215-100000.json", 3L),
            AutoBackupEntry("4", "yunayu-auto-backup-20261222-100000.json", 4L),
            AutoBackupEntry("5", "yunayu-auto-backup-20261228-100000.json", 5L),
            AutoBackupEntry("6", "yunayu-auto-backup-20261229-100000.json", 6L),
            AutoBackupEntry("manual", "yunayu-backup-20261201.json", 0L),
            AutoBackupEntry("other", "notes.txt", 0L),
        )

        val toDelete = selectAutoBackupEntriesToDelete(entries, maxKeepCount = 4)

        assertEquals(
            listOf(
                "yunayu-auto-backup-20261208-100000.json",
                "yunayu-auto-backup-20261201-100000.json",
            ),
            toDelete.map { it.displayName },
        )
    }

    @Test
    fun `returns empty when auto backups within keep limit`() {
        val entries = listOf(
            AutoBackupEntry("1", "yunayu-auto-backup-20261201-100000.json", 1L),
            AutoBackupEntry("manual", "manual.json", 0L),
        )

        assertTrue(selectAutoBackupEntriesToDelete(entries, maxKeepCount = 5).isEmpty())
    }
}
