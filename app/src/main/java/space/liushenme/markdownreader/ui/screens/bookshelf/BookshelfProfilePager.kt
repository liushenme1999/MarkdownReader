package space.liushenme.markdownreader.ui.screens.bookshelf

import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import space.liushenme.markdownreader.ui.screens.profile.ProfileScreen

internal const val PAGER_TRACE_TAG = "MDReaderPager"

private data class OuterPagerTrace(
    val scrolling: Boolean,
    val current: Int,
    val target: Int,
    val settled: Int,
    val offset: Float?,
    val showProfile: Boolean,
    val selectionMode: Boolean,
)

internal fun PagerState.traceState(): String =
    "scrolling=$isScrollInProgress current=$currentPage target=$targetPage " +
        "settled=$settledPage offset=$currentPageOffsetFraction"

/**
 * 最外层顶级页面容器：第 0 页是书架（内部再用 pager 切换分组），第 1 页是「我的」。
 *
 * 两页在同一个 HorizontalPager 里，所以从最右分组继续拖动时书架整页跟手左移、
 * 「我的」从右侧推入；反向拖动亦然。子页面仍由 NavController 负责。
 */
@Composable
fun BookshelfProfilePager(
    navController: NavController,
    showProfilePage: Boolean,
    onShowProfilePageChange: (Boolean) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit = {},
    pendingExternalUri: Uri? = null,
    onPendingExternalUriConsumed: () -> Unit = {},
    selectedGroup: String? = null,
    onSelectedGroupChange: (String?) -> Unit = {},
) {
    var selectionMode by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(
        initialPage = if (showProfilePage) 1 else 0,
        pageCount = { 2 },
    )
    val traceShowProfile by rememberUpdatedState(showProfilePage)
    val traceSelectionMode by rememberUpdatedState(selectionMode)

    LaunchedEffect(pagerState) {
        snapshotFlow {
            val scrolling = pagerState.isScrollInProgress
            OuterPagerTrace(
                scrolling = scrolling,
                current = pagerState.currentPage,
                target = pagerState.targetPage,
                settled = pagerState.settledPage,
                offset = if (scrolling) null else pagerState.currentPageOffsetFraction,
                showProfile = traceShowProfile,
                selectionMode = traceSelectionMode,
            )
        }.distinctUntilChanged().collect { Log.w(PAGER_TRACE_TAG, "OUTER $it") }
    }

    LaunchedEffect(showProfilePage) {
        val target = if (showProfilePage) 1 else 0
        // Always snap to the logical page (even when currentPage matches) so a
        // fractional offset restored from saved state cannot leave the pager half-way.
        Log.w(PAGER_TRACE_TAG, "OUTER sync START show=$showProfilePage target=$target ${pagerState.traceState()}")
        try {
            pagerState.animateScrollToPage(target)
            Log.w(PAGER_TRACE_TAG, "OUTER sync DONE target=$target ${pagerState.traceState()}")
        } catch (e: CancellationException) {
            Log.w(PAGER_TRACE_TAG, "OUTER sync CANCELLED target=$target ${pagerState.traceState()}")
            throw e
        }
    }
    // Recovery for a cancelled animation or an offset restored while the app was killed.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress to pagerState.currentPageOffsetFraction }
            .collect { (scrolling, offset) ->
                if (!scrolling && kotlin.math.abs(offset) > 0.001f) {
                    Log.w(
                        PAGER_TRACE_TAG,
                        "OUTER FRACTIONAL OFFSET recovery: offset=$offset " +
                            "scrollToPage(${pagerState.currentPage}) ${pagerState.traceState()}",
                    )
                    pagerState.scrollToPage(pagerState.currentPage)
                    Log.w(PAGER_TRACE_TAG, "OUTER recovery DONE ${pagerState.traceState()}")
                }
            }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            Log.d(
                PAGER_TRACE_TAG,
                "OUTER settledPage=$page -> notifyShowProfile=${page == 1} ${pagerState.traceState()}",
            )
            onShowProfilePageChange(page == 1)
        }
    }
    // 「我的」顶层页返回键先回书架上一次分组，而不是直接退出应用。
    BackHandler(enabled = showProfilePage) {
        Log.w(PAGER_TRACE_TAG, "OUTER BackHandler -> notifyShowProfile=false ${pagerState.traceState()}")
        onShowProfilePageChange(false)
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = !selectionMode,
        beyondViewportPageCount = 1,
    ) { page ->
        if (page == 0) {
            BookshelfScreen(
                navController = navController,
                onSelectionModeChange = {
                    Log.w(PAGER_TRACE_TAG, "OUTER selectionMode=$it ${pagerState.traceState()}")
                    selectionMode = it
                    onSelectionModeChange(it)
                },
                pendingExternalUri = pendingExternalUri,
                onPendingExternalUriConsumed = onPendingExternalUriConsumed,
                selectedGroup = selectedGroup,
                onSelectedGroupChange = onSelectedGroupChange,
            )
        } else {
            ProfileScreen(navController = navController)
        }
    }
}
