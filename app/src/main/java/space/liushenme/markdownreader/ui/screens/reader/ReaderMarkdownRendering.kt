package space.liushenme.markdownreader.ui.screens.reader

import android.annotation.SuppressLint

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.Selection
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ClickableSpan
import android.text.style.BackgroundColorSpan
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.view.ActionMode
import android.view.HapticFeedbackConstants
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.textclassifier.TextClassifier
import android.text.method.ArrowKeyMovementMethod
import android.text.method.LinkMovementMethod
import android.text.method.MovementMethod
import android.text.style.ImageSpan
import android.text.style.ReplacementSpan
import android.view.View
import android.widget.TextView
import android.widget.Toast
import io.noties.markwon.ext.latex.ReaderCompoundInlineLatexSpan
import io.noties.markwon.ext.latex.ReaderInlineLatexSpan
import io.noties.markwon.image.AsyncDrawableSpan
import space.liushenme.markdownreader.markdown.ReaderMathSymbolSpan
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import space.liushenme.markdownreader.data.local.entity.HighlightEntity
import space.liushenme.markdownreader.importing.ImportedBookFormat
import space.liushenme.markdownreader.importing.PdfReaderContent
import space.liushenme.markdownreader.model.ReaderPageTurnMode
import space.liushenme.markdownreader.ui.components.iconTintForDeleteStrip
import space.liushenme.markdownreader.ui.theme.MarkdownReaderTheme
import space.liushenme.markdownreader.ui.theme.ReadingTheme
import space.liushenme.markdownreader.R
import space.liushenme.markdownreader.markdown.DiagramImageLoader
import space.liushenme.markdownreader.markdown.MarkdownAnchorIndex
import space.liushenme.markdownreader.markdown.ReaderMediaCache
import space.liushenme.markdownreader.markdown.PreparedMarkdown
import space.liushenme.markdownreader.markdown.ReaderCodeBlockSettings
import space.liushenme.markdownreader.markdown.ReaderFullScreenCodeRenderer
import space.liushenme.markdownreader.markdown.ReaderMarkwonFactory
import space.liushenme.markdownreader.markdown.ReaderScrollableCodeBlockSpan
import space.liushenme.markdownreader.markdown.CodeBlockHighlightRange
import space.liushenme.markdownreader.markdown.CodeHighlightTheme
import space.liushenme.markdownreader.markdown.CodeSourceAnchor
import space.liushenme.markdownreader.markdown.CodeSourceViewport
import space.liushenme.markdownreader.markdown.ReaderTableSpacing
import space.liushenme.markdownreader.ui.screens.reader.anchor.sourceSpanForRenderedQuote
import ru.noties.jlatexmath.JLatexMathDrawable
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import io.noties.markwon.Markwon
import io.noties.markwon.core.spans.HeadingSpan
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Markwon 解析 + 渲染（Markdown → Spanned）也搬到后台线程，主线程只剩 setText + measure。 */
internal val readerMarkwonRenderExecutor =
    java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "reader-markwon-render").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }

/** Markwon 非线程安全（HtmlPlugin 内部状态）；串行化 parse/render，避免与后台 toMarkdown 并发。 */
internal val markwonRenderLock = Any()

private val readerDraftHighlightId = AtomicLong(-1L)

internal fun nextReaderDraftHighlightId(): Long = readerDraftHighlightId.getAndDecrement()

/** 曾用于主线程同步渲染；现一律走 [readerMarkwonRenderExecutor] 以避免 HtmlPlugin 并发崩溃。 */
internal const val MARKWON_BACKGROUND_RENDER_THRESHOLD = 4000

internal fun readerContentSignature(
    content: String,
    renderPlainText: Boolean,
    themeName: String,
    fontSize: Int,
    codeBlockWrap: Boolean = true,
    codeHighlightTheme: CodeHighlightTheme = CodeHighlightTheme.DEFAULT,
    codeBlockLanguage: String? = null,
    codeLineNumbers: Boolean = true,
): String =
    "${renderPlainText}_${content.length}_${content.hashCode()}_${themeName}_${fontSize}_w$codeBlockWrap" +
        "_code=${codeBlockLanguage.orEmpty()}_syntax=${codeHighlightTheme.stableId}" +
        "_lineNumbers=$codeLineNumbers"

internal fun readerHighlightSignature(
    highlights: List<HighlightEntity>,
): String = highlights.joinToString("|") {
    "${it.id}_${it.startPosition}_${it.endPosition}_${it.color}_${it.style}"
}

/** 兼容旧调用：内容签名 + 划线签名。 */
internal fun readerRenderSignature(
    content: String,
    renderPlainText: Boolean,
    themeName: String,
    fontSize: Int,
    highlights: List<HighlightEntity>,
    codeBlockWrap: Boolean = true,
    codeHighlightTheme: CodeHighlightTheme = CodeHighlightTheme.DEFAULT,
    codeBlockLanguage: String? = null,
    codeLineNumbers: Boolean = true,
): String =
    "${readerContentSignature(content, renderPlainText, themeName, fontSize, codeBlockWrap, codeHighlightTheme, codeBlockLanguage, codeLineNumbers)}" +
        "|${readerHighlightSignature(highlights)}"

/** 把最新划线状态挂到 TextView，供异步 Markdown/纯文本渲染完成时读取（避免闭包捕获空列表）。 */
internal fun syncReaderPendingHighlights(
    textView: TextView,
    highlights: List<HighlightEntity>,
    highlightColorArgb: Int,
    sourceContentLength: Int,
    sourceText: String? = null,
) {
    val safe = textView as? SafeReaderTextView ?: return
    safe.pendingHighlights = highlights
    safe.pendingHighlightColorArgb = highlightColorArgb
    safe.pendingHighlightSourceLength = sourceContentLength
    if (sourceText != null) {
        safe.pendingHighlightSourceText = sourceText
    }
}

/** 用 TextView 上挂着的最新划线刷新 span。 */
internal fun refreshReaderHighlightSpansFromPending(
    textView: TextView,
    fallbackSourceLength: Int = -1,
    sourceText: String? = null,
) {
    val safe = textView as? SafeReaderTextView
    val highlights = safe?.pendingHighlights ?: emptyList()
    val color = safe?.pendingHighlightColorArgb ?: 0
    val sourceLen = when {
        safe != null && safe.pendingHighlightSourceLength >= 0 -> safe.pendingHighlightSourceLength
        fallbackSourceLength >= 0 -> fallbackSourceLength
        else -> textView.text?.length ?: 0
    }
    refreshReaderHighlightSpans(
        textView = textView,
        highlights = highlights,
        highlightColorArgb = color,
        sourceContentLength = sourceLen,
        highlightSig = readerHighlightSignature(highlights),
        sourceText = sourceText ?: safe?.pendingHighlightSourceText,
    )
}

internal fun applyReaderTextContent(
    textView: TextView,
    content: String,
    renderPlainText: Boolean,
    renderSig: String,
    markwon: Markwon,
    highlights: List<HighlightEntity>,
    highlightColorArgb: Int,
    pdfFullWidthImages: Boolean = false,
    pdfCenterImageVertically: Boolean = false,
    codeBlockWrap: Boolean = true,
    codeHighlightTheme: CodeHighlightTheme = CodeHighlightTheme.DEFAULT,
    codeBlockLanguage: String? = null,
    codeLineNumbers: Boolean = true,
) {
    syncReaderPendingHighlights(
        textView = textView,
        highlights = highlights,
        highlightColorArgb = highlightColorArgb,
        sourceContentLength = content.length,
        sourceText = content,
    )
    val prevSig = textView.getTag(TAG_READER_RENDER_SIG) as? String
    val prevComplete = textView.getTag(R.id.reader_markdown_render_complete) as? String
    // 同签名已在渲染中或已完成：跳过，避免 AndroidView 误重建 / 周期重组触发全量 Markwon。
    // 目录再次点同一章时窗口不变、签名相同，但仍须执行置顶，否则 scrollY 停在旧位置。
    if (prevSig == renderSig) {
        readerOpenDbg(
            "markwonQueue skip sameSig complete=${prevComplete == renderSig} " +
                "contentLen=${content.length}",
        )
        if (applyReaderScrollToTopIfAny(textView, clearAfter = true)) {
            (textView as? SafeReaderTextView)?.signalOpenPositionReady("sameSigScrollToTop")
        }
        return
    }
    (textView as? SafeReaderTextView)?.dismissSelection()
    textView.setTag(TAG_READER_RENDER_SIG, renderSig)
    // 正文异步渲染期间可能先刷过划线签名；清掉以免完成后被「已同步」挡住二次刷新。
    textView.setTag(TAG_READER_HIGHLIGHT_SIG, null)
    if (!renderPlainText) {
        applyMarkdownContent(
            textView = textView,
            content = content,
            renderSig = renderSig,
            markwon = markwon,
            pdfFullWidthImages = pdfFullWidthImages,
            pdfCenterImageVertically = pdfCenterImageVertically,
            codeBlockWrap = codeBlockWrap,
            codeHighlightTheme = codeHighlightTheme,
            codeBlockLanguage = codeBlockLanguage,
            codeLineNumbers = codeLineNumbers,
        )
        return
    }
    // 正文必须是普通 Spannable：PrecomputedText 会让 Layout.getPrimaryHorizontal /
    // getOffsetForHorizontal / getSelectionPath 把行内每个 offset 都算成行右边界，
    // 于是划词只能整行命中。后台预测量省下的主线程时间不足以抵消这个代价。
    val sp = SpannableString(content)
    refreshStashedExpandAnchorBeforeContentSwap(textView)
    textView.setText(sp, TextView.BufferType.SPANNABLE)
    // 先恢复划线，再按 highlightId 定位；重复文字时不能先走文本指纹回退。
    refreshReaderHighlightSpansFromPending(textView, fallbackSourceLength = content.length)
    if (!applyReaderScrollToTopIfAny(textView, clearAfter = true)) {
        if (!applyStashedSavedPositionSnapIfAny(textView)) {
            applyStashedSourceScrollRestoreIfAny(textView, renderPlainText = true)
        }
    }
}

internal fun applyMarkdownContent(
    textView: TextView,
    content: String,
    renderSig: String,
    markwon: Markwon,
    pdfFullWidthImages: Boolean = false,
    pdfCenterImageVertically: Boolean = false,
    codeBlockWrap: Boolean = true,
    codeHighlightTheme: CodeHighlightTheme = CodeHighlightTheme.DEFAULT,
    codeBlockLanguage: String? = null,
    codeLineNumbers: Boolean = true,
) {
    fun finishMarkdownRender() {
        textView.setTag(R.id.reader_markdown_render_complete, renderSig)
        readerOpenDbg(
            "finishMarkdown completeTagTail=${renderSig.takeLast(48)} " +
                "textLen=${textView.text?.length} layout=${textView.layout != null}",
        )
        // 必须读 pending：闭包里的 highlights 可能是启动渲染时的空列表。并且要在 snap 前
        // 完成 span/代码块范围恢复，确保划线跳转优先按真实 highlightId 定位。
        refreshReaderHighlightSpansFromPending(textView, fallbackSourceLength = content.length)
        // 目录跳转置顶意图优先：直接 scrollY=0 并清意图，不再走扩窗 stash 恢复。
        // 打开书/书签 snap 次之：同帧滚到目标，避免 scrollY=0 先画一帧「别的章节」再跳回。
        // 扩窗滚动恢复交给 onLayout（首帧 draw 前）。此处若 layout 未就绪不要 post，
        // 否则会在 scrollY=0 先画一帧「开头」再跳回。
        val positioned = when {
            applyReaderScrollToTopIfAny(textView, clearAfter = true) -> {
                (textView as? SafeReaderTextView)?.signalOpenPositionReady("finishScrollToTop")
                true
            }
            applyStashedSavedPositionSnapIfAny(textView) -> {
                (textView as? SafeReaderTextView)?.signalOpenPositionReady("finishSnap")
                true
            }
            else -> {
                applyStashedSourceScrollRestoreIfAny(textView, renderPlainText = false)
                false
            }
        }
        if (!positioned && !isReaderTextViewLayoutReady(textView)) {
            // 促发首帧 layout；onLayout 里会再 snap 并 signalOpenPositionReady。
            textView.requestLayout()
        }
        val anchorIndex = textView.getTag(R.id.markdown_anchor_index) as? space.liushenme.markdownreader.markdown.MarkdownAnchorIndex
        if (anchorIndex != null) {
            textView.post { space.liushenme.markdownreader.markdown.RenderedAnchorBinder.bind(textView, anchorIndex) }
        }
        if (pdfFullWidthImages) {
            if (pdfCenterImageVertically) {
                PdfImageLayoutHelper.clearLayoutState(textView)
            }
            PdfImageLayoutHelper.scheduleApplyPdfPageLayout(
                textView = textView,
                centerVertically = pdfCenterImageVertically,
            )
        }
    }

    textView.setTag(R.id.reader_markdown_render_complete, null)
    (textView as? SafeReaderTextView)?.clearOpenPositionReadySignal()
    // prepareMarkdown / rewriteCachedUrls / toMarkdown 全部进后台，避免进页主线程卡顿。
    val appContext = textView.context.applicationContext
    val measuredViewport = (textView.width - textView.paddingLeft - textView.paddingRight)
        .takeIf { it > 0 }
        ?: appContext.resources.displayMetrics.widthPixels
    val renderT0 = android.os.SystemClock.uptimeMillis()
    readerOpenDbg(
        "markwonQueue contentLen=${content.length} syntax=${codeHighlightTheme.stableId} " +
            "sigTail=${renderSig.takeLast(48)}",
    )
    // Snapshot the exact TextView paint on the main thread. The replacement span builds its large
    // inner StaticLayout with this paint, then reuses that layout after setText.
    val codeLayoutPaint = if (codeBlockLanguage != null) Paint(textView.paint) else null
    readerMarkwonRenderExecutor.execute {
        ReaderCodeBlockSettings.wrapEnabled = codeBlockWrap
        ReaderCodeBlockSettings.showLineNumbers = codeLineNumbers
        if (measuredViewport > 0) {
            ReaderCodeBlockSettings.viewportWidthPx = measuredViewport
        }

        if (codeBlockLanguage != null) {
            val renderCodeT0 = android.os.SystemClock.uptimeMillis()
            val prepared = runCatching {
                ReaderFullScreenCodeRenderer.prepare(
                    context = appContext,
                    content = content,
                    language = codeBlockLanguage,
                    codeHighlightTheme = codeHighlightTheme,
                    layoutPaint = codeLayoutPaint,
                    viewportWidthPx = measuredViewport,
                    showLineNumbers = codeLineNumbers,
                )
            }.getOrElse {
                readerOpenDbg("fullScreenCodePrepare failed ${it.javaClass.simpleName}")
                null
            }
            val prepareCodeMs = android.os.SystemClock.uptimeMillis() - renderCodeT0
            readerOpenDbg(
                "fullScreenCodePrepare total=${prepareCodeMs}ms sourceLen=${content.length}",
            )
            val rendered = prepared?.text ?: android.text.SpannableString(content)
            textView.post {
                if (textView.getTag(TAG_READER_RENDER_SIG) != renderSig) {
                    readerOpenDbg("fullScreenCodePost skip staleSig")
                    return@post
                }
                textView.setTag(R.id.markdown_anchor_index, MarkdownAnchorIndex())
                refreshStashedExpandAnchorBeforeContentSwap(textView)
                (textView as? SafeReaderTextView)
                    ?.let { host ->
                        host.captureFullScreenCodeViewportForRestore()?.let(
                            host::stashFullScreenCodeViewportRestore,
                        )
                    }
                val tSet0 = android.os.SystemClock.uptimeMillis()
                textView.setText(rendered, TextView.BufferType.SPANNABLE)
                readerOpenDbg("fullScreenCodeSetText +${android.os.SystemClock.uptimeMillis() - tSet0}ms")
                finishMarkdownRender()
                readerOpenDbg(
                    "fullScreenCodeDone wall=${android.os.SystemClock.uptimeMillis() - renderT0}ms",
                )
            }
            if (prepared != null) {
                // Publish the plain source first. Regex highlighting then updates only colors on
                // the already laid-out span, keeping a large file interactive during this pass.
                val highlightT0 = android.os.SystemClock.uptimeMillis()
                val ranges = runCatching {
                    ReaderFullScreenCodeRenderer.highlight(
                        span = prepared.span,
                        language = codeBlockLanguage,
                        codeHighlightTheme = codeHighlightTheme,
                    )
                }.getOrElse {
                    readerOpenDbg("fullScreenCodeHighlight failed ${it.javaClass.simpleName}")
                    emptyList()
                }
                readerOpenDbg(
                    "fullScreenCodeHighlight total=${android.os.SystemClock.uptimeMillis() - highlightT0}ms " +
                        "ranges=${ranges.size}",
                )
                val styledLayoutT0 = android.os.SystemClock.uptimeMillis()
                val styledLayout = runCatching {
                    codeLayoutPaint?.let { layoutPaint ->
                        prepared.span.prepareStyledSyntaxLayout(
                            basePaint = layoutPaint,
                            viewportPx = measuredViewport,
                            ranges = ranges,
                        )
                    }
                }.getOrElse {
                    readerOpenDbg("fullScreenCodeStyledLayout failed ${it.javaClass.simpleName}")
                    null
                }
                readerOpenDbg(
                    "fullScreenCodeStyledLayout total=" +
                        "${android.os.SystemClock.uptimeMillis() - styledLayoutT0}ms " +
                        "spans=${ranges.size}",
                )
                textView.post {
                    if (textView.getTag(TAG_READER_RENDER_SIG) != renderSig) {
                        readerOpenDbg("fullScreenCodeHighlightPost skip staleSig")
                        return@post
                    }
                    val spans = textView.text as? Spanned
                    val attached = spans?.getSpans(
                        0,
                        spans.length,
                        ReaderScrollableCodeBlockSpan::class.java,
                    )?.contains(prepared.span) == true
                    if (!attached) {
                        readerOpenDbg("fullScreenCodeHighlightPost skip detached")
                        return@post
                    }
                    prepared.span.setSyntaxHighlightRanges(ranges, styledLayout)
                    (textView as? SafeReaderTextView)
                        ?.redrawFullScreenCodeSpan(prepared.span)
                        ?: textView.invalidate()
                    readerOpenDbg(
                        "fullScreenCodeHighlightApplied wall=" +
                            "${android.os.SystemClock.uptimeMillis() - renderT0}ms",
                    )
                }
            }
            return@execute
        }

        val tPrep0 = android.os.SystemClock.uptimeMillis()
        val prepared = runCatching { ReaderMarkwonFactory.prepareMarkdown(content, appContext) }
            .getOrElse { PreparedMarkdown(text = content, anchorIndex = MarkdownAnchorIndex()) }
        val markdown = ReaderMediaCache.rewriteCachedReferences(appContext, prepared.text)
        val tPrep1 = android.os.SystemClock.uptimeMillis()
        val rendered: CharSequence = synchronized(markwonRenderLock) {
            runCatching { markwon.toMarkdown(markdown) }.getOrNull() ?: content
        }
        val tMd1 = android.os.SystemClock.uptimeMillis()
        readerOpenDbg(
            "markwonBg prepare=${tPrep1 - tPrep0}ms toMarkdown=${tMd1 - tPrep1}ms " +
                "totalBg=${tMd1 - renderT0}ms outLen=${rendered.length}",
        )
        textView.post {
            if (textView.getTag(TAG_READER_RENDER_SIG) != renderSig) {
                readerOpenDbg("markwonPost skip staleSig")
                return@post
            }
            textView.setTag(R.id.markdown_anchor_index, prepared.anchorIndex)
            // 新内容替换前重抓扩窗锚点：渲染在途时用户可能已滑动旧内容，旧锚点会把视口拉回去。
            refreshStashedExpandAnchorBeforeContentSwap(textView)
            val tSet0 = android.os.SystemClock.uptimeMillis()
            synchronized(markwonRenderLock) {
                markwon.setParsedMarkdown(
                    textView,
                    rendered as? android.text.Spanned ?: android.text.SpannableString(rendered),
                )
            }
            readerOpenDbg("setParsedMarkdown +${android.os.SystemClock.uptimeMillis() - tSet0}ms")
            finishMarkdownRender()
            readerOpenDbg("markwonDone wall=${android.os.SystemClock.uptimeMillis() - renderT0}ms")
        }
    }
}

@Composable
// android.text.Layout 的断行常量与 android.graphics.text.LineBreaker 数值相同（0/1/2），
// 后者 API 29 才提供；这里用 Layout 常量以兼容 minSdk 24，Lint 的 WrongConstant 属误报。
@SuppressLint("WrongConstant")
internal fun MarkdownReaderView(
    content: String,
    renderPlainText: Boolean,
    theme: ReadingTheme,
    codeHighlightTheme: CodeHighlightTheme = CodeHighlightTheme.DEFAULT,
    fontSize: Int,
    readerPaddingDp: Int,
    readerPaddingHorizontalDp: Int = readerPaddingDp,
    readerPaddingTopDp: Int = readerPaddingDp,
    readerLineSpacingMultiplier: Float,
    highlights: List<space.liushenme.markdownreader.data.local.entity.HighlightEntity>,
    retainedHighlights: List<HighlightEntity> = highlights,
    modifier: Modifier = Modifier.fillMaxSize(),
    onHighlightMenuClick: (
        text: String,
        displayedStart: Int,
        displayedEnd: Int,
        selectionBoundsInWindow: android.graphics.Rect,
    ) -> Unit = { _, _, _, _ -> },
    resolveExistingHighlightId: (text: String, displayedStart: Int, displayedEnd: Int) -> Long? =
        { _, _, _ -> null },
    onRemoveHighlightClick: (highlightId: Long) -> Unit = {},
    onScroll: (Float) -> Unit,
    onReadingVerticalScroll: (verticalScrollDeltaPx: Int) -> Unit,
    onViewReady: (TextView) -> Unit,
    allowVerticalScroll: Boolean = true,
    onSwipeRightBookmark: () -> Unit = {},
    onSwipeDownBookmark: (() -> Unit)? = null,
    onCenterTap: () -> Unit,
    onDiagramTap: (android.graphics.Bitmap) -> Unit = {},
    onReaderTextSelectionActiveChange: (Boolean) -> Unit = {},
    pdfFullWidthImages: Boolean = false,
    codeBlockWrap: Boolean = true,
    codeBlockLanguage: String? = null,
    codeLineNumbers: Boolean = true,
    onOpenPositionReady: () -> Unit = {},
) {
    val context = LocalContext.current
    val pdfPagedLayout = pdfFullWidthImages && !allowVerticalScroll
    val invertPdfPages = pdfFullWidthImages && shouldInvertPdfPages(theme.backgroundColor.luminance())
    val paperBaseColor = rememberPaperBaseColor(theme)
    val paperColorArgb = paperBaseColor.toArgb()
    val fullScreenCodeDocument = codeBlockLanguage != null
    val markwon = remember(
        pdfFullWidthImages,
        paperColorArgb,
        codeHighlightTheme,
        fullScreenCodeDocument,
    ) {
        ReaderMarkwonFactory.create(
            context = context,
            paperColor = paperBaseColor,
            codeHighlightTheme = codeHighlightTheme,
            fullScreenCodeDocument = fullScreenCodeDocument,
        )
    }
    val touchState = remember { ReaderTouchState() }
    val slop = ViewConfiguration.get(context).scaledTouchSlop
    val latestOpenPositionReady by rememberUpdatedState(onOpenPositionReady)
    val latestOnScroll by rememberUpdatedState(onScroll)
    val themeSignature = theme.contentSignature()

    Box(modifier = modifier) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            readerOpenDbg("androidView factory contentLen=${content.length}")
            SafeReaderTextView(ctx).apply {
                this.allowVerticalScroll = allowVerticalScroll
                this.renderPlainTextBody = renderPlainText
                // 横向分页：行级分页按「行高之和 == 可见高度」计算页面，字体 padding 会造成
                // 页尾多出几像素把最后一行裁掉，因此分页视图统一关闭 font padding。
                if (!allowVerticalScroll) {
                    includeFontPadding = false
                    // 行级分页用 StaticLayout 探针按「行」切页，断行策略必须与探针一致
                    // （见 buildReaderProbeLayout），否则探针的行数/行高与真实渲染不同。
                    breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
                    hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
                }
                if (pdfPagedLayout) {
                    PdfImageLayoutHelper.applyPagedPdfTextGravity(this, centerVertically = true)
                    includeFontPadding = false
                }
                if (pdfFullWidthImages) {
                    PdfImageLayoutHelper.setInvertPages(this, invertPdfPages)
                }
                movementMethod = LinkMovementMethod.getInstance()
                setTextColor(theme.textColor.toArgb())
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                textSize = fontSize.toFloat()
                val density = resources.displayMetrics.density
                val padHPx = (readerPaddingHorizontalDp * density).toInt().coerceAtLeast(0)
                val padBottomPx = (readerPaddingDp * density).toInt().coerceAtLeast(0)
                val padTopPx = (readerPaddingTopDp * density).toInt().coerceAtLeast(0)
                setPadding(padHPx, padTopPx, padHPx, padBottomPx)
                ReaderTableSpacing.lineSpacingMultiplier = readerLineSpacingMultiplier
                setLineSpacing(0f, readerLineSpacingMultiplier)
                setTag(TAG_READER_LINE_SPACING, readerLineSpacingMultiplier)
                this.onOpenPositionReady = { latestOpenPositionReady() }

                val sig0 = readerContentSignature(
                    content = content,
                    renderPlainText = renderPlainText,
                    themeName = themeSignature,
                    fontSize = fontSize,
                    codeBlockWrap = codeBlockWrap,
                    codeHighlightTheme = codeHighlightTheme,
                    codeBlockLanguage = codeBlockLanguage,
                    codeLineNumbers = codeLineNumbers,
                )
                syncReaderPendingHighlights(
                    textView = this,
                    highlights = highlights,
                    highlightColorArgb = theme.highlightColor.toArgb(),
                    sourceContentLength = content.length,
                    sourceText = content,
                )
                applyReaderTextContent(
                    textView = this,
                    content = content,
                    renderPlainText = renderPlainText,
                    renderSig = sig0,
                    markwon = markwon,
                    highlights = highlights,
                    highlightColorArgb = theme.highlightColor.toArgb(),
                    pdfFullWidthImages = pdfFullWidthImages,
                    pdfCenterImageVertically = pdfPagedLayout,
                    codeBlockWrap = codeBlockWrap,
                    codeHighlightTheme = codeHighlightTheme,
                    codeBlockLanguage = codeBlockLanguage,
                    codeLineNumbers = codeLineNumbers,
                )

                this.onReaderTextSelectionActiveChange = onReaderTextSelectionActiveChange
                this.onHighlightMenuClick = onHighlightMenuClick
                this.resolveExistingHighlightId = resolveExistingHighlightId
                this.onRemoveHighlightClick = onRemoveHighlightClick
                bindReaderGesturesAndScroll(
                    textView = this,
                    touchState = touchState,
                    slop = slop,
                    allowVerticalScroll = allowVerticalScroll,
                    onScroll = { latestOnScroll(it) },
                    onReadingVerticalScroll = onReadingVerticalScroll,
                    onSwipeRightBookmark = onSwipeRightBookmark,
                    onSwipeDownBookmark = onSwipeDownBookmark,
                    onCenterTap = onCenterTap,
                    onDiagramTap = onDiagramTap,
                )
                post { onViewReady(this) }
            }
        },
        update = { textView ->
            textView.allowVerticalScroll = allowVerticalScroll
            textView.renderPlainTextBody = renderPlainText
            textView.onOpenPositionReady = { latestOpenPositionReady() }
            textView.onReaderTextSelectionActiveChange = onReaderTextSelectionActiveChange
            textView.onHighlightMenuClick = onHighlightMenuClick
            textView.resolveExistingHighlightId = resolveExistingHighlightId
            textView.onRemoveHighlightClick = onRemoveHighlightClick
            textView.setTextColor(theme.textColor.toArgb())
            textView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
            textView.textSize = fontSize.toFloat()
            val density = textView.resources.displayMetrics.density
            val padHPx = (readerPaddingHorizontalDp * density).toInt().coerceAtLeast(0)
            val padBottomPx = (readerPaddingDp * density).toInt().coerceAtLeast(0)
            val padTopPx = (readerPaddingTopDp * density).toInt().coerceAtLeast(0)
            val contentSig = readerContentSignature(
                content = content,
                renderPlainText = renderPlainText,
                themeName = themeSignature,
                fontSize = fontSize,
                codeBlockWrap = codeBlockWrap,
                codeHighlightTheme = codeHighlightTheme,
                codeBlockLanguage = codeBlockLanguage,
                codeLineNumbers = codeLineNumbers,
            )
            val highlightSig = readerHighlightSignature(highlights)
            val highlightColorArgb = theme.highlightColor.toArgb()
            textView.retainedHighlights = retainedHighlights.ifEmpty { highlights }
            // 无论正文是否变化，都同步最新划线，供异步渲染完成时读取。
            syncReaderPendingHighlights(
                textView = textView,
                highlights = highlights,
                highlightColorArgb = highlightColorArgb,
                sourceContentLength = content.length,
                sourceText = content,
            )
            val prevContentSig = textView.getTag(TAG_READER_RENDER_SIG) as? String
            val prevHighlightSig = textView.getTag(TAG_READER_HIGHLIGHT_SIG) as? String
            // TAG_READER_RENDER_SIG 仅存内容签名，改划线颜色/样式时只刷新 span
            val contentChanged = prevContentSig != contentSig
            val highlightsChanged = prevHighlightSig != highlightSig
            if (contentChanged) {
                readerOpenDbg(
                    "contentChanged prevNull=${prevContentSig == null} " +
                        "len=${content.length} hash=${content.hashCode()} " +
                        "prevTail=${prevContentSig?.takeLast(40)}",
                )
                if (pdfPagedLayout) {
                    PdfImageLayoutHelper.clearLayoutState(textView)
                }
                textView.setPadding(padHPx, padTopPx, padHPx, padBottomPx)
            } else if (pdfPagedLayout) {
                textView.setPadding(padHPx, textView.paddingTop, padHPx, padBottomPx)
            } else {
                textView.setPadding(padHPx, padTopPx, padHPx, padBottomPx)
            }
            ReaderTableSpacing.lineSpacingMultiplier = readerLineSpacingMultiplier
            textView.setLineSpacing(0f, readerLineSpacingMultiplier)
            val prevLineSpacing = textView.getTag(TAG_READER_LINE_SPACING) as? Float
            if (prevLineSpacing != null && prevLineSpacing != readerLineSpacingMultiplier && !contentChanged) {
                textView.post {
                    val t = textView.text
                    if (!t.isNullOrEmpty()) textView.text = t
                }
            }
            textView.setTag(TAG_READER_LINE_SPACING, readerLineSpacingMultiplier)
            if (!allowVerticalScroll) {
                textView.includeFontPadding = false
                textView.breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
                textView.hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
            }
            if (pdfPagedLayout) {
                PdfImageLayoutHelper.applyPagedPdfTextGravity(textView, centerVertically = true)
                textView.includeFontPadding = false
            }
            val pdfInvertChanged = if (pdfFullWidthImages) {
                val prevInvert = textView.getTag(R.id.reader_pdf_invert_pages) == true
                PdfImageLayoutHelper.setInvertPages(textView, invertPdfPages)
                prevInvert != invertPdfPages
            } else {
                false
            }

            if (contentChanged) {
                applyReaderTextContent(
                    textView = textView,
                    content = content,
                    renderPlainText = renderPlainText,
                    renderSig = contentSig,
                    markwon = markwon,
                    highlights = highlights,
                    highlightColorArgb = highlightColorArgb,
                    pdfFullWidthImages = pdfFullWidthImages,
                    pdfCenterImageVertically = pdfPagedLayout,
                    codeBlockWrap = codeBlockWrap,
                    codeHighlightTheme = codeHighlightTheme,
                    codeBlockLanguage = codeBlockLanguage,
                    codeLineNumbers = codeLineNumbers,
                )
            } else if (highlightsChanged) {
                val renderComplete = textView.getTag(R.id.reader_markdown_render_complete) as? String
                val markdownStillRendering =
                    !renderPlainText && renderComplete != contentSig
                if (markdownStillRendering) {
                    // 正文尚未落地：只更新 pending，等 finishMarkdownRender 再刷，
                    // 避免在空/旧文本上写死 HIGHLIGHT_SIG 后被空闭包覆盖且不再重组。
                    textView.setTag(TAG_READER_HIGHLIGHT_SIG, null)
                } else if (textView.highlightStylePickerShowing) {
                    // 样式浮窗打开时保留选区上的即时划线，关掉后再按落库位置重刷。
                    textView.setTag(TAG_READER_HIGHLIGHT_SIG, null)
                } else {
                    refreshReaderHighlightSpans(
                        textView = textView,
                        highlights = highlights,
                        highlightColorArgb = highlightColorArgb,
                        sourceContentLength = content.length,
                        highlightSig = highlightSig,
                        sourceText = content,
                    )
                }
            }

            bindReaderGesturesAndScroll(
                textView = textView,
                touchState = touchState,
                slop = slop,
                allowVerticalScroll = allowVerticalScroll,
                onScroll = { latestOnScroll(it) },
                onReadingVerticalScroll = onReadingVerticalScroll,
                onSwipeRightBookmark = onSwipeRightBookmark,
                onSwipeDownBookmark = onSwipeDownBookmark,
                onCenterTap = onCenterTap,
                onDiagramTap = onDiagramTap,
            )
            // 顶栏显隐会重组 AndroidView.update；不要每次都重绑 PDF 布局/滚回 0，
            // 否则点按唤出功能栏时页内滚动会被打回某一页开头。
            if (pdfFullWidthImages &&
                textView.text?.isNotEmpty() == true &&
                (contentChanged || pdfInvertChanged)
            ) {
                PdfImageLayoutHelper.scheduleApplyPdfPageLayout(
                    textView = textView,
                    centerVertically = pdfPagedLayout,
                )
            }
            if (!allowVerticalScroll && contentChanged) {
                textView.post {
                    textView.scrollTo(0, 0)
                    if (pdfPagedLayout) {
                        PdfImageLayoutHelper.applyPdfPageLayout(textView)
                    }
                }
            }
            textView.post { onViewReady(textView) }
        },
    )
    }
}

internal class ReaderTouchState(
    var downX: Float = 0f,
    var downY: Float = 0f,
    var scrollYOnDown: Int = 0,
    /** 本次触摸开始时已有选区，或划词过程中出现选区 → 禁用滑动加书签 */
    var blockBookmarkSwipeGesture: Boolean = false,
    /** 按下时命中可横滑代码块 */
    var codeBlockSpan: ReaderScrollableCodeBlockSpan? = null,
    var lastCodeTouchX: Float = 0f,
    var codeScrolling: Boolean = false,
    /** 按下时命中表格单元格 → 本次触摸禁用滑动加书签，避免与表格拖选/单元格操作互相抢手势 */
    var downOnTableCell: Boolean = false,
    /** 本次触摸已判定为「下拉加书签」手势 */
    var downwardBookmarkSwipe: Boolean = false,
)

/** 当前是否处于文本选区（含 SafeReaderTextView 会话与 Spannable 选区）。 */
internal fun TextView.hasActiveReaderTextSelection(): Boolean {
    (this as? SafeReaderTextView)?.let { return it.isInTextSelection() }
    val spannable = text as? Spannable ?: return false
    val start = Selection.getSelectionStart(spannable)
    val end = Selection.getSelectionEnd(spannable)
    return start >= 0 && end >= 0 && start != end
}

internal fun bindReaderGesturesAndScroll(
    textView: TextView,
    touchState: ReaderTouchState,
    slop: Int,
    allowVerticalScroll: Boolean,
    onScroll: (Float) -> Unit,
    onReadingVerticalScroll: (verticalScrollDeltaPx: Int) -> Unit,
    onSwipeRightBookmark: () -> Unit,
    onSwipeDownBookmark: (() -> Unit)? = null,
    onCenterTap: () -> Unit,
    onDiagramTap: (android.graphics.Bitmap) -> Unit = {},
) {
    var lastFullScreenCodeScrollMs = Long.MIN_VALUE
    fun notifyReaderScroll(tv: TextView, force: Boolean = false) {
        val safe = tv as? SafeReaderTextView
        if (safe?.isFullScreenCodeDocument() == true) {
            val now = android.os.SystemClock.uptimeMillis()
            if (!force && now - lastFullScreenCodeScrollMs < 32L) return
            lastFullScreenCodeScrollMs = now
            // ReaderScreen resolves the source viewport from the host span. Its float argument is
            // the normal Markdown top-character progress and is unused for code documents.
            onScroll(0f)
        } else {
            onScroll(localCharProgressAtScrollTop(tv))
        }
    }

    textView.setOnScrollChangeListener { v, _, scrollY, _, oldScrollY ->
        if (!allowVerticalScroll) return@setOnScrollChangeListener
        if (scrollY != oldScrollY) {
            onReadingVerticalScroll(kotlin.math.abs(scrollY - oldScrollY))
        }
        val tv = v as? TextView ?: return@setOnScrollChangeListener
        notifyReaderScroll(tv)
    }

    (textView as? SafeReaderTextView)?.onReaderCenterTap = onCenterTap
    textView.setOnTouchListener { v, e ->
        val tv = v as? TextView
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchState.downX = e.x
                touchState.downY = e.y
                touchState.scrollYOnDown = tv?.scrollY ?: 0
                touchState.blockBookmarkSwipeGesture = tv?.hasActiveReaderTextSelection() == true
                touchState.codeScrolling = false
                touchState.lastCodeTouchX = e.x
                (tv as? SafeReaderTextView)?.prepareForNewTouch(e.x, e.y)
                val downTarget = (tv as? SafeReaderTextView)?.readerHitTargetAt(e.x, e.y)
                touchState.codeBlockSpan = downTarget?.span as? ReaderScrollableCodeBlockSpan
                touchState.downOnTableCell = downTarget?.kind == ReaderHitKind.TABLE_CELL
                touchState.downwardBookmarkSwipe = false
                // 手指按下即解除目录/书签跳转锁定：否则滑走后 diagram 仍按标题 offset 拉回。
                if (allowVerticalScroll) {
                    clearPendingScrollCharOffset(tv)
                }
                if (tv is SafeReaderTextView && tv.isInTextSelection()) {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                } else if (!allowVerticalScroll && touchState.codeBlockSpan == null) {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val gestureDx = e.x - touchState.downX
                val gestureDy = e.y - touchState.downY
                // 分页模式下只要手势离开按下点，就不允许再触发划词长按：
                // 翻页横滑、下拉加书签、斜向拖动都可能让手指停住超过 500ms，
                // 不在这里取消的话，慢速下拉会被判成长按并弹出划词工具条。
                if (!allowVerticalScroll &&
                    (kotlin.math.abs(gestureDx) > slop || kotlin.math.abs(gestureDy) > slop)
                ) {
                    (tv as? SafeReaderTextView)?.cancelPendingSelectionLongPressForGesture(e.x, e.y)
                }
                // 分页（左右滑动翻页）模式的「下拉加书签」：一旦识别为向下拖动就取消长按，
                // 否则慢速下拉会被 TextView 判成长按，错误弹出选中文案工具栏。
                if (!allowVerticalScroll && onSwipeDownBookmark != null) {
                    val sdx = gestureDx
                    val sdy = gestureDy
                    // 向下为主（1.2 倍即可，斜向下滑也算）：取消长按、独占事件，
                    // 避免被 TextView 判成长按选中，也避免父级 HorizontalPager 抢走触发翻页。
                    if (sdy > slop && sdy > kotlin.math.abs(sdx) * 1.2f) {
                        tv?.cancelLongPress()
                        (tv as? SafeReaderTextView)?.cancelPendingSelectionLongPressForGesture(e.x, e.y)
                        touchState.blockBookmarkSwipeGesture = false
                        touchState.downwardBookmarkSwipe = true
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        return@setOnTouchListener true
                    }
                }
                if (tv?.hasActiveReaderTextSelection() == true) {
                    touchState.blockBookmarkSwipeGesture = true
                }
                if (tv is SafeReaderTextView && tv.isInTextSelection() &&
                    touchState.codeBlockSpan == null &&
                    !tv.isCodeBlockScrolling()
                ) {
                    return@setOnTouchListener false
                }
                val moveTarget = (tv as? SafeReaderTextView)?.readerHitTargetAt(e.x, e.y)
                val codeSpan = touchState.codeBlockSpan
                    ?: (moveTarget?.span as? ReaderScrollableCodeBlockSpan)
                if (codeSpan != null && tv is SafeReaderTextView) {
                    val dx = e.x - touchState.downX
                    val dy = e.y - touchState.downY
                    val adx = kotlin.math.abs(dx)
                    val ady = kotlin.math.abs(dy)
                    if (tv.isCodeBlockScrolling() || (adx > slop && adx > ady)) {
                        touchState.codeScrolling = true
                        touchState.blockBookmarkSwipeGesture = true
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        // 不 return true：横滑由 onTouchEvent 在 super 之前消费，避免 Editor 抢走
                    }
                }
                if (allowVerticalScroll && tv is SafeReaderTextView) {
                    val dx = e.x - touchState.downX
                    val dy = e.y - touchState.downY
                    val markedDrag = tv.tryMarkVerticalScrollDrag(dx, dy)
                    if (markedDrag) {
                        // 用户真正开始拖动即放弃目录置顶意图（程序触发的 scrollTo 不经此路径，故安全）。
                        clearReaderScrollToTop(tv)
                        // 纵向拖动一开始就走 onScroll：清除跳转补滚，并在顶部/底部无 scrollY 变化时仍能扩窗。
                        notifyReaderScroll(tv)
                    } else if (tv.isUserVerticalScrollDrag()) {
                        val atTopPullingPrev = tv.scrollY <= 0 && dy > slop
                        val atBottomPullingNext = isReaderTextViewAtScrollBottom(tv) && dy < -slop
                        if (atTopPullingPrev || atBottomPullingNext) {
                            notifyReaderScroll(tv)
                        }
                    }
                }
                if (!allowVerticalScroll && tv != null &&
                    !touchState.codeScrolling &&
                    (tv as? SafeReaderTextView)?.isCodeBlockScrolling() != true &&
                    touchState.codeBlockSpan == null
                ) {
                    val dx = e.x - touchState.downX
                    val dy = e.y - touchState.downY
                    val adx = kotlin.math.abs(dx)
                    val ady = kotlin.math.abs(dy)
                    when {
                        ady > adx && ady > slop -> {
                            // 纵向手势由 TextView 消费，避免上下滚动；横向交给 HorizontalPager 翻页
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            return@setOnTouchListener true
                        }
                        adx > ady && adx > slop -> {
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                            return@setOnTouchListener false
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                (tv as? SafeReaderTextView)?.endTouchGestureForConsumedEvent()
                if (!allowVerticalScroll) {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                }
                val wasVerticalDrag = (tv as? SafeReaderTextView)?.isUserVerticalScrollDrag() == true
                if (allowVerticalScroll && wasVerticalDrag) {
                    clearPendingScrollCharOffset(tv)
                    if (tv != null) notifyReaderScroll(tv, force = true)
                }
                val blockBookmarkSwipe = touchState.blockBookmarkSwipeGesture ||
                    touchState.downOnTableCell ||
                    touchState.codeScrolling ||
                    (tv as? SafeReaderTextView)?.isCodeBlockScrolling() == true ||
                    tv?.hasActiveReaderTextSelection() == true
                val wasCodeScrolling = touchState.codeScrolling ||
                    (tv as? SafeReaderTextView)?.isCodeBlockScrolling() == true
                touchState.blockBookmarkSwipeGesture = false
                touchState.codeScrolling = false
                touchState.codeBlockSpan = null
                touchState.downOnTableCell = false
                if (e.actionMasked != MotionEvent.ACTION_UP) return@setOnTouchListener false
                // 划词/选区期间跳过预览、链接与滑动加书签
                if (tv is SafeReaderTextView && tv.isInTextSelection()) {
                    return@setOnTouchListener false
                }
                val dismissedSelection = (tv as? SafeReaderTextView)?.takeOutsideTapDismissedSelection() == true
                val dx = e.x - touchState.downX
                val dy = e.y - touchState.downY
                val adx = kotlin.math.abs(dx)
                val ady = kotlin.math.abs(dy)
                if (adx < slop && ady < slop) {
                    if (tv is SafeReaderTextView &&
                        tv.dispatchCodeBlockCopyIfPresent(touchState.downX, touchState.downY)
                    ) {
                        return@setOnTouchListener true
                    }
                    val upTarget = (tv as? SafeReaderTextView)?.readerHitTargetAt(
                        touchState.downX,
                        touchState.downY,
                    )
                    val previewBitmap = if (upTarget?.canPreview == true) {
                        (tv as? SafeReaderTextView)?.previewableBitmapAt(
                            touchState.downX,
                            touchState.downY,
                        )
                    } else {
                        null
                    }
                    if (previewBitmap != null) {
                        onDiagramTap(previewBitmap)
                        return@setOnTouchListener true
                    }
                    if (tv is SafeReaderTextView && tv.dispatchLinkClickIfPresent(e.x, e.y)) {
                        return@setOnTouchListener true
                    }
                    if (tv is SafeReaderTextView && tv.selectCoveringHighlightAt(e.x, e.y)) {
                        return@setOnTouchListener true
                    }
                    val onCodeBlock = upTarget?.kind == ReaderHitKind.CODE_BLOCK
                    // 代码块由 TextView 自己处理中部点按，避免溢出手势独占时漏掉、普通路径重复触发。
                    if (!dismissedSelection && !blockBookmarkSwipe && !onCodeBlock &&
                        (tv as? SafeReaderTextView)?.isReaderCenterChromeZone(e.x, e.y) == true
                    ) {
                        onCenterTap()
                    }
                } else if (!blockBookmarkSwipe && !wasCodeScrolling &&
                    allowVerticalScroll && dx > 120f && dx > ady * 2f
                ) {
                    onSwipeRightBookmark()
                } else if (!blockBookmarkSwipe && onSwipeDownBookmark != null &&
                    (touchState.downwardBookmarkSwipe || dy > 120f) &&
                    dy > adx * 1.2f &&
                    (!allowVerticalScroll ||
                        (tv != null && touchState.scrollYOnDown == 0 && tv.scrollY == 0))
                ) {
                    onSwipeDownBookmark.invoke()
                    return@setOnTouchListener true
                }
            }
        }
        false
    }
}

internal fun scrollTextViewToProgress(tv: TextView, progress: Float) {
    val layout = tv.layout ?: return
    val innerH = tv.height - tv.paddingTop - tv.paddingBottom
    if (innerH <= 0) return
    val maxScroll = (layout.height - innerH).coerceAtLeast(0)
    val y = (maxScroll * progress.coerceIn(0f, 1f)).toInt()
    tv.scrollTo(0, y)
}

/** 取 TextView 当前视口顶部附近可见的纯文本，用作书签预览。 */
internal fun previewPlainTextFromTextViewTop(tv: TextView): String {
    val layout = tv.layout ?: return ""
    val text = tv.text ?: return ""
    val len = text.length
    if (len == 0) return ""
    val padTop = tv.compoundPaddingTop
    val y = (tv.scrollY + padTop).coerceAtLeast(0)
    val line = layout.getLineForVertical(y).coerceIn(0, (layout.lineCount - 1).coerceAtLeast(0))
    val start = layout.getLineStart(line).coerceIn(0, (len - 1).coerceAtLeast(0))
    val end = (start + 160).coerceAtMost(len)
    return text.substring(start, end)
        .replace('\n', ' ')
        .trim()
        .ifEmpty { tv.context.getString(R.string.bookmark_default_preview) }
        .take(100)
}

/**
 * TextView.bringPointIntoView 会把光标所在行的行顶滚进视口。
 * PDF 页图通常整页是一行且高于屏幕：点按页中会把「当前页开头」跳到顶部。
 * 若该超高行已经与视口相交，则不要再对齐行顶。
 */
internal fun shouldSkipBringPointIntoViewForVisibleTallLine(
    lineTop: Int,
    lineBottom: Int,
    scrollY: Int,
    innerHeight: Int,
): Boolean {
    if (innerHeight <= 0) return false
    if (lineBottom - lineTop <= innerHeight) return false
    return lineBottom > scrollY && lineTop < scrollY + innerHeight
}

private const val CODE_ANCHOR_RESTORE_ATTEMPTS = 6

internal data class FullScreenCodeViewportRestore(
    val anchor: CodeSourceAnchor,
    val horizontalScrollX: Int,
    val replacedSpan: ReaderScrollableCodeBlockSpan,
    val replacedText: CharSequence,
)

/**
 * 阅读器 TextView：参考 Legado 自管触摸选区、文字高亮和首尾句柄；
 * 保留 textIsSelectable 仅用于无障碍，触摸路径不与系统 Editor 混用。
 */
/**
 * 纵向滚动松手后是否启动惯性滑动（fling）。
 *
 * 规则：
 * 1. 只在纵向滚动模式下有意义，且必须有可滚动范围；
 * 2. 纵向速度必须超过 [minVelocityPx]（速度太小、只是慢慢拖到底就不滑）；
 * 3. 手势必须以纵向为主（横滑翻页/加书签不触发）。
 */
internal fun shouldStartVerticalFling(
    velocityY: Float,
    velocityX: Float,
    minVelocityPx: Int,
    maxScroll: Int,
): Boolean {
    if (maxScroll <= 0) return false
    if (kotlin.math.abs(velocityY) < minVelocityPx.coerceAtLeast(1)) return false
    if (kotlin.math.abs(velocityY) <= kotlin.math.abs(velocityX)) return false
    return true
}

/**
 * 纵向惯性滑动的最小触发速度（dp/s）。
 *
 * 取 400dp/s：正常「甩一下」远高于它，而慢慢拖动再松手（约 200~600dp/s）不会继续滑，
 * 符合「速度过小不触发」的预期，也避免阅读时误触发大段滑动。
 */
internal const val READER_MIN_FLING_VELOCITY_DP = 400f

internal open class SafeReaderTextView(context: Context) : TextView(context) {
    var allowVerticalScroll: Boolean = true
    /** 正文是否按纯文本渲染；扩窗 stash 恢复时需与写入内容一致。 */
    var renderPlainTextBody: Boolean = false
    var onReaderTextSelectionActiveChange: ((Boolean) -> Unit)? = null
    /** 选区菜单点「划线」时回调选中文本、展示层起止与窗口坐标选区矩形（保持选区）。 */
    var onHighlightMenuClick: (
        (
            text: String,
            displayedStart: Int,
            displayedEnd: Int,
            selectionBoundsInWindow: android.graphics.Rect,
        ) -> Unit
    )? = null
    /** 当前选区若已有划线则返回其 id，用于菜单显示「取消划线」。 */
    var resolveExistingHighlightId: ((text: String, displayedStart: Int, displayedEnd: Int) -> Long?)? =
        null
    /** 选区菜单点「取消划线」。 */
    var onRemoveHighlightClick: ((highlightId: Long) -> Unit)? = null
    /**
     * 本次选区刚创建的划线 id。Markdown 展示坐标与源码坐标不一致时，
     * [resolveExistingHighlightId] 可能暂时匹配不到，靠此把菜单切成「取消划线」。
     */
    var selectionBoundHighlightId: Long? = null
        private set
    private var selectionBoundStart: Int = -1
    private var selectionBoundEnd: Int = -1
    /** 已点「划线」、落库尚未完成：菜单先显示「取消划线」。 */
    private var selectionHighlightPending: Boolean = false
    /** 落库完成前用户已点「取消划线」：收到 id 后立刻删掉。 */
    private var selectionHighlightAddCancelled: Boolean = false
    /**
     * 本地刚点「取消划线」：删除尚未从 Flow 反映时 [resolveExistingHighlightId] 仍可能命中，
     * 此期间菜单强制显示「划线」，直到选区变化或再次点划线。
     */
    private var suppressCancelTitleAfterLocalRemove: Boolean = false
    /**
     * 划线样式浮窗是否正在显示。为 true 时暂不按落库结果重刷划线，保留选区上的即时样式。
     * 点到选区外或系统关掉浮动菜单时仍结束选区，不再把「复制 / 取消划线」拉回来。
     */
    var highlightStylePickerShowing: Boolean = false
    /** 本次按下已经因为点到选区外而清掉选区，松手时不要再唤出顶栏。 */
    private var outsideTapDismissedSelection = false
    /** 系统关掉浮动菜单后已 post 结束选区；测试里同步执行这段收尾。 */
    internal var postedExternalSelectionDismissForTest = false
    /**
     * Compose update 写入的最新划线；异步 Markdown/PrecomputedText 完成时从此读取，
     * 避免启动渲染时闭包捕获的空列表在完成后把 span 清掉。
     */
    var pendingHighlights: List<HighlightEntity> = emptyList()
    /**
     * 全书划线，含当前窗口没投影成功的条目。
     * 重刷时若源码坐标对不上展示层，用它把已经画上的样式留住。
     */
    var retainedHighlights: List<HighlightEntity> = emptyList()
    private val activeDraftHighlightIds = LinkedHashSet<Long>()
    private val cancelledDraftHighlightIds = LinkedHashSet<Long>()
    var pendingHighlightColorArgb: Int = 0
    var pendingHighlightSourceLength: Int = -1
    var pendingHighlightSourceText: String? = null
    /**
     * 打开书/书签定位已落到正确 scroll 后回调（主线程）。
     * 用于尽早揭开进页遮罩，不必再等 Compose await 轮询。
     */
    var onOpenPositionReady: (() -> Unit)? = null
    /** 代码块独占触摸时 OnTouchListener 收不到 UP，由此补中部点按唤栏。 */
    var onReaderCenterTap: (() -> Unit)? = null
    /** 同一轮 Markdown 渲染只通知一次揭罩，避免 onLayout 重复 bump restore。 */
    private var openPositionSignaledForRender: Any? = null
    /**
     * 全屏代码的 ReplacementSpan 只画当前可视行。TextView 纵向滚动时，硬件渲染可能只平移
     * 已缓存的行显示列表而不重新调用 span.draw，结果首屏之后出现空白；因此滚动中必须显式
     * 请求重绘。这里只在正文对象变化时扫描一次 span，避免每个滚动帧做 SpanSet 查询。
     */
    private var codeViewportStateText: CharSequence? = null
    private var hasFullScreenCodeDocument = false
    private var fullScreenCodeSpan: ReaderScrollableCodeBlockSpan? = null
    private var cachedCodeViewportSpan: ReaderScrollableCodeBlockSpan? = null
    private var cachedCodeViewportLayout: Layout? = null
    private var cachedCodeViewportScrollY = Int.MIN_VALUE
    private var cachedCodeViewportHeight = -1
    private var cachedCodeViewportWidth = -1
    private var cachedCodeViewportOriginY = Float.NaN
    private var cachedCodeViewport: CodeSourceViewport? = null
    private var pendingFullScreenCodeViewportRestore: FullScreenCodeViewportRestore? = null
    /** 上次全屏代码 layout 的宽度：只有宽度变化（旋转/分屏）才需要按源码锚点重定位。 */
    private var lastFullScreenCodeLayoutWidth = -1

    fun registerDraftHighlight(highlightId: Long) {
        if (highlightId < 0L) activeDraftHighlightIds += highlightId
    }

    fun unregisterDraftHighlight(highlightId: Long) {
        activeDraftHighlightIds -= highlightId
    }

    fun cancelDraftHighlight(highlightId: Long) {
        if (highlightId >= 0L) return
        activeDraftHighlightIds -= highlightId
        cancelledDraftHighlightIds += highlightId
    }

    fun consumeDraftHighlightCancellation(highlightId: Long): Boolean =
        cancelledDraftHighlightIds.remove(highlightId)

    fun isDraftHighlightActive(highlightId: Long): Boolean =
        highlightId < 0L && highlightId in activeDraftHighlightIds

    fun clearOpenPositionReadySignal() {
        openPositionSignaledForRender = null
    }

    fun signalOpenPositionReady(reason: String) {
        val complete = getTag(R.id.reader_markdown_render_complete) ?: return
        if (openPositionSignaledForRender == complete) return
        openPositionSignaledForRender = complete
        readerOpenDbg("openPositionReady reason=$reason scrollY=$scrollY")
        onOpenPositionReady?.invoke()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        ReaderTableSpacing.lineSpacingMultiplier = lineSpacingMultiplier
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (isFullScreenCodeDocument()) {
            // 纯代码文档：把视图高度撑到约束允许的最大高度（通常即整屏视口）。
            // 短文件时 TextView 否则按内容收缩，导致横向滚动条贴在代码末行下方、
            // 且代码下方空白区域脱离视图触摸范围（无法横滑查看代码）。
            val heightMode = MeasureSpec.getMode(heightMeasureSpec)
            val heightSize = MeasureSpec.getSize(heightMeasureSpec)
            if (measuredHeight < heightSize &&
                (heightMode == MeasureSpec.AT_MOST || heightMode == MeasureSpec.UNSPECIFIED)
            ) {
                setMeasuredDimension(measuredWidth, heightSize)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        ReaderTableSpacing.lineSpacingMultiplier = lineSpacingMultiplier
        publishCodeBlockViewport()
        refreshCodeViewportRedrawState()
        // 纯色底画在文字下；下划线画在文字上。不用 LineBackgroundSpan，避免 ParagraphStyle 卡死布局。
        drawReaderHighlightDecorations(this, canvas, underText = true)
        drawReaderSelectionBackground(canvas)
        drawReaderTableSelection(canvas)
        // A full-screen source document is one object-replacement character. Its host-drawn
        // implementation already paints every visible row, so TextView's cached text line would
        // only add an empty replacement glyph pass on each scroll frame.
        val drewFullScreenCode = if (hasFullScreenCodeDocument) {
            // Some MIUI hardware-rendered interop layers do not clip a host-drawn
            // ReplacementSpan to the AndroidView bounds. Keep the full-screen code strictly
            // inside its own TextView so a sticky definition bar above it cannot be overpainted.
            val save = canvas.save()
            try {
                // onDraw receives a canvas already translated by the TextView's scroll offset.
                // Clip in that same content coordinate space; clipping at 0..height makes the
                // visible region empty as soon as a large source document scrolls.
                canvas.clipRect(
                    scrollX.toFloat(),
                    scrollY.toFloat(),
                    (scrollX + width).toFloat(),
                    (scrollY + height).toFloat(),
                )
                drawFullScreenCodeDocument(canvas)
            } finally {
                canvas.restoreToCount(save)
            }
        } else {
            false
        }
        if (!drewFullScreenCode) {
            super.onDraw(canvas)
        }
        // 行内公式的底色画在 ReplacementSpan 里，会盖住先画的选区；公式画完后再补一层。
        drawInlineFormulaSelectionOverlay(canvas)
        drawReaderHighlightDecorations(this, canvas, underText = false)
        drawReaderSelectionHandles(canvas)
    }

    /**
     * ReplacementSpan gets the full laid-out document as its canvas clip on some devices, so
     * publish the actual on-screen viewport for full-screen code blocks.
     */
    private fun publishCodeBlockViewport() {
        ReaderCodeBlockSettings.viewportTopPx =
            (scrollY - totalPaddingTop).coerceAtLeast(0)
        ReaderCodeBlockSettings.viewportHeightPx =
            (height - totalPaddingTop - totalPaddingBottom).coerceAtLeast(0)
    }

    private fun refreshCodeViewportRedrawState() {
        val currentText = text ?: return
        if (currentText === codeViewportStateText) return
        codeViewportStateText = currentText
        fullScreenCodeSpan = (currentText as? Spanned)
            ?.getSpans(0, currentText.length, ReaderScrollableCodeBlockSpan::class.java)
            ?.firstOrNull { it.fullScreenCodeDocument }
        val hadFullScreenCodeDocument = hasFullScreenCodeDocument
        hasFullScreenCodeDocument = fullScreenCodeSpan != null
        if (!hadFullScreenCodeDocument && hasFullScreenCodeDocument) {
            // 纯代码文档就绪时，onMeasure 首测通常发生在 setText 之前（当时还不是代码文档，
            // 不会撑满视口高度）。这里补一次布局，让视图高度扩展到整屏：
            // 短代码文件的横向滚动条才能固定在屏幕底部，空白区域也纳入触摸范围。
            requestLayout()
        }
    }

    /**
     * TextView caches the TextLine that owns a ReplacementSpan. The cache survives vertical
     * scrolling and can leave most of a large code file blank. Painting the code in the host
     * View's own display list makes scroll invalidation deterministic and avoids span reattachment.
     */
    private fun drawFullScreenCodeDocument(canvas: Canvas): Boolean {
        val span = fullScreenCodeSpan ?: return false
        val textLayout = layout ?: return false
        val spanned = text as? Spanned ?: return false
        val start = spanned.getSpanStart(span)
        if (start < 0) return false
        val line = textLayout.getLineForOffset(start)
        span.drawFullScreenByHost(
            canvas = canvas,
            x = textLayout.getLineLeft(line),
            top = textLayout.getLineTop(line),
            bottom = textLayout.getLineBottom(line),
            paint = paint,
            viewportPx = codeBlockViewportWidth(),
        )
        return true
    }

    /** 引用计数：多个并发异步渲染各自递增，仅全部完成后才解除抑制。 */
    private var suppressScrollRefCount: Int = 0
    val suppressReaderScrollSideEffects: Boolean
        get() = suppressScrollRefCount > 0
    var allowReaderScrollSideEffects: Boolean = false
        private set

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val scrollDragSlop = touchSlop * 3
    private var touchDownX = 0f
    private var touchDownY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var isVerticalScrollDrag = false
    /** 纵向惯性滑动（fling）：Scroller 驱动 computeScroll 逐帧 scrollTo。 */
    private val verticalFlingScroller = android.widget.OverScroller(context)
    private var verticalFlingActive = false
    private var lastFlingFrameUptimeMs = 0L
    private var flingVelocityTracker: VelocityTracker? = null
    /**
     * 本次手势是否已进入纵向拖动。
     *
     * 手势层的 OnTouchListener 在 ACTION_UP 会先调 [endTouchGestureForConsumedEvent] 把
     * [isVerticalScrollDrag] 复位，之后 `onTouchEvent` 再判就永远是 false，惯性滑动不会触发，
     * 所以这里单独记一份，只在 DOWN 时清零。
     */
    private var verticalDragStartedThisGesture = false
    private val minFlingVelocityPx =
        (READER_MIN_FLING_VELOCITY_DP * resources.displayMetrics.density).toInt()
    /** 当前手势相对按下点的纵向位移（+ 手指下移=想看上文；- 手指上移=想看下文），用于扩窗方向门控。 */
    private var lastDragDy = 0f
    /** 本次触摸落在 Mermaid/图表 span 上，整段手势内禁止扩窗。 */
    private var gestureOnDiagram = false
    /** 本次触摸落在可横滑代码块上。 */
    private var gestureOnCodeBlock = false
    private var activeCodeBlockSpan: ReaderScrollableCodeBlockSpan? = null
    private var lastCodeTouchX = 0f
    private var lastCodeTouchY = 0f
    private var codeScrolling = false
    private var codeGestureCanceledTextView = false
    private var codeCopyDown = false
    /** 超宽代码块从 DOWN 起由 dispatchTouchEvent 独占，防止 Compose 父级先截走 MOVE。 */
    private var interceptOverflowCodeGesture = false
    private var codeSelectionSpan: ReaderScrollableCodeBlockSpan? = null
    private var codeSelectionAnchor = -1
    private var codeHandleDraggingEnd: Boolean? = null
    /** 每次手指按下只允许触发一次扩窗，避免连续扩到全书末尾。 */
    private var windowExpandConsumedThisGesture = false
    private var selectionActive = false
    private var tableSelection: ReaderTableSelection? = null
    private var tableSelectionAnchor: ReaderTableCellHit? = null
    private var savedSelStart = -1
    private var savedSelEnd = -1
    private var readerSelectionActionMode: ActionMode? = null
    /** true 表示当前选区完全由阅读器管理；系统无障碍选区仍使用 Editor 原生句柄。 */
    private var customSelectionSessionActive = false
    private var activeSelectionHandle: ReaderTextSelectionTouch.SelectionHandle? = null
    private var selectionHandleAnchorOffset = -1
    private val readerSelectionColor = highlightColor
    private val selectionBackgroundPath = Path()
    private val formulaSelectionPath = Path()
    private val selectionBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val selectionHandlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    /** DOWN 在选区外时先标记，UP 仍为轻微点击且仍在选区外才真正清除（避免句柄 DOWN 被误杀）。 */
    private var pendingOutsideTapDismiss = false
    /** 正在主动清理选区 UI，避免 ActionMode.onDestroy 递归再 dismiss。 */
    private var clearingSelectionUi = false
    /**
     * 正在为刷新「划线/取消划线」文案而重建 Floating ActionMode。
     * MIUI FloatingToolbar 按 itemId 缓存按钮文字，invalidate/setTitle 都不会改文案，必须 finish 再拉起。
     */
    private var recreatingSelectionActionMode = false
    /** 已应用到浮动菜单的文案状态；同状态不再 finish/start，避免连闪两次。 */
    private var appliedMenuShowsCancel: Boolean? = null
    /** [refreshHighlightMenuTitle] 已 post，合并多次调用为一次重建。 */
    private var menuRefreshQueued = false
    /** 划词选区是否已递增 suppressScrollRefCount（配对递减）。 */
    private var selectionIncrementedSuppress = false
    /** DOWN 时命中链接，UP 时优先跳转而非进入 Editor 选词。 */
    private var pendingLinkTarget: ReaderHitTarget? = null

    private val linkMovement = ReaderLinkMovementMethod.getInstance()
    private val selectionMovement = ArrowKeyMovementMethod.getInstance()

    /**
     * 必须用 [ActionMode.Callback2]：手动 [startActionMode] 重建菜单时，
     * 若无 [ActionMode.Callback2.onGetContentRect]，浮动条会落到屏幕顶部。
     */
    private val selectionActionModeCallback = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            readerSelectionActionMode = mode
            populateSelectionMenu(menu)
            // MIUI/HyperOS 常在回调返回后再注入系统芯片，延迟清理
            scheduleHideSelectionSearchAction()
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            populateSelectionMenu(menu)
            scheduleHideSelectionSearchAction()
            return true
        }

        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
            return when (item?.itemId) {
                MENU_ID_COPY -> copySelectionToClipboard()
                MENU_ID_HIGHLIGHT, MENU_ID_CANCEL_HIGHLIGHT -> handleHighlightMenuClick(mode)
                else -> launchProcessTextFromMenu(item)
            }
        }

        override fun onDestroyActionMode(mode: ActionMode?) {
            if (readerSelectionActionMode == mode) readerSelectionActionMode = null
            // 主动重建菜单：保留选区，由 recreate 的 post 重新拉起 ActionMode。
            if (recreatingSelectionActionMode) return
            // 手指仍按着且由我们扩选时，系统若暂时拆菜单，等当前手势结束再恢复。
            // 松手后不能继续保护，否则会留下「高亮还在、句柄已消失」的孤儿选区。
            if ((freezeSelectionExtendUntilUp || tableSelection != null) && pointerDown) {
                post {
                    if (!clearingSelectionUi &&
                        selectionActive &&
                        (freezeSelectionExtendUntilUp || tableSelection != null) &&
                        pointerDown &&
                        (tableSelection != null || hasSelectionRange()) &&
                        readerSelectionActionMode == null
                    ) {
                        restoreSelectionActionMode()
                    }
                }
                return
            }
            // 点到选区外时系统会先关掉浮动菜单。这里结束选区，样式浮窗也不能把按钮再拉起来。
            if (!clearingSelectionUi && selectionActive) {
                postedExternalSelectionDismissForTest = true
                post {
                    if (!clearingSelectionUi &&
                        selectionActive &&
                        readerSelectionActionMode == null &&
                        !recreatingSelectionActionMode &&
                        !(freezeSelectionExtendUntilUp && pointerDown) &&
                        !(tableSelection != null && pointerDown)
                    ) {
                        dismissSelection()
                    }
                }
            }
        }

        override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: Rect) {
            tableSelection?.let { selection ->
                tableSelectionBoundsInView(this@SafeReaderTextView, selection)?.let {
                    outRect.set(it)
                    return
                }
            }
            val range = currentSelectionRange()
            val local = if (range != null) {
                selectionContentRectInView(range.first, range.last + 1)
            } else {
                null
            }
            if (local != null) {
                outRect.set(local)
            } else {
                // 避免空矩形被框架当成 (0,0) 贴顶
                outRect.set(
                    paddingLeft,
                    paddingTop,
                    (width - paddingRight).coerceAtLeast(paddingLeft + 1),
                    paddingTop + 1,
                )
            }
        }
    }

    init {
        // 保留 selectable 以支持系统辅助功能；触摸长按选区与句柄由阅读器统一管理，
        // 避免 Editor 与自定义字符命中同时生成两套选区。
        setTextIsSelectable(true)
        includeFontPadding = false
        movementMethod = linkMovement
        isVerticalScrollBarEnabled = false
        isLongClickable = true
        isFocusable = true
        isFocusableInTouchMode = true
        customSelectionActionModeCallback = selectionActionModeCallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setTextClassifier(TextClassifier.NO_OP)
        }
    }

    /**
     * 系统翻译从 [getText] 截当前选区。代码块内部选区在底层只是对象替换符，
     * 导出时换成真正选中的源码。
     */
    override fun getText(): CharSequence {
        val raw = super.getText() ?: return ""
        val spannable = raw as? Spannable ?: return raw
        val span = codeSelectionSpan
        if (span == null || !span.hasSelection()) return raw
        val cached = processTextExportText
        if (cached != null && cached.delegate === spannable) return cached
        return ProcessTextExportSpannable(spannable).also { processTextExportText = it }
    }

    private var processTextExportText: ProcessTextExportSpannable? = null

    private fun populateSelectionMenu(menu: Menu?) {
        menu ?: return
        menu.clear()
        menu.add(Menu.NONE, MENU_ID_COPY, 0, context.getString(R.string.selection_menu_copy))
        if (tableSelection != null) {
            stripSearchMenuItems(menu)
            stripUnsupportedTableSelectionItems(menu)
            patchProcessTextMenuItems(menu)
            appliedMenuShowsCancel = false
            return
        }
        // 划线 / 取消划线必须用不同 itemId：MIUI FloatingToolbar 按 id 缓存芯片文案，
        // 同 id 只改 title 时界面仍显示「划线」。
        val showCancel = shouldShowCancelHighlightTitle()
        if (showCancel) {
            menu.add(
                Menu.NONE,
                MENU_ID_CANCEL_HIGHLIGHT,
                1,
                context.getString(R.string.selection_menu_cancel_highlight),
            )
        } else {
            menu.add(
                Menu.NONE,
                MENU_ID_HIGHLIGHT,
                1,
                context.getString(R.string.selection_menu_highlight),
            )
        }
        appliedMenuShowsCancel = showCancel
        // 若系统/ROM 在 clear 之后又塞回「搜索」，立刻剔除
        stripSearchMenuItems(menu)
        patchProcessTextMenuItems(menu)
    }

    /** 系统翻译读取 Menu Intent 里预先写入的选区；代码块必须改成内部源码。 */
    private fun patchProcessTextMenuItems(menu: Menu?) {
        menu ?: return
        val selected = currentSelectedText()
        if (selected.isBlank()) return
        for (i in 0 until menu.size()) {
            val item = menu.getItem(i) ?: continue
            val intent = item.intent ?: continue
            if (intent.action == Intent.ACTION_PROCESS_TEXT) {
                intent.putExtra(Intent.EXTRA_PROCESS_TEXT, selected)
                intent.putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            }
        }
    }

    private fun launchProcessTextFromMenu(item: MenuItem?): Boolean {
        val intent = item?.intent ?: return false
        if (intent.action != Intent.ACTION_PROCESS_TEXT) return false
        val selected = currentSelectedText()
        if (selected.isBlank()) return false
        intent.putExtra(Intent.EXTRA_PROCESS_TEXT, selected)
        intent.putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** 去掉划词菜单里的「搜索」（含 WEB_SEARCH / 标题匹配）。 */
    private fun stripSearchMenuItems(menu: Menu?) {
        menu ?: return
        val removeIds = ArrayList<Int>(4)
        for (i in 0 until menu.size()) {
            val item = menu.getItem(i) ?: continue
            if (isSelectionSearchMenuItem(item)) {
                removeIds.add(item.itemId)
            }
        }
        for (id in removeIds) {
            menu.removeItem(id)
        }
    }

    private fun isSelectionSearchMenuItem(item: MenuItem): Boolean {
        val title = item.title?.toString()?.trim().orEmpty()
        if (title == "搜索" ||
            title == "網頁搜尋" ||
            title == "网页搜索" ||
            title.equals("Search", ignoreCase = true) ||
            title.equals("Web search", ignoreCase = true)
        ) {
            return true
        }
        val action = item.intent?.action
        return action == Intent.ACTION_WEB_SEARCH || action == Intent.ACTION_SEARCH
    }

    /**
     * 表格选区不是 TextView 的字符范围。澎湃系统注入的「选择」会尝试用
     * WordIterator 重新选词，「常用语」也会读取同一套字符下标，都会对表格
     * 的自定义选区触发 IndexOutOfBoundsException。表格菜单只保留复制。
     */
    private fun stripUnsupportedTableSelectionItems(menu: Menu?) {
        if (tableSelection == null) return
        menu ?: return
        val removeIds = ArrayList<Int>(2)
        for (i in 0 until menu.size()) {
            val item = menu.getItem(i) ?: continue
            if (isUnsupportedTableSelectionItem(item)) {
                removeIds.add(item.itemId)
            }
        }
        for (id in removeIds) {
            menu.removeItem(id)
        }
    }

    private fun isUnsupportedTableSelectionItem(item: MenuItem): Boolean {
        val title = item.title?.toString()?.trim().orEmpty()
        return title == "选择" ||
            title == "選擇" ||
            title.equals("Select", ignoreCase = true) ||
            title == "常用语" ||
            title == "常用語" ||
            title.equals("Common phrases", ignoreCase = true)
    }

    private fun scheduleHideSelectionSearchAction() {
        val mode = readerSelectionActionMode
        val sanitize = {
            if (readerSelectionActionMode === mode) {
                val menu = mode?.menu
                stripSearchMenuItems(menu)
                stripUnsupportedTableSelectionItems(menu)
                patchProcessTextMenuItems(menu)
            }
        }
        sanitize()
        // HyperOS 可能在 onCreateActionMode/onPrepareActionMode 返回后异步注入按钮。
        // 两次短延迟覆盖不同版本的 FloatingToolbar 注入时机，普通正文仍只清理搜索。
        post(sanitize)
        postDelayed(sanitize, 120L)
    }

    private fun shouldShowCancelHighlightTitle(): Boolean {
        if (suppressCancelTitleAfterLocalRemove) return false
        return selectionHighlightPending || currentSelectionExistingHighlightId() != null
    }

    private fun currentSelectedText(): String {
        tableSelection?.let { return tableSelectionText(this, it) }
        val codeSpan = codeSelectionSpan
        if (codeSpan != null && codeSpan.hasSelection()) {
            return codeSpan.selectedText()
        }
        val range = currentSelectionRange() ?: return ""
        val body = text ?: return ""
        return extractReaderSelectionText(body, range.first, range.last + 1, context)
    }

    private fun currentSelectionRange(): IntRange? {
        val body = text ?: return null
        val selStart = Selection.getSelectionStart(body)
        val selEnd = Selection.getSelectionEnd(body)
        if (selStart < 0 || selEnd < 0 || selStart == selEnd) return null
        val start = minOf(selStart, selEnd)
        val end = maxOf(selStart, selEnd).coerceAtMost(body.length)
        if (start >= end) return null
        return start until end
    }

    private fun currentSelectionExistingHighlightId(): Long? {
        if (tableSelection != null) return null
        val codeSpan = codeSelectionSpan
        if (codeSpan != null && codeSpan.hasSelection()) {
            val covering = codeSpan.highlightRangeCovering(codeSpan.selectionStart)
            if (covering != null &&
                covering.highlightId > 0L &&
                covering.start == codeSpan.selectionStart &&
                covering.end == codeSpan.selectionEnd
            ) {
                return covering.highlightId
            }
        }
        val range = currentSelectionRange() ?: return null
        val start = range.first
        val endExclusive = range.last + 1
        (text as? Spanned)?.let { spanned ->
            readerHighlightIdCovering(spanned, start, endExclusive)?.let { return it }
        }
        val boundId = selectionBoundHighlightId
        if (boundId != null &&
            selectionBoundStart >= 0 &&
            selectionBoundEnd > selectionBoundStart &&
            kotlin.math.abs(start - selectionBoundStart) <= 2 &&
            kotlin.math.abs(endExclusive - selectionBoundEnd) <= 2
        ) {
            return boundId
        }
        val selected = currentSelectedText()
        if (selected.isBlank()) return null
        return resolveExistingHighlightId?.invoke(selected, start, endExclusive)
    }

    /** 划线落库成功后绑定到当前选区，并把菜单标题改为「取消划线」。 */
    fun bindSelectionHighlightId(highlightId: Long?, displayedStart: Int, displayedEnd: Int) {
        if (highlightId == null || highlightId <= 0L || displayedEnd <= displayedStart) {
            clearSelectionBoundHighlight()
            refreshHighlightMenuTitle()
            return
        }
        if (selectionHighlightAddCancelled) {
            selectionHighlightAddCancelled = false
            clearSelectionBoundHighlight()
            onRemoveHighlightClick?.invoke(highlightId)
            refreshHighlightMenuTitle()
            return
        }
        // 点「划线」时已因 pending 排队切到「取消划线」；落库再 refresh 会二次 finish/start 闪一下
        val menuRefreshAlreadyInFlight =
            selectionHighlightPending ||
                menuRefreshQueued ||
                recreatingSelectionActionMode ||
                appliedMenuShowsCancel == true
        selectionHighlightPending = false
        selectionBoundHighlightId = highlightId
        selectionBoundStart = displayedStart
        selectionBoundEnd = displayedEnd
        if (!menuRefreshAlreadyInFlight) {
            refreshHighlightMenuTitle()
        }
    }

    private fun clearSelectionBoundHighlight() {
        selectionBoundHighlightId = null
        selectionBoundStart = -1
        selectionBoundEnd = -1
        selectionHighlightPending = false
    }

    /**
     * 样式浮窗关闭且尚未落库时调用：取消 pending，菜单恢复「划线」。
     * 若已 [bindSelectionHighlightId]，则保持「取消划线」。
     */
    fun clearPendingHighlightMenuIfUnbound() {
        if (selectionBoundHighlightId != null) {
            selectionHighlightPending = false
            return
        }
        if (!selectionHighlightPending && !selectionHighlightAddCancelled) return
        selectionHighlightPending = false
        selectionBoundStart = -1
        selectionBoundEnd = -1
        // 保留 selectionHighlightAddCancelled，等 bind 时删掉刚写入的划线
        refreshHighlightMenuTitle()
    }

    /** 复制选区到剪贴板并结束选区。 */
    private fun copySelectionToClipboard(): Boolean {
        val selected = currentSelectedText().trim()
        if (selected.isEmpty()) return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText("selection", selected))
        dismissSelection()
        return true
    }

    /**
     * 选区菜单「划线 / 取消划线」：
     * - 已划线 → 删除该划线，刷新菜单标题，保持选区与 ActionMode
     * - 未划线 → 打开样式浮窗，保持选区与 ActionMode（复制/划线按钮不消失）
     */
    private fun handleHighlightMenuClick(mode: ActionMode?): Boolean {
        val range = currentSelectionRange() ?: return false
        val selected = currentSelectedText()
        if (selected.isBlank()) return false
        val existingId = currentSelectionExistingHighlightId()
        if (existingId != null || selectionHighlightPending) {
            // 先压住「取消划线」文案，再删库：否则 Flow 未更新时 resolve 仍命中，菜单切不回去
            suppressCancelTitleAfterLocalRemove = true
            selectionHighlightPending = false
            if (existingId == null) {
                selectionHighlightAddCancelled = true
            }
            clearSelectionBoundHighlight()
            // 立刻清掉选区上的装饰，避免等 Flow 重组前仍显示划线
            clearReaderHighlightSpansAtRange(this, range.first, range.last + 1)
            if (existingId != null) {
                onRemoveHighlightClick?.invoke(existingId)
            } else {
                onRemoveHighlightClick?.invoke(-1L)
            }
            // 强制重建为「划线」（忽略 applied 同态短路：取消后必切）
            forceRefreshHighlightMenuTitle()
            return true
        }
        return requestHighlightFromSelection()
    }

    /** 打开划线浮窗；不结束选区，保留系统复制/划线菜单。 */
    private fun requestHighlightFromSelection(): Boolean {
        val range = currentSelectionRange() ?: return false
        val selected = currentSelectedText()
        if (selected.isBlank()) return false
        val bounds = selectionBoundsInWindow(range.first, range.last + 1) ?: return false
        highlightStylePickerShowing = true
        selectionHighlightAddCancelled = false
        suppressCancelTitleAfterLocalRemove = false
        selectionHighlightPending = true
        selectionBoundStart = range.first
        selectionBoundEnd = range.last + 1
        // 先切成「取消划线」，无需等 Room 回调（MIUI 靠 invalidate 刷新文案）
        refreshHighlightMenuTitle()
        onHighlightMenuClick?.invoke(selected, range.first, range.last + 1, bounds)
        return true
    }

    /**
     * 刷新选区浮动菜单「划线/取消划线」文案。
     * HyperOS/MIUI 的 FloatingToolbar 会缓存按钮，[ActionMode.invalidate] 与 setTitle 均无效，
     * 需 finish 后按当前状态重新 [startActionMode]（itemId 也已区分）。
     * 同文案状态会跳过；多次调用合并为一次重建，避免连闪。
     */
    fun refreshHighlightMenuTitle() {
        queueHighlightMenuRefresh(force = false)
    }

    /** 取消划线后必须切回「划线」，即使 applied 状态尚未同步也重建。 */
    private fun forceRefreshHighlightMenuTitle() {
        appliedMenuShowsCancel = null
        queueHighlightMenuRefresh(force = true)
    }

    private fun queueHighlightMenuRefresh(force: Boolean) {
        val wantCancel = shouldShowCancelHighlightTitle()
        if (!force &&
            appliedMenuShowsCancel == wantCancel &&
            readerSelectionActionMode != null &&
            !recreatingSelectionActionMode
        ) {
            return
        }
        if (menuRefreshQueued) {
            if (force) {
                // 已排队的刷新在 post 里会再读 shouldShow；强制时清掉 applied 即可
                appliedMenuShowsCancel = null
            }
            return
        }
        menuRefreshQueued = true
        // 勿在 onActionItemClicked 同步 finish，等点击回调返回后再重建
        post {
            menuRefreshQueued = false
            val showCancel = shouldShowCancelHighlightTitle()
            if (!force &&
                appliedMenuShowsCancel == showCancel &&
                readerSelectionActionMode != null &&
                !recreatingSelectionActionMode
            ) {
                return@post
            }
            recreateSelectionActionModeForMenuRefresh()
        }
    }

    /** @deprecated 使用 [refreshHighlightMenuTitle]。 */
    fun invalidateSelectionActionModeMenu() {
        refreshHighlightMenuTitle()
    }

    private fun recreateSelectionActionModeForMenuRefresh() {
        if (!selectionActive || !hasSelectionRange()) return
        val body = text
        val selStart = if (body != null) Selection.getSelectionStart(body) else -1
        val selEnd = if (body != null) Selection.getSelectionEnd(body) else -1
        val mode = readerSelectionActionMode
        if (mode == null) {
            restoreSelectionActionMode()
            return
        }
        recreatingSelectionActionMode = true
        try {
            mode.finish()
        } catch (_: Throwable) {
            recreatingSelectionActionMode = false
            try {
                mode.menu?.let { populateSelectionMenu(it) }
                mode.invalidate()
            } catch (_: Throwable) {
                // ignore
            }
            return
        }
        post {
            recreatingSelectionActionMode = false
            if (body is android.text.Spannable &&
                selStart >= 0 &&
                selEnd > selStart &&
                selEnd <= body.length
            ) {
                val curStart = Selection.getSelectionStart(body)
                val curEnd = Selection.getSelectionEnd(body)
                if (curStart < 0 || curStart == curEnd) {
                    Selection.setSelection(body, selStart, selEnd)
                }
            }
            if (selectionActive && hasSelectionRange() && readerSelectionActionMode == null) {
                restoreSelectionActionMode()
            }
        }
    }

    private fun restoreSelectionActionMode() {
        if (readerSelectionActionMode != null) return
        if (tableSelection == null && !hasSelectionRange()) return
        try {
            val mode = startActionMode(selectionActionModeCallback, ActionMode.TYPE_FLOATING)
            // 拉起后立刻按选区校正锚点（部分 ROM 首帧会用默认 0,0）
            mode?.invalidateContentRect()
            scheduleHideSelectionSearchAction()
        } catch (_: Throwable) {
            try {
                startActionMode(selectionActionModeCallback)?.invalidateContentRect()
                scheduleHideSelectionSearchAction()
            } catch (_: Throwable) {
                // 部分机型无法手动拉起，至少保留选区高亮与句柄
            }
        }
    }

    private fun invalidateSelectionActionModeContentRect() {
        if (!selectionActive || (tableSelection == null && !hasSelectionRange())) return
        try {
            readerSelectionActionMode?.invalidateContentRect()
        } catch (_: Throwable) {
            // 部分 ROM 在 FloatingToolbar 正在关闭时会拒绝更新，下一次选区变化再重试。
        }
    }

    /** 选区在 TextView 坐标系中的包围盒（Floating ActionMode 锚点）。 */
    private fun selectionContentRectInView(selStart: Int, selEnd: Int): android.graphics.Rect? {
        codeSelectionContentRectInView()?.let { return it }
        val layout = layout ?: return null
        val len = text?.length ?: return null
        if (len == 0) return null
        val start = selStart.coerceIn(0, len)
        val end = selEnd.coerceIn(0, len)
        if (start >= end) return null
        val startLine = layout.getLineForOffset(start)
        val endLine = layout.getLineForOffset((end - 1).coerceAtLeast(start))
        // 与 Editor 一致：含 padding，并扣除 scroll，相对本 View
        val top = extendedPaddingTop + layout.getLineTop(startLine) - scrollY
        val bottom = extendedPaddingTop + layout.getLineBottom(endLine) - scrollY
        val left: Int
        val right: Int
        if (startLine == endLine) {
            val x0 = layout.getPrimaryHorizontal(start)
            val x1 = if (layout.getLineForOffset(end) == endLine) {
                layout.getPrimaryHorizontal(end)
            } else {
                layout.getLineRight(endLine)
            }
            left = compoundPaddingLeft + minOf(x0, x1).toInt() - scrollX
            right = compoundPaddingLeft + maxOf(x0, x1).toInt() - scrollX
        } else {
            left = compoundPaddingLeft
            right = width - compoundPaddingRight
        }
        return android.graphics.Rect(
            left,
            top,
            right.coerceAtLeast(left + 1),
            bottom.coerceAtLeast(top + 1),
        )
    }

    /** 代码块内部选区的 View 坐标，避免浮动菜单锚到整块 ReplacementSpan 顶部。 */
    private fun codeSelectionContentRectInView(): android.graphics.Rect? {
        val span = codeSelectionSpan ?: return null
        if (!span.hasSelection()) return null
        val origin = codeSpanOrigin(span) ?: return null
        span.prepareForTouch(paint, codeBlockViewportWidth())
        val bounds = span.selectionBoundsInLayout(paint, origin.first, origin.second) ?: return null
        val left = (bounds.left + totalPaddingLeft - scrollX).toInt()
        val top = (bounds.top + extendedPaddingTop - scrollY).toInt()
        val right = (bounds.right + totalPaddingLeft - scrollX).toInt()
        val bottom = (bounds.bottom + extendedPaddingTop - scrollY).toInt()
        return android.graphics.Rect(
            left,
            top,
            right.coerceAtLeast(left + 1),
            bottom.coerceAtLeast(top + 1),
        )
    }

    /** 单元测试：Floating ActionMode 当前锚点矩形。 */
    internal fun selectionActionModeRectForTest(): android.graphics.Rect? {
        tableSelection?.let { return tableSelectionBoundsInView(this, it) }
        val range = currentSelectionRange()
        return if (range != null) {
            selectionContentRectInView(range.first, range.last + 1)
        } else {
            codeSelectionContentRectInView()
        }
    }

    internal fun tableSelectionForTest(): ReaderTableSelection? = tableSelection

    internal fun selectedTextForTest(): String = currentSelectedText()

    /** 选区在窗口坐标系中的包围盒（用于划线浮窗定位）。 */
    internal fun selectionBoundsInWindow(selStart: Int, selEnd: Int): android.graphics.Rect? {
        val local = selectionContentRectInView(selStart, selEnd) ?: return null
        val loc = IntArray(2)
        getLocationInWindow(loc)
        return android.graphics.Rect(
            local.left + loc[0],
            local.top + loc[1],
            local.right + loc[0],
            local.bottom + loc[1],
        )
    }

    /** 单元测试：填充选区菜单项。 */
    internal fun populateSelectionMenuForTest(menu: Menu) {
        populateSelectionMenu(menu)
    }

    /** 单元测试：模拟 ROM 在 ActionMode 回调之后注入系统菜单项，再执行清理。 */
    internal fun sanitizeSelectionMenuForTest(menu: Menu) {
        stripSearchMenuItems(menu)
        stripUnsupportedTableSelectionItems(menu)
    }

    /** 单元测试：模拟点击选区菜单项。 */
    internal fun performSelectionMenuActionForTest(itemId: Int): Boolean {
        return when (itemId) {
            MENU_ID_COPY -> copySelectionToClipboard()
            MENU_ID_HIGHLIGHT, MENU_ID_CANCEL_HIGHLIGHT ->
                handleHighlightMenuClick(readerSelectionActionMode)
            else -> false
        }
    }

    fun shouldSuppressReaderScrollSideEffects(): Boolean =
        suppressReaderScrollSideEffects || selectionActive

    /** 用户手指正在纵向拖动滚动（用于区分布局重排触发的 scroll 变化）。 */
    fun isUserVerticalScrollDrag(): Boolean = isVerticalScrollDrag

    /** 手指下移（想看上文）→ 才允许向上扩窗；避免目录置顶后 scrollY=0 时向下滑也误触发向上扩窗。 */
    fun isDragTowardPrevious(): Boolean = lastDragDy > touchSlop

    /** 手指上移（想看下文）→ 才允许向下扩窗。 */
    fun isDragTowardNext(): Boolean = lastDragDy < -touchSlop

    /** 本次手势是否从 diagram 区域开始（扩窗应忽略）。 */
    fun isGestureOnDiagram(): Boolean = gestureOnDiagram

    fun isGestureOnCodeBlock(): Boolean = gestureOnCodeBlock

    fun isCodeBlockScrolling(): Boolean = codeScrolling

    /** Whole-file source reader, represented by one host-drawn replacement span. */
    internal fun isFullScreenCodeDocument(): Boolean {
        refreshCodeViewportRedrawState()
        return hasFullScreenCodeDocument
    }

    fun diagramBitmapAt(x: Float, y: Float): android.graphics.Bitmap? {
        return previewableBitmapAt(x, y)
    }

    fun previewableBitmapAt(x: Float, y: Float): android.graphics.Bitmap? {
        val span = ReaderTextLinkTouch.findAsyncDrawableSpanAt(this, x, y) ?: return null
        if (isLatexImageSpan(span)) return null
        val destination = span.drawable.destination.orEmpty()
        if (PdfReaderContent.isPageImageDestination(destination)) return null
        if (destination.startsWith("diagram://")) {
            return DiagramImageLoader.cachedBitmapForDestination(destination)
        }
        if (!span.drawable.hasResult()) return null
        return (span.drawable.result as? BitmapDrawable)?.bitmap
    }

    fun scrollableCodeBlockSpanAt(x: Float, y: Float): ReaderScrollableCodeBlockSpan? {
        val layout = layout ?: return null
        val spanned = text as? Spanned ?: return null
        if (spanned.isEmpty()) return null
        val contentX = x - totalPaddingLeft
        val contentW = (width - totalPaddingLeft - totalPaddingRight).toFloat()
        val contentY = y + scrollY - totalPaddingTop
        val spans = spanned.getSpans(0, spanned.length, ReaderScrollableCodeBlockSpan::class.java)
        var fullScreenSpan: ReaderScrollableCodeBlockSpan? = null
        for (span in spans) {
            if (span.fullScreenCodeDocument) {
                // 纯代码文档：代码文本可能不满一屏，空白区域也应支持横向滚动查看代码，
                // 因此整个视口都视为命中（横向偏移由 span 自身 clamp，纵向无需处理）。
                fullScreenSpan = span
                continue
            }
            val spanStart = spanned.getSpanStart(span)
            val spanEnd = spanned.getSpanEnd(span)
            if (spanStart < 0 || spanEnd <= spanStart) continue
            val firstLine = layout.getLineForOffset(spanStart)
            val lastLine = layout.getLineForOffset((spanEnd - 1).coerceAtLeast(spanStart))
            val top = layout.getLineTop(firstLine).toFloat()
            val bottom = layout.getLineBottom(lastLine).toFloat()
            if (contentY < top || contentY > bottom) continue
            // 窗口按整行视口铺满，勿用 lastViewportWidth（getSize 阶段可能仍是 1）
            if (contentW > 0f && (contentX < -8f || contentX > contentW + 8f)) continue
            return span
        }
        return fullScreenSpan
    }

    /**
     * Source character at the top of a full-screen code document.
     *
     * The whole file is rendered as one ReplacementSpan, so normal TextView line lookup only
     * finds the replacement character. Ask the span's inner StaticLayout instead.
     */
    internal fun fullScreenCodeSourceOffsetAtViewportTop(): Int? {
        return fullScreenCodeViewportSourceOffsets()?.top
    }

    /**
     * One layout lookup for both visible code edges.
     *
     * Scroll handlers need the top offset for the sticky outline and the bottom offset for
     * reading progress. Resolving them separately repeatedly reached into the same inner
     * StaticLayout and was a measurable source of frame-time jank in large source files.
     */
    internal fun fullScreenCodeViewportSourceOffsets(): CodeSourceViewport? {
        val spanned = text as? Spanned ?: return null
        val span = fullScreenCodeSpan
            ?: spanned
                .getSpans(0, spanned.length, ReaderScrollableCodeBlockSpan::class.java)
                .firstOrNull { it.fullScreenCodeDocument }
            ?: return null
        val origin = codeSpanOrigin(span) ?: return null
        val viewportTop = (scrollY - totalPaddingTop).toFloat()
        val viewportHeight = (height - totalPaddingTop - totalPaddingBottom).coerceAtLeast(0)
        val viewportWidth = codeBlockViewportWidth()
        val cached = cachedCodeViewport
        if (cached != null &&
            cachedCodeViewportSpan === span &&
            cachedCodeViewportLayout === layout &&
            cachedCodeViewportScrollY == scrollY &&
            cachedCodeViewportHeight == height &&
            cachedCodeViewportWidth == viewportWidth &&
            cachedCodeViewportOriginY == origin.second
        ) {
            return cached
        }
        val sourceViewport = span.sourceViewportAtLayout(
            contentTopY = viewportTop,
            contentBottomY = viewportTop + viewportHeight,
            originTop = origin.second,
            viewportPx = viewportWidth,
            paint = paint,
        )
        cachedCodeViewportSpan = span
        cachedCodeViewportLayout = layout
        cachedCodeViewportScrollY = scrollY
        cachedCodeViewportHeight = height
        cachedCodeViewportWidth = viewportWidth
        cachedCodeViewportOriginY = origin.second
        cachedCodeViewport = sourceViewport
        return sourceViewport
    }

    /**
     * Captures the full-screen code viewport before its span is replaced by a new theme or
     * line-number configuration. The replacement span has a new inner layout, so a plain
     * scrollY snapshot would land on an unrelated source line after reflow.
     */
    internal fun captureFullScreenCodeViewportForRestore(): FullScreenCodeViewportRestore? {
        refreshCodeViewportRedrawState()
        val span = fullScreenCodeSpan ?: return null
        val currentText = text ?: return null
        val origin = codeSpanOrigin(span) ?: return null
        val viewportTop = (scrollY - totalPaddingTop).toFloat()
        val anchor = span.sourceAnchorAtLayoutY(
            contentY = viewportTop,
            originTop = origin.second,
            paint = paint,
        ) ?: return null
        readerOpenDbg(
            "codeRestoreCapture scrollY=$scrollY anchor=${anchor.sourceOffset} " +
                "lineOffset=${anchor.inLineOffsetPx.roundToInt()} horizontal=${span.scrollX} " +
                "layoutHeight=${layout?.height ?: -1} contentHeight=${span.contentHeight(paint)}",
        )
        return FullScreenCodeViewportRestore(
            anchor = anchor,
            horizontalScrollX = span.scrollX,
            replacedSpan = span,
            replacedText = currentText,
        )
    }

    internal fun stashFullScreenCodeViewportRestore(restore: FullScreenCodeViewportRestore) {
        pendingFullScreenCodeViewportRestore = restore
    }

    internal val hasPendingFullScreenCodeViewportRestore: Boolean
        get() = pendingFullScreenCodeViewportRestore != null

    internal fun applyFullScreenCodeViewportRestore(): Boolean {
        val restore = pendingFullScreenCodeViewportRestore ?: return false
        refreshCodeViewportRedrawState()
        val span = fullScreenCodeSpan
        if (span == null) {
            if (text !== restore.replacedText) {
                pendingFullScreenCodeViewportRestore = null
            }
            return false
        }
        if (span === restore.replacedSpan) return false
        val textLayout = layout ?: return false
        if (textLayout.text.length != text?.length) return false
        val origin = codeSpanOrigin(span) ?: return false
        span.prepareForTouch(paint, codeBlockViewportWidth())
        val contentHeight = span.contentHeight(paint)
        if (textLayout.height < contentHeight) {
            // TextView can publish a transient one-line layout after setText. Clamping the
            // restored source anchor against that layout clears the only copy of the old
            // viewport and leaves the reader at line 1 while the sticky outline stays stale.
            readerOpenDbg(
                "codeRestoreDefer layoutHeight=${textLayout.height} contentHeight=$contentHeight " +
                    "scrollY=$scrollY anchor=${restore.anchor.sourceOffset}",
            )
            post {
                if (pendingFullScreenCodeViewportRestore === restore) {
                    applyFullScreenCodeViewportRestore()
                }
            }
            return false
        }
        val innerY = span.layoutYForSourceAnchor(
            anchor = restore.anchor,
            originTop = origin.second,
            paint = paint,
        ) ?: return false
        span.restoreScrollX(restore.horizontalScrollX)
        val innerHeight = (height - totalPaddingTop - totalPaddingBottom).coerceAtLeast(0)
        val maxScroll = (textLayout.height - innerHeight).coerceAtLeast(0)
        val target = (totalPaddingTop + innerY).roundToInt().coerceIn(0, maxScroll)
        pendingFullScreenCodeViewportRestore = null
        readerOpenDbg(
            "codeRestoreApply anchor=${restore.anchor.sourceOffset} innerY=${innerY.roundToInt()} " +
                "target=$target before=$scrollY max=$maxScroll layoutHeight=${textLayout.height} " +
                "contentHeight=$contentHeight horizontal=${span.scrollX}",
        )
        if (target != scrollY) {
            super.scrollTo(scrollX, target)
        }
        return true
    }

    private fun retryCodeSourceAnchorRestore(anchor: CodeSourceAnchor, attemptsLeft: Int) {
        if (applyCodeSourceAnchorAfterLayout(anchor)) return
        if (attemptsLeft <= 0) return
        post { retryCodeSourceAnchorRestore(anchor, attemptsLeft - 1) }
    }

    /** 当前源码视口锚点（全屏代码专用；与字符行锚点无关）。 */
    internal fun captureCodeSourceAnchor(): CodeSourceAnchor? {
        refreshCodeViewportRedrawState()
        val span = fullScreenCodeSpan ?: return null
        if (layout == null) return null
        val origin = codeSpanOrigin(span) ?: return null
        val viewportTop = (scrollY - totalPaddingTop).toFloat()
        return span.sourceAnchorAtLayoutY(
            contentY = viewportTop,
            originTop = origin.second,
            paint = paint,
        )
    }

    /**
     * layout 完成后按源码锚点还原视口（旋转/分屏/系统栏变化）。
     * 代码行由 span 排版，不能走 TextView 的字符行锚点补偿。
     */
    internal fun applyCodeSourceAnchorAfterLayout(anchor: CodeSourceAnchor): Boolean {
        val span = fullScreenCodeSpan ?: return false
        val textLayout = layout ?: return false
        span.prepareForTouch(paint, codeBlockViewportWidth())
        if (textLayout.height < span.contentHeight(paint)) return false
        val origin = codeSpanOrigin(span) ?: return false
        val innerY = span.layoutYForSourceAnchor(
            anchor = anchor,
            originTop = origin.second,
            paint = paint,
        ) ?: return false
        val innerHeight = (height - totalPaddingTop - totalPaddingBottom).coerceAtLeast(0)
        val maxScroll = (textLayout.height - innerHeight).coerceAtLeast(0)
        val target = (totalPaddingTop + innerY).roundToInt().coerceIn(0, maxScroll)
        if (target != scrollY) super.scrollTo(scrollX, target)
        return true
    }

    /** 打开代码书时的「上次阅读位置」：等 layout 就绪后一次性滚到源码偏移。 */
    internal fun applyPendingCodeSourceOffset(): Boolean {
        val pending = getTag(R.id.reader_pending_code_source_offset) as? Int ?: return false
        val ok = scrollFullScreenCodeToSourceOffset(pending)
        if (!ok) return false
        setTag(R.id.reader_pending_code_source_offset, null)
        return true
    }

    internal fun setPendingCodeSourceOffset(offset: Int) {
        setTag(R.id.reader_pending_code_source_offset, offset)
    }

    /** 把全屏代码文档滚动到指定源码偏移（行首）。 */
    fun scrollFullScreenCodeToSourceOffset(sourceOffset: Int, inLineOffsetPx: Float = 0f): Boolean {
        refreshCodeViewportRedrawState()
        val span = fullScreenCodeSpan ?: return false
        val textLayout = layout ?: return false
        span.prepareForTouch(paint, codeBlockViewportWidth())
        if (textLayout.height < span.contentHeight(paint)) return false
        val origin = codeSpanOrigin(span) ?: return false
        val innerY = span.layoutYForSourceAnchor(
            anchor = CodeSourceAnchor(
                sourceOffset = sourceOffset.coerceAtLeast(0),
                inLineOffsetPx = inLineOffsetPx,
            ),
            originTop = origin.second,
            paint = paint,
        ) ?: return false
        val innerHeight = (height - totalPaddingTop - totalPaddingBottom).coerceAtLeast(0)
        val maxScroll = (textLayout.height - innerHeight).coerceAtLeast(0)
        val target = (totalPaddingTop + innerY).roundToInt().coerceIn(0, maxScroll)
        if (target != scrollY) super.scrollTo(scrollX, target)
        return true
    }

    private fun codeBlockViewportWidth(): Int =
        (width - totalPaddingLeft - totalPaddingRight).coerceAtLeast(0)

    /** Invalidates the host-drawn full-screen source without reattaching its ReplacementSpan. */
    internal fun redrawFullScreenCodeSpan(expected: ReaderScrollableCodeBlockSpan? = null) {
        refreshCodeViewportRedrawState()
        val span = fullScreenCodeSpan ?: return
        if (expected != null && span !== expected) return
        invalidate()
    }

    private fun codeSpanOrigin(span: ReaderScrollableCodeBlockSpan): Pair<Float, Float>? {
        val layout = layout ?: return null
        val spanned = text as? Spanned ?: return null
        val start = spanned.getSpanStart(span)
        if (start < 0) return null
        val line = layout.getLineForOffset(start)
        return layout.getLineLeft(line) to layout.getLineTop(line).toFloat()
    }

    private fun clearCodeBlockSelectionVisual() {
        val span = codeSelectionSpan ?: return
        span.clearSelection()
        invalidateMutableCodeBlockSpan(span)
        codeSelectionSpan = null
        codeSelectionAnchor = -1
        codeHandleDraggingEnd = null
        processTextExportText = null
        stopCodeSelectionAutoScroll()
    }

    internal fun codeSelectionSpanForTest(): ReaderScrollableCodeBlockSpan? = codeSelectionSpan

    /** 代码块选区使用 ReplacementSpan 内部坐标，不能用外层 TextView 的 ￼ 偏移落库。 */
    internal fun codeSelectionSnapshotForSource(): CodeBlockSelectionSnapshot? {
        val span = codeSelectionSpan ?: return null
        if (!span.hasSelection()) return null
        return CodeBlockSelectionSnapshot(
            rawCode = span.rawCode,
            start = span.selectionStart,
            end = span.selectionEnd,
            selectedText = span.selectedText(),
        )
    }

    internal fun currentSelectedTextForTest(): String = currentSelectedText()

    internal fun setCodeInnerSelectionForTest(start: Int, end: Int, anchor: Int = start) {
        val span = codeSelectionSpan ?: return
        span.setSelection(start, end)
        codeSelectionAnchor = anchor
        processTextExportText = null
    }

    internal fun dragCodeSelectionHandleToOffsetForTest(
        handle: ReaderTextSelectionTouch.SelectionHandle,
        currentOffset: Int,
    ): Boolean {
        beginSelectionHandleDrag(handle)
        return applyCodeSelectionToOffset(currentOffset)
    }

    internal fun wouldExtendCodeSelectionOnMoveForTest(): Boolean =
        shouldExtendExistingCodeSelection()

    internal fun extendCodeBlockSelectionToForTest(x: Float, y: Float): Boolean =
        extendCodeBlockSelectionTo(x, y)

    internal fun codeBlockScrollXForTest(): Int = codeSelectionSpan?.scrollX ?: 0

    private fun startCodeBlockSelectionAtPressed(): Boolean {
        val span = scrollableCodeBlockSpanAt(touchDownX, touchDownY) ?: return false
        val contentX = touchDownX - totalPaddingLeft
        val contentY = touchDownY + scrollY - totalPaddingTop
        if (span.isOnCopyButton(contentX, contentY)) return false
        span.prepareForTouch(paint, codeBlockViewportWidth())
        val origin = codeSpanOrigin(span) ?: return false
        val offset = span.offsetAt(contentX, contentY, paint, origin.first, origin.second)
            ?: return false
        val covering = span.highlightRangeCovering(offset)
        val selStart = covering?.start ?: offset
        val selEnd = covering?.end ?: (offset + 1).coerceAtMost(span.codeLength())
        if (selEnd <= selStart) return false
        span.selectionFillColor = android.graphics.Color.argb(
            0x66,
            android.graphics.Color.red(readerSelectionColor),
            android.graphics.Color.green(readerSelectionColor),
            android.graphics.Color.blue(readerSelectionColor),
        )
        span.setSelection(selStart, selEnd)
        codeSelectionSpan = span
        codeSelectionAnchor = selStart
        val spanned = ensureReaderSpannable(this) ?: return false
        val spanStart = spanned.getSpanStart(span)
        val spanEnd = spanned.getSpanEnd(span)
        if (spanStart < 0 || spanEnd <= spanStart) return false
        customSelectionSessionActive = true
        setHighlightColor(android.graphics.Color.TRANSPARENT)
        selectionAnchorOffset = spanStart
        lockedSelectionStart = spanStart
        lockedSelectionEnd = spanEnd
        // 点在已有划线上时保持整段选区，避免手指微移把选区收成一个字符。
        freezeSelectionExtendUntilUp = covering == null
        if (!applySelectionOffsets(spanStart, spanEnd)) return false
        onSelectionChanged(spanStart, spanEnd)
        cancelLongPress()
        parent?.requestDisallowInterceptTouchEvent(true)
        restoreSelectionActionMode()
        pendingOutsideTapDismiss = false
        invalidateMutableCodeBlockSpan(span)
        return true
    }

    private var lastCodeSelectionDragX = 0f
    private var lastCodeSelectionDragY = 0f
    private var codeSelectionAutoScrollScheduled = false
    private val codeSelectionAutoScrollRunnable = Runnable {
        codeSelectionAutoScrollScheduled = false
        if (!shouldExtendExistingCodeSelection()) return@Runnable
        if (codeSelectionSpan?.canScrollHorizontally() != true) return@Runnable
        extendCodeBlockSelectionTo(lastCodeSelectionDragX, lastCodeSelectionDragY)
    }

    private fun extendCodeBlockSelectionTo(x: Float, y: Float): Boolean {
        lastCodeSelectionDragX = x
        lastCodeSelectionDragY = y
        val span = codeSelectionSpan ?: return false
        if (codeSelectionAnchor < 0) return false
        span.prepareForTouch(paint, codeBlockViewportWidth())
        val origin = codeSpanOrigin(span) ?: return false
        val scrolled = autoScrollCodeBlockForSelectionDrag(span, origin.first, x)
        val contentX = x - totalPaddingLeft
        val contentY = y + scrollY - totalPaddingTop
        val current = span.offsetAt(
            contentX,
            contentY,
            paint,
            origin.first,
            origin.second,
            clampToContent = true,
        )
        val applied = if (current != null) {
            applyCodeSelectionToOffset(current)
        } else {
            scrolled
        }
        if (scrolled) {
            scheduleCodeSelectionAutoScroll()
        } else {
            stopCodeSelectionAutoScroll()
        }
        return applied
    }

    private fun autoScrollCodeBlockForSelectionDrag(
        span: ReaderScrollableCodeBlockSpan,
        originLeft: Float,
        viewX: Float,
    ): Boolean {
        if (!span.canScrollHorizontally()) return false
        val contentX = viewX - totalPaddingLeft
        val delta = span.selectionEdgeScrollDelta(
            contentX = contentX,
            originLeft = originLeft,
            viewportWidth = codeBlockViewportWidth(),
        )
        if (kotlin.math.abs(delta) < 0.5f) return false
        if (!span.scrollBy(delta)) return false
        invalidateMutableCodeBlockSpan(span)
        return true
    }

    private fun scheduleCodeSelectionAutoScroll() {
        if (codeSelectionAutoScrollScheduled) return
        codeSelectionAutoScrollScheduled = true
        postOnAnimation(codeSelectionAutoScrollRunnable)
    }

    private fun stopCodeSelectionAutoScroll() {
        codeSelectionAutoScrollScheduled = false
        removeCallbacks(codeSelectionAutoScrollRunnable)
    }

    private fun shouldExtendExistingCodeSelection(): Boolean =
        activeSelectionHandle != null || freezeSelectionExtendUntilUp

    private fun applyCodeSelectionToOffset(current: Int): Boolean {
        val span = codeSelectionSpan ?: return false
        if (codeSelectionAnchor < 0) return false
        val start = minOf(codeSelectionAnchor, current)
        val end = (maxOf(codeSelectionAnchor, current) + 1).coerceAtMost(span.codeLength())
        if (end <= start) return false
        span.setSelection(start, end)
        invalidateMutableCodeBlockSpan(span)
        onSelectionChanged(lockedSelectionStart, lockedSelectionEnd)
        return true
    }

    /**
     * 在 [onTouchEvent] 里处理代码块横滑，必须赶在 Editor / 正文滚动之前。
     * @return true 表示已消费，调用方不要再交给 super。
     */
    fun handleCodeBlockTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activeCodeBlockSpan = scrollableCodeBlockSpanAt(event.x, event.y)
                lastCodeTouchX = event.x
                lastCodeTouchY = event.y
                codeScrolling = false
                codeGestureCanceledTextView = false
                activeCodeBlockSpan?.prepareForTouch(paint, codeBlockViewportWidth())
                codeCopyDown = activeCodeBlockSpan?.let {
                    it.isOnCopyButton(event.x - totalPaddingLeft, event.y + scrollY - totalPaddingTop)
                } == true
                gestureOnCodeBlock = activeCodeBlockSpan != null
                if (activeCodeBlockSpan != null) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val span = activeCodeBlockSpan ?: return false
                if (shouldExtendExistingCodeSelection()) {
                    extendCodeBlockSelectionTo(event.x, event.y)
                    return true
                }
                if (selectionActive && !codeScrolling) {
                    dismissSelection()
                }
                val dx = event.x - touchDownX
                val dy = event.y - touchDownY
                val adx = kotlin.math.abs(dx)
                val ady = kotlin.math.abs(dy)
                if (codeCopyDown && adx <= touchSlop && ady <= touchSlop) {
                    return false
                }
                if (codeCopyDown && (adx > touchSlop || ady > touchSlop)) {
                    codeCopyDown = false
                }
                val horizontal = codeScrolling || (adx > touchSlop && adx >= ady)
                if (!horizontal) return false
                span.prepareForTouch(paint, codeBlockViewportWidth())
                val delta = lastCodeTouchX - event.x
                lastCodeTouchX = event.x
                span.scrollBy(delta)
                invalidateMutableCodeBlockSpan(span)
                codeScrolling = true
                gestureOnCodeBlock = true
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val span = activeCodeBlockSpan
                val tapCopy = event.actionMasked == MotionEvent.ACTION_UP &&
                    !codeScrolling &&
                    codeCopyDown &&
                    span != null &&
                    isTapGesture(event.x, event.y) &&
                    span.isOnCopyButton(
                        event.x - totalPaddingLeft,
                        event.y + scrollY - totalPaddingTop,
                    )
                if (tapCopy && span != null) {
                    copyCodeBlockToClipboard(span)
                    codeScrolling = false
                    codeCopyDown = false
                    activeCodeBlockSpan = null
                    return true
                }
                val consumed = codeScrolling
                val idleTap = event.actionMasked == MotionEvent.ACTION_UP &&
                    !consumed &&
                    !freezeSelectionExtendUntilUp &&
                    span != null &&
                    handleCodeBlockIdleTap(event.x, event.y)
                codeScrolling = false
                codeCopyDown = false
                activeCodeBlockSpan = null
                return consumed || idleTap
            }
        }
        return false
    }

    /**
     * TextView/StaticLayout 在部分硬件加速设备上会缓存 ReplacementSpan 所在行的显示列表；
     * 仅 invalidate() 不一定重新调用 draw。普通 Markdown 代码块需重设原 span 通知
     * ChangeWatcher 该行已变化。全屏代码由宿主 View 直接绘制，继续跳过重设以避免大文件重排。
     */
    private fun invalidateMutableCodeBlockSpan(span: ReaderScrollableCodeBlockSpan) {
        if (!span.fullScreenCodeDocument) {
            val body = text as? Spannable
            if (body != null) {
                val start = body.getSpanStart(span)
                val end = body.getSpanEnd(span)
                if (start >= 0 && end > start) {
                    val flags = body.getSpanFlags(span)
                    body.setSpan(span, start, end, flags)
                }
            }
        }
        invalidate()
        postInvalidateOnAnimation()
    }

    fun dispatchCodeBlockCopyIfPresent(x: Float, y: Float): Boolean {
        if (selectionActive) return false
        val target = readerHitTargetAt(x, y)
        val span = target.span as? ReaderScrollableCodeBlockSpan ?: return false
        if (!span.isOnCopyButton(x - totalPaddingLeft, y + scrollY - totalPaddingTop)) {
            return false
        }
        copyCodeBlockToClipboard(span)
        return true
    }

    private fun copyCodeBlockToClipboard(span: ReaderScrollableCodeBlockSpan) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("code", span.rawCode))
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        Toast.makeText(context, context.getString(R.string.reader_code_block_copied), Toast.LENGTH_SHORT)
            .show()
    }

    /**
     * 轻触链接时分发跳转（由 [bindReaderGesturesAndScroll] 在 OnTouchListener 中优先调用）。
     * 可选中 TextView 下 Editor 会吞掉 LinkMovementMethod，需显式触发 [ClickableSpan.onClick]。
     */
    fun dispatchLinkClickIfPresent(x: Float, y: Float): Boolean {
        if (selectionActive || gestureOnDiagram) return false
        if (!isTapGesture(x, y)) return false
        val target = readerHitTargetAt(x, y)
        if (target.kind != ReaderHitKind.LINK) return false
        val span = target.span as? ClickableSpan ?: return false
        // bindReaderGesturesAndScroll consumes ACTION_UP before TextView.onTouchEvent
        // gets a chance to cancel the long-press runnable. Cancel it here as well,
        // otherwise it can fire behind the external-link warning dialog and open the
        // copy/highlight ActionMode after the link has already been clicked.
        cancelSelectionLongPress()
        pointerDown = false
        parent?.requestDisallowInterceptTouchEvent(false)
        pendingLinkTarget = null
        ReaderTextLinkTouch.dispatchClickableSpan(this, span)
        (text as? Spannable)?.let { Selection.removeSelection(it) }
        return true
    }

    private fun isTapGesture(x: Float, y: Float): Boolean {
        val dx = kotlin.math.abs(x - touchDownX)
        val dy = kotlin.math.abs(y - touchDownY)
        return dx <= touchSlop && dy <= touchSlop
    }

    /** 每次 DOWN 仅允许一次扩窗；返回 false 表示本手势已扩过窗。 */
    fun consumeWindowExpandThisGesture(): Boolean {
        if (windowExpandConsumedThisGesture) return false
        windowExpandConsumedThisGesture = true
        return true
    }

    /** diagram 等异步改行高时临时抑制扩窗/进度副作用。 */
    fun runSuppressingScrollSideEffects(block: () -> Unit) {
        suppressScrollRefCount++
        try {
            block()
        } finally {
            suppressScrollRefCount--
        }
    }

    /** 开始异步抑制（跨 requestLayout → post 周期），配对 [endAsyncScrollSuppression]。 */
    fun beginAsyncScrollSuppression() {
        suppressScrollRefCount++
    }

    /** 结束异步抑制。 */
    fun endAsyncScrollSuppression() {
        suppressScrollRefCount = (suppressScrollRefCount - 1).coerceAtLeast(0)
    }

    /** 划词会话进行中（含拖句柄），不要求 Spannable 此刻仍有有效 range。 */
    fun isInTextSelection(): Boolean = selectionActive

    fun hasVisibleTextSelection(): Boolean =
        selectionActive && (tableSelection != null || hasSelectionRange())

    fun prepareForNewTouch(x: Float, y: Float) {
        isVerticalScrollDrag = false
        lastDragDy = 0f
        windowExpandConsumedThisGesture = false
        val target = readerHitTargetAt(x, y)
        gestureOnDiagram = target.kind == ReaderHitKind.DIAGRAM
        gestureOnCodeBlock = target.kind == ReaderHitKind.CODE_BLOCK
        allowReaderScrollSideEffects = false
        outsideTapDismissedSelection = false
        if (selectionActive || readerSelectionActionMode != null || hasSelectionRange()) {
            pendingOutsideTapDismiss = !isTouchNearSelection(x, y)
        } else {
            pendingOutsideTapDismiss = false
        }
    }

    /** 本次手势已因点到选区外清掉选区时返回 true，并清掉标记。 */
    internal fun takeOutsideTapDismissedSelection(): Boolean {
        val dismissed = outsideTapDismissedSelection
        outsideTapDismissedSelection = false
        return dismissed
    }

    fun markVerticalScrollDrag() {
        if (selectionActive) return
        allowReaderScrollSideEffects = true
        isVerticalScrollDrag = true
        verticalDragStartedThisGesture = true
        cancelSelectionLongPress()
    }

    internal fun tryMarkVerticalScrollDrag(dx: Float, dy: Float): Boolean {
        if (!allowVerticalScroll || selectionActive) return false
        lastDragDy = dy
        if (kotlin.math.abs(dy) <= scrollDragSlop || kotlin.math.abs(dy) <= kotlin.math.abs(dx)) {
            return false
        }
        markVerticalScrollDrag()
        return true
    }

    fun dismissSelection() {
        val hadChrome = selectionActive || tableSelection != null ||
            readerSelectionActionMode != null || hasSelectionRange()
        if (pointerDown && hadChrome) {
            outsideTapDismissedSelection = true
        }
        highlightStylePickerShowing = false
        if (!selectionActive) {
            resetSelectionUiOnly()
            return
        }
        setSelectionActive(false)
        resetSelectionUiOnly()
    }

    /** 单元测试：同步 Spannable 选区到阅读器划词状态。 */
    internal fun applySelectionRangeForTest(start: Int, end: Int) {
        customSelectionSessionActive = true
        setHighlightColor(android.graphics.Color.TRANSPARENT)
        ensureSelectionInteractionMode()
        (text as? Spannable)?.let { Selection.setSelection(it, start, end) }
        onSelectionChanged(start, end)
    }

    /**
     * 单元测试：模拟系统结束划词 ActionMode（句柄消失），验证选区阴影会同步清除。
     *
     * 生产路径在 [onDestroyActionMode] 里 `post { dismissSelection() }`；测试里改为同步执行，
     * 避免 Robolectric 推进 looper 时被划词句柄动画以 0 delay 反复入队而挂死。
     */
    internal fun simulateSystemActionModeDestroyForTest() {
        val mode = object : ActionMode() {
            override fun setTitle(title: CharSequence?) = Unit
            override fun setTitle(resId: Int) = Unit
            override fun setSubtitle(subtitle: CharSequence?) = Unit
            override fun setSubtitle(resId: Int) = Unit
            override fun setCustomView(view: android.view.View?) = Unit
            override fun invalidate() = Unit
            override fun finish() = Unit
            override fun getMenu(): Menu = throw UnsupportedOperationException()
            override fun getTitle(): CharSequence = ""
            override fun getSubtitle(): CharSequence = ""
            override fun getCustomView(): android.view.View? = null
            override fun getMenuInflater(): android.view.MenuInflater =
                throw UnsupportedOperationException()
        }
        postedExternalSelectionDismissForTest = false
        readerSelectionActionMode = mode
        selectionActionModeCallback.onDestroyActionMode(mode)
        if (postedExternalSelectionDismissForTest &&
            !clearingSelectionUi &&
            selectionActive &&
            readerSelectionActionMode == null
        ) {
            postedExternalSelectionDismissForTest = false
            dismissSelection()
        }
    }

    private fun setSelectionActive(active: Boolean) {
        if (selectionActive == active) return
        selectionActive = active
        post { onReaderTextSelectionActiveChange?.invoke(active) }
    }

    private fun resetSelectionUiOnly() {
        clearingSelectionUi = true
        try {
            savedSelStart = -1
            savedSelEnd = -1
            pendingOutsideTapDismiss = false
            clearSelectionBoundHighlight()
            appliedMenuShowsCancel = null
            menuRefreshQueued = false
            recreatingSelectionActionMode = false
            selectionHighlightAddCancelled = false
            suppressCancelTitleAfterLocalRemove = false
            if (selectionIncrementedSuppress) {
                suppressScrollRefCount = (suppressScrollRefCount - 1).coerceAtLeast(0)
                selectionIncrementedSuppress = false
            }
            allowReaderScrollSideEffects = false
            customSelectionSessionActive = false
            tableSelection = null
            tableSelectionAnchor = null
            setHighlightColor(readerSelectionColor)
            activeSelectionHandle = null
            selectionHandleAnchorOffset = -1
            codeHandleDraggingEnd = null
            clearCodeBlockSelectionVisual()
            readerSelectionActionMode?.finish()
            readerSelectionActionMode = null
            movementMethod = linkMovement
            (text as? Spannable)?.let { Selection.removeSelection(it) }
            parent?.requestDisallowInterceptTouchEvent(false)
            invalidate()
        } finally {
            clearingSelectionUi = false
        }
    }

    private fun restoreSavedSelectionRange() {
        val spannable = text as? Spannable ?: return
        if (savedSelStart < 0 || savedSelEnd <= savedSelStart) return
        val start = savedSelStart.coerceIn(0, spannable.length)
        val end = savedSelEnd.coerceIn(0, spannable.length)
        if (start < end) {
            Selection.setSelection(spannable, start, end)
        }
    }

    private fun revertToLinkModeIfIdle() {
        if (selectionActive || tableSelection != null || hasSelectionRange()) return
        movementMethod = linkMovement
    }

    /** 图片/图表及可横滑代码块不允许进入正文长按选区。 */
    private fun allowLongPressSelectionAt(x: Float, y: Float): Boolean {
        return readerHitTargetAt(x, y).canSelect
    }

    /**
     * 手指仍按着时始终拒绝 Editor 长按，防止它在自定义划词回调附近竞态生成第二套选区。
     * 无手指的无障碍/程序化长按仍走系统路径。
     */
    private fun shouldHonorFingerLongClick(): Boolean = !pointerDown

    override fun performLongClick(): Boolean {
        if (!shouldHonorFingerLongClick()) return false
        if (gestureOnDiagram || !allowLongPressSelectionAt(lastTouchX, lastTouchY)) return false
        return super.performLongClick()
    }

    override fun performLongClick(x: Float, y: Float): Boolean {
        lastTouchX = x
        lastTouchY = y
        if (!shouldHonorFingerLongClick()) return false
        if (gestureOnDiagram || !allowLongPressSelectionAt(x, y)) return false
        return super.performLongClick(x, y)
    }

    override fun onDetachedFromWindow() {
        cancelSelectionLongPress()
        clearLockedSelectionGesture()
        super.onDetachedFromWindow()
    }

    private fun hasSelectionRange(): Boolean {
        val spannable = text as? Spannable ?: return false
        val start = Selection.getSelectionStart(spannable)
        val end = Selection.getSelectionEnd(spannable)
        return start >= 0 && end >= 0 && start != end
    }

    private fun isTouchNearSelection(x: Float, y: Float): Boolean {
        tableSelection?.let { selection ->
            val bounds = tableSelectionBoundsInView(this, selection) ?: return false
            val slop = (8f * resources.displayMetrics.density).toInt()
            bounds.inset(-slop, -slop)
            return bounds.contains(x.toInt(), y.toInt())
        }
        if (codeSelectionSpan != null && codeSelectionSpan?.hasSelection() == true) {
            if (selectionHandleAtIncludingCode(x, y) != null) return true
            return isTouchOnCodeBlockInnerSelection(x, y)
        }
        return ReaderTextSelectionTouch.isTouchNearSelectionOnTextView(this, x, y)
    }

    fun isReaderCenterChromeZone(x: Float, y: Float): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return false
        return x in (w * 0.32f)..(w * 0.68f) && y in (h * 0.36f)..(h * 0.64f)
    }

    private fun isTouchOnCodeBlockInnerSelection(x: Float, y: Float): Boolean {
        val span = codeSelectionSpan ?: return false
        if (!span.hasSelection()) return false
        val origin = codeSpanOrigin(span) ?: return false
        span.prepareForTouch(paint, codeBlockViewportWidth())
        val contentX = x - totalPaddingLeft
        val contentY = y + scrollY - totalPaddingTop
        val slop = 8f * resources.displayMetrics.density
        return span.isSelectionHit(
            contentX,
            contentY,
            paint,
            origin.first,
            origin.second,
            slop,
        )
    }

    /**
     * 代码块内轻点：点在选区外则取消选中；无选区且落在屏幕中部则唤起功能栏。
     * @return true 表示已消费此次轻点。
     */
    private fun handleCodeBlockIdleTap(x: Float, y: Float): Boolean {
        val tap = isTapGesture(x, y)
        val centerZone = isReaderCenterChromeZone(x, y)
        if (!tap) return false
        if (codeSelectionSpan?.hasSelection() == true) {
            if (selectionHandleAtIncludingCode(x, y) != null) return false
            if (!isTouchOnCodeBlockInnerSelection(x, y)) {
                dismissSelection()
                return true
            }
            return false
        }
        if (!selectionActive && centerZone) {
            onReaderCenterTap?.invoke()
            return true
        }
        return false
    }

    private fun ensureSelectionInteractionMode() {
        movementMethod = selectionMovement
    }

    override fun canScrollVertically(direction: Int): Boolean =
        allowVerticalScroll && super.canScrollVertically(direction)

    /**
     * 视口顶字符行锚点：随每次滚动更新；文本异步重排（表格测量、图片/图表占位符→实际高度、
     * 字号变化）导致锚点行位移时，在 onLayout（绘制前）按同一字符行重新定位，视口不动。
     * 若只按像素保留 scrollY，上方内容高度变化会把视口顶到更早的内容（表现为「过一会跳回前面」）。
     *
     * 手指拖动 / 惯性滑动期间禁止程序化 scrollTo，否则与 TouchScroller 争抢会抖。
     */
    private var viewportAnchorTextLen = -1
    private var viewportAnchorChar = -1
    private var viewportAnchorInLineOffset = 0
    private var pointerDown = false
    private var selectionLongPressScheduled = false
    /**
     * 长按划词成功后到松手前：不把 MOVE 交给 Editor（避免 drag accelerator 拉到换行处），
     * 由我们按锚点 + 就近字符自行扩展。
     */
    private var freezeSelectionExtendUntilUp = false
    /** 长按落点字符 offset，拖动扩选时一端固定在此。 */
    private var selectionAnchorOffset = -1
    private var lockedSelectionStart = -1
    private var lockedSelectionEnd = -1
    private var suppressingSelectionCallback = false
    private val startSelectionLongPressRunnable = Runnable {
        selectionLongPressScheduled = false
        if (!pointerDown || selectionActive || tableSelection != null || isVerticalScrollDrag) return@Runnable
        if (gestureOnDiagram || codeCopyDown || codeScrolling) return@Runnable
        if (!isTapGesture(lastTouchX, lastTouchY)) return@Runnable
        if (gestureOnCodeBlock || scrollableCodeBlockSpanAt(lastTouchX, lastTouchY) != null) {
            startCodeBlockSelectionAtPressed()
            return@Runnable
        }
        val target = readerHitTargetAt(touchDownX, touchDownY)
        if (target.kind == ReaderHitKind.TABLE_CELL) {
            startTableSelectionAtPressed()
            return@Runnable
        }
        startSelectionAtPressedChar()
    }

    private fun cancelSelectionLongPress() {
        if (!selectionLongPressScheduled) {
            removeCallbacks(startSelectionLongPressRunnable)
            return
        }
        selectionLongPressScheduled = false
        removeCallbacks(startSelectionLongPressRunnable)
    }

    private fun maybeScheduleSelectionLongPress() {
        cancelSelectionLongPress()
        if (!pointerDown || selectionActive || tableSelection != null) return
        if (gestureOnDiagram || codeCopyDown) return
        selectionLongPressScheduled = true
        postDelayed(startSelectionLongPressRunnable, SELECTION_LONG_PRESS_TIMEOUT_MS)
    }

    internal fun isSelectionLongPressScheduledForTest(): Boolean = selectionLongPressScheduled

    /**
     * 手势已被判定为「滑动」（翻页 / 下拉加书签 / 竖滑）时调用：
     * 先刷新触点位置，让 [isTapGesture] 不再成立，再移除待定的划词长按回调。
     *
     * 只调用 View.cancelLongPress() 不够：它清不掉本类自己 postDelayed 的
     * [startSelectionLongPressRunnable]，慢速下拉仍会在 500ms 后弹出划词工具条。
     */
    internal fun cancelPendingSelectionLongPressForGesture(x: Float, y: Float) {
        lastTouchX = x
        lastTouchY = y
        cancelSelectionLongPress()
    }

    /**
     * 手势层（AndroidView 的 OnTouchListener）提前消费了 UP/CANCEL 时调用：
     * 这些事件不会再进入本类的 onTouchEvent，[pointerDown] 会一直为 true，
     * 之后的长按划词判断（shouldHonorFingerLongClick / startSelectionLongPressRunnable）全部失效。
     */
    internal fun endTouchGestureForConsumedEvent() {
        pointerDown = false
        isVerticalScrollDrag = false
        cancelSelectionLongPress()
        cancelLongPress()
    }

    /** 立刻执行已预约的划词，避免 Robolectric idleFor 被 Editor 0-delay 任务拖死。 */
    internal fun fireScheduledSelectionLongPressForTest(): Boolean {
        if (!selectionLongPressScheduled) return false
        removeCallbacks(startSelectionLongPressRunnable)
        startSelectionLongPressRunnable.run()
        return true
    }

    private var lastInteractiveScrollUptimeMs = 0L
    private val settleViewportAfterScrollRunnable = Runnable {
        if (pointerDown || isVerticalScrollDrag) return@Runnable
        if (shouldSkipProgrammaticScrollCompensation()) return@Runnable
        maintainViewportCharAnchorAfterLayout(
            snapTextLen = viewportAnchorTextLen,
            snapChar = viewportAnchorChar,
            snapInLineOffset = viewportAnchorInLineOffset,
        )
    }

    private fun updateViewportCharAnchor() {
        if (!allowVerticalScroll) {
            viewportAnchorTextLen = -1
            return
        }
        val layout = layout ?: return
        val len = text?.length ?: 0
        if (len == 0 || layout.text.length != len || layout.lineCount <= 0) {
            viewportAnchorTextLen = -1
            return
        }
        val y = (scrollY + paddingTop).coerceAtLeast(0)
        val line = layout.getLineForVertical(y).coerceIn(0, layout.lineCount - 1)
        viewportAnchorChar = layout.getLineStart(line).coerceIn(0, len - 1)
        viewportAnchorInLineOffset = scrollY - layout.getLineTop(line)
        viewportAnchorTextLen = len
    }

    /**
     * 用户正在拖动、手指仍按下，或松手后惯性窗口内：不要程序化改 scrollY。
     * DiagramImageLoader 等异步纠偏也应遵守此门控。
     */
    fun shouldSkipProgrammaticScrollCompensation(): Boolean {
        if (pointerDown || isVerticalScrollDrag) return true
        if (verticalFlingActive) return true
        val now = android.os.SystemClock.uptimeMillis()
        // 松手后的惯性窗口内也不要补偿：jank 时 fling 帧间隔可能 >160ms。
        if (now - lastFlingFrameUptimeMs < 160L) return true
        return now - lastInteractiveScrollUptimeMs < 160L
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        publishCodeBlockViewport()
        refreshCodeViewportRedrawState()
        if (t != oldt && hasFullScreenCodeDocument) {
            // The host View paints the visible source rows itself. Standard View invalidation
            // coalesces repeated scroll events into one display-list record per frame.
            invalidate()
        }
        if (l != oldl || t != oldt) {
            invalidateSelectionActionModeContentRect()
        }
        val now = android.os.SystemClock.uptimeMillis()
        if (hasFullScreenCodeDocument) {
            if (t != oldt) {
                // The source has no text lines that can reflow inside the span. A settle callback
                // and a character-line anchor would only add work while the host repaints rows.
                lastInteractiveScrollUptimeMs = now
            }
            return
        }
        // 拖动或惯性滚动期间延续抑制窗口，避免松手后 fling 仍与 maintain scrollTo 争抢。
        val inInteractiveWindow = pointerDown || isVerticalScrollDrag ||
            now - lastInteractiveScrollUptimeMs < 160L
        if (inInteractiveWindow && t != oldt) {
            lastInteractiveScrollUptimeMs = now
            removeCallbacks(settleViewportAfterScrollRunnable)
            postDelayed(settleViewportAfterScrollRunnable, 180L)
        }
        updateViewportCharAnchor()
    }

    /** 布局重排后按快照锚点维持视口顶字符行；返回 true 表示做了补偿滚动。 */
    private fun maintainViewportCharAnchorAfterLayout(
        snapTextLen: Int,
        snapChar: Int,
        snapInLineOffset: Int,
    ): Boolean {
        if (!allowVerticalScroll) return false
        // 划词期间 Editor 可能自行 bringPointIntoView，不与其争抢滚动。
        if (selectionActive) return false
        // 拖动/惯性中只刷新锚点，不 scrollTo，避免与手势叠加抖动。
        if (shouldSkipProgrammaticScrollCompensation()) {
            updateViewportCharAnchor()
            return false
        }
        val layout = layout ?: return false
        val len = text?.length ?: 0
        if (len == 0 || layout.text.length != len) return false
        if (snapTextLen != len || snapChar !in 0 until len) {
            // 新文本首个布局：只建立锚点，不滚动。
            updateViewportCharAnchor()
            return false
        }
        val innerH = height - paddingTop - paddingBottom
        if (innerH <= 0) return false
        val line = layout.getLineForOffset(snapChar)
            .coerceIn(0, (layout.lineCount - 1).coerceAtLeast(0))
        val newLineTop = layout.getLineTop(line)
        val maxScroll = (layout.height - innerH).coerceAtLeast(0)
        val target = (newLineTop + snapInLineOffset).coerceIn(0, maxScroll)
        if (target != scrollY) {
            // scrollTo 触发 onScrollChanged，锚点随新布局刷新。
            super.scrollTo(scrollX, target)
            return true
        }
        updateViewportCharAnchor()
        return false
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        // 目录跳转置顶优先：目标章节即首行，首帧就压在顶部，避免闪一下再跳。
        val scrollToTop = hasReaderScrollToTop(this)
        // 全屏代码：layout 会因旋转/分屏/系统栏变化触发，而代码行由 span 自己排版、
        // viewportAnchorChar 在代码模式下从不更新。必须在 super 前按「源码锚点」抓当前视口，
        // 否则后面会用打开时的旧字符行做补偿，表现为横屏下滑后被拉回原位。
        val codeLayoutWidth = right - left
        val codeWidthChanged = hasFullScreenCodeDocument &&
            lastFullScreenCodeLayoutWidth > 0 &&
            lastFullScreenCodeLayoutWidth != codeLayoutWidth
        val codeRelayoutAnchor = if (codeWidthChanged && !scrollToTop) {
            captureCodeSourceAnchor()
        } else {
            null
        }
        if (hasFullScreenCodeDocument) {
            lastFullScreenCodeLayoutWidth = codeLayoutWidth
            super.onLayout(changed, left, top, right, bottom)
            if (scrollToTop) {
                if (scrollY != 0) super.scrollTo(0, 0)
                signalOpenPositionReady("onLayoutScrollToTop")
                return
            }
            if (applyPendingCodeSourceOffset()) return
            codeRelayoutAnchor?.let { anchor ->
                // 布局过程中 span 的临时高度可能还没跟上（换宽/换行时），
                // 一帧内重试几次，否则 scrollY 会被 layout 重置到顶部。
                retryCodeSourceAnchorRestore(anchor, CODE_ANCHOR_RESTORE_ATTEMPTS)
                return
            }
            return
        }
        val snapTextLen0 = viewportAnchorTextLen
        val hasSnapStash = !scrollToTop && hasPendingSavedPositionSnap(this)
        val hasExpandStash = !scrollToTop && !hasSnapStash && hasPendingSourceScrollRestore(this)
        // 快照必须在 super.onLayout 之前抓：布局过程中的内部 scrollTo 会经 onScrollChanged 污染锚点。
        val snapTextLen = viewportAnchorTextLen
        val snapChar = viewportAnchorChar
        val snapInLineOffset = viewportAnchorInLineOffset
        super.onLayout(changed, left, top, right, bottom)
        if (scrollToTop) {
            // 不清意图：等 finishMarkdownRender 匹配新内容后再清，确保新窗口首帧也在顶部。
            if (scrollY != 0) super.scrollTo(0, 0)
            signalOpenPositionReady("onLayoutScrollToTop")
            return
        }
        if (hasSnapStash) {
            if (applyStashedSavedPositionSnapIfAny(this)) {
                signalOpenPositionReady("onLayoutSnap")
            }
            return
        }
        if (hasExpandStash) {
            // 内容尚未替换时 restore 会失败并保留 stash；此时仍走 maintain，避免高度变化无补偿。
            if (!applyStashedSourceScrollRestoreIfAny(this, renderPlainText = renderPlainTextBody)) {
                maintainViewportCharAnchorAfterLayout(snapTextLen, snapChar, snapInLineOffset)
            }
            return
        }
        if (applyFullScreenCodeViewportRestore()) return
        maintainViewportCharAnchorAfterLayout(snapTextLen, snapChar, snapInLineOffset)
    }

    /** 手指按下时重建速度追踪；松手时用来判断是否达到惯性滑动阈值。 */
    private fun trackFlingVelocity(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            // 新手势先停下上一次惯性，避免继续滑。
            stopVerticalFling()
            verticalDragStartedThisGesture = false
            val tracker = flingVelocityTracker ?: VelocityTracker.obtain().also {
                flingVelocityTracker = it
            }
            tracker.clear()
            tracker.addMovement(event)
            return
        }
        flingVelocityTracker?.addMovement(event)
    }

    /** 松手：纵向速度足够时启动惯性滑动；速度太小则不触发。 */
    private fun maybeStartVerticalFling() {
        if (!allowVerticalScroll) return
        val tracker = flingVelocityTracker ?: return
        tracker.computeCurrentVelocity(
            1000,
            ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat(),
        )
        val velocityY = tracker.yVelocity
        val velocityX = tracker.xVelocity
        tracker.recycle()
        flingVelocityTracker = null

        val layout = layout ?: return
        val innerHeight = (height - totalPaddingTop - totalPaddingBottom).coerceAtLeast(0)
        val maxScroll = (layout.height + totalPaddingTop + totalPaddingBottom - height)
            .coerceAtLeast(0)
        if (innerHeight <= 0) return
        if (!shouldStartVerticalFling(velocityY, velocityX, minFlingVelocityPx, maxScroll)) return

        verticalFlingScroller.forceFinished(true)
        verticalFlingScroller.fling(
            0,
            scrollY.coerceIn(0, maxScroll),
            0,
            (-velocityY).toInt(),
            0,
            0,
            0,
            maxScroll,
        )
        verticalFlingActive = true
        lastFlingFrameUptimeMs = SystemClock.uptimeMillis()
        removeCallbacks(verticalFlingRunnable)
        postOnAnimation(verticalFlingRunnable)
    }

    private fun releaseFlingVelocityTracker() {
        flingVelocityTracker?.recycle()
        flingVelocityTracker = null
    }

    private fun stopVerticalFling() {
        if (!verticalFlingActive) return
        verticalFlingActive = false
        removeCallbacks(verticalFlingRunnable)
        verticalFlingScroller.forceFinished(true)
    }

    internal fun isVerticalFlingActive(): Boolean = verticalFlingActive

    /** 供手势层/Compose 层调用：任何触摸都应立刻停住进行中的惯性滑动。 */
    fun stopReaderFling() {
        stopVerticalFling()
    }

    /**
     * 惯性滑动逐帧驱动。
     *
     * 不用 `computeScroll()`：TextView 在 Compose 的 AndroidView 里，父容器不一定会回调
     * `computeScroll()`，只 `postInvalidateOnAnimation()` 会出现「Scroller 在跑但视图不动」。
     * 这里用 `postOnAnimation` 自己驱动，每帧读 Scroller 并 scrollTo。
     */
    private fun applyFlingScroll(y: Int) {
        super.scrollTo(0, y)
    }

    private val verticalFlingRunnable = object : Runnable {
        override fun run() {
            if (!verticalFlingActive) return
            if (verticalFlingScroller.computeScrollOffset()) {
                applyFlingScroll(verticalFlingScroller.currY)
                val now = SystemClock.uptimeMillis()
                lastFlingFrameUptimeMs = now
                lastInteractiveScrollUptimeMs = now
                postOnAnimation(this)
            } else {
                verticalFlingActive = false
                lastInteractiveScrollUptimeMs = SystemClock.uptimeMillis()
                removeCallbacks(settleViewportAfterScrollRunnable)
                postDelayed(settleViewportAfterScrollRunnable, 120L)
            }
        }
    }

    override fun scrollTo(x: Int, y: Int) {
        val targetY = if (allowVerticalScroll) y else 0
        super.scrollTo(x, targetY)
    }

    override fun bringPointIntoView(offset: Int): Boolean {
        if (shouldSkipBringPointIntoView(offset)) return false
        return super.bringPointIntoView(offset)
    }

    override fun bringPointIntoView(offset: Int, requestRectWithoutFocus: Boolean): Boolean {
        if (shouldSkipBringPointIntoView(offset)) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            super.bringPointIntoView(offset, requestRectWithoutFocus)
        } else {
            super.bringPointIntoView(offset)
        }
    }

    private fun shouldSkipBringPointIntoView(offset: Int): Boolean {
        if (!allowVerticalScroll) return false
        val layout = layout ?: return false
        val len = layout.text.length
        if (len <= 0) return false
        val clamped = offset.coerceIn(0, len - 1)
        val line = layout.getLineForOffset(clamped)
        val innerH = height - totalPaddingTop - totalPaddingBottom
        return shouldSkipBringPointIntoViewForVisibleTallLine(
            lineTop = layout.getLineTop(line),
            lineBottom = layout.getLineBottom(line),
            scrollY = scrollY,
            innerHeight = innerH,
        )
    }

    private fun shouldDismissSelectionOnOutsideTap(): Boolean {
        if (!pendingOutsideTapDismiss || !selectionActive) return false
        val dx = kotlin.math.abs(lastTouchX - touchDownX)
        val dy = kotlin.math.abs(lastTouchY - touchDownY)
        if (dx > touchSlop || dy > touchSlop) return false
        return !isTouchNearSelection(lastTouchX, lastTouchY)
    }

    private fun dismissSelectionOnOutsideTapIfNeeded() {
        if (shouldDismissSelectionOnOutsideTap()) {
            dismissSelection()
        }
    }

    internal fun charOffsetForHitTest(x: Float, y: Float): Int? {
        val len = text?.length ?: 0
        if (len == 0 || layout == null) return null
        return ReaderTextSelectionTouch.offsetNearestCharOnTextView(this, x, y)
    }

    private fun touchOffsetToCharOffset(x: Float, y: Float): Int? = charOffsetForHitTest(x, y)

    private fun applySelectionOffsets(start: Int, end: Int): Boolean {
        val spannable = ensureReaderSpannable(this) ?: return false
        if (end <= start) return false
        ensureSelectionInteractionMode()
        if (!requestFocus()) {
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
        }
        suppressingSelectionCallback = true
        try {
            Selection.setSelection(spannable, start, end)
        } catch (_: Throwable) {
            val copy = SpannableString(spannable)
            setText(copy, BufferType.SPANNABLE)
            Selection.setSelection(copy, start, end)
        } finally {
            suppressingSelectionCallback = false
        }
        return hasSelectionRange()
    }

    /** 按按下点就近字符重设选区，纠正 Editor 跨行/换行处的词选。 */
    private fun applyPressedSelectionRange(x: Float, y: Float): Boolean {
        val layout = layout ?: return false
        val spannable = ensureReaderSpannable(this) ?: return false
        if (spannable.isEmpty()) return false
        val offset = ReaderTextSelectionTouch.offsetNearestCharOnTextView(this, x, y) ?: return false
        if (!canSelectAtOffset(offset)) return false
        val range = ReaderTextSelectionTouch.rangeAround(
            spannable,
            layout,
            offset,
            selectLatinWord = !renderPlainTextBody,
        )
        if (range.isEmpty()) return false
        val start = range.first
        val end = range.last + 1
        if (!applySelectionOffsets(start, end)) return false
        onSelectionChanged(start, end)
        return true
    }

    /**
     * 手指仍按着、已超出 slop：从长按锚点扩到当前就近字。不走 Editor。
     */
    private fun extendSelectionFromAnchorToTouch(x: Float, y: Float): Boolean {
        if (selectionAnchorOffset < 0) return false
        val layout = layout ?: return false
        val spannable = ensureReaderSpannable(this) ?: return false
        if (spannable.isEmpty()) return false
        val current = ReaderTextSelectionTouch.offsetNearestCharOnTextView(this, x, y) ?: return false
        if (!canSelectAtOffset(current)) return false
        val range = ReaderTextSelectionTouch.rangeBetween(
            spannable,
            layout,
            selectionAnchorOffset,
            current,
            selectLatinWord = !renderPlainTextBody,
        )
        if (range.isEmpty()) return false
        val start = range.first
        val end = range.last + 1
        lockedSelectionStart = start
        lockedSelectionEnd = end
        if (!applySelectionOffsets(start, end)) return false
        onSelectionChanged(start, end)
        return true
    }

    private fun beginSelectionHandleDrag(handle: ReaderTextSelectionTouch.SelectionHandle) {
        val codeSpan = codeSelectionSpan
        if (codeSpan != null && codeSpan.hasSelection()) {
            activeSelectionHandle = handle
            codeHandleDraggingEnd = handle == ReaderTextSelectionTouch.SelectionHandle.END
            codeSelectionAnchor = when (handle) {
                ReaderTextSelectionTouch.SelectionHandle.START ->
                    (codeSpan.selectionEnd - 1).coerceAtLeast(codeSpan.selectionStart)
                ReaderTextSelectionTouch.SelectionHandle.END -> codeSpan.selectionStart
            }
            parent?.requestDisallowInterceptTouchEvent(true)
            return
        }
        val spannable = text as? Spannable ?: return
        var start = Selection.getSelectionStart(spannable)
        var end = Selection.getSelectionEnd(spannable)
        if (start < 0 || end < 0 || start == end) return
        if (start > end) {
            val swap = start
            start = end
            end = swap
        }
        activeSelectionHandle = handle
        selectionHandleAnchorOffset = when (handle) {
            ReaderTextSelectionTouch.SelectionHandle.START -> (end - 1).coerceAtLeast(start)
            ReaderTextSelectionTouch.SelectionHandle.END -> start
        }
        parent?.requestDisallowInterceptTouchEvent(true)
    }

    private fun updateSelectionFromHandleDrag(x: Float, y: Float): Boolean {
        if (codeSelectionSpan != null) {
            return extendCodeBlockSelectionTo(x, y)
        }
        val anchor = selectionHandleAnchorOffset
        if (anchor < 0) return false
        val layout = layout ?: return false
        val spannable = ensureReaderSpannable(this) ?: return false
        val current = ReaderTextSelectionTouch.offsetNearestCharOnTextView(this, x, y) ?: return false
        if (!canSelectAtOffset(current)) return false
        // 句柄拖动按字符走，才能把长按选中的整词再收成部分字母。
        val range = ReaderTextSelectionTouch.rangeBetween(
            spannable,
            layout,
            anchor,
            current,
            selectLatinWord = false,
        )
        if (range.isEmpty()) return false
        val start = range.first
        val end = range.last + 1
        if (!applySelectionOffsets(start, end)) return false
        onSelectionChanged(start, end)
        invalidate()
        return true
    }

    private fun finishSelectionHandleDrag() {
        activeSelectionHandle = null
        selectionHandleAnchorOffset = -1
        stopCodeSelectionAutoScroll()
        restoreSelectionActionMode()
        parent?.requestDisallowInterceptTouchEvent(true)
        invalidate()
    }

    /**
     * 自管选区必须自己画高亮。这里只使用 Layout 内容坐标；View.draw 已应用 scroll 平移，
     * 若再次减 scroll，选区就会悬在屏幕上而不随正文移动。
     */
    private fun drawReaderSelectionBackground(canvas: Canvas) {
        if (codeSelectionSpan != null) return
        if (!customSelectionSessionActive || !selectionActive || !hasSelectionRange()) return
        val layout = layout ?: return
        val spannable = text as? Spannable ?: return
        var start = Selection.getSelectionStart(spannable)
        var end = Selection.getSelectionEnd(spannable)
        if (start < 0 || end < 0 || start == end) return
        if (start > end) {
            val swap = start
            start = end
            end = swap
        }
        selectionBackgroundPath.reset()
        layout.getSelectionPath(start, end, selectionBackgroundPath)
        selectionBackgroundPaint.color = readerSelectionColor
        canvas.save()
        canvas.clipRect(
            scrollX + compoundPaddingLeft,
            scrollY + extendedPaddingTop,
            scrollX + width - compoundPaddingRight,
            scrollY + height - extendedPaddingBottom,
        )
        canvas.translate(compoundPaddingLeft.toFloat(), extendedPaddingTop.toFloat())
        canvas.drawPath(selectionBackgroundPath, selectionBackgroundPaint)
        canvas.restore()
    }

    private fun drawReaderTableSelection(canvas: Canvas) {
        val selection = tableSelection ?: return
        val spanned = text as? Spanned ?: return
        val layout = layout ?: return
        val spans = spanned.getSpans(0, spanned.length, space.liushenme.markdownreader.markdown.ReaderTableRowSpan::class.java)
            .filter { it.tableId == selection.tableId && it.rowIndex in selection.startRow..selection.endRow }
        if (spans.isEmpty()) return

        selectionBackgroundPaint.color = ColorUtils.setAlphaComponent(readerSelectionColor, 88)
        canvas.save()
        canvas.clipRect(
            scrollX + compoundPaddingLeft,
            scrollY + extendedPaddingTop,
            scrollX + width - compoundPaddingRight,
            scrollY + height - extendedPaddingBottom,
        )
        canvas.translate(compoundPaddingLeft.toFloat(), extendedPaddingTop.toFloat())
        for (span in spans) {
            for (column in selection.startColumn..selection.endColumn) {
                val rect = tableCellBoundsInContent(spanned, layout, span, column) ?: continue
                canvas.drawRect(rect, selectionBackgroundPaint)
            }
        }
        canvas.restore()
    }

    /**
     * 行内公式底色由 ReplacementSpan 在文字绘制阶段盖住选区。
     * 公式画完后，只把选区再画到公式跨度上，普通文字仍保持选区在字形下方。
     */
    private fun drawInlineFormulaSelectionOverlay(canvas: Canvas) {
        if (codeSelectionSpan != null) return
        if (!customSelectionSessionActive || !selectionActive || !hasSelectionRange()) return
        val layout = layout ?: return
        val spannable = text as? Spanned ?: return
        var start = Selection.getSelectionStart(spannable)
        var end = Selection.getSelectionEnd(spannable)
        if (start < 0 || end < 0 || start == end) return
        if (start > end) {
            val swap = start
            start = end
            end = swap
        }
        val formulas = spannable.getSpans(start, end, ReplacementSpan::class.java)
            .filter { isInlineFormulaSpan(it) }
        if (formulas.isEmpty()) return
        selectionBackgroundPaint.color = readerSelectionColor
        canvas.save()
        canvas.clipRect(
            scrollX + compoundPaddingLeft,
            scrollY + extendedPaddingTop,
            scrollX + width - compoundPaddingRight,
            scrollY + height - extendedPaddingBottom,
        )
        canvas.translate(compoundPaddingLeft.toFloat(), extendedPaddingTop.toFloat())
        for (span in formulas) {
            val spanStart = spannable.getSpanStart(span)
            val spanEnd = spannable.getSpanEnd(span)
            val drawStart = maxOf(start, spanStart)
            val drawEnd = minOf(end, spanEnd)
            if (drawStart >= drawEnd) continue
            formulaSelectionPath.reset()
            layout.getSelectionPath(drawStart, drawEnd, formulaSelectionPath)
            canvas.drawPath(formulaSelectionPath, selectionBackgroundPaint)
        }
        canvas.restore()
    }

    private fun isInlineFormulaSpan(span: ReplacementSpan): Boolean =
        span is ReaderCompoundInlineLatexSpan ||
            span is ReaderInlineLatexSpan ||
            span is ReaderMathSymbolSpan

    private fun drawReaderSelectionHandles(canvas: Canvas) {
        if (!customSelectionSessionActive || !selectionActive || !hasSelectionRange()) return
        val startPoint: Pair<Float, Float>
        val endPoint: Pair<Float, Float>
        val codeSpan = codeSelectionSpan
        if (codeSpan != null && codeSpan.hasSelection()) {
            startPoint = codeHandleViewPosition(isEnd = false) ?: return
            endPoint = codeHandleViewPosition(isEnd = true) ?: return
        } else {
            val spannable = text as? Spannable ?: return
            var start = Selection.getSelectionStart(spannable)
            var end = Selection.getSelectionEnd(spannable)
            if (start < 0 || end < 0 || start == end) return
            if (start > end) {
                val swap = start
                start = end
                end = swap
            }
            startPoint = ReaderTextSelectionTouch.selectionHandlePositionOnTextView(
                this,
                start,
                isEnd = false,
            ) ?: return
            endPoint = ReaderTextSelectionTouch.selectionHandlePositionOnTextView(
                this,
                end,
                isEnd = true,
            ) ?: return
        }
        val density = resources.displayMetrics.density
        val radius = 7f * density
        val stem = 5f * density
        selectionHandlePaint.color = ColorUtils.setAlphaComponent(readerSelectionColor, 255)
        selectionHandlePaint.strokeWidth = 2.5f * density
        for (point in listOf(startPoint, endPoint)) {
            val drawX = point.first + scrollX
            val drawY = point.second + scrollY
            canvas.drawLine(
                drawX,
                drawY,
                drawX,
                drawY + stem,
                selectionHandlePaint,
            )
            canvas.drawCircle(
                drawX,
                drawY + stem + radius,
                radius,
                selectionHandlePaint,
            )
        }
    }

    private fun codeHandleViewPosition(isEnd: Boolean): Pair<Float, Float>? {
        val span = codeSelectionSpan ?: return null
        if (!span.hasSelection()) return null
        val origin = codeSpanOrigin(span) ?: return null
        val offset = if (isEnd) span.selectionEnd else span.selectionStart
        val layoutPoint = span.handlePositionInLayout(
            offset,
            isEnd,
            paint,
            origin.first,
            origin.second,
        ) ?: return null
        return (layoutPoint.first + totalPaddingLeft - scrollX) to
            (layoutPoint.second + totalPaddingTop - scrollY)
    }

    internal fun selectionHandleAtForHitTest(x: Float, y: Float): ReaderTextSelectionTouch.SelectionHandle? {
        val codeSpan = codeSelectionSpan
        if (codeSpan != null && codeSpan.hasSelection()) {
            val startPoint = codeHandleViewPosition(isEnd = false) ?: return null
            val endPoint = codeHandleViewPosition(isEnd = true) ?: return null
            val radius = ReaderTextSelectionTouch.HANDLE_TOUCH_RADIUS_DP *
                resources.displayMetrics.density
            val maxDistance = radius * radius
            fun dist(px: Float, py: Float): Float {
                val dx = x - px
                val dy = y - py
                return dx * dx + dy * dy
            }
            val startDistance = dist(startPoint.first, startPoint.second)
            val endDistance = dist(endPoint.first, endPoint.second)
            val startHit = startDistance <= maxDistance
            val endHit = endDistance <= maxDistance
            return when {
                startHit && endHit ->
                    if (startDistance <= endDistance) {
                        ReaderTextSelectionTouch.SelectionHandle.START
                    } else {
                        ReaderTextSelectionTouch.SelectionHandle.END
                    }
                startHit -> ReaderTextSelectionTouch.SelectionHandle.START
                endHit -> ReaderTextSelectionTouch.SelectionHandle.END
                else -> null
            }
        }
        return ReaderTextSelectionTouch.selectionHandleAtOnTextView(this, x, y)
    }

    private fun selectionHandleAtIncludingCode(x: Float, y: Float): ReaderTextSelectionTouch.SelectionHandle? =
        selectionHandleAtForHitTest(x, y)

    /**
     * 轻点已划线区域：选中整段划线并拉起菜单，按钮为「取消划线」。
     */
    internal fun selectCoveringHighlightAt(x: Float, y: Float): Boolean {
        if (selectionActive) return false
        val target = readerHitTargetAt(x, y)
        if (target.kind != ReaderHitKind.EXISTING_HIGHLIGHT) return false
        val start = target.displayedStart
        val end = target.displayedEnd
        if (start < 0 || end <= start) return false
        if (!applySelectionOffsets(start, end)) return false
        onSelectionChanged(start, end)
        customSelectionSessionActive = true
        setHighlightColor(android.graphics.Color.TRANSPARENT)
        selectionAnchorOffset = start
        lockedSelectionStart = start
        lockedSelectionEnd = end
        freezeSelectionExtendUntilUp = false
        cancelSelectionLongPress()
        parent?.requestDisallowInterceptTouchEvent(true)
        restoreSelectionActionMode()
        pendingOutsideTapDismiss = false
        invalidate()
        return true
    }

    /**
     * 自定义长按划词：不走 Editor.performLongClick（会开启 drag accelerator，
     * TXT 软换行段落松手时把选区拽到行末/下一行行首，甚至拆掉菜单）。
     */
    private fun startSelectionAtPressedChar(): Boolean {
        val target = readerHitTargetAt(touchDownX, touchDownY)
        if (!target.canSelect) return false
        val anchor = ReaderTextSelectionTouch.offsetNearestCharOnTextView(this, touchDownX, touchDownY)
            ?: return false
        val spannable = text as? Spannable ?: return false
        val covering = readerHighlightRangeCovering(spannable, anchor)
        val fixedRange = when {
            covering != null -> covering
            target.kind == ReaderHitKind.HEADING && target.displayedEnd > target.displayedStart ->
                target.displayedStart until target.displayedEnd
            target.kind == ReaderHitKind.INLINE_FORMULA && target.displayedEnd > target.displayedStart ->
                target.displayedStart until target.displayedEnd
            else -> null
        }
        val selected = if (fixedRange != null) {
            applySelectionOffsets(fixedRange.first, fixedRange.last + 1)
        } else {
            applyPressedSelectionRange(touchDownX, touchDownY)
        }
        if (!selected) return false
        val start = Selection.getSelectionStart(spannable)
        val end = Selection.getSelectionEnd(spannable)
        if (start < 0 || end <= start) return false
        if (fixedRange != null) {
            onSelectionChanged(start, end)
        }
        // A link may still be pending from ACTION_DOWN. Once the custom long-press
        // creates a selection, the eventual ACTION_UP must not dispatch the link.
        pendingLinkTarget = null
        customSelectionSessionActive = true
        setHighlightColor(android.graphics.Color.TRANSPARENT)
        selectionAnchorOffset = fixedRange?.first ?: anchor
        lockedSelectionStart = start
        lockedSelectionEnd = end
        freezeSelectionExtendUntilUp = fixedRange == null
        cancelLongPress()
        parent?.requestDisallowInterceptTouchEvent(true)
        restoreSelectionActionMode()
        invalidate()
        return true
    }

    private fun startTableSelectionAtPressed(): Boolean {
        val hit = tableCellHitAt(this, touchDownX, touchDownY) ?: return false
        tableSelectionAnchor = hit
        tableSelection = ReaderTableSelection(
            tableId = hit.span.tableId,
            startRow = hit.row,
            endRow = hit.row,
            startColumn = hit.column,
            endColumn = hit.column,
        )
        pendingLinkTarget = null
        customSelectionSessionActive = false
        selectionAnchorOffset = -1
        lockedSelectionStart = -1
        lockedSelectionEnd = -1
        freezeSelectionExtendUntilUp = false
        ensureSelectionInteractionMode()
        if (!requestFocus()) {
            isFocusable = true
            isFocusableInTouchMode = true
            requestFocus()
        }
        setSelectionActive(true)
        suppressScrollRefCount++
        selectionIncrementedSuppress = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        parent?.requestDisallowInterceptTouchEvent(true)
        restoreSelectionActionMode()
        invalidate()
        return true
    }

    private fun extendTableSelectionTo(x: Float, y: Float): Boolean {
        val anchor = tableSelectionAnchor ?: return false
        val hit = tableCellHitAt(this, x, y) ?: return false
        val next = ReaderTableSelection.between(anchor, hit) ?: return false
        if (next == tableSelection) return true
        tableSelection = next
        invalidateSelectionActionModeContentRect()
        invalidate()
        return true
    }

    private fun reapplyLockedSelectionRange(): Boolean {
        if (lockedSelectionStart < 0 || lockedSelectionEnd <= lockedSelectionStart) return false
        val spannable = ensureReaderSpannable(this) ?: return false
        val len = spannable.length
        val start = lockedSelectionStart.coerceIn(0, len)
        val end = lockedSelectionEnd.coerceIn(start, len)
        if (end <= start) return false
        ensureSelectionInteractionMode()
        suppressingSelectionCallback = true
        try {
            Selection.setSelection(spannable, start, end)
        } finally {
            suppressingSelectionCallback = false
        }
        savedSelStart = start
        savedSelEnd = end
        if (!selectionActive) {
            setSelectionActive(true)
        }
        invalidateSelectionActionModeContentRect()
        return true
    }

    private fun clearLockedSelectionGesture() {
        freezeSelectionExtendUntilUp = false
        selectionAnchorOffset = -1
        lockedSelectionStart = -1
        lockedSelectionEnd = -1
    }

    internal fun canSelectAtOffsetForHitTest(offset: Int): Boolean {
        val spannable = text as? Spanned ?: return true
        if (spannable.isEmpty()) return false
        val check = offset.coerceIn(0, spannable.length - 1)
        return spannable.getSpans(check, check + 1, Any::class.java).none {
            when (it) {
                // Inline LaTeX is represented by an AsyncDrawableSpan too, but its
                // source text is recoverable by ReaderSelectionText and should be
                // selectable/highlightable like normal text.
                is AsyncDrawableSpan -> !isLatexImageSpan(it)
                is ImageSpan -> true
                else -> false
            }
        }
    }

    internal fun canSelectAtOffsetForTest(offset: Int): Boolean = canSelectAtOffsetForHitTest(offset)

    private fun canSelectAtOffset(offset: Int): Boolean = canSelectAtOffsetForHitTest(offset)

    private fun isTouchOnDiagramSpan(x: Float, y: Float): Boolean {
        return readerHitTargetAt(x, y).kind == ReaderHitKind.DIAGRAM
    }

    internal fun isLatexImageSpanForHitTest(span: AsyncDrawableSpan): Boolean {
        val result = span.drawable.result
        if (result is JLatexMathDrawable) return true
        var cls: Class<*>? = span.javaClass
        while (cls != null) {
            val name = cls.simpleName
            if (name.contains("Latex", ignoreCase = true) ||
                name.contains("JLatex", ignoreCase = true)
            ) {
                return true
            }
            cls = cls.superclass
        }
        return false
    }

    private fun isLatexImageSpan(span: AsyncDrawableSpan): Boolean = isLatexImageSpanForHitTest(span)

    internal fun isInlineFormulaSpanForHitTest(span: ReplacementSpan): Boolean =
        span is ReaderCompoundInlineLatexSpan ||
            span is ReaderInlineLatexSpan ||
            span is ReaderMathSymbolSpan

    private fun diagramDestinationAt(x: Float, y: Float): String? {
        val layout = layout ?: return null
        val spanned = text as? Spanned ?: return null
        if (spanned.isEmpty()) return null
        val contentX = x - totalPaddingLeft
        if (contentX < 0f || contentX > (width - totalPaddingLeft - totalPaddingRight)) return null
        val contentY = (y + scrollY - totalPaddingTop).toInt().coerceAtLeast(0)
        val line = layout.getLineForVertical(contentY).coerceIn(0, layout.lineCount - 1)
        val lineStart = layout.getLineStart(line).coerceIn(0, spanned.length)
        val lineEnd = layout.getLineEnd(line).coerceIn(lineStart, spanned.length)
        val spans = spanned.getSpans(lineStart, lineEnd, AsyncDrawableSpan::class.java)
        for (span in spans) {
            val spanStart = spanned.getSpanStart(span)
            val spanEnd = spanned.getSpanEnd(span)
            if (spanStart < lineEnd && spanEnd > lineStart) {
                val destination = span.drawable.destination
                if (destination.startsWith("diagram://")) return destination
            }
        }
        return null
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // 速度采样必须在最外层做：可横滑的代码块和整屏代码文档的手势会被下面的分支
        // 直接消费掉，不会进入 onTouchEvent——之前只在 onTouchEvent 采样，这些区域松手时
        // 速度永远是 0，导致惯性滑动失效。
        trackFlingVelocity(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Code-block overflow gestures need the concrete span even when a
                // normal text selection handle is also near the touch point.
                val span = scrollableCodeBlockSpanAt(event.x, event.y)
                span?.prepareForTouch(paint, codeBlockViewportWidth())
                val contentX = event.x - totalPaddingLeft
                val contentY = event.y + scrollY - totalPaddingTop
                val copyDown = span?.isOnCopyButton(contentX, contentY) == true
                val touchedHandle = if (span != null &&
                    codeSelectionSpan != null &&
                    selectionActive &&
                    customSelectionSessionActive
                ) {
                    selectionHandleAtIncludingCode(event.x, event.y)
                } else {
                    null
                }
                if (span != null && (span.canScrollHorizontally() || copyDown || touchedHandle != null)) {
                    removeCallbacks(settleViewportAfterScrollRunnable)
                    if (copyDown) {
                        cancelSelectionLongPress()
                    }
                    pointerDown = true
                    touchDownX = event.x
                    touchDownY = event.y
                    lastTouchX = event.x
                    lastTouchY = event.y
                    lastCodeTouchX = event.x
                    lastCodeTouchY = event.y
                    activeCodeBlockSpan = span
                    codeScrolling = false
                    codeCopyDown = copyDown
                    gestureOnCodeBlock = true
                    interceptOverflowCodeGesture = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    if (touchedHandle != null) {
                        cancelSelectionLongPress()
                        beginSelectionHandleDrag(touchedHandle)
                    } else if (!copyDown) {
                        maybeScheduleSelectionLongPress()
                    }
                    return true
                }
                interceptOverflowCodeGesture = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (interceptOverflowCodeGesture) {
                    val span = activeCodeBlockSpan ?: return finishOverflowCodeGesture()
                    val totalDx = event.x - touchDownX
                    val totalDy = event.y - touchDownY
                    val adx = kotlin.math.abs(totalDx)
                    val ady = kotlin.math.abs(totalDy)
                    if (codeCopyDown && (adx > touchSlop || ady > touchSlop)) {
                        codeCopyDown = false
                    }
                    when {
                        shouldExtendExistingCodeSelection() -> {
                            extendCodeBlockSelectionTo(event.x, event.y)
                        }
                        codeScrolling || (adx > touchSlop && adx >= ady) -> {
                            cancelSelectionLongPress()
                            val delta = lastCodeTouchX - event.x
                            lastCodeTouchX = event.x
                            span.scrollBy(delta)
                            codeScrolling = true
                            invalidateMutableCodeBlockSpan(span)
                        }
                        ady > touchSlop && ady > adx && allowVerticalScroll -> {
                            cancelSelectionLongPress()
                            val deltaY = event.y - lastCodeTouchY
                            lastCodeTouchY = event.y
                            val layoutH = layout?.height ?: 0
                            val innerH =
                                (height - totalPaddingTop - totalPaddingBottom).coerceAtLeast(0)
                            val maxY = (layoutH - innerH).coerceAtLeast(0)
                            scrollTo(0, (scrollY - deltaY.toInt()).coerceIn(0, maxY))
                            markVerticalScrollDrag()
                        }
                    }
                    lastTouchX = event.x
                    lastTouchY = event.y
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (interceptOverflowCodeGesture) {
                    val span = activeCodeBlockSpan
                    val tapCopy = event.actionMasked == MotionEvent.ACTION_UP &&
                        !codeScrolling &&
                        codeCopyDown &&
                        span != null &&
                        kotlin.math.abs(event.x - touchDownX) <= touchSlop &&
                        kotlin.math.abs(event.y - touchDownY) <= touchSlop &&
                        span.isOnCopyButton(
                            event.x - totalPaddingLeft,
                            event.y + scrollY - totalPaddingTop,
                        )
                    if (tapCopy && span != null) {
                        copyCodeBlockToClipboard(span)
                    } else if (event.actionMasked == MotionEvent.ACTION_UP &&
                        !codeScrolling &&
                        !freezeSelectionExtendUntilUp &&
                        span != null
                    ) {
                        handleCodeBlockIdleTap(event.x, event.y)
                    }
                    if (activeSelectionHandle != null) {
                        if (event.actionMasked == MotionEvent.ACTION_UP) {
                            updateSelectionFromHandleDrag(event.x, event.y)
                        }
                        finishSelectionHandleDrag()
                    }
                    // 代码块内 / 整屏代码文档里的纵向拖动松手：与正文一样启动惯性滑动。
                    // 这里被提前 return 的代码手势不会走到 onTouchEvent 末尾的惯性与分支。
                    if (event.actionMasked == MotionEvent.ACTION_UP &&
                        !codeScrolling &&
                        allowVerticalScroll &&
                        (isVerticalScrollDrag || verticalDragStartedThisGesture)
                    ) {
                        maybeStartVerticalFling()
                    }
                    return finishOverflowCodeGesture()
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }

    private fun finishOverflowCodeGesture(): Boolean {
        interceptOverflowCodeGesture = false
        activeCodeBlockSpan = null
        codeScrolling = false
        codeCopyDown = false
        gestureOnCodeBlock = false
        pointerDown = false
        isVerticalScrollDrag = false
        stopCodeSelectionAutoScroll()
        clearLockedSelectionGesture()
        cancelLongPress()
        cancelSelectionLongPress()
        parent?.requestDisallowInterceptTouchEvent(false)
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(settleViewportAfterScrollRunnable)
                cancelSelectionLongPress()
                clearLockedSelectionGesture()
                pointerDown = true
                // 精确命中确认在正文选区和首尾句柄之外时立即结束旧会话。
                // 这样本次手势可以继续滚动、打开链接或长按新位置，且不会被 Editor
                // 先折叠 range、随后又由 restoreSavedSelectionRange 拉回孤儿高亮。
                val hasSelectionChrome = selectionActive ||
                    readerSelectionActionMode != null ||
                    hasSelectionRange()
                val touchedSelectionHandle = if (hasSelectionChrome && customSelectionSessionActive) {
                    selectionHandleAtIncludingCode(event.x, event.y)
                } else {
                    null
                }
                if (touchedSelectionHandle != null) {
                    beginSelectionHandleDrag(touchedSelectionHandle)
                } else if (hasSelectionChrome &&
                    codeSelectionSpan == null &&
                    !isTouchNearSelection(event.x, event.y)
                ) {
                    dismissSelection()
                }
                touchDownX = event.x
                touchDownY = event.y
                lastTouchX = event.x
                lastTouchY = event.y
                isVerticalScrollDrag = false
                windowExpandConsumedThisGesture = false
                gestureOnDiagram = isTouchOnDiagramSpan(event.x, event.y)
                handleCodeBlockTouch(event)
                pendingLinkTarget = if (!selectionActive) {
                    readerHitTargetAt(event.x, event.y).takeIf { it.kind == ReaderHitKind.LINK }
                } else {
                    null
                }
                if (pendingLinkTarget != null) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    // Keep short-tap link dispatch, but also allow the same pointer
                    // down to become a long-press text selection.
                    maybeScheduleSelectionLongPress()
                    return true
                }
                // 超宽代码块：按下即接管，避免 Editor / 正文滚动把横滑吃掉
                if (activeCodeBlockSpan?.canScrollHorizontally() == true || codeCopyDown) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                if (activeSelectionHandle != null) {
                    pendingOutsideTapDismiss = false
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                if (tableSelection != null && isTouchNearSelection(event.x, event.y)) {
                    pendingOutsideTapDismiss = false
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                if (selectionActive || readerSelectionActionMode != null || hasSelectionRange()) {
                    pendingOutsideTapDismiss = !isTouchNearSelection(event.x, event.y)
                } else {
                    pendingOutsideTapDismiss = false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                lastTouchX = event.x
                lastTouchY = event.y
                if (tableSelection != null) {
                    extendTableSelectionTo(event.x, event.y)
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                if (activeSelectionHandle != null) {
                    updateSelectionFromHandleDrag(event.x, event.y)
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                if (freezeSelectionExtendUntilUp) {
                    if (!isTapGesture(event.x, event.y)) {
                        if (codeSelectionSpan != null) {
                            extendCodeBlockSelectionTo(event.x, event.y)
                        } else {
                            extendSelectionFromAnchorToTouch(event.x, event.y)
                        }
                    }
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                if (!selectionActive && !isTapGesture(event.x, event.y)) {
                    cancelSelectionLongPress()
                }
                if (!selectionActive && selectionLongPressScheduled && isTapGesture(event.x, event.y)) {
                    return true
                }
                if (handleCodeBlockTouch(event)) {
                    lastCodeTouchY = event.y
                    if (!codeGestureCanceledTextView) {
                        codeGestureCanceledTextView = true
                        val cancel = MotionEvent.obtain(event).also {
                            it.action = MotionEvent.ACTION_CANCEL
                        }
                        try {
                            super.onTouchEvent(cancel)
                        } catch (_: NullPointerException) {
                        } catch (_: IndexOutOfBoundsException) {
                        } finally {
                            cancel.recycle()
                        }
                    }
                    return true
                }
                if (activeCodeBlockSpan != null && allowVerticalScroll) {
                    val dy = event.y - lastCodeTouchY
                    lastCodeTouchY = event.y
                    if (kotlin.math.abs(event.y - touchDownY) > touchSlop) {
                        val layoutH = layout?.height ?: 0
                        val innerH = (height - totalPaddingTop - totalPaddingBottom).coerceAtLeast(0)
                        val maxScroll = (layoutH - innerH).coerceAtLeast(0)
                        scrollTo(0, (scrollY - dy.toInt()).coerceIn(0, maxScroll))
                        tryMarkVerticalScrollDrag(event.x - touchDownX, event.y - touchDownY)
                    }
                    return true
                }
                if (selectionActive && isTouchNearSelection(event.x, event.y)) {
                    pendingOutsideTapDismiss = false
                }
                tryMarkVerticalScrollDrag(event.x - touchDownX, event.y - touchDownY)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                lastTouchX = event.x
                lastTouchY = event.y
                pointerDown = false
                // 代码块轻点/横滑会提前消费 UP，需显式清掉 View 自带的系统长按，
                // 否则它会在松手后选词并触发选区状态，导致刚出现的功能栏被收起。
                cancelLongPress()
                cancelSelectionLongPress()
                lastInteractiveScrollUptimeMs = SystemClock.uptimeMillis()
                // 松手后等惯性结束，再补一次视口锚点补偿（拖动中跳过的异步重排）。
                removeCallbacks(settleViewportAfterScrollRunnable)
                postDelayed(settleViewportAfterScrollRunnable, 180L)
                if (tableSelection != null) {
                    if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        dismissSelection()
                    } else {
                        restoreSelectionActionMode()
                        invalidate()
                    }
                    isVerticalScrollDrag = false
                    gestureOnDiagram = false
                    gestureOnCodeBlock = false
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                val codeConsumed = handleCodeBlockTouch(event)
                if (codeConsumed) {
                    pendingLinkTarget = null
                } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                    val link = pendingLinkTarget
                    pendingLinkTarget = null
                    if (link?.span is ClickableSpan && isTapGesture(event.x, event.y)) {
                        ReaderTextLinkTouch.dispatchClickableSpan(this, link.span as ClickableSpan)
                        (text as? Spannable)?.let { Selection.removeSelection(it) }
                        return true
                    }
                } else {
                    pendingLinkTarget = null
                }
                if (codeConsumed) {
                    isVerticalScrollDrag = false
                    gestureOnDiagram = false
                    gestureOnCodeBlock = false
                    codeGestureCanceledTextView = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    revertToLinkModeIfIdle()
                    return true
                }
                if (activeSelectionHandle != null) {
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        updateSelectionFromHandleDrag(event.x, event.y)
                    }
                    finishSelectionHandleDrag()
                    isVerticalScrollDrag = false
                    gestureOnDiagram = false
                    gestureOnCodeBlock = false
                    return true
                }
            }
        }
        // 自定义长按后的 UP 也不交 Editor，避免它再生成第二套词选区/句柄；
        // 普通点击和系统辅助功能路径仍使用 TextView 默认事件处理。
        val handled = if (
            freezeSelectionExtendUntilUp &&
            (event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL)
        ) {
            true
        } else {
            try {
                super.onTouchEvent(event)
            } catch (_: NullPointerException) {
                false
            } catch (_: IndexOutOfBoundsException) {
                false
            }
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            maybeScheduleSelectionLongPress()
        }
        if (event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            if (freezeSelectionExtendUntilUp) {
                reapplyLockedSelectionRange()
                restoreSelectionActionMode()
            }
            clearLockedSelectionGesture()
        }
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
            releaseFlingVelocityTracker()
        }
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            // dismiss 会清掉 pending 标记，先记下本次是否区外轻点。
            val outsideTap = pendingOutsideTapDismiss
            dismissSelectionOnOutsideTapIfNeeded()
            val wasVerticalDrag = isVerticalScrollDrag || verticalDragStartedThisGesture
            if (wasVerticalDrag && !selectionActive && tableSelection == null) {
                maybeStartVerticalFling()
            }
            verticalDragStartedThisGesture = false
            releaseFlingVelocityTracker()
            isVerticalScrollDrag = false
            gestureOnDiagram = false
            gestureOnCodeBlock = false
            if (!selectionActive) {
                allowReaderScrollSideEffects = false
            }
            if (selectionActive && !hasSelectionRange()) {
                // 区外手势期间系统已清掉 range/句柄时，勿再 restore，否则只剩选区阴影。
                // 选区内/拖句柄时仍恢复，避免 Editor 瞬时丢 range 导致选区闪断。
                if (outsideTap) {
                    dismissSelection()
                } else {
                    restoreSavedSelectionRange()
                }
            }
            if (selectionActive) {
                ensureSelectionInteractionMode()
                parent?.requestDisallowInterceptTouchEvent(true)
            } else {
                parent?.requestDisallowInterceptTouchEvent(false)
                revertToLinkModeIfIdle()
            }
        }
        return handled
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        if (suppressingSelectionCallback) {
            super.onSelectionChanged(selStart, selEnd)
            return
        }
        if (freezeSelectionExtendUntilUp &&
            lockedSelectionStart >= 0 &&
            lockedSelectionEnd > lockedSelectionStart &&
            selStart >= 0 &&
            selEnd >= 0 &&
            selStart != selEnd
        ) {
            val lo = minOf(selStart, selEnd)
            val hi = maxOf(selStart, selEnd)
            if (lo != lockedSelectionStart || hi != lockedSelectionEnd) {
                val spannable = text as? Spannable
                if (spannable != null) {
                    suppressingSelectionCallback = true
                    try {
                        Selection.setSelection(
                            spannable,
                            lockedSelectionStart,
                            lockedSelectionEnd,
                        )
                    } finally {
                        suppressingSelectionCallback = false
                    }
                }
                return
            }
        }
        super.onSelectionChanged(selStart, selEnd)
        if (selStart >= 0 && selEnd >= 0 && selStart != selEnd) {
            val newStart = minOf(selStart, selEnd)
            val newEnd = maxOf(selStart, selEnd)
            // 拖动句柄改变选区后，允许重新按真实划线状态显示「取消划线」
            if (suppressCancelTitleAfterLocalRemove &&
                (newStart != savedSelStart || newEnd != savedSelEnd)
            ) {
                suppressCancelTitleAfterLocalRemove = false
            }
            savedSelStart = newStart
            savedSelEnd = newEnd
            ensureSelectionInteractionMode()
            if (!selectionActive) {
                setSelectionActive(true)
                suppressScrollRefCount++
                selectionIncrementedSuppress = true
                parent?.requestDisallowInterceptTouchEvent(true)
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
            invalidateSelectionActionModeContentRect()
        } else if (selStart >= 0 &&
            selStart == selEnd &&
            selectionActive &&
            !freezeSelectionExtendUntilUp &&
            !clearingSelectionUi &&
            !recreatingSelectionActionMode &&
            !highlightStylePickerShowing
        ) {
            // Editor 可能在 DOWN/句柄交叉时短暂折叠 range；下一帧仍折叠才结束会话。
            post {
                val spannable = text as? Spannable
                val currentStart = spannable?.let { Selection.getSelectionStart(it) } ?: -1
                val currentEnd = spannable?.let { Selection.getSelectionEnd(it) } ?: -1
                if (selectionActive &&
                    currentStart >= 0 &&
                    currentStart == currentEnd &&
                    !freezeSelectionExtendUntilUp &&
                    !clearingSelectionUi &&
                    !recreatingSelectionActionMode &&
                    !highlightStylePickerShowing
                ) {
                    dismissSelection()
                }
            }
        }
    }

    companion object {
        internal const val MENU_ID_COPY = 0x4D520001
        internal const val MENU_ID_HIGHLIGHT = 0x4D520002
        /** 与 [MENU_ID_HIGHLIGHT] 分离，避免 MIUI 浮动条按 id 缓存「划线」文案。 */
        internal const val MENU_ID_CANCEL_HIGHLIGHT = 0x4D520003
        /** 按住且几乎未移动达到此时长才进入划词，避免翻页滑动误选。 */
        internal const val SELECTION_LONG_PRESS_TIMEOUT_MS = 600L
    }
}

internal data class CodeBlockSelectionSnapshot(
    val rawCode: String,
    val start: Int,
    val end: Int,
    val selectedText: String,
)

/** @see ReaderMarkwonFactory */
internal fun createMarkwon(context: Context): Markwon = ReaderMarkwonFactory.create(context)

/** PDF 阅读：与默认配置相同，渲染后由 [PdfImageLayoutHelper] 将页图拉满内容区宽度。 */
internal fun createPdfMarkwon(context: Context): Markwon = ReaderMarkwonFactory.create(context)

/**
 * 在渲染后的文本上为划线上色。优先使用页/窗内相对 [HighlightEntity.startPosition]/[endPosition]；
 * 源码与 Spanned 长度不一致时，只在估算位置附近匹配，避免同文的另一处被标上。
 */
internal fun applyHighlightsToRenderedText(
    textView: TextView,
    highlights: List<space.liushenme.markdownreader.data.local.entity.HighlightEntity>,
    highlightColorArgb: Int,
    sourceContentLength: Int = -1,
    sourceText: String? = null,
) {
    val text = ensureReaderSpannable(textView) ?: return
    val full = text.toString()
    val codeSpans = text.getSpans(0, text.length, ReaderScrollableCodeBlockSpan::class.java)
    codeSpans.forEach { it.clearHighlightRanges() }
    if (highlights.isEmpty()) {
        textView.invalidate()
        return
    }
    highlights.forEach { highlight ->
        val spanColor = if (android.graphics.Color.alpha(highlight.color) < 16) {
            highlightColorArgb
        } else {
            highlight.color
        }
        val style = space.liushenme.markdownreader.model.HighlightStyle.fromStorageKey(highlight.style)
        val snippet = highlight.highlightedText
        val sourceCodeSpan = codeSpanForSourceHighlight(
            codeSpans = codeSpans,
            sourceText = sourceText,
            sourceOffset = highlight.startPosition,
            snippet = snippet,
            displayedLength = full.length,
            displayedText = text,
        )
        val headingRange = displayedRangeForSourceHeading(
            displayed = text,
            source = sourceText.orEmpty(),
            sourceStart = highlight.startPosition,
            snippet = snippet,
        )
        // 源码区间在标题行上时，找不到对应标题 span 就先不画，避免落到正文同句。
        val range = when {
            // 代码块在外层 TextView 中只是一个占位符。源码坐标已明确落在围栏块时，
            // 只在该 ReaderScrollableCodeBlockSpan 内恢复，避免画到正文里的同文。
            sourceCodeSpan != null -> null
            headingRange != null -> headingRange
            sourceOffsetLockedToHeading(sourceText.orEmpty(), highlight.startPosition, snippet) -> null
            else -> resolveHighlightDisplayedRange(
                displayed = full,
                highlight = highlight,
                sourceContentLength = sourceContentLength,
                sourceText = sourceText,
            )
        }
        val overlappingCode = when {
            sourceCodeSpan != null -> listOf(sourceCodeSpan)
            range != null -> codeSpans.filter { codeSpan ->
                val spanStart = text.getSpanStart(codeSpan)
                val spanEnd = text.getSpanEnd(codeSpan)
                spanStart >= 0 && range.first < spanEnd && range.last + 1 > spanStart
            }
            // 代码块在正文里只是一个占位符，片段不在展示字符串中。只标估算位置落在的那一块。
            snippet.isNotEmpty() && full.isNotEmpty() -> {
                val length = sourceContentLength.coerceAtLeast(1)
                val estimate = ((highlight.startPosition.toLong() * full.length) / length)
                    .toInt()
                    .coerceIn(0, full.length - 1)
                codeSpans.mapNotNull { codeSpan ->
                    val spanStart = text.getSpanStart(codeSpan)
                    val spanEnd = text.getSpanEnd(codeSpan)
                    if (spanStart < 0 || spanEnd <= spanStart) return@mapNotNull null
                    if (codeSpan.rangeOfSnippet(snippet) == null) return@mapNotNull null
                    val dist = if (estimate in spanStart until spanEnd) {
                        0
                    } else {
                        minOf(
                            kotlin.math.abs(estimate - spanStart),
                            kotlin.math.abs(estimate - (spanEnd - 1)),
                        )
                    }
                    // 占位符前后常有换行，允许几个字符的偏差，但不串到另一块代码。
                    if (dist > 8) return@mapNotNull null
                    dist to codeSpan
                }.minByOrNull { it.first }?.let { listOf(it.second) }.orEmpty()
            }
            else -> emptyList()
        }
        var paintedCode = false
        if (snippet.isNotEmpty()) {
            for (codeSpan in overlappingCode) {
                val codeRange = codeSpan.rangeOfSnippet(snippet) ?: continue
                codeSpan.addHighlightRange(
                    CodeBlockHighlightRange(
                        start = codeRange.first,
                        end = codeRange.last + 1,
                        color = spanColor,
                        underline = style != space.liushenme.markdownreader.model.HighlightStyle.Background,
                        wavy = style == space.liushenme.markdownreader.model.HighlightStyle.Wavy,
                        highlightId = highlight.id,
                    ),
                )
                paintedCode = true
            }
        }
        if (range == null) return@forEach
        val coveredByCode = paintedCode && overlappingCode.any { codeSpan ->
            val spanStart = text.getSpanStart(codeSpan)
            val spanEnd = text.getSpanEnd(codeSpan)
            range.first >= spanStart && range.last + 1 <= spanEnd
        }
        if (coveredByCode) return@forEach
        val spanStart = range.first
        val spanEnd = range.last + 1
        val span: Any = when (style) {
            space.liushenme.markdownreader.model.HighlightStyle.Background ->
                HighlightBackgroundSpan(spanColor, highlight.id)
            space.liushenme.markdownreader.model.HighlightStyle.Underline ->
                HighlightUnderlineSpan(spanColor, wavy = false, highlightId = highlight.id)
            space.liushenme.markdownreader.model.HighlightStyle.Wavy ->
                HighlightUnderlineSpan(spanColor, wavy = true, highlightId = highlight.id)
        }
        text.setSpan(
            span,
            spanStart,
            spanEnd,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }
    textView.invalidate()
}

