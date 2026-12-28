package space.liushenme.markdownreader.ui.components

import com.kyant.backdrop.Backdrop
import space.liushenme.markdownreader.ui.components.interactive.LiquidBottomTab
import space.liushenme.markdownreader.ui.components.interactive.LiquidBottomTabs

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.liushenme.markdownreader.ui.theme.MainNavTabSelectedTint
import space.liushenme.markdownreader.ui.theme.appInDarkTheme
import space.liushenme.markdownreader.ui.theme.glass.LiquidGlassTokens
import androidx.compose.runtime.compositionLocalOf

/** Shared with the bookshelf import button so it can align with the floating bottom bar. */
internal val MainGlassBottomBarHeight = 56.dp
internal val MainGlassBottomBarVerticalPadding = 4.dp

data class LiquidGlassNavItem(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
)

/** Bottom content clearance for the floating glass bar (set only while the bar is visible). */
val LocalMainGlassNavClearance = compositionLocalOf { 0.dp }

/**
 * Floating Liquid Glass tab bar. Drawn above the page content (not in the Scaffold bottomBar)
 * so the shelf/profile can scroll beneath the material.
 */
@Composable
fun LiquidGlassMainBottomBar(
    items: List<LiquidGlassNavItem>,
    selectedIndex: Int,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
) {
    // LiquidBottomTabs keeps currentIndex state keyed by this lambda. Keep the lambda
    // reference stable and feed it from rememberUpdatedState, otherwise an external
    // selectedIndex change resets the state object the snapshotFlow is watching and the
    // lens never animates (tap-select stays on the old tab).
    val latestSelectedIndex = rememberUpdatedState(selectedIndex)
    val selectedIndexProvider = remember { { latestSelectedIndex.value } }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = MainGlassBottomBarVerticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        LiquidBottomTabs(
            selectedTabIndex = selectedIndexProvider,
            onTabSelected = { index -> items.getOrNull(index)?.onClick?.invoke() },
            backdrop = backdrop,
            tabsCount = items.size,
            modifier = Modifier
                .fillMaxWidth(0.62f)
                .widthIn(min = 218.dp, max = 310.dp)
                .height(MainGlassBottomBarHeight),
        ) {
            items.forEach { item ->
                LiquidBottomTab(onClick = item.onClick) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Landscape equivalent of the floating tab bar. */
@Composable
fun LiquidGlassMainNavigationRail(
    items: List<LiquidGlassNavItem>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        LiquidGlassSurface(
            modifier = Modifier.width(60.dp),
            shape = LiquidGlassTokens.CapsuleShape,
            strong = true,
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val interactionSource = remember { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    Column(
                        modifier = Modifier
                            .size(width = 48.dp, height = 54.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MainNavTabSelectedTint.copy(alpha = 0.22f) else Color.Transparent,
                            )
                            .selectable(
                                selected = selected,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = item.onClick,
                            )
                            .graphicsLayer {
                                val s = if (pressed) 0.92f else 1f
                                scaleX = s
                                scaleY = s
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = if (selected) MainNavTabSelectedTint else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (selected) MainNavTabSelectedTint else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
