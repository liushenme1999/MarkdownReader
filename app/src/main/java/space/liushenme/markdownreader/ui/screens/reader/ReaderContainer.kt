package space.liushenme.markdownreader.ui.screens.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import space.liushenme.markdownreader.ui.components.LiquidGlassSnackbarHost
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import space.liushenme.markdownreader.ui.components.ShelfStyleStatusBarBackdrop
import space.liushenme.markdownreader.ui.theme.ReadingTheme
import kotlinx.coroutines.flow.first

/**
 * Stable reader page shell. Document rendering is supplied as a slot so
 * background, insets, scaffold and floating controls cannot alter its state.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun ReaderContainer(
    isPdf: Boolean,
    immersive: Boolean,
    textSelectionActive: Boolean,
    hideSystemBars: Boolean,
    theme: ReadingTheme,
    paperColor: Color,
    chromeColor: Color,
    codeBackgroundColor: Color? = null,
    chromeTheme: ReadingTheme = theme,
    snackbarHostState: SnackbarHostState,
    title: String,
    chapterTitle: String?,
    chromeVisible: Boolean,
    wideNavigation: Boolean = false,
    tocEntries: List<MarkdownTocEntry> = emptyList(),
    currentTocEntry: MarkdownTocEntry? = null,
    tocTitle: String = "目录",
    tocEmptyMessage: String = "暂无目录",
    onTocEntryClick: (MarkdownTocEntry) -> Unit = {},
    isTocEntryFoldable: ((MarkdownTocEntry) -> Boolean)? = null,
    isTocEntryFolded: ((MarkdownTocEntry) -> Boolean)? = null,
    onToggleTocFold: ((MarkdownTocEntry) -> Unit)? = null,
    onNavigateBack: () -> Unit,
    onToc: () -> Unit,
    onBookmarks: () -> Unit,
    onReadingSettings: () -> Unit,
    /** 阅读页任意位置按下时回调（用于打断惯性滑动，含顶栏/章节条等 Compose 区域）。 */
    onUserTouchDown: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val pageSurfaceColor = codeBackgroundColor ?: if (isPdf) paperColor else Color.Transparent
    val showsPaperBackground = !isPdf && codeBackgroundColor == null
    val touchDownModifier = if (onUserTouchDown == null) {
        Modifier
    } else {
        Modifier.pointerInput(onUserTouchDown) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                onUserTouchDown()
            }
        }
    }
    Box(Modifier.fillMaxSize().then(touchDownModifier)) {
        if (showsPaperBackground) {
            ReaderPaperBackground(
                theme = theme,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Scaffold(
            containerColor = pageSurfaceColor,
            snackbarHost = { LiquidGlassSnackbarHost(snackbarHostState) },
            contentWindowInsets = if (immersive) {
                WindowInsets(0, 0, 0, 0)
            } else {
                ScaffoldDefaults.contentWindowInsets
            },
            topBar = {
                if (!immersive && !textSelectionActive) {
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(
                            Modifier
                                .fillMaxWidth()
                                .windowInsetsTopHeight(WindowInsets.statusBars),
                        )
                        ReaderTopAppBar(
                            title = title,
                            chapterTitle = chapterTitle,
                            onNavigateBack = onNavigateBack,
                            theme = chromeTheme,
                        )
                    }
                }
            },
        ) { paddingValues ->
            val readerContentPadding = if (immersive) PaddingValues(0.dp) else paddingValues
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageSurfaceColor),
            ) {
                if (immersive && !isPdf && (codeBackgroundColor != null || !hideSystemBars)) {
                    ShelfStyleStatusBarBackdrop(
                        backgroundColor = chromeColor,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(100f),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(readerContentPadding)
                        .then(
                            when {
                                immersive && codeBackgroundColor != null ->
                                    Modifier
                                        // 菜单显隐会同步切换系统栏可见性。代码页正文必须使用
                                        // 忽略可见性的固定安全区，否则每次唤出/关闭菜单都会
                                        // 改变正文测量尺寸，造成整页上下抖动。系统栏区域仍由
                                        // 代码主题背景铺满，不会露出阅读纸面底色。
                                        .padding(
                                            top = stableStatusBarTopInset(),
                                            bottom = stableNavigationBarBottomInset(),
                                        )
                                immersive && !hideSystemBars -> {
                                    if (isPdf || codeBackgroundColor != null) {
                                        Modifier.statusBarsPadding().navigationBarsPadding()
                                    } else {
                                        Modifier.navigationBarsPadding()
                                    }
                                }
                                else -> Modifier
                            },
                        ),
                ) {
                    if (wideNavigation) {
                        WideReaderTocRail(
                            entries = tocEntries,
                            currentEntry = currentTocEntry,
                            title = tocTitle,
                            emptyMessage = tocEmptyMessage,
                            onEntryClick = onTocEntryClick,
                            modifier = Modifier.width(280.dp),
                        )
                        HorizontalDivider(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(1.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        content = content,
                    )
                }
                ReaderChrome(
                    visible = chromeVisible,
                    title = title,
                    chapterTitle = chapterTitle,
                    theme = chromeTheme,
                    backgroundColor = chromeColor,
                    onNavigateBack = onNavigateBack,
                    onToc = onToc,
                    onBookmarks = onBookmarks,
                    onReadingSettings = onReadingSettings,
                    // Above the legacy top-only status backdrop (zIndex 100). Without this the
                    // backdrop draws after ReaderChrome and keeps painting chromeColor over the
                    // page-coloured status strip while the immersive toolbar is visible.
                    modifier = Modifier.fillMaxSize().zIndex(101f),
                )
            }
        }
    }
}

@Composable
private fun WideReaderTocRail(
    entries: List<MarkdownTocEntry>,
    currentEntry: MarkdownTocEntry?,
    title: String,
    emptyMessage: String,
    onEntryClick: (MarkdownTocEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(entries, currentEntry?.sourceOffset) {
        val currentIndex = currentEntry?.let { selected ->
            entries.indexOfFirst { it.sourceOffset == selected.sourceOffset }
        } ?: -1
        if (currentIndex < 0) return@LaunchedEffect

        // The effect can run before LazyColumn's first measure. Wait for the
        // item provider to be ready, otherwise a missed scroll would never be
        // retried until the next chapter change.
        snapshotFlow { listState.layoutInfo.totalItemsCount }
            .first { it >= entries.size }

        // Avoid moving the outline when the current heading is already visible.
        val isVisible = listState.layoutInfo.visibleItemsInfo.any {
            it.index == currentIndex
        }
        if (!isVisible) {
            listState.animateScrollToItem(currentIndex)
        }
    }

    Column(modifier = modifier.fillMaxHeight()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
        HorizontalDivider()
        if (entries.isEmpty()) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
                state = listState,
            ) {
                items(entries, key = { "wide_toc_${it.sourceOffset}_${it.level}" }) { entry ->
                    val selected = currentEntry?.sourceOffset == entry.sourceOffset
                    Text(
                        text = entry.rawTitle.ifBlank { entry.title },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEntryClick(entry) }
                            .padding(
                                start = (16 + entry.level.coerceIn(0, 4) * 14).dp,
                                end = 16.dp,
                                top = 10.dp,
                                bottom = 10.dp,
                            ),
                    )
                }
            }
        }
    }
}
