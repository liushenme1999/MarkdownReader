package space.liushenme.markdownreader.ui.theme.glass

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/** Runtime capabilities for the Liquid Glass material. Never changes app behaviour. */
data class LiquidGlassPolicy(
    val blurEnabled: Boolean,
    val motionEnabled: Boolean,
)

object LiquidGlassPolicyRules {
    fun blurEnabled(sdkInt: Int, powerSaveMode: Boolean): Boolean =
        sdkInt >= Build.VERSION_CODES.S && !powerSaveMode

    fun motionEnabled(animatorDurationScale: Float): Boolean = animatorDurationScale > 0f
}

val LocalLiquidGlassPolicy = staticCompositionLocalOf {
    LiquidGlassPolicy(blurEnabled = true, motionEnabled = true)
}

@Composable
fun rememberLiquidGlassPolicy(): LiquidGlassPolicy {
    val context = LocalContext.current
    val animationsScale = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }.getOrDefault(1f)
    val powerSave = runCatching {
        context.getSystemService(Context.POWER_SERVICE)
            ?.let { (it as PowerManager).isPowerSaveMode } == true
    }.getOrDefault(false)
    return LiquidGlassPolicy(
        blurEnabled = LiquidGlassPolicyRules.blurEnabled(Build.VERSION.SDK_INT, powerSave),
        motionEnabled = LiquidGlassPolicyRules.motionEnabled(animationsScale),
    )
}
