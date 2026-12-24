package space.liushenme.markdownreader.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp

/**
 * App-wide replacement for Material's black SnackbarHost: the message uses the same Liquid
 * Glass capsule material as the rest of the chrome, on light and dark app themes alike.
 */
@Composable
fun LiquidGlassSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    // Scaffold's snackbar slot is bottom-anchored. Making the host fill the page and aligning
    // the glass pill to the top places messages where in-page loading indicators live.
    SnackbarHost(hostState = hostState, modifier = modifier.fillMaxSize()) { data ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Scaffold's snackbar slot has already consumed the status-bar inset (measured
                // from the top of the screen), so reserve a fixed header allowance here.
                .padding(top = 124.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            LiquidGlassSnackbar(data)
        }
    }
}

@Composable
private fun LiquidGlassSnackbar(data: SnackbarData) {
    val visuals = data.visuals
    LiquidGlassSurface(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(24.dp),
        tint = MaterialTheme.colorScheme.surface,
        strong = true,
        shadowElevation = 12.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = visuals.message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            visuals.actionLabel?.let { label ->
                TextButton(onClick = { data.performAction() }) {
                    Text(
                        text = label,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
