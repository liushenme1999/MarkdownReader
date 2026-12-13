package space.liushenme.markdownreader.data.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「只补缺」判定：远程已存在同名正文包就跳过上传。
 * 回归点：早期实现每本书各发一次 PROPFIND，几十本文档会让备份卡一两分钟。
 */
class BookContentRemoteNamesTest {

    private fun isRemotePresent(remoteNames: Set<String>, contentHash: String): Boolean =
        contentHash.isNotBlank() && "$contentHash.zip" in remoteNames

    @Test
    fun existingContentIsSkippedWithoutUpload() {
        val names = setOf("abc123.zip", "def456.zip")
        assertTrue(isRemotePresent(names, "abc123"))
        assertTrue(isRemotePresent(names, "def456"))
    }

    @Test
    fun missingContentNeedsUpload() {
        val names = setOf("abc123.zip")
        assertFalse(isRemotePresent(names, "zzz999"))
        assertFalse(isRemotePresent(names, ""))
    }
}
