package space.liushenme.markdownreader.ui.screens.reader

import android.app.Activity
import android.content.Context
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.text.method.LinkMovementMethod
import android.view.View
import android.widget.TextView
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Toc
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import space.liushenme.markdownreader.R
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import androidx.core.text.PrecomputedTextCompat
import androidx.core.view.WindowCompat
import androidx.core.widget.TextViewCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import space.liushenme.markdownreader.data.local.entity.HighlightEntity
import space.liushenme.markdownreader.importing.ImportedBookFormat
import space.liushenme.markdownreader.markdown.CodeDefinition
import space.liushenme.markdownreader.markdown.CodeHighlightTheme
import space.liushenme.markdownreader.markdown.CodeOutline
import space.liushenme.markdownreader.model.ReaderPageTurnMode
import space.liushenme.markdownreader.ui.components.MarkdownInlineHtmlText
import space.liushenme.markdownreader.ui.components.LiquidGlassSurface
import space.liushenme.markdownreader.ui.components.LiquidGlassToolbarIconButton
import space.liushenme.markdownreader.ui.theme.glass.LiquidGlassTokens
import space.liushenme.markdownreader.ui.components.iconTintForDeleteStrip
import space.liushenme.markdownreader.ui.theme.MarkdownReaderTheme
import space.liushenme.markdownreader.ui.theme.ReadingTheme
import io.noties.markwon.Markwon
import io.noties.markwon.core.CorePlugin
import io.noties.markwon.core.spans.HeadingSpan
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.latex.JLatexMathPlugin
import io.noties.markwon.html.HtmlPlugin
import io.noties.markwon.image.ImagesPlugin
import io.noties.markwon.image.file.FileSchemeHandler
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin
import io.noties.markwon.linkify.LinkifyPlugin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating reader controls. Keeping this layer outside ReaderScreen prevents
 * chrome animation and layout details from mixing with document restoration.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ReaderChrome(
    visible: Boolean,
    title: String,
    chapterTitle: String?,
    theme: ReadingTheme,
    backgroundColor: Color,
    onNavigateBack: () -> Unit,
    onToc: () -> Unit,
    onBookmarks: () -> Unit,
    onReadingSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .zIndex(2f),
            enter = slideInVertically(
                initialOffsetY = { -it },
                animationSpec = tween(300),
            ) + fadeIn(animationSpec = tween(300)),
            exit = slideOutVertically(
                targetOffsetY = { -it },
                animationSpec = tween(300),
            ) + fadeOut(animationSpec = tween(300)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                // 状态栏区域必须与下方阅读纸面完全一致：
                // - 有背景图：复用全屏 ReaderPaperBackground 的同一张顶部裁剪；
                // - 纯色：直接用阅读主题底色（不是 chromeColor，后者是深 4% 的栏色）。
                // 之前铺 backgroundColor 会在竖屏唤出工具栏时出现一条略深的色带。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(stableStatusBarTopInset())
                        // 直接铺在外层 Box 上；matchParentSize 子 Box 曾导致该区域没有绘制底色，
                        // 露出 Activity 根的 #F2F2F4 灰底。
                        .background(theme.backgroundColor),
                ) {
                    if (theme.backgroundImageAsset != null) {
                        ReaderPaperBackgroundTopStrip(
                            theme = theme,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LiquidGlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 860.dp),
                        shape = RoundedCornerShape(28.dp),
                        tint = backgroundColor,
                        dark = backgroundColor.luminance() < 0.45f,
                        strong = true,
                        shadowElevation = 16.dp,
                    ) {
                        ReaderTopAppBar(
                            title = title,
                            chapterTitle = chapterTitle,
                            onNavigateBack = onNavigateBack,
                            theme = theme,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .zIndex(2f),
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(300),
            ) + fadeIn(animationSpec = tween(300)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(300),
            ) + fadeOut(animationSpec = tween(300)),
        ) {
            ReaderImmersiveBottomBar(
                modifier = Modifier.fillMaxWidth(),
                theme = theme,
                chromeBackground = backgroundColor,
                onToc = onToc,
                onBookmarks = onBookmarks,
                onReadingSettings = onReadingSettings,
            )
        }
    }
}

@Composable
internal fun ReaderImmersiveChapterTitleBar(
    tocEntries: List<MarkdownTocEntry>,
    readingProgress: Float,
    viewportTopChar: Int,
    viewportBottomChar: Int,
    visibleChapterOffset: Int?,
    fallbackTitle: String,
    theme: ReadingTheme,
    modifier: Modifier = Modifier,
    reserveStatusBarInset: Boolean = true,
) {
    val chapterEntry = remember(tocEntries, viewportTopChar, viewportBottomChar, visibleChapterOffset) {
        chapterEntryForTitleBar(tocEntries, viewportTopChar, viewportBottomChar, visibleChapterOffset)
    }
    ReaderImmersiveChapterTitleBar(
        title = chapterEntry?.rawTitle ?: chapterEntry?.title ?: fallbackTitle,
        theme = theme,
        progressPercent = (readingProgress * 100).toInt(),
        modifier = modifier,
        reserveStatusBarInset = reserveStatusBarInset,
    )
}

@Composable
internal fun rememberChapterTitleForProgress(
    tocEntries: List<MarkdownTocEntry>,
    viewportTopChar: Int,
    viewportBottomChar: Int,
    visibleChapterOffset: Int?,
): String? {
    val chapterEntry = remember(tocEntries, viewportTopChar, viewportBottomChar, visibleChapterOffset) {
        chapterEntryForTitleBar(tocEntries, viewportTopChar, viewportBottomChar, visibleChapterOffset)
    }
    return chapterEntry?.rawTitle ?: chapterEntry?.title
}

internal fun chapterEntryForTitleBar(
    tocEntries: List<MarkdownTocEntry>,
    topChar: Int,
    bottomChar: Int,
    visibleChapterOffset: Int?,
): MarkdownTocEntry? {
    val pinned = visibleChapterOffset?.let { offset ->
        tocEntries.firstOrNull { it.sourceOffset == offset }
            ?: tocEntries.lastOrNull { it.sourceOffset <= offset }
    }
    return pinned ?: currentChapterEntryForViewport(tocEntries, topChar, bottomChar)
}

/**
 * VS Code-style sticky scroll for full-screen code documents.
 *
 * Every row is an original declaration line without its source line number. The extra start
 * inset keeps text clear of the large curved corners used by some Xiaomi devices.
 */
@Composable
internal fun ReaderCodeBreadcrumbBar(
    outline: CodeOutline?,
    lineState: IntState,
    codeHighlightTheme: CodeHighlightTheme,
    modifier: Modifier = Modifier,
) {
    val line = lineState.intValue
    val definitions = remember(outline, line) {
        outline?.pathAtLine(line).orEmpty()
    }
    if (definitions.isEmpty()) return

    val palette = codeHighlightTheme.palette
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(palette.headerBackground))
            .windowInsetsPadding(
                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
            ),
    ) {
        definitions.takeLast(MAX_STICKY_CODE_DEFINITIONS).forEach { definition ->
            Text(
                text = definition.text,
                color = Color(palette.foreground),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 44.dp + (definition.depth * 12).dp,
                        end = 24.dp,
                        top = 5.dp,
                        bottom = 4.dp,
                    ),
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = Color(palette.divider),
        )
    }
}

private const val MAX_STICKY_CODE_DEFINITIONS = 3

@Composable
internal fun ReaderImmersiveChapterTitleBar(
    title: String,
    theme: ReadingTheme,
    progressPercent: Int,
    modifier: Modifier = Modifier,
    reserveStatusBarInset: Boolean = true,
) {
    val percent = progressPercent.coerceIn(0, 100)
    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        if (reserveStatusBarInset) {
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
            )
        }
        val sidePadding = if (reserveStatusBarInset) 16.dp else 28.dp
        val topPadding = if (reserveStatusBarInset) 2.dp else 8.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = sidePadding, end = sidePadding, top = topPadding, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MarkdownInlineHtmlText(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = theme.textColor.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium,
                color = theme.textColor.copy(alpha = 0.7f),
                maxLines = 1,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ReaderImmersiveBottomBar(
    modifier: Modifier = Modifier,
    theme: ReadingTheme,
    chromeBackground: Color,
    onToc: () -> Unit,
    onBookmarks: () -> Unit,
    onReadingSettings: () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = stableNavigationBarBottomInset() + 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxWidth(0.58f)
                .widthIn(min = 240.dp, max = 320.dp),
            shape = LiquidGlassTokens.CapsuleShape,
            tint = chromeBackground,
            dark = chromeBackground.luminance() < 0.45f,
            strong = true,
            shadowElevation = 16.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidGlassToolbarIconButton(
                    imageVector = Icons.AutoMirrored.Filled.Toc,
                    contentDescription = stringResource(R.string.reader_chrome_toc_cd),
                    onClick = onToc,
                    tint = theme.textColor,
                )
                LiquidGlassToolbarIconButton(
                    imageVector = Icons.Default.Bookmark,
                    contentDescription = stringResource(R.string.reader_chrome_bookmark_cd),
                    onClick = onBookmarks,
                    tint = theme.textColor,
                )
                LiquidGlassToolbarIconButton(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.reader_chrome_settings_cd),
                    onClick = onReadingSettings,
                    tint = theme.textColor,
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun stableStatusBarTopInset(): Dp {
    val density = LocalDensity.current
    val context = LocalContext.current
    val composeInset = WindowInsets.statusBarsIgnoringVisibility
        .asPaddingValues()
        .calculateTopPadding()
    val cutoutInset = WindowInsets.displayCutout
        .asPaddingValues()
        .calculateTopPadding()
    val resourceInset = remember(context, density) {
        val resourceId = context.resources.getIdentifier(
            "status_bar_height",
            "dimen",
            "android",
        )
        if (resourceId == 0) {
            0.dp
        } else {
            with(density) { context.resources.getDimensionPixelSize(resourceId).toDp() }
        }
    }
    return maxOf(composeInset, cutoutInset, resourceInset)
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun stableNavigationBarBottomInset(): Dp {
    val density = LocalDensity.current
    val context = LocalContext.current
    val composeInset = WindowInsets.navigationBarsIgnoringVisibility
        .asPaddingValues()
        .calculateBottomPadding()
    val resourceInset = remember(context, density) {
        val resourceId = context.resources.getIdentifier(
            "navigation_bar_height",
            "dimen",
            "android",
        )
        if (resourceId == 0) {
            0.dp
        } else {
            with(density) { context.resources.getDimensionPixelSize(resourceId).toDp() }
        }
    }
    return maxOf(composeInset, resourceInset)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderTopAppBar(
    title: String,
    chapterTitle: String?,
    onNavigateBack: () -> Unit,
    theme: ReadingTheme,
    modifier: Modifier = Modifier
) {
    TopAppBar(
        modifier = modifier,
        // Scaffold topBar 或外层 statusBarsPadding 已处理顶 inset，避免与 TopAppBar 默认 insets 叠加
        windowInsets = WindowInsets(),
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = theme.textColor,
            navigationIconContentColor = theme.textColor,
            actionIconContentColor = theme.textColor
        ),
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = theme.textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (chapterTitle != null) {
                    MarkdownInlineHtmlText(
                        text = chapterTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = {
            LiquidGlassToolbarIconButton(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back_cd),
                onClick = onNavigateBack,
                tint = theme.textColor,
            )
        }
    )
}

internal suspend fun SnackbarHostState.showBriefSnackbar(message: String, visibleMs: Long = 1400L) {
    coroutineScope {
        val snackJob = launch {
            showSnackbar(message = message, duration = SnackbarDuration.Indefinite)
        }
        delay(visibleMs)
        currentSnackbarData?.dismiss()
        snackJob.join()
    }
}
