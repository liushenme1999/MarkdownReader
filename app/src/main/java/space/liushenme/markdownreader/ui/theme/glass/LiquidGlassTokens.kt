package space.liushenme.markdownreader.ui.theme.glass

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Shared values for the 1.5.0 Liquid Glass material (controls and navigation only). */
object LiquidGlassTokens {
    val BlurRadius = 24.dp
    val CardShape = RoundedCornerShape(28.dp)
    val CapsuleShape = RoundedCornerShape(percent = 50)
    val DialogShape = RoundedCornerShape(32.dp)
    val SheetShape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)
    val SmallShape = RoundedCornerShape(18.dp)

    fun tintAlpha(dark: Boolean, strong: Boolean): Float = when {
        strong && dark -> 0.86f
        strong -> 0.88f
        dark -> 0.62f
        else -> 0.66f
    }

    fun fallbackAlpha(dark: Boolean, strong: Boolean): Float = when {
        strong && dark -> 0.96f
        strong -> 0.97f
        dark -> 0.88f
        else -> 0.90f
    }

    fun rimLight(dark: Boolean): Color = Color.White.copy(alpha = if (dark) 0.34f else 0.58f)
    fun rimShadow(dark: Boolean): Color = Color.Black.copy(alpha = if (dark) 0.45f else 0.16f)
}
