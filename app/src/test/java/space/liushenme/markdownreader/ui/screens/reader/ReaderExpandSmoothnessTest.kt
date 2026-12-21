package space.liushenme.markdownreader.ui.screens.reader

import android.view.View
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 向下扩窗的流畅性回归：
 * - 只按字符进度触发时，首窗往往到接近底部才开始重排（太重，惯性还没等完就撞底）
 *   现在距窗口底不足几屏就提前触发；
 * - 扩窗恢复不能把 setText 到 layout 之间惯性已前进的位移抹回 stash 时的 scrollY。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ReaderExpandSmoothnessTest {

    private fun layoutTextView(tv: TextView, width: Int = 400, height: Int = 300) {
        tv.layoutParams = android.view.ViewGroup.LayoutParams(width, height)
        tv.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        tv.layout(0, 0, width, height)
    }

    private fun longText(): String = (1..200).joinToString("\n") {
        "行 $it 一些正文内容用于测试滚动和扩窗恢复"
    }

    @Test
    fun shouldTriggerReaderExpandDown_beforeCharProgressThresholdWhenNearBottom() {
        val context = RuntimeEnvironment.getApplication()
        val tv = TextView(context).apply {
            text = longText()
            textSize = 18f
            setPadding(24, 12, 24, 12)
        }
        layoutTextView(tv, 400, 600)
        val innerH = tv.height - tv.paddingTop - tv.paddingBottom
        val maxScroll = (tv.layout.height - innerH).coerceAtLeast(0)
        assertTrue("layout should be many screens tall: ${tv.layout.height}", maxScroll > innerH * 5)

        // 还差 3 屏到底：按旧的 78% 字符阈值还不会触发，但像素余量已不足 5 屏。
        tv.scrollTo(0, maxScroll - innerH * 3)
        val progress = localCharProgressAtScrollTop(tv)
        assertTrue("char progress should still be below threshold, was $progress", progress < READER_EXPAND_TRIGGER_LOCAL_PROGRESS)
        assertTrue(shouldTriggerReaderExpandDown(tv))
    }

    @Test
    fun shouldTriggerReaderExpandDown_stillFalseEarlyInWindow() {
        val context = RuntimeEnvironment.getApplication()
        val tv = TextView(context).apply {
            text = longText()
            textSize = 18f
        }
        layoutTextView(tv, 400, 300)
        tv.scrollTo(0, 0)
        assertTrue(!shouldTriggerReaderExpandDown(tv))
    }

    @Test
    fun downExpandRestore_keepsInertiaProgressMadeBeforeLayout() {
        val context = RuntimeEnvironment.getApplication()
        val oldText = longText()
        val tv = TextView(context).apply { text = oldText; textSize = 16f }
        layoutTextView(tv, 400, 300)
        val innerH = tv.height - tv.paddingTop - tv.paddingBottom
        val maxScroll = (tv.layout.height - innerH).coerceAtLeast(0)
        val startScroll = (maxScroll * 0.6f).toInt()
        tv.scrollTo(0, startScroll)
        val anchor = captureTextViewScrollAnchor(tv, windowStart = 0)
        stashPendingSourceScrollRestore(
            tv = tv,
            sourceOffset = 4_000,
            windowStart = 0,
            windowEnd = oldText.length,
            anchor = anchor,
        )

        // 扩窗：整窗重新 setText 并 layout，文本变长。
        val newText = oldText + "\n" + (1..120).joinToString("\n") { "新增行 $it 追加内容" }
        tv.text = newText
        layoutTextView(tv, 400, 300)

        // setText 到 layout 之间，惯性又往前滑了 70px。
        tv.scrollTo(0, startScroll + 70)

        assertTrue(applyStashedSourceScrollRestoreIfAny(tv, renderPlainText = false))
        assertEquals(
            "restore should not rewind motion made after stash",
            startScroll + 70,
            tv.scrollY,
        )
    }
}
