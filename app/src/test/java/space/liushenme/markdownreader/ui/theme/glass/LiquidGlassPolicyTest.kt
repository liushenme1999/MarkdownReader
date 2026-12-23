package space.liushenme.markdownreader.ui.theme.glass

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassPolicyTest {
    @Test
    fun blurRequiresAndroid12AndNonPowerSave() {
        assertFalse(LiquidGlassPolicyRules.blurEnabled(sdkInt = 30, powerSaveMode = false))
        assertTrue(LiquidGlassPolicyRules.blurEnabled(sdkInt = 31, powerSaveMode = false))
        assertFalse(LiquidGlassPolicyRules.blurEnabled(sdkInt = 31, powerSaveMode = true))
        assertFalse(LiquidGlassPolicyRules.blurEnabled(sdkInt = 35, powerSaveMode = true))
    }

    @Test
    fun motionIsDisabledWhenAnimatorScaleIsZero() {
        assertFalse(LiquidGlassPolicyRules.motionEnabled(0f))
        assertTrue(LiquidGlassPolicyRules.motionEnabled(0.5f))
        assertTrue(LiquidGlassPolicyRules.motionEnabled(1f))
    }
}
