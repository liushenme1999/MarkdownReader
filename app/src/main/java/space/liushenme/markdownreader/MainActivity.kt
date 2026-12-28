package space.liushenme.markdownreader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import space.liushenme.markdownreader.intent.IncomingFileIntent
import space.liushenme.markdownreader.navigation.AppNavHost
import space.liushenme.markdownreader.navigation.AppRoutes
import space.liushenme.markdownreader.data.repository.PrivacyConsentRepository
import space.liushenme.markdownreader.navigation.MarkdownLinkNavigation
import space.liushenme.markdownreader.ui.screens.consent.PrivacyConsentScreen
import space.liushenme.markdownreader.ui.screens.consent.PrivacyConsentViewModel
import space.liushenme.markdownreader.ui.components.LiquidGlassMainBottomBar
import space.liushenme.markdownreader.ui.components.LiquidGlassMainNavigationRail
import space.liushenme.markdownreader.ui.components.LiquidGlassNavItem
import space.liushenme.markdownreader.ui.theme.glass.rememberLiquidGlassPolicy
import space.liushenme.markdownreader.ui.theme.glass.LocalLiquidGlassPolicy
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import space.liushenme.markdownreader.ui.components.ExternalLinkWarningDialog
import space.liushenme.markdownreader.ui.components.ShelfStyleStatusBarBackdrop
import space.liushenme.markdownreader.ui.components.ShelfStyleStatusBarEffect
import space.liushenme.markdownreader.ui.components.shelfStylePageBackground
import space.liushenme.markdownreader.ui.screens.profile.AppSettingsViewModel
import space.liushenme.markdownreader.ui.theme.BookshelfPageBackground
import space.liushenme.markdownreader.ui.theme.BookshelfPageBackgroundDark
import space.liushenme.markdownreader.data.backup.BackupManager
import space.liushenme.markdownreader.ui.theme.MarkdownReaderTheme
import space.liushenme.markdownreader.ui.theme.resolveDarkTheme
import space.liushenme.markdownreader.ui.layout.isLandscapeWindow
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.liushenme.markdownreader.R

private data class PendingExternalLink(
    val url: String,
    val proceed: () -> Unit,
)

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val appSettingsViewModel: AppSettingsViewModel by viewModels()
    private val privacyConsentViewModel: PrivacyConsentViewModel by viewModels()

    @Inject
    lateinit var backupManager: BackupManager

    @Inject
    lateinit var privacyConsentRepository: PrivacyConsentRepository

    private var remoteBackupChecked = false

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE,
            MotionEvent.ACTION_HOVER_EXIT -> return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private var pendingOpenUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Establish edge-to-edge before Compose adds its content view. On
        // HyperOS, toggling this after the AppCompat content hierarchy has
        // measured leaves the status-bar inset as a persistent white band.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        pendingOpenUri = IncomingFileIntent.extractOpenableUri(intent)
        setContent {
            val themeMode by appSettingsViewModel.appThemeMode.collectAsStateWithLifecycle()
            val darkTheme = themeMode.resolveDarkTheme()
            val consentState by privacyConsentViewModel.consentState.collectAsStateWithLifecycle()

            ApplySystemBarStyles(darkTheme = darkTheme)

            MarkdownReaderTheme(darkTheme = darkTheme) {
                when (consentState) {
                    // DataStore 尚未读出：先空白一帧，避免先闪一下弹窗再跳进书架。
                    null -> Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {}
                    false -> PrivacyConsentScreen(
                        onAgree = {
                            privacyConsentViewModel.accept()
                            (application as MarkdownReaderApp).startPostConsentWork()
                            checkRemoteBackupOnLaunch()
                        },
                        onDisagree = { finishAffinity() },
                    )
                    true -> MainAppContent(
                        pendingOpenUri = pendingOpenUri,
                        onPendingOpenUriConsumed = { pendingOpenUri = null },
                    )
                }
            }
        }
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                // 未同意隐私政策前不做任何联网检查。
                if (privacyConsentRepository.isAccepted()) {
                    checkRemoteBackupOnLaunch()
                }
            }
        }
    }

    private fun checkRemoteBackupOnLaunch() {
        if (remoteBackupChecked) return
        remoteBackupChecked = true
        lifecycleScope.launch {
            val newer = withContext(Dispatchers.IO) {
                backupManager.findNewerRemoteBackup()
            } ?: return@launch
            if (isFinishing) return@launch
            AlertDialog.Builder(this@MainActivity)
                .setTitle(R.string.backup_new_remote_title)
                .setMessage(getString(R.string.backup_new_remote_message, newer.displayName))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.backup_action_restore) { _, _ ->
                    lifecycleScope.launch {
                        Toast.makeText(
                            this@MainActivity,
                            R.string.backup_restoring,
                            Toast.LENGTH_SHORT,
                        ).show()
                        val result = withContext(Dispatchers.IO) {
                            backupManager.restore(newer.displayName)
                        }
                        val msg = if (result.isSuccess) {
                            getString(R.string.backup_toast_restore_success)
                        } else {
                            getString(
                                R.string.backup_toast_restore_failed,
                                result.exceptionOrNull()?.localizedMessage
                                    ?: result.exceptionOrNull()?.toString().orEmpty(),
                            )
                        }
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                    }
                }
                .show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingOpenUri = IncomingFileIntent.extractOpenableUri(intent)
    }

}

@Composable
private fun ApplySystemBarStyles(darkTheme: Boolean) {
    val activity = LocalContext.current as? ComponentActivity
    val statusLight = BookshelfPageBackground.toArgb()
    val statusDark = BookshelfPageBackgroundDark.toArgb()
    val navLight = Color.White.toArgb()
    val navDark = BookshelfPageBackgroundDark.toArgb()

    SideEffect {
        activity?.enableEdgeToEdge(
            // 状态栏使用透明 scrim：各页自己铺底色（书架系有 ShelfStyleStatusBarBackdrop，
            // 阅读页由玻璃顶栏区域的阅读纸色填充），否则阅读页顶部会露出书架灰底。
            statusBarStyle = if (darkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                )
            },
            navigationBarStyle = if (darkTheme) {
                SystemBarStyle.dark(navDark)
            } else {
                SystemBarStyle.light(navLight, navLight)
            },
        )
    }
}

@Composable
private fun MainAppContent(
    pendingOpenUri: Uri? = null,
    onPendingOpenUriConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    var pendingExternalLink by remember { mutableStateOf<PendingExternalLink?>(null) }
    // 顶层的「我的」不属于任何书架分组；切走再滑动回来时仍要回到离开前的分组。
    var bookshelfSelectedGroup by rememberSaveable { mutableStateOf<String?>(null) }
    // 顶层「我的」是书架 pager 的第二页；保留独立状态以同步底部导航选中项。
    var showProfilePage by rememberSaveable { mutableStateOf(false) }
    // 只用于底部导航高亮显示，跟随外层 pager 的实时目标页，不驱动 pager。
    var profilePageIndicator by remember { mutableStateOf(showProfilePage) }
    DisposableEffect(navController) {
        MarkdownLinkNavigation.setupNavigation(navController) { url, proceed ->
            pendingExternalLink = PendingExternalLink(url = url, proceed = proceed)
        }
        onDispose {
            MarkdownLinkNavigation.cleanup()
        }
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val shelfPageBg = shelfStylePageBackground()
    val appBackdrop = rememberLayerBackdrop {
        drawRect(shelfPageBg)
        drawContent()
    }
    val windowSize = LocalWindowInfo.current.containerSize
    val isLandscape = isLandscapeWindow(windowSize.width, windowSize.height)
    val usesShelfStyleChrome = currentRoute in AppRoutes.shelfStyleRoutes
    if (usesShelfStyleChrome) {
        ShelfStyleStatusBarEffect(shelfPageBg)
    }
    val glassPolicy = rememberLiquidGlassPolicy()
    val shelfTabLabel = stringResource(R.string.nav_bookshelf)
    val profileTabLabel = stringResource(R.string.nav_profile)
    val navItems = listOf(
        LiquidGlassNavItem(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            label = shelfTabLabel,
            onClick = {
                if (currentRoute == AppRoutes.BOOKSHELF) {
                    showProfilePage = false
                    profilePageIndicator = false
                } else {
                    showProfilePage = false
                    profilePageIndicator = false
                    navController.navigate(AppRoutes.BOOKSHELF) {
                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            },
        ),
        LiquidGlassNavItem(
            icon = Icons.Default.Person,
            label = profileTabLabel,
            onClick = {
                if (currentRoute == AppRoutes.BOOKSHELF) {
                    showProfilePage = true
                    // Tap must move the interactive bar immediately; the pager's targetPage
                    // callback only arrives once animateScrollToPage starts.
                    profilePageIndicator = true
                } else {
                    navController.navigate(AppRoutes.PROFILE) {
                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            },
        ),
    )
    val navSelectedIndex = if (currentRoute == AppRoutes.PROFILE ||
        (currentRoute == AppRoutes.BOOKSHELF && profilePageIndicator)
    ) 1 else 0
    CompositionLocalProvider(
        LocalLiquidGlassPolicy provides glassPolicy,
    ) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (usesShelfStyleChrome) {
            shelfPageBg
        } else {
            MaterialTheme.colorScheme.background
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            var bookshelfHideBottomNav by remember { mutableStateOf(false) }
            val showBottomBar =
                (currentRoute == AppRoutes.BOOKSHELF || currentRoute == AppRoutes.PROFILE) &&
                    !bookshelfHideBottomNav && !isLandscape
            val showRail =
                (currentRoute == AppRoutes.BOOKSHELF || currentRoute == AppRoutes.PROFILE) &&
                    !bookshelfHideBottomNav && isLandscape

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
            ) { paddingValues ->
                val useMainScaffoldInsets = currentRoute in AppRoutes.shelfStyleRoutes
                val layoutDirection = LocalLayoutDirection.current
                val navHostPadding = if (useMainScaffoldInsets) {
                    PaddingValues(
                        // In landscape the NavigationRail already occupies the leading edge.
                        // Applying the outer Scaffold's horizontal safe inset after the rail
                        // creates an oversized gap before the page content.
                        start = if (isLandscape) {
                            0.dp
                        } else {
                            paddingValues.calculateStartPadding(layoutDirection)
                        },
                        top = paddingValues.calculateTopPadding(),
                        end = paddingValues.calculateEndPadding(layoutDirection),
                        bottom = when {
                            // The floating glass tab bar overlays the page; the list itself
                            // reserves clearance so the last item can scroll above it.
                            bookshelfHideBottomNav && currentRoute == AppRoutes.BOOKSHELF -> 0.dp
                            showBottomBar -> 0.dp
                            else -> paddingValues.calculateBottomPadding()
                        },
                    )
                } else {
                    PaddingValues()
                }
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showRail) {
                        LiquidGlassMainNavigationRail(
                            items = navItems,
                            selectedIndex = navSelectedIndex,
                        )
                    }
                    AppNavHost(
                        navController = navController,
                        modifier = Modifier
                            .weight(1f)
                            .padding(navHostPadding)
                            .layerBackdrop(appBackdrop),
                        pendingOpenUri = pendingOpenUri,
                        onPendingExternalUriConsumed = onPendingOpenUriConsumed,
                        onSelectionModeChange = { bookshelfHideBottomNav = it },
                        bookshelfSelectedGroup = bookshelfSelectedGroup,
                        onBookshelfSelectedGroupChange = { bookshelfSelectedGroup = it },
                        showProfilePage = showProfilePage,
                        onShowProfilePageChange = { showProfilePage = it },
                        onProfilePageDisplayedChange = { profilePageIndicator = it },
                    )
                }
            }
            if (showBottomBar) {
                LiquidGlassMainBottomBar(
                    items = navItems,
                    selectedIndex = navSelectedIndex,
                    backdrop = appBackdrop,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            if (usesShelfStyleChrome) {
                ShelfStyleStatusBarBackdrop(
                    backgroundColor = shelfPageBg,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
            pendingExternalLink?.let { pending ->
                ExternalLinkWarningDialog(
                    url = pending.url,
                    onConfirm = {
                        pendingExternalLink = null
                        pending.proceed()
                    },
                    onDismiss = {
                        pendingExternalLink = null
                    },
                )
            }
        }
    }
    }
}

@Preview(showBackground = true, name = "主导航底栏")
@Composable
private fun MainBottomNavigationPreview() {
    MarkdownReaderTheme {
        val previewBackdrop = rememberLayerBackdrop {
            drawRect(Color(0xFFF2F2F4))
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(previewBackdrop),
        ) {
            LiquidGlassMainBottomBar(
                items = listOf(
                    LiquidGlassNavItem(
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        label = stringResource(R.string.nav_bookshelf),
                        onClick = {},
                    ),
                    LiquidGlassNavItem(
                        icon = Icons.Default.Person,
                        label = stringResource(R.string.nav_profile),
                        onClick = {},
                    ),
                ),
                selectedIndex = 0,
                backdrop = previewBackdrop,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
