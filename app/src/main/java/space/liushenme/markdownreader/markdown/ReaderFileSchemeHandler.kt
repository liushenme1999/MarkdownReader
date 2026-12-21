package space.liushenme.markdownreader.markdown

import android.net.Uri
import io.noties.markwon.image.ImageItem
import io.noties.markwon.image.SchemeHandler
import java.io.File
import java.io.FileInputStream

/**
 * `file://` 本地图片加载，替代 Markwon 自带的 FileSchemeHandler。
 *
 * 自带实现用 `MimeTypeMap.getFileExtensionFromUrl(uri.lastPathSegment)` 推断 MIME。
 * 中文文件名（Git 仓库里的插图很常见，如 `01_智能体循环.svg`）或带空格的名称
 * 会被该 API 的合法字符白名单判为「无扩展名」，contentType 为空，于是 SVG 落到
 * 默认 BitmapFactory 解码器上直接失败（整张图空白）。这里按地址末尾的扩展名
 * 识别类型，中文文件名同样能命中 SVG 解码器。
 */
internal class ReaderFileSchemeHandler : SchemeHandler() {

    override fun handle(raw: String, uri: Uri): ImageItem {
        val path = uri.path ?: throw IllegalStateException("Invalid file path: $raw")
        val file = File(path)
        if (!file.isFile) throw IllegalStateException("File not found: $raw")
        val contentType = NetworkImageCache.guessContentType(null, raw)
            ?: NetworkImageCache.guessContentType(null, path)
        return ImageItem.withDecodingNeeded(contentType, FileInputStream(file))
    }

    override fun supportedSchemes(): Collection<String> = listOf(SCHEME_FILE)

    companion object {
        const val SCHEME_FILE = "file"

        fun create(): ReaderFileSchemeHandler = ReaderFileSchemeHandler()
    }
}
