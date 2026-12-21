package space.liushenme.markdownreader.markdown

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.Markwon
import io.noties.markwon.MarkwonConfiguration
import io.noties.markwon.SoftBreakAddsNewLinePlugin
import io.noties.markwon.core.CorePlugin
import io.noties.markwon.ext.latex.ReaderLatexPlugins
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tasklist.TaskListPlugin
import io.noties.markwon.image.ImagesPlugin
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin
import io.noties.markwon.linkify.LinkifyPlugin
import space.liushenme.markdownreader.ui.theme.ReadingTheme

/** 阅读器统一的 Markwon 实例（Markdown 书籍与 PDF 衍生 Markdown 共用）。 */
object ReaderMarkwonFactory {

    fun create(
        context: Context,
        paperColor: Color = ReadingTheme.Paper.backgroundColor,
        codeHighlightTheme: CodeHighlightTheme = CodeHighlightTheme.DEFAULT,
        fullScreenCodeDocument: Boolean = false,
    ): Markwon {
        val appContext = context.applicationContext
        val paperColorArgb = paperColor.toArgb()
        val metrics = appContext.resources.displayMetrics
        val fontScale = appContext.resources.configuration.fontScale
        val latexTextSize = 15f * metrics.density * fontScale
        return Markwon.builder(appContext)
            .usePlugin(CorePlugin.create())
            .usePlugin(SoftBreakAddsNewLinePlugin.create())
            .usePlugin(MarkwonInlineParserPlugin.create())
            .apply {
                ReaderLatexPlugins.create(
                    context = appContext,
                    latexTextSize = latexTextSize,
                    density = metrics.density,
                    paperColorArgb = paperColorArgb,
                ).forEach(::usePlugin)
            }
            .usePlugin(
                ReaderCodeStylePlugin.create(
                    context = appContext,
                    paperColorArgb = paperColorArgb,
                    codeHighlightTheme = codeHighlightTheme,
                    fullScreenCodeDocument = fullScreenCodeDocument,
                ),
            )
            // 在 JLatex 的 `$$...$$` 行内解析之后，补充 `$...$`（勿用预处理转成 $$，否则会块级换行）
            .usePlugin(ReaderSingleDollarLatexPlugin.create())
            .usePlugin(ReaderSpacingPlugin.create(appContext))
            .usePlugin(ReaderHtmlPlugin.create())
            .usePlugin(StrikethroughPlugin.create())
            .usePlugin(ReaderTablePlugin.create(appContext))
            .usePlugin(TaskListPlugin.create(appContext))
            .usePlugin(LinkifyPlugin.create())
            .usePlugin(
                ImagesPlugin.create { plugin ->
                    plugin
                        .addSchemeHandler(ReaderFileSchemeHandler.create())
                        .addSchemeHandler(CachedNetworkSchemeHandler.create(appContext))
                        .addSchemeHandler(DiagramSchemeHandler.create(appContext))
                        // Git 项目与网络图片中的 SVG：本地文件与网络缓存按扩展名
                        // 产出 image/svg+xml（本地文件用 ReaderFileSchemeHandler，
                        // 中文文件名也能命中）。用带兼容性清洗的解码器（Mermaid 导出的
                        // SVG2 标记会让原生 AndroidSVG 解析失败，整图空白）。
                        .addMediaDecoder(SanitizedSvgMediaDecoder(appContext.resources))
                        .placeholderProvider { drawable ->
                            NetworkImagePlaceholderProvider.provide(appContext, drawable)
                        }
                },
            )
            .usePlugin(DiagramImagesPlugin.create(appContext))
            .usePlugin(ReaderImagePlugin.create())
            .usePlugin(
                object : AbstractMarkwonPlugin() {
                    override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
                        builder.syntaxHighlight(ReaderSyntaxHighlight(codeHighlightTheme))
                        builder.linkResolver(ReaderLinkResolver())
                    }
                },
            )
            .build()
    }

    fun prepareMarkdown(source: String, context: Context): PreparedMarkdown {
        val anchorIndex = MarkdownAnchorIndex.build(source)
        val text = MarkdownPreprocessor.prepare(source, context)
        return PreparedMarkdown(text = text, anchorIndex = anchorIndex)
    }
}
