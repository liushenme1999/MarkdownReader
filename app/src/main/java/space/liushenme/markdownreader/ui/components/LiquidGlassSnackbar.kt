package space.liushenme.markdownreader.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * App-wide replacement for Material's black SnackbarHost: the message uses the same Liquid
 * Glass capsule material as the rest of the chrome, on light and dark app themes alike.
 */
@Composable
fun LiquidGlassSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    /**
     * The Scaffold's snackbar slot starts at the app-content top (below the status bar), not
     * below its top bar. Reserve the 52–56dp title bar plus a small visual gap.
     */
    topPadding: Dp = 56.dp,
) {
    // Scaffold's snackbar slot is bottom-anchored. Making the host fill the page and aligning
    // the glass pill to the top places messages where in-page loading indicators live.
    SnackbarHost(hostState = hostState, modifier = modifier.fillMaxSize()) { data ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Scaffold's snackbar slot starts below its top bar; a small gap puts the
                // message right under the title bar instead of floating far down the page.
                .padding(top = topPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LiquidGlassSnackbar(data)
        }
    }
}

@Composable
private fun LiquidGlassSnackbar(data: SnackbarData) {
    val visuals = data.visuals
    // 胶囊按内容自适应宽度：短提示不要拉成整屏，长提示最多占 560dp 并自动换行。
    LiquidGlassSurface(
        modifier = Modifier
            // Keep only a hairline gap below the top bar; the 56dp host offset already
            // accounts for the 52dp title bar.
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .widthIn(max = 560.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(24.dp),
        tint = MaterialTheme.colorScheme.surface,
        strong = true,
        shadowElevation = 12.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            Text(
                text = visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            visuals.actionLabel?.let { label ->
                TextButton(
                    onClick = { data.performAction() },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(
                        text = label,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
