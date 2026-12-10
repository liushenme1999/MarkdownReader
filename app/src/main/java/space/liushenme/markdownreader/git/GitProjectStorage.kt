package space.liushenme.markdownreader.git

import android.content.Context
import java.io.File

object GitProjectStorage {
    const val ROOT_DIR_NAME = "git_projects"
    /** clone 后目录体积超过该阈值时 Toast 提示（不硬拦） */
    const val SIZE_WARN_BYTES: Long = 200L * 1024L * 1024L

    fun rootDir(context: Context): File =
        File(context.filesDir, ROOT_DIR_NAME).also { it.mkdirs() }

    fun projectDir(context: Context, projectId: Long): File =
        File(rootDir(context), projectId.toString())

    /** 用户主动清理过 `.git` 的标记文件；存在时不再自动重新克隆。 */
    const val STRIPPED_MARKER = ".mdreader-git-stripped"

    fun isGitStripped(projectDir: File): Boolean =
        File(projectDir, STRIPPED_MARKER).isFile

    fun hasValidRepo(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val dir = File(path)
        return dir.isDirectory && File(dir, ".git").exists()
    }

    fun resolveFile(projectRoot: File, relativePath: String): File? {
        val normalized = relativePath.trim().trimStart('/').replace('\\', '/')
        if (normalized.isEmpty() || normalized.contains("..")) return null
        val file = File(projectRoot, normalized)
        val rootCanon = projectRoot.canonicalFile
        val fileCanon = runCatching { file.canonicalFile }.getOrNull() ?: return null
        if (!fileCanon.path.startsWith(rootCanon.path + File.separator) && fileCanon != rootCanon) {
            return null
        }
        return fileCanon
    }

    fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length()
        }
        return total
    }

    /** `.git` 目录（版本库数据）体积；不存在返回 0。 */
    fun gitDirSizeBytes(projectDir: File): Long =
        directorySizeBytes(File(projectDir, ".git"))

    /**
     * 删除版本库数据、只保留工作区（文档）。
     *
     * 导入用的是 depth=1 的浅克隆，本身已不含完整历史；`.git` 里主要是一份压缩快照。
     * 对「只阅读、不更新」的项目删掉它可以省下这部分空间，但之后无法再拉取更新。
     *
     * @return 释放的字节数
     */
    fun stripGitMetadata(projectDir: File): Long {
        val gitDir = File(projectDir, ".git")
        val freed = directorySizeBytes(gitDir)
        runCatching { gitDir.deleteRecursively() }
        // 标记「用户主动清理」：否则下次打开项目会因缺少 .git 被当成「本机还没克隆」而自动重新克隆，
        // 空间又回来了。
        runCatching { File(projectDir, STRIPPED_MARKER).writeText("1") }
        return freed
    }

    fun deleteProjectDir(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).deleteRecursively() }
    }
}
