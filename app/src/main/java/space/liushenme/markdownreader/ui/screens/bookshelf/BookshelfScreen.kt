package space.liushenme.markdownreader.ui.screens.bookshelf

import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import space.liushenme.markdownreader.ui.components.LiquidGlassSnackbarHost
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule
import space.liushenme.markdownreader.ui.components.MainGlassBottomBarHeight
import space.liushenme.markdownreader.ui.components.MainGlassBottomBarVerticalPadding
import space.liushenme.markdownreader.ui.components.ProfileStyleTopAppBar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import space.liushenme.markdownreader.R
import space.liushenme.markdownreader.data.local.entity.ShelfGroups
import space.liushenme.markdownreader.data.local.entity.isAllGroup
import space.liushenme.markdownreader.data.local.entity.isFavoritesGroup
import space.liushenme.markdownreader.data.local.entity.isSystemGroup
import space.liushenme.markdownreader.importing.BookImportSupport
import space.liushenme.markdownreader.model.BookshelfLayoutMode
import space.liushenme.markdownreader.navigation.AppRoutes
import space.liushenme.markdownreader.ui.components.LiquidGlassIconButton
import space.liushenme.markdownreader.ui.components.LiquidGlassSurface
import space.liushenme.markdownreader.ui.components.ShelfStyleTopBarBackground
import space.liushenme.markdownreader.ui.components.shelfStylePageBackground
import space.liushenme.markdownreader.data.local.entity.BookEntity
import space.liushenme.markdownreader.data.local.entity.GitProjectEntity
import space.liushenme.markdownreader.git.GitHubRepoUrlParser
import space.liushenme.markdownreader.ui.layout.isLandscapeWindow

/** 书架混合卡片：书籍与 Git 项目按同一套活动时间规则交错排序。 */
private sealed class ShelfCardItem {
    abstract val isPinned: Boolean
    abstract val pinOrder: Long
    abstract val activityAtMillis: Long
    abstract val sortKey: String

    data class Book(val entity: BookEntity) : ShelfCardItem() {
        override val isPinned: Boolean get() = entity.isPinned
        override val pinOrder: Long get() = entity.pinOrder
        override val activityAtMillis: Long
            get() = (entity.lastReadTime ?: entity.addTime).time
        override val sortKey: String get() = "book_${entity.id}"
    }

    data class Project(val entity: GitProjectEntity) : ShelfCardItem() {
        override val isPinned: Boolean get() = entity.isPinned
        override val pinOrder: Long get() = entity.pinOrder
        override val activityAtMillis: Long
            get() = (entity.lastOpenedAt ?: entity.addTime).time
        override val sortKey: String get() = "git_${entity.id}"
    }
}

private fun mergeShelfItems(
    books: List<BookEntity>,
    projects: List<GitProjectEntity>,
): List<ShelfCardItem> {
    return (books.map { ShelfCardItem.Book(it) } + projects.map { ShelfCardItem.Project(it) })
        .sortedWith(
            compareByDescending<ShelfCardItem> { it.isPinned }
                .thenByDescending { it.pinOrder }
                .thenByDescending { it.activityAtMillis }
                .thenByDescending { it.sortKey },
        )
}

/** 分组筛选结果，供外层多选状态与转场页面复用，避免两处筛选规则不一致。 */
private fun booksForShelfGroup(books: List<BookEntity>, groupKey: String?): List<BookEntity> =
    when (groupKey) {
        null -> books
        ShelfGroups.FAVORITES_SENTINEL -> books.filter { it.isFavorite }
        else -> books.filter { it.shelfGroup == groupKey }
    }

private fun projectsForShelfGroup(
    projects: List<GitProjectEntity>,
    groupKey: String?,
): List<GitProjectEntity> = when (groupKey) {
    null -> projects
    ShelfGroups.FAVORITES_SENTINEL -> projects.filter { it.isFavorite }
    else -> projects.filter { it.shelfGroup == groupKey }
}

private fun shelfItemsForGroup(
    books: List<BookEntity>,
    projects: List<GitProjectEntity>,
    groupKey: String?,
): List<ShelfCardItem> = mergeShelfItems(
    booksForShelfGroup(books, groupKey),
    projectsForShelfGroup(projects, groupKey),
)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun BookshelfScreen(
    navController: NavController,
    onSelectionModeChange: (Boolean) -> Unit = {},
    pendingExternalUri: Uri? = null,
    onPendingExternalUriConsumed: () -> Unit = {},
    selectedGroup: String? = null,
    onSelectedGroupChange: (String?) -> Unit = {},
    profilePagerState: androidx.compose.foundation.pager.PagerState,
    viewModel: BookshelfViewModel = hiltViewModel(),
) {
    val windowSize = LocalWindowInfo.current.containerSize
    val portraitWindow = !isLandscapeWindow(windowSize.width, windowSize.height)
    val books by viewModel.books.collectAsState()
    val gitProjects by viewModel.gitProjects.collectAsState()
    val shelfGroups by viewModel.shelfGroups.collectAsState()
    val layoutMode by viewModel.layoutMode.collectAsState()
    val gridColumns by viewModel.gridColumns.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullingProjectIds by viewModel.pullingProjectIds.collectAsState()
    val gitImporting by viewModel.gitImporting.collectAsState()
    val gitImportProgress by viewModel.gitImportProgress.collectAsState()
    val localImportJobs by viewModel.localImportJobs.collectAsState()
    val context = LocalContext.current
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var selectedProjectIds by remember { mutableStateOf(setOf<Long>()) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var groupInput by remember { mutableStateOf("") }
    var showImportMethodDialog by remember { mutableStateOf(false) }
    var showUrlImportDialog by remember { mutableStateOf(false) }
    var showGitHubImportDialog by remember { mutableStateOf(false) }
    var urlImportText by remember { mutableStateOf("") }
    var gitHubUrlText by remember { mutableStateOf("") }
    var gitHubBranchText by remember { mutableStateOf("") }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coverImageCache = remember { LruCache<String, ImageBitmap>(20) }
    val allGroupLabel = stringResource(R.string.bookshelf_group_all)
    val favoritesGroupLabel = stringResource(R.string.bookshelf_group_favorites)

    val visibleTabs = remember(shelfGroups, allGroupLabel, favoritesGroupLabel) {
        shelfGroups.filter { it.isVisible }.map { group ->
            when {
                group.isAllGroup ->
                    ShelfGroupTab(id = group.id, filterKey = null, label = allGroupLabel)
                group.isFavoritesGroup ->
                    ShelfGroupTab(
                        id = group.id,
                        filterKey = ShelfGroups.FAVORITES_SENTINEL,
                        label = favoritesGroupLabel,
                    )
                else ->
                    ShelfGroupTab(id = group.id, filterKey = group.name, label = group.name)
            }
        }
    }
    val dialogGroupNames = remember(shelfGroups) {
        shelfGroups.filter { !it.isSystemGroup }.map { it.name }
    }

    // 分组页用 HorizontalPager 实现真正的跟手拖动：相邻分组实时进入视口。
    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { visibleTabs.size.coerceAtLeast(1) },
    )
    var pagerReady by remember { mutableStateOf(false) }

    // 同向嵌套的 pager 会把内层 Scrollable 的剩余 delta 一路透传给外层 pager。
    // 这里把横向余量全部消费掉：分组滑动绝不带动「我的」页面；到了最右分组后
    // 由下面的手动拖拽直接驱动外层 profilePagerState，保证跟手且只跟手。
    val groupNestedScroll = remember(pagerState, visibleTabs, selectionMode) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (selectionMode) return Offset.Zero
                return Offset(available.x, 0f)
            }
        }
    }

    // 在最右分组已停稳时，向左拖动不交给内层（内层已无下一页），而是
    // 逐帧 dispatchRawDelta 给外层的 profile pager：整页（含顶栏）真实跟手。
    val atLastGroup = visibleTabs.isNotEmpty() &&
        visibleTabs.lastOrNull()?.filterKey == selectedGroup
    val profileDragScope = rememberCoroutineScope()
    val profileDragModifier = if (!selectionMode && atLastGroup) {
        Modifier.pointerInput(visibleTabs) {
            val startThreshold = 48.dp.toPx()
            val commitThreshold = 72.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                // 只在「已经停在最右分组」时接管的新手势里生效；从上一组滑来同一手势不接管。
                if (pagerState.settledPage != visibleTabs.lastIndex) return@awaitEachGesture
                var totalX = 0f
                var totalY = 0f
                var draggingProfile = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val dx = change.position.x - change.previousPosition.x
                    val dy = change.position.y - change.previousPosition.y
                    totalX += dx
                    totalY += dy
                    if (!draggingProfile && totalX < -startThreshold &&
                        -totalX > kotlin.math.abs(totalY)
                    ) {
                        draggingProfile = true
                        profilePagerState.dispatchRawDelta(-totalX)
                        change.consume()
                    } else if (draggingProfile) {
                        profilePagerState.dispatchRawDelta(-dx)
                        change.consume()
                    }
                    if (!change.pressed) {
                        if (draggingProfile) {
                            val commit = -totalX >= commitThreshold || profilePagerState.currentPage == 1
                            profileDragScope.launch {
                                profilePagerState.animateScrollToPage(if (commit) 1 else 0)
                            }
                        }
                        break
                    }
                }
            }
        }
    } else {
        Modifier
    }

    LaunchedEffect(visibleTabs, selectedGroup, pagerState) {
        if (visibleTabs.isEmpty()) return@LaunchedEffect
        val targetIndex = visibleTabs.indexOfFirst { it.filterKey == selectedGroup }
        if (targetIndex < 0) {
            onSelectedGroupChange(visibleTabs.first().filterKey)
            return@LaunchedEffect
        }
        if (!pagerReady) {
            // 首次进入 / 从「我的」回来时直接对齐到上次分组，不播放跨页动画。
            pagerState.scrollToPage(targetIndex)
            pagerReady = true
        } else if (pagerState.currentPage != targetIndex) {
            // 点击分组标签同样走 pager，这样保留与手势一致的整页推移。
            pagerState.animateScrollToPage(targetIndex)
        }
    }
    // 只有真正停下（settledPage）才把分组写回外部状态。写状态会重启上面的
    // LaunchedEffect；如果在拖动中途用 targetPage 写回去，它会立即触发
    // animateScrollToPage 反过来和手指抢滚动，造成「学习→收藏」严重卡顿。
    LaunchedEffect(pagerState, visibleTabs, pagerReady) {
        if (!pagerReady || visibleTabs.isEmpty()) return@LaunchedEffect
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val key = visibleTabs.getOrNull(page)?.filterKey ?: return@collect
            onSelectedGroupChange(key)
        }
    }
    // 顶部标签的高亮直接跟 pager 的实时目标页走（只用于显示，不写状态、不触发
    // animateScrollToPage）：滑动越过半页即切换，但没有反馈回路，所以顺滑跟手。
    val pagerSelectedGroup = if (pagerReady) {
        // 注意：「全部」分组的 filterKey 合法地就是 null，不能用 `?.filterKey ?: selectedGroup`
        // 兜底，否则滑回「全部」时会误用旧的收藏分组，标签高亮停在收藏。
        val targetTab = visibleTabs.getOrNull(pagerState.targetPage)
        if (targetTab != null) targetTab.filterKey else selectedGroup
    } else {
        selectedGroup
    }

    val displayedBooks = remember(books, selectedGroup) {
        booksForShelfGroup(books, selectedGroup)
    }
    val displayedProjects = remember(gitProjects, selectedGroup) {
        projectsForShelfGroup(gitProjects, selectedGroup)
    }
    val shelfItems = remember(displayedBooks, displayedProjects) {
        mergeShelfItems(displayedBooks, displayedProjects)
    }
    // 不再单列「继续阅读」卡片：书架本身就按最后阅读时间排序，最近在读的书已在最顶部
    //（置顶项会排在更前，属于用户显式选择）。Git 项目页的「继续阅读」仍保留。
    val gitUpdateByProjectId = remember(gitProjects) {
        gitProjects.associate { it.id to it.hasRemoteUpdate }
    }

    val importTarget = remember(selectedGroup) {
        BookImportTarget.fromSelectedGroup(selectedGroup)
    }
    val latestImportTarget = rememberUpdatedState(importTarget)

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.importFromLocalUris(context, uris, latestImportTarget.value)
        }
    }

    fun openImportChooser() {
        showImportMethodDialog = true
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(Unit) {
        viewModel.gitPullToasts.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(pendingExternalUri) {
        val uri = pendingExternalUri ?: return@LaunchedEffect
        viewModel.importFromLocalUri(
            context = context,
            uri = uri,
            openReaderWhenDone = true,
        )
        onPendingExternalUriConsumed()
    }

    LaunchedEffect(viewModel) {
        viewModel.readerOpenRequests.collectLatest { bookId ->
            navController.navigate(AppRoutes.reader(bookId)) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.projectOpenRequests.collectLatest { projectId ->
            navController.navigate(AppRoutes.project(projectId)) {
                launchSingleTop = true
            }
        }
    }

    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
        selectedProjectIds = emptySet()
    }

    val selectionCount = selectedIds.size + selectedProjectIds.size
    val allVisibleSelected = shelfItems.isNotEmpty() &&
        displayedBooks.all { it.id in selectedIds } &&
        displayedProjects.all { it.id in selectedProjectIds }

    fun toggleSelectAllVisible() {
        if (allVisibleSelected) {
            selectedIds = emptySet()
            selectedProjectIds = emptySet()
        } else {
            selectedIds = displayedBooks.map { it.id }.toSet()
            selectedProjectIds = displayedProjects.map { it.id }.toSet()
        }
    }

    BackHandler(enabled = selectionMode) { exitSelection() }

    val shelfBg = shelfStylePageBackground()

    DisposableEffect(Unit) {
        onDispose { onSelectionModeChange(false) }
    }

    val barBg = MaterialTheme.colorScheme.surface
    val managementVisible = selectionMode && selectionCount > 0
    val gridBottomPadding = 116.dp + if (managementVisible) 80.dp else 0.dp

    LaunchedEffect(selectionMode) {
        onSelectionModeChange(selectionMode)
    }

    // Kyant Backdrop: record the actual bookshelf content and draw the Surface Liquid
    // Button over it with vibrancy + blur + lens + a 30% white surface.
    val backdrop = rememberLayerBackdrop {
        drawRect(shelfBg)
        drawContent()
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
            containerColor = shelfBg,
            snackbarHost = {
                LiquidGlassSnackbarHost(snackbarHostState)
            },
            topBar = {
                ShelfStyleTopBarBackground(shelfBg) {
                    if (selectionMode) {
                        ProfileStyleTopAppBar(
                            title = stringResource(R.string.bookshelf_selected_count, selectionCount),
                            navigationIcon = {
                                LiquidGlassIconButton(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.bookshelf_exit_management_cd),
                                    onClick = { exitSelection() },
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            },
                            actions = {
                                TextButton(
                                    onClick = { toggleSelectAllVisible() },
                                    enabled = shelfItems.isNotEmpty(),
                                ) {
                                    Text(
                                        stringResource(
                                            if (allVisibleSelected) {
                                                R.string.bookshelf_deselect_all
                                            } else {
                                                R.string.bookshelf_select_all
                                            },
                                        ),
                                    )
                                }
                            },
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShelfGroupTabs(
                                tabs = visibleTabs,
                                selectedGroup = pagerSelectedGroup,
                                onSelect = onSelectedGroupChange,
                                modifier = Modifier.weight(1f),
                            )
                            LiquidGlassIconButton(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.bookshelf_search_cd),
                                onClick = {
                                    navController.navigate(AppRoutes.BOOKSHELF_SEARCH)
                                },
                            )
                            Box {
                                LiquidGlassIconButton(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.bookshelf_more_cd),
                                    onClick = { moreMenuExpanded = true },
                                )
                                DropdownMenu(
                                    expanded = moreMenuExpanded,
                                    onDismissRequest = { moreMenuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.bookshelf_menu_local_import))
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            filePickerLauncher.launch(BookImportSupport.importMimeTypes)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.AutoMirrored.Filled.InsertDriveFile,
                                                contentDescription = null,
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.bookshelf_menu_url_import))
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            showUrlImportDialog = true
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Link, contentDescription = null)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.bookshelf_menu_github_import))
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            showGitHubImportDialog = true
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Code, contentDescription = null)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.bookshelf_menu_manage))
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            selectionMode = true
                                            selectedIds = emptySet()
                                            selectedProjectIds = emptySet()
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Default.Edit, contentDescription = null)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.bookshelf_menu_layout))
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            navController.navigate(AppRoutes.BOOKSHELF_LAYOUT)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.DashboardCustomize,
                                                contentDescription = null,
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.bookshelf_menu_group_manage))
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            navController.navigate(AppRoutes.BOOKSHELF_GROUPS)
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Default.FolderSpecial,
                                                contentDescription = null,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { paddingValues ->
            val contentPadding = PaddingValues(
                start = 0.dp,
                top = paddingValues.calculateTopPadding(),
                end = 0.dp,
                bottom = if (managementVisible) 0.dp else paddingValues.calculateBottomPadding(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(shelfBg)
                    .then(profileDragModifier)
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(groupNestedScroll),
                    userScrollEnabled = !selectionMode,
                    // 不让分组 pager 的 overscroll 吃掉最右页剩下的横向 delta：
                    // 只有去掉它，继续向左的余量才能通过上面的 nestedScroll gate 交给「我的」。
                    overscrollEffect = null,
                    beyondViewportPageCount = 1,
                    key = { page -> visibleTabs.getOrNull(page)?.id ?: -1L },
                ) { page ->
                    val pageGroup = visibleTabs.getOrNull(page)?.filterKey
                    val pageShelfItems = remember(books, gitProjects, pageGroup) {
                        shelfItemsForGroup(books, gitProjects, pageGroup)
                    }
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = {
                            if (!selectionMode) viewModel.syncProgressWithCloud()
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding),
                    ) {
                        if (books.isEmpty() && gitProjects.isEmpty() && localImportJobs.isEmpty()) {
                            // 空态也要可滚动，否则 PullToRefreshBox 收不到下拉手势
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                item(key = "empty_bookshelf") {
                                    EmptyBookshelf(
                                        onImportClick = { openImportChooser() },
                                        modifier = Modifier.fillParentMaxSize(),
                                    )
                                }
                            }
                        } else {
                            fun onBookClick(book: BookEntity, selected: Boolean) {
                                if (selectionMode) {
                                    selectedIds =
                                        if (selected) selectedIds - book.id else selectedIds + book.id
                                } else {
                                    navController.navigate(AppRoutes.reader(book.id))
                                }
                            }

                            fun onBookLongClick(book: BookEntity) {
                                if (!selectionMode) {
                                    selectionMode = true
                                    selectedIds = setOf(book.id)
                                } else {
                                    selectedIds =
                                        if (book.id in selectedIds) selectedIds - book.id
                                        else selectedIds + book.id
                                }
                            }

                            fun onProjectClick(project: GitProjectEntity, selected: Boolean) {
                                if (selectionMode) {
                                    selectedProjectIds =
                                        if (selected) {
                                            selectedProjectIds - project.id
                                        } else {
                                            selectedProjectIds + project.id
                                        }
                                } else {
                                    navController.navigate(AppRoutes.project(project.id))
                                }
                            }

                            fun onProjectLongClick(project: GitProjectEntity) {
                                if (!selectionMode) {
                                    selectionMode = true
                                    selectedProjectIds = setOf(project.id)
                                    selectedIds = emptySet()
                                } else {
                                    selectedProjectIds =
                                        if (project.id in selectedProjectIds) {
                                            selectedProjectIds - project.id
                                        } else {
                                            selectedProjectIds + project.id
                                        }
                                }
                            }

                            when (layoutMode) {
                                BookshelfLayoutMode.List -> {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 16.dp,
                                            end = 16.dp,
                                            top = 12.dp,
                                            bottom = gridBottomPadding,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (pageShelfItems.isEmpty() && localImportJobs.isEmpty() && !selectionMode) {
                                            item(key = "group_empty_hint") {
                                                BookshelfGroupEmptyHint()
                                            }
                                        }
                                        if (!selectionMode) {
                                            items(
                                                items = localImportJobs,
                                                key = { "import_job_${it.jobId}" },
                                            ) { job ->
                                                ImportingListCard(
                                                    job = job,
                                                    onClick = { viewModel.notifyImportInProgress() },
                                                )
                                            }
                                        }
                                        items(
                                            items = pageShelfItems,
                                            key = { it.sortKey },
                                        ) { item ->
                                            when (item) {
                                                is ShelfCardItem.Project -> {
                                                    val project = item.entity
                                                    val selected = project.id in selectedProjectIds
                                                    val parsed = GitHubRepoUrlParser.parse(
                                                        project.remoteUrl,
                                                    )
                                                    GitProjectListCard(
                                                        repoName = parsed?.repo
                                                            ?: project.title,
                                                        owner = parsed?.owner.orEmpty(),
                                                        selected = selected,
                                                        selectionMode = selectionMode,
                                                        isPinned = project.isPinned,
                                                        isFavorite = project.isFavorite,
                                                        hasRemoteUpdate = project.hasRemoteUpdate,
                                                        isPulling = project.id in pullingProjectIds,
                                                        onClick = { onProjectClick(project, selected) },
                                                        onLongClick = { onProjectLongClick(project) },
                                                    )
                                                }
                                                is ShelfCardItem.Book -> {
                                                    val book = item.entity
                                                    val selected = book.id in selectedIds
                                                    BookSearchResultCard(
                                                        book = book,
                                                        coverImageCache = coverImageCache,
                                                        selected = selected,
                                                        selectionMode = selectionMode,
                                                        hasRemoteUpdate = book.gitProjectId
                                                            ?.let { gitUpdateByProjectId[it] } == true,
                                                        onClick = { onBookClick(book, selected) },
                                                        onLongClick = { onBookLongClick(book) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                BookshelfLayoutMode.Grid -> {
                                    LazyVerticalGrid(
                                        columns = if (portraitWindow) {
                                            GridCells.Fixed(gridColumns)
                                        } else {
                                            GridCells.Adaptive(
                                                minSize = when (gridColumns) {
                                                    2 -> 220.dp
                                                    3 -> 180.dp
                                                    4 -> 144.dp
                                                    else -> 120.dp
                                                },
                                            )
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 16.dp,
                                            end = 16.dp,
                                            top = 12.dp,
                                            bottom = gridBottomPadding,
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp),
                                    ) {
                                        if (pageShelfItems.isEmpty() && localImportJobs.isEmpty() && !selectionMode) {
                                            item(
                                                key = "group_empty_hint",
                                                span = { GridItemSpan(maxLineSpan) },
                                            ) {
                                                BookshelfGroupEmptyHint()
                                            }
                                        }
                                        if (!selectionMode) {
                                            items(
                                                items = localImportJobs,
                                                key = { "import_job_${it.jobId}" },
                                            ) { job ->
                                                ImportingBookCard(
                                                    job = job,
                                                    onClick = { viewModel.notifyImportInProgress() },
                                                )
                                            }
                                        }
                                        items(
                                            items = pageShelfItems,
                                            key = { it.sortKey },
                                        ) { item ->
                                            when (item) {
                                                is ShelfCardItem.Project -> {
                                                    val project = item.entity
                                                    val selected = project.id in selectedProjectIds
                                                    val parsed = GitHubRepoUrlParser.parse(
                                                        project.remoteUrl,
                                                    )
                                                    GitProjectCard(
                                                        repoName = parsed?.repo
                                                            ?: project.title,
                                                        owner = parsed?.owner.orEmpty(),
                                                        selected = selected,
                                                        selectionMode = selectionMode,
                                                        isPinned = project.isPinned,
                                                        isFavorite = project.isFavorite,
                                                        hasRemoteUpdate = project.hasRemoteUpdate,
                                                        isPulling = project.id in pullingProjectIds,
                                                        onClick = { onProjectClick(project, selected) },
                                                        onLongClick = { onProjectLongClick(project) },
                                                    )
                                                }
                                                is ShelfCardItem.Book -> {
                                                    val book = item.entity
                                                    val selected = book.id in selectedIds
                                                    BookCard(
                                                        book = book,
                                                        selected = selected,
                                                        selectionMode = selectionMode,
                                                        coverImageCache = coverImageCache,
                                                        hasRemoteUpdate = book.gitProjectId
                                                            ?.let { gitUpdateByProjectId[it] } == true,
                                                        onClick = { onBookClick(book, selected) },
                                                        onLongClick = { onBookLongClick(book) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (managementVisible) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidGlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(32.dp),
                            strong = true,
                            shadowElevation = 16.dp,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ManagementBarButton(
                                    icon = Icons.Default.DeleteOutline,
                                    label = stringResource(R.string.bookshelf_action_remove),
                                    onClick = { showRemoveConfirm = true }
                                )
                                ManagementBarButton(
                                    icon = Icons.Default.PushPin,
                                    label = stringResource(R.string.bookshelf_action_pin),
                                    onClick = {
                                        viewModel.togglePinForSelection(selectedIds, selectedProjectIds)
                                    }
                                )
                                ManagementBarButton(
                                    icon = Icons.Default.FavoriteBorder,
                                    label = stringResource(R.string.bookshelf_action_favorite),
                                    onClick = {
                                        viewModel.toggleFavoriteForSelection(
                                            selectedIds,
                                            selectedProjectIds,
                                        )
                                    }
                                )
                                ManagementBarButton(
                                    icon = Icons.Default.FolderSpecial,
                                    label = stringResource(R.string.bookshelf_action_group),
                                    onClick = {
                                        val selectedBooks = books.filter { it.id in selectedIds }
                                        val selectedProjects =
                                            gitProjects.filter { it.id in selectedProjectIds }
                                        val groups = (
                                            selectedBooks.map { it.shelfGroup } +
                                                selectedProjects.map { it.shelfGroup }
                                            ).distinct()
                                        groupInput = groups.singleOrNull().orEmpty()
                                        showGroupDialog = true
                                    }
                                )
                            }
                        }
                    }
                }

            }
        }
        if (!selectionMode && (books.isNotEmpty() || gitProjects.isNotEmpty())) {
            val importDescription = stringResource(R.string.bookshelf_import_cd)
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val scale by animateFloatAsState(
                targetValue = if (pressed) 0.94f else 1f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 650f),
                label = "importButtonScale",
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(
                        end = 16.dp,
                        bottom = MainGlassBottomBarVerticalPadding,
                    )
                    .size(MainGlassBottomBarHeight)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            // Same recipe as the catalog's Surface Liquid Button:
                            // vibrancy + 2dp blur + lens(12dp, 24dp) + 30% white surface.
                            vibrancy()
                            blur(2.dp.toPx())
                            lens(12.dp.toPx(), 24.dp.toPx())
                        },
                        onDrawSurface = {
                            drawRect(Color.White.copy(alpha = 0.30f))
                        },
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = { openImportChooser() },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = importDescription,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }

    if (showRemoveConfirm) {
        BookshelfRemoveConfirmDialog(
            selectedCount = selectionCount,
            showDeleteCloudBackup = selectedIds.isNotEmpty(),
            onConfirm = { deleteCloudBackup ->
                viewModel.deleteSelection(selectedIds, selectedProjectIds, deleteCloudBackup)
                showRemoveConfirm = false
                exitSelection()
            },
            onDismiss = { showRemoveConfirm = false }
        )
    }

    if (showGroupDialog) {
        BookshelfGroupDialog(
            groupInput = groupInput,
            existingGroups = dialogGroupNames,
            onGroupInputChange = { groupInput = it },
            onConfirm = {
                viewModel.moveSelectedToGroup(selectedIds, selectedProjectIds, groupInput)
                showGroupDialog = false
                exitSelection()
            },
            onDismiss = { showGroupDialog = false }
        )
    }

    if (showImportMethodDialog) {
        BookshelfImportMethodDialog(
            onLocalImport = {
                showImportMethodDialog = false
                filePickerLauncher.launch(BookImportSupport.importMimeTypes)
            },
            onUrlImport = {
                showImportMethodDialog = false
                showUrlImportDialog = true
            },
            onGitHubImport = {
                showImportMethodDialog = false
                showGitHubImportDialog = true
            },
            onDismiss = { showImportMethodDialog = false }
        )
    }

    if (showUrlImportDialog) {
        BookshelfUrlImportDialog(
            urlText = urlImportText,
            onUrlTextChange = { urlImportText = it },
            onConfirm = {
                val url = urlImportText.trim()
                if (url.isNotEmpty()) {
                    viewModel.importFromUrl(url, latestImportTarget.value)
                }
                showUrlImportDialog = false
                urlImportText = ""
            },
            onDismiss = {
                showUrlImportDialog = false
                urlImportText = ""
            }
        )
    }

    if (showGitHubImportDialog) {
        BookshelfGitHubImportDialog(
            urlText = gitHubUrlText,
            branchText = gitHubBranchText,
            onUrlTextChange = { gitHubUrlText = it },
            onBranchTextChange = { gitHubBranchText = it },
            onConfirm = {
                val url = gitHubUrlText.trim()
                if (url.isNotEmpty()) {
                    viewModel.importFromGitHub(
                        rawUrl = url,
                        branch = gitHubBranchText.trim().ifEmpty { null },
                        target = latestImportTarget.value,
                    )
                }
                showGitHubImportDialog = false
                gitHubUrlText = ""
                gitHubBranchText = ""
            },
            onDismiss = {
                showGitHubImportDialog = false
                gitHubUrlText = ""
                gitHubBranchText = ""
            },
        )
    }

    if (gitImporting) {
        BookshelfGitCloneProgressDialog(
            detail = gitImportProgress?.detail.orEmpty(),
            percent = gitImportProgress?.percent ?: -1,
        )
    }
}

@Composable
private fun BookshelfGroupEmptyHint() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.Inbox,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.bookshelf_group_empty),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
        )
    }
}
