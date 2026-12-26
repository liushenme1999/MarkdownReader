package space.liushenme.markdownreader.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import space.liushenme.markdownreader.ui.theme.glass.LiquidGlassTokens

/**
 * Glass variant of Material's ModalBottomSheet. The sheet surface stays translucent and the
 * dialog window blurs the activity behind it on API 31+; below that the tinted scrim is used.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(),
    /** 隐藏窗口背景模糊，只保留 scrim 与弹层自身的阴影（用于轻量操作表）。 */
    blurBackground: Boolean = true,
    scrimColor: Color = Color.Black.copy(alpha = 0.32f),
    containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
    showDragHandle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = containerColor,
        tonalElevation = 0.dp,
        scrimColor = scrimColor,
        shape = LiquidGlassTokens.SheetShape,
        dragHandle = if (showDragHandle) {
            { BottomSheetDefaults.DragHandle() }
        } else {
            null
        },
    ) {
        LiquidGlassDialogWindowBlur(radius = 26.dp, enabled = blurBackground)
        content()
    }
}
