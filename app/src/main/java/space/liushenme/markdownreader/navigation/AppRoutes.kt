package space.liushenme.markdownreader.navigation

import android.net.Uri
import space.liushenme.markdownreader.model.LegalWebDocument

/** 主导航路由常量，避免魔法字符串分散在各 Composable 中。 */
object AppRoutes {
    const val BOOKSHELF = "bookshelf"
    const val BOOKSHELF_SEARCH = "bookshelf_search"
    const val BOOKSHELF_GROUPS = "bookshelf_groups"
    const val BOOKSHELF_LAYOUT = "bookshelf_layout"
    const val PROFILE = "profile"
    const val PROFILE_EDIT = "profile_edit"
    const val NOTES = "notes"
    const val STATISTICS = "statistics"
    const val READING_SETTINGS = "reading_settings"
    const val BACKUP_RESTORE = "backup_restore"
    const val BACKUP_HELP = "backup_help"
    const val USER_AGREEMENT = "user_agreement"
    const val PRIVACY_POLICY = "privacy_policy"
    const val SERVICE_AGREEMENT = "service_agreement"
    const val LEGAL_WEB = "legal_web/{docKey}"
    const val ABOUT = "about"
    const val READER =
        "reader/{bookId}?jumpKind={jumpKind}&jumpPosition={jumpPosition}" +
            "&jumpHighlightId={jumpHighlightId}&jumpBookmarkId={jumpBookmarkId}" +
            "&jumpPreview={jumpPreview}"
    const val PROJECT = "project/{projectId}"
    const val WEB_LINK = "web_link?url={url}"

    /** 使用书架统一页面背景与状态栏配色的路由 */
    val shelfStyleRoutes = setOf(
        BOOKSHELF,
        BOOKSHELF_SEARCH,
        BOOKSHELF_GROUPS,
        BOOKSHELF_LAYOUT,
        PROFILE,
        PROFILE_EDIT,
        NOTES,
        STATISTICS,
        READING_SETTINGS,
        BACKUP_RESTORE,
        BACKUP_HELP,
        USER_AGREEMENT,
        PRIVACY_POLICY,
        SERVICE_AGREEMENT,
        LEGAL_WEB,
        ABOUT,
        PROJECT,
    )

    fun reader(bookId: Long): String = "reader/$bookId"

    fun readerAnnotation(
        bookId: Long,
        kind: String,
        position: Int,
        preview: String?,
        highlightId: Long? = null,
        bookmarkId: Long? = null,
    ): String {
        val encodedPreview = Uri.encode(preview.orEmpty())
        return "reader/$bookId?jumpKind=${Uri.encode(kind)}" +
            "&jumpPosition=$position" +
            "&jumpHighlightId=${highlightId ?: -1L}" +
            "&jumpBookmarkId=${bookmarkId ?: -1L}" +
            "&jumpPreview=$encodedPreview"
    }

    fun project(projectId: Long): String = "project/$projectId"

    fun webLink(url: String): String = "web_link?url=${Uri.encode(url)}"

    fun legalWeb(document: LegalWebDocument): String = "legal_web/${document.name}"
}
