package space.liushenme.markdownreader.git

import java.io.File
import org.eclipse.jgit.api.Git
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GitRepoCompactorTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = File.createTempFile("git-compactor", "").let {
            it.delete()
            it.mkdirs()
            it
        }
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun staleBranchRefs_keepsOnlyCurrentLocalAndRemoteBranch() {
        val refs = listOf(
            "refs/heads/main",
            "refs/heads/feature/x",
            "refs/remotes/origin/main",
            "refs/remotes/origin/feature/x",
            "refs/remotes/upstream/other",
            "refs/tags/v1.0.0",
            "HEAD",
        )
        assertEquals(
            listOf("refs/heads/feature/x", "refs/remotes/origin/feature/x"),
            GitRepoCompactor.staleBranchRefs(refs, "main"),
        )
    }

    @Test
    fun staleBranchRefs_ignoresTagsAndOtherRemotes() {
        val refs = listOf(
            "refs/heads/main",
            "refs/remotes/origin/main",
            "refs/tags/v1",
            "refs/remotes/upstream/main",
        )
        assertTrue(GitRepoCompactor.staleBranchRefs(refs, "main").isEmpty())
    }

    @Test
    fun compact_removesOldBranchRefsAndKeepsCurrent() {
        Git.init().setInitialBranch("main").setDirectory(dir).call().use { git ->
            val repo = git.repository
            File(dir, "a.txt").writeText("1")
            git.add().addFilepattern("a.txt").call()
            git.commit()
                .setMessage("c1")
                .setAuthor("tester", "t@example.com")
                .setCommitter("tester", "t@example.com")
                .call()
            val head = repo.resolve("HEAD")
            git.branchCreate().setName("old-branch").call()
            repo.updateRef("refs/remotes/origin/main").apply {
                setNewObjectId(head)
                update()
            }
            repo.updateRef("refs/remotes/origin/old-branch").apply {
                setNewObjectId(head)
                update()
            }

            GitRepoCompactor.compact(git, "main")

            val names = repo.refDatabase.refs.map { it.name }
            assertTrue("当前分支必须保留", names.contains("refs/heads/main"))
            assertTrue("当前远程跟踪分支必须保留", names.contains("refs/remotes/origin/main"))
            assertFalse("旧本地分支应被清理", names.contains("refs/heads/old-branch"))
            assertFalse("旧远程跟踪分支应被清理", names.contains("refs/remotes/origin/old-branch"))
        }
    }
}
