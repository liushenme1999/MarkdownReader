package space.liushenme.markdownreader.ui.screens.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderVerticalFlingTest {

    @Test
    fun fastVerticalSwipe_startsFling() {
        assertTrue(
            shouldStartVerticalFling(
                velocityY = -2400f,
                velocityX = 40f,
                minVelocityPx = 300,
                maxScroll = 10_000,
            ),
        )
        assertTrue(
            shouldStartVerticalFling(
                velocityY = 2400f,
                velocityX = 40f,
                minVelocityPx = 300,
                maxScroll = 10_000,
            ),
        )
    }

    @Test
    fun slowDrag_doesNotStartFling() {
        assertFalse(
            shouldStartVerticalFling(
                velocityY = -120f,
                velocityX = 30f,
                minVelocityPx = 300,
                maxScroll = 10_000,
            ),
        )
    }

    @Test
    fun horizontalDominantGesture_doesNotStartFling() {
        // 横滑（翻页手势）即使纵向分量超过阈值，也不应触发行级惯性。
        assertFalse(
            shouldStartVerticalFling(
                velocityY = -900f,
                velocityX = -1800f,
                minVelocityPx = 300,
                maxScroll = 10_000,
            ),
        )
    }

    @Test
    fun noScrollableRange_doesNotStartFling() {
        assertFalse(
            shouldStartVerticalFling(
                velocityY = -3000f,
                velocityX = 0f,
                minVelocityPx = 300,
                maxScroll = 0,
            ),
        )
    }

    @Test
    fun thresholdBoundary() {
        assertFalse(
            shouldStartVerticalFling(-299f, 0f, minVelocityPx = 300, maxScroll = 1_000),
        )
        assertTrue(
            shouldStartVerticalFling(-300f, 0f, minVelocityPx = 300, maxScroll = 1_000),
        )
    }

    @Test
    fun defaultThreshold_isHighEnoughToIgnoreSlowDrags() {
        // 慢速拖动通常 < 600dp/s；阈值必须明显高于它，才能做到「速度过小不触发」。
        assertEquals(400f, READER_MIN_FLING_VELOCITY_DP)
    }
}
