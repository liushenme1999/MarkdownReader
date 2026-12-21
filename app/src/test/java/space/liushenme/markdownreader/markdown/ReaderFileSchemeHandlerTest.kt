package space.liushenme.markdownreader.markdown

import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 回归：中文 / 带空格的本地图片名也要能识别出 MIME，SVG 才能进入 SVG 解码器。
 *
 * Markwon 自带 FileSchemeHandler 用 MimeTypeMap.getFileExtensionFromUrl 推断类型，
 * 中文文件名会被判为无扩展名 → contentType 为空 → SVG 被 BitmapFactory 解码失败、整图空白。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ReaderFileSchemeHandlerTest {

    private val dir = File(
        RuntimeEnvironment.getApplication().cacheDir,
        "reader_file_scheme_handler_test",
    ).apply {
        deleteRecursively()
        mkdirs()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun chineseNamedSvg_isDetectedAsSvg() {
        val file = File(dir, "01_智能体循环_矢量_v1-435af8e0.svg").apply {
            writeText("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"10\" height=\"10\"/>")
        }
        val raw = Uri.fromFile(file).toString()

        val item = ReaderFileSchemeHandler().handle(raw, Uri.parse(raw))

        assertTrue(item.hasDecodingNeeded())
        assertEquals("image/svg+xml", item.asWithDecodingNeeded.contentType())
        item.asWithDecodingNeeded.inputStream().use { stream ->
            assertTrue(stream.readBytes().isNotEmpty())
        }
    }

    @Test
    fun plainNamedPng_stillDetected() {
        val file = File(dir, "demo.png").apply {
            FileOutputStream(this).use { it.write(byteArrayOf(1, 2, 3)) }
        }
        val raw = "file://${file.absolutePath}"

        val item = ReaderFileSchemeHandler().handle(raw, Uri.parse(raw))

        assertEquals("image/png", item.asWithDecodingNeeded.contentType())
    }
}
