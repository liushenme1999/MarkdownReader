package space.liushenme.markdownreader.ui.screens.reader

import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import io.noties.markwon.Markwon
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import space.liushenme.markdownreader.markdown.CodeHighlightTheme
import space.liushenme.markdownreader.markdown.ReaderCodeBlockSettings
import space.liushenme.markdownreader.markdown.ReaderFullScreenCodeRenderer
import space.liushenme.markdownreader.markdown.ReaderMarkwonFactory
import space.liushenme.markdownreader.markdown.ReaderScrollableCodeBlockSpan

/**
 * 回归：可横滑的代码块 / 整屏代码文档里纵向拖动松手，要能继续惯性滑动。
 *
 * 之前这些手势在 dispatchTouchEvent 里就被 handleCodeBlockTouch 消费掉了，既没做速度采样
 * （采样在 onTouchEvent），松手时也不会走到启动惯性的分支，表现为「代码区域滑不动，只能一下一下拖」。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ReaderCodeFlingTest {

    @After
    fun tearDown() {
        ReaderCodeBlockSettings.wrapEnabled = true
        ReaderCodeBlockSettings.viewportWidthPx = 0
    }

    @Test
    fun overflowingCodeBlock_verticalDragStartsFling() {
        val context = RuntimeEnvironment.getApplication()
        ReaderCodeBlockSettings.wrapEnabled = false
        ReaderCodeBlockSettings.viewportWidthPx = 352
        val markwon: Markwon = ReaderMarkwonFactory.create(context)
        val longLine = "val result = " + "abcdefghij".repeat(60)
        val body = buildString {
            append("```kotlin\n")
            repeat(80) { append(longLine).append('\n') }
            append("```\n")
        }
        val rendered = markwon.toMarkdown(body)
        val span = rendered
            .getSpans(0, rendered.length, ReaderScrollableCodeBlockSpan::class.java)
            .single()
        val textView = SafeReaderTextView(context).apply {
            textSize = 18f
            setPadding(24, 24, 24, 24)
        }
        markwon.setParsedMarkdown(textView, rendered)
        val parent = FrameLayout(context).apply { addView(textView) }
        parent.measure(exactly(400), exactly(800))
        parent.layout(0, 0, 400, 800)
        textView.measure(exactly(400), exactly(700))
        textView.layout(0, 0, 400, 700)
        bindReaderGesturesAndScroll(
            textView = textView,
            touchState = ReaderTouchState(),
            slop = 8,
            allowVerticalScroll = true,
            onScroll = {},
            onReadingVerticalScroll = {},
            onSwipeRightBookmark = {},
            onCenterTap = {},
        )
        assertTrue(textView.layout.height > textView.height)

        val spanned = textView.text as android.text.Spanned
        val line = textView.layout.getLineForOffset(spanned.getSpanStart(span))
        val startY = textView.totalPaddingTop +
            (textView.layout.getLineTop(line) + textView.layout.getLineBottom(line)) / 2f
        dispatchVerticalFlingGesture(textView, x = 300f, startY = startY)

        assertTrue("overlong code block drag should start fling", textView.isVerticalFlingActive())
    }

    @Test
    fun fullScreenCodeDocument_verticalDragStartsFling() {
        val context = RuntimeEnvironment.getApplication()
        ReaderCodeBlockSettings.wrapEnabled = false
        ReaderCodeBlockSettings.viewportWidthPx = 352
        // Robolectric 的字体测量很窄，这里用超长行保证确实超过视口（真实设备上几十个字符就够）。
        val longLine = "val result = " + "abcdefghij".repeat(100)
        val code = buildString {
            repeat(120) { append(longLine).append('\n') }
        }
        val prepared = ReaderFullScreenCodeRenderer.prepare(
            context = context,
            content = code,
            language = "kotlin",
            codeHighlightTheme = CodeHighlightTheme.DEFAULT,
        )
        val textView = SafeReaderTextView(context).apply {
            textSize = 18f
            setPadding(24, 24, 24, 24)
            setText(prepared.text, android.widget.TextView.BufferType.SPANNABLE)
        }
        val parent = FrameLayout(context).apply { addView(textView) }
        parent.measure(exactly(400), exactly(800))
        parent.layout(0, 0, 400, 800)
        textView.measure(exactly(400), exactly(700))
        textView.layout(0, 0, 400, 700)
        bindReaderGesturesAndScroll(
            textView = textView,
            touchState = ReaderTouchState(),
            slop = 8,
            allowVerticalScroll = true,
            onScroll = {},
            onReadingVerticalScroll = {},
            onSwipeRightBookmark = {},
            onCenterTap = {},
        )
        assertTrue("full-screen code document needs a scrollable range", textView.layout.height > textView.height)

        // 真实打开文件时宿主已用视图画笔预热过布局；这里同样预热，
        // 拿到 canScrollHorizontally() 为 true 的「不换行长行」情形。
        prepared.span.prewarmLayout(textView.paint, 352)
        assertTrue(
            "full-screen long-line code should be horizontally scrollable",
            prepared.span.canScrollHorizontally(),
        )
        dispatchVerticalFlingGesture(textView, x = 200f, startY = 500f)

        assertTrue("full-screen code drag should start fling", textView.isVerticalFlingActive())
    }

    @Test
    fun slowCodeBlockDrag_doesNotStartFling() {
        val context = RuntimeEnvironment.getApplication()
        ReaderCodeBlockSettings.wrapEnabled = false
        ReaderCodeBlockSettings.viewportWidthPx = 352
        val markwon: Markwon = ReaderMarkwonFactory.create(context)
        val longLine = "val result = " + "abcdefghij".repeat(60)
        val body = buildString {
            append("```kotlin\n")
            repeat(80) { append(longLine).append('\n') }
            append("```\n")
        }
        val rendered = markwon.toMarkdown(body)
        val span = rendered
            .getSpans(0, rendered.length, ReaderScrollableCodeBlockSpan::class.java)
            .single()
        val textView = SafeReaderTextView(context).apply {
            textSize = 18f
            setPadding(24, 24, 24, 24)
        }
        markwon.setParsedMarkdown(textView, rendered)
        val parent = FrameLayout(context).apply { addView(textView) }
        parent.measure(exactly(400), exactly(800))
        parent.layout(0, 0, 400, 800)
        textView.measure(exactly(400), exactly(700))
        textView.layout(0, 0, 400, 700)
        bindReaderGesturesAndScroll(
            textView = textView,
            touchState = ReaderTouchState(),
            slop = 8,
            allowVerticalScroll = true,
            onScroll = {},
            onReadingVerticalScroll = {},
            onSwipeRightBookmark = {},
            onCenterTap = {},
        )
        val spanned = textView.text as android.text.Spanned
        val line = textView.layout.getLineForOffset(spanned.getSpanStart(span))
        val startY = textView.totalPaddingTop +
            (textView.layout.getLineTop(line) + textView.layout.getLineBottom(line)) / 2f

        dispatchVerticalFlingGesture(textView, x = 300f, startY = startY, slow = true)

        assertFalse("slow drag must not start fling", textView.isVerticalFlingActive())
    }

    /**
     * 纵向快速下滑手势：DOWN → 多步 MOVE → UP。
     * [slow] = true 时用很慢的位移速度，应低于 400dp/s 的惯性阈值。
     */
    private fun dispatchVerticalFlingGesture(
        view: SafeReaderTextView,
        x: Float,
        startY: Float,
        slow: Boolean = false,
    ) {
        val stepCount = 6
        val step = if (slow) 10f else 45f
        val timeStep = if (slow) 120L else 16L
        val events = ArrayList<MotionEvent>()
        val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, startY, 0)
        events.add(down)
        var y = startY
        for (i in 1..stepCount) {
            y -= step
            events.add(
                MotionEvent.obtain(
                    0,
                    timeStep * i,
                    MotionEvent.ACTION_MOVE,
                    x,
                    y,
                    0,
                ),
            )
        }
        events.add(
            MotionEvent.obtain(0, timeStep * (stepCount + 1), MotionEvent.ACTION_UP, x, y, 0),
        )
        try {
            events.forEach { view.dispatchTouchEvent(it) }
        } finally {
            events.forEach { it.recycle() }
        }
    }

    private fun exactly(px: Int): Int =
        View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY)
}
