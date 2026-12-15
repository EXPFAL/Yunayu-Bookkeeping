package com.expfal.yunayu.domain.backup

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class BackupPrefsRollbackTest {

    @Test
    fun `replace failure rolls prefs back to pre-import snapshot`() = runTest {
        var budget = 12_000L
        var lastUsed: Long? = 7L
        var keys = setOf("sub:1")
        val failure = IllegalStateException("room failed")
        val error = runCatching {
            BackupPreferenceChanges.applyAndCommit {
                set(budget, 99_000L) { budget = it }
                set(lastUsed, null) { lastUsed = it }
                set(keys, setOf("sub:9")) { keys = it }
                throw failure
            }
        }.exceptionOrNull()
        assertSame(failure, error)
        assertEquals(12_000L, budget)
        assertEquals(7L, lastUsed)
        assertEquals(setOf("sub:1"), keys)
    }

    @Test
    fun `partial preference failure preserves original cause and attempts remaining undo`() = runTest {
        val writes = mutableListOf<Int>()
        val failure = IllegalStateException("write")
        val rollbackFailure = IllegalStateException("undo")
        val error = runCatching {
            BackupPreferenceChanges.applyAndCommit {
                set(1, 2) { writes += it }
                set(3, 4) {
                    writes += it
                    throw if (it == 4) failure else rollbackFailure
                }
                error("should not commit")
            }
        }.exceptionOrNull()
        assertSame(failure, error)
        assertSame(rollbackFailure, failure.suppressed.single())
        assertEquals(listOf(2, 4, 3, 1), writes)
    }

    @Test
    fun `cancellation still permits suspending undo`() = runTest {
        var budget = 1
        val job = launch {
            BackupPreferenceChanges.applyAndCommit {
                set(budget, 2) {
                    if (it == 1) yield()
                    budget = it
                    if (it == 2) awaitCancellation()
                }
            }
        }
        yield()
        assertEquals(2, budget)
        job.cancelAndJoin()
        assertEquals(1, budget)
    }
}
