package space.liushenme.markdownreader.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupRestoreOutcomeTest {

    @Test
    fun restoreOutcome_carriesContentStats() {
        val outcome = BackupManager.RestoreOutcome(
            restoredBooks = 12,
            contentFetched = 10,
            contentFailed = 2,
        )
        assertEquals(12, outcome.restoredBooks)
        assertEquals(10, outcome.contentFetched)
        assertEquals(2, outcome.contentFailed)
    }

    @Test
    fun batchResult_defaultSkippedCountsAsTotalConsistency() {
        val batch = BookContentBatchResult(success = 3, skipped = 5, failed = 1, total = 9)
        assertEquals(batch.total, batch.success + batch.skipped + batch.failed)
    }
}
