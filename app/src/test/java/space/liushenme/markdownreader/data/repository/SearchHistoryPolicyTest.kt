package space.liushenme.markdownreader.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchHistoryPolicyTest {
    @Test
    fun newQueryIsTrimmedAndPutFirst() {
        assertEquals(listOf("Kotlin", "Markdown"), updatedSearchHistory(listOf("Markdown"), "  Kotlin  "))
    }

    @Test
    fun duplicateIsCaseInsensitiveAndMovesToFront() {
        assertEquals(
            listOf("markdown", "Kotlin"),
            updatedSearchHistory(listOf("Kotlin", "Markdown", "markdown"), "markdown"),
        )
        assertEquals(
            listOf("KOTLIN", "Markdown"),
            updatedSearchHistory(listOf("Kotlin", "Markdown"), "KOTLIN"),
        )
    }

    @Test
    fun blankQueryDoesNotChangeHistory() {
        val history = listOf("Kotlin", "Markdown")
        assertEquals(history, updatedSearchHistory(history, "   "))
    }

    @Test
    fun historyIsCappedAtTheNewestEntries() {
        val history = (1..MAX_SEARCH_HISTORY).map { "term$it" }
        val updated = updatedSearchHistory(history, "new")
        assertEquals(MAX_SEARCH_HISTORY, updated.size)
        assertEquals("new", updated.first())
        assertEquals("term${MAX_SEARCH_HISTORY - 1}", updated.last())
    }
}
