package space.liushenme.markdownreader.ui.components

import android.app.Activity
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import space.liushenme.markdownreader.ui.theme.appInDarkTheme
import space.liushenme.markdownreader.ui.theme.glass.LiquidGlassTokens

/**
 * Applies Android's window-level background blur to a dialog/popup window and clears it when
 * the window leaves composition. API < 31 keeps the regular dim scrim fallback.
 */
@Composable
fun LiquidGlassDialogWindowBlur(radius: Dp = 30.dp, enabled: Boolean = true) {
    val view = LocalView.current
    val radiusPx = with(androidx.compose.ui.platform.LocalDensity.current) { radius.roundToPx() }
    DisposableEffect(view, radiusPx, enabled) {
        if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@DisposableEffect onDispose {}
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
            ?: sequenceOf<View?>(view).flatMap { generateSequence(it) { v -> v.parent as? View } }
                .mapNotNull { it as? DialogWindowProvider }.firstOrNull()?.window
            ?: (view.context as? Activity)?.window
        val targetView = sequenceOf<View?>(view).flatMap { generateSequence(it) { v -> v.parent as? View } }
            .firstOrNull { it.layoutParams is WindowManager.LayoutParams }
        val originalBackground = targetView?.background
        val originalFlags = (targetView?.layoutParams as? WindowManager.LayoutParams)?.flags
        runCatching {
            dialogWindow?.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            targetView?.background = ColorDrawable(AndroidColor.TRANSPARENT)
            val params = targetView?.layoutParams as? WindowManager.LayoutParams ?: return@runCatching
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            params.setBlurBehindRadius(radiusPx)
            val wm = view.context.getSystemService(android.content.Context.WINDOW_SERVICE) as? WindowManager
            wm?.updateViewLayout(targetView, params)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dialogWindow?.setBackgroundBlurRadius(radiusPx)
            }
        }
        onDispose {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    dialogWindow?.setBackgroundBlurRadius(0)
                }
                val params = targetView?.layoutParams as? WindowManager.LayoutParams
                if (params != null && targetView != null) {
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    if (originalFlags != null) params.flags = (params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()) or (originalFlags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    params.setBlurBehindRadius(0)
                    (view.context.getSystemService(android.content.Context.WINDOW_SERVICE) as? WindowManager)
                        ?.updateViewLayout(targetView, params)
                }
                targetView?.background = originalBackground
            }
        }
    }
}

/**
 * Drop-in replacement for Material AlertDialog with the Liquid Glass container.
 * Call sites keep the familiar title / text / confirmButton / dismissButton parameters.
 */
@Composable
fun LiquidGlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = LiquidGlassTokens.DialogShape,
) {
    val dark = appInDarkTheme()
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        LiquidGlassDialogWindowBlur()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (dark) 0.42f else 0.24f))
                .pointerInput(Unit) { detectTapGestures(onTap = { onDismissRequest() }) },
            contentAlignment = Alignment.Center,
        ) {
            LiquidGlassSurface(
                modifier = modifier
                    .padding(horizontal = 28.dp)
                    .widthIn(min = 260.dp, max = 460.dp)
                    .pointerInput(Unit) { detectTapGestures { } },
                shape = shape,
                strong = true,
                shadowElevation = 24.dp,
            ) {
                Column(
                    modifier = Modifier.padding(
                        PaddingValues(horizontal = 24.dp, vertical = 22.dp),
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    icon?.let { it() }
                    title?.let {
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.material3.LocalContentColor provides
                                MaterialTheme.colorScheme.onSurface,
                        ) { it() }
                    }
                    text?.let {
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.material3.LocalContentColor provides
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        ) { it() }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        dismissButton?.let { it() }
                        confirmButton()
                    }
                }
            }
        }
    }
}

/** Small glass action button for dialog rows. Destructive actions keep explicit text color. */
@Composable
fun LiquidGlassDialogActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    LiquidGlassButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        contentColor = color,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = color,
        )
    }
}
