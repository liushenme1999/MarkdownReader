package space.liushenme.markdownreader.git

data class GitProgress(
    val phase: Phase,
    /** 0–100，未知时为 -1 */
    val percent: Int = -1,
    val detail: String = "",
) {
    enum class Phase {
        PREPARING,
        CLONING,
        FETCHING,
        UPDATING,
        /** 拉取/切分支后清理旧分支引用与不可达对象 */
        CLEANING,
        INDEXING,
        DONE,
        FAILED,
    }
}
