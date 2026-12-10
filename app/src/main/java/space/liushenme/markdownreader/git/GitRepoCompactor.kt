package space.liushenme.markdownreader.git

import java.util.Date
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.lib.Ref

/**
 * 清理 Git 仓库里「已经用不到的旧分支」和不可达对象。
 *
 * 导入/拉取用的是 depth=1 浅克隆，本身不含完整历史；但每次「拉取更新」都会把新的提交抓下来，
 * 反复切换分支也会留下 `refs/remotes/origin/<旧分支>` 与对应的对象。Git 不会自动回收这些
 * 不可达对象，`.git` 会越滚越大。
 *
 * 因此拉取/切分支成功后：
 * 1. 删除除当前分支外的本地分支（`refs/heads/…`）与远程跟踪分支（`refs/remotes/origin/…`）；
 * 2. 跑一次 `gc --prune=now`（`setExpire(Date())` + 丢弃旧 pack），把不可达对象真正回收。
 */
object GitRepoCompactor {

    private const val HEADS_PREFIX = "refs/heads/"
    private const val REMOTE_PREFIX = "refs/remotes/origin/"

    /**
     * 需要删除的分支引用：所有本地/远程跟踪分支中，除 [keepBranch] 对应的两条之外的引用。
     * 标签（`refs/tags/…`）与其它引用保持不动。
     */
    internal fun staleBranchRefs(refNames: List<String>, keepBranch: String): List<String> {
        val keep = setOf("$HEADS_PREFIX$keepBranch", "$REMOTE_PREFIX$keepBranch")
        return refNames.filter { name ->
            (name.startsWith(HEADS_PREFIX) || name.startsWith(REMOTE_PREFIX)) && name !in keep
        }
    }

    fun compact(
        git: Git,
        keepBranch: String,
        onProgress: (GitProgress) -> Unit = {},
    ) {
        val repo = git.repository
        val refs: List<Ref> = repo.refDatabase.refs.toList()
        val stale = staleBranchRefs(refs.map { it.name }, keepBranch)
        if (stale.isNotEmpty()) {
            onProgress(GitProgress(GitProgress.Phase.CLEANING, detail = keepBranch))
            stale.forEach { name ->
                runCatching {
                    repo.updateRef(name).apply {
                        isForceUpdate = true
                        delete()
                    }
                }
            }
        }
        // 回收不可达对象：不加这套参数时 git 默认只清理两周前的对象，反复拉取后空间迟迟不降。
        runCatching {
            git.gc()
                .setExpire(Date())
                .setPreserveOldPacks(false)
                .setPrunePreserved(true)
                .call()
        }
    }
}
