package space.liushenme.markdownreader.ui.screens.bookshelf

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import space.liushenme.markdownreader.ui.screens.profile.ProfileScreen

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

    LaunchedEffect(showProfilePage) {
        val target = if (showProfilePage) 1 else 0
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            onShowProfilePageChange(page == 1)
        }
    }
    // 「我的」顶层页返回键先回书架上一次分组，而不是直接退出应用。
    BackHandler(enabled = showProfilePage) { onShowProfilePageChange(false) }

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
                    selectionMode = it
                    onSelectionModeChange(it)
                },
                pendingExternalUri = pendingExternalUri,
                onPendingExternalUriConsumed = onPendingExternalUriConsumed,
                selectedGroup = selectedGroup,
                onSelectedGroupChange = onSelectedGroupChange,
                onShowProfilePageChange = onShowProfilePageChange,
            )
        } else {
            ProfileScreen(navController = navController)
        }
    }
}
