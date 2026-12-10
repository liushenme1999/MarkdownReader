package space.liushenme.markdownreader.git

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GitProjectStorageStripTest {

    private lateinit var root: File

    @Before
    fun setUp() {
        root = File.createTempFile("git-project", "").let {
            it.delete()
            it.mkdirs()
            it
        }
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun writeProject() {
        File(root, "docs").mkdirs()
        File(root, "docs/a.md").writeText("# A\nhello")
        File(root, "README.md").writeText("# readme")
        File(root, ".git/objects/pack").mkdirs()
        File(root, ".git/HEAD").writeText("ref: refs/heads/main\n")
        File(root, ".git/objects/pack/pack-1.pack").writeBytes(ByteArray(4096) { 1 })
    }

    @Test
    fun gitDirSize_countsOnlyGitDirectory() {
        writeProject()
        val gitBytes = GitProjectStorage.gitDirSizeBytes(root)
        assertTrue(gitBytes >= 4096)
        val total = GitProjectStorage.directorySizeBytes(root)
        assertTrue(total > gitBytes)
    }

    @Test
    fun stripGitMetadata_removesGitAndKeepsWorkingTree() {
        writeProject()
        val freed = GitProjectStorage.stripGitMetadata(root)
        assertTrue(freed >= 4096)
        assertFalse(File(root, ".git").exists())
        assertTrue(File(root, "docs/a.md").isFile)
        assertEquals("# A\nhello", File(root, "docs/a.md").readText())
        assertEquals(0L, GitProjectStorage.gitDirSizeBytes(root))
    }

    @Test
    fun stripGitMetadata_marksProjectSoItIsNotReClonedAutomatically() {
        writeProject()
        assertFalse(GitProjectStorage.isGitStripped(root))
        GitProjectStorage.stripGitMetadata(root)
        assertTrue(GitProjectStorage.isGitStripped(root))
    }

    @Test
    fun hasValidRepo_falseAfterStrip() {
        writeProject()
        assertTrue(GitProjectStorage.hasValidRepo(root.absolutePath))
        GitProjectStorage.stripGitMetadata(root)
        assertFalse(GitProjectStorage.hasValidRepo(root.absolutePath))
    }

    @Test
    fun stripGitMetadata_missingGitIsNoop() {
        File(root, "docs").mkdirs()
        File(root, "docs/a.md").writeText("x")
        assertEquals(0L, GitProjectStorage.stripGitMetadata(root))
        assertTrue(File(root, "docs/a.md").isFile)
    }
}
