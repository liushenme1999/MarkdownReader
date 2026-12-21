package space.liushenme.markdownreader.markdown

import android.content.Context
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MarkdownPreprocessorLocalImageTest {

    private val context: Context
        get() = RuntimeEnvironment.getApplication()


    @Test
    fun stripLocalRelativeImages_replacesMarkdownWithAlt() {
        val md = "![本地素材图](static/images/demo.jpg)"
        val out = MarkdownPreprocessor.stripLocalRelativeImages(md)
        assertEquals("本地素材图", out)
    }

    @Test
    fun stripLocalRelativeImages_keepsHttpImages() {
        val md = "![net](https://picsum.photos/200/100)"
        val out = MarkdownPreprocessor.stripLocalRelativeImages(md)
        assertEquals(md, out)
    }

    @Test
    fun stripLocalRelativeImages_stripsHtmlImgWithRelativeSrc() {
        val md = """<img src="static/images/demo.jpg" alt="本地">"""
        val out = MarkdownPreprocessor.stripLocalRelativeImages(md)
        assertEquals("本地", out)
    }

    @Test
    fun isLoadableImageRef_detectsRemoteAndSpecialSchemes() {
        assertTrue(MarkdownPreprocessor.isLoadableImageRef("https://a/b.png"))
        assertTrue(MarkdownPreprocessor.isLoadableImageRef("file:///tmp/x"))
        assertTrue(MarkdownPreprocessor.isLoadableImageRef("diagram://mermaid/abc"))
        assertFalse(MarkdownPreprocessor.isLoadableImageRef("static/x.jpg"))
    }

    @Test
    fun prepare_stripsLocalImageInPipeline() {
        val md = "## 7.3\n![本地](static/images/demo.jpg)\n"
        val out = MarkdownPreprocessor.prepare(md, context)
        assertFalse(out.contains("static/images/demo.jpg"))
        assertTrue(out.contains("本地"))
    }

    @Test
    fun rewriteRelativeImagesToFileUri_rewritesExistingFile() {
        val dir = File(context.cacheDir, "img_rewrite_test").apply {
            deleteRecursively()
            mkdirs()
        }
        val img = File(dir, "demo.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val md = "![本地](./demo.png)"
        val out = MarkdownPreprocessor.rewriteRelativeImagesToFileUri(md, dir)
        assertTrue(out.contains("file://${img.canonicalFile.absolutePath}"))
        assertTrue(out.contains("![本地]"))
    }

    @Test
    fun rewriteRelativeImagesToFileUri_missingFileKeepsAlt() {
        val dir = File(context.cacheDir, "img_rewrite_missing").apply {
            deleteRecursively()
            mkdirs()
        }
        val md = "![本地](./missing.png)"
        val out = MarkdownPreprocessor.rewriteRelativeImagesToFileUri(md, dir)
        assertEquals("本地", out)
    }

    @Test
    fun rewriteRelativeImagesToFileUri_decodesPercentEncodedChineseFileName() {
        // 复现 datawhalechina/how-agentic docs/zh/part01/chapter01.md：
        // 文件在 docs/zh/part01，插图在 docs/assets/chapter01/zh，且文件名是 URL 编码的中文。
        val docs = File(context.cacheDir, "img_rewrite_git_encoded").apply {
            deleteRecursively()
            mkdirs()
        }
        val baseDir = File(docs, "zh/part01").apply { mkdirs() }
        val imgDir = File(docs, "assets/chapter01/zh").apply { mkdirs() }
        val img = File(imgDir, "01_智能体循环_矢量_v1-435af8e0.svg").apply {
            writeText("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"10\" height=\"10\"/>")
        }
        val md = "![运行循环](../../assets/chapter01/zh/" +
            "01_%E6%99%BA%E8%83%BD%E4%BD%93%E5%BE%AA%E7%8E%AF_%E7%9F%A2%E9%87%8F_v1-435af8e0.svg)"
        val out = MarkdownPreprocessor.rewriteRelativeImagesToFileUri(md, baseDir)

        val url = Regex("""\]\((file://[^)]+)\)""").find(out)?.groupValues?.get(1)
        assertTrue("image should be rewritten to a file URI, got: $out", url != null)
        assertEquals(img.canonicalPath, android.net.Uri.parse(url!!).path)
    }

    @Test
    fun rewriteRelativeImagesToFileUri_stripsQueryAndFragment() {
        val dir = File(context.cacheDir, "img_rewrite_query").apply {
            deleteRecursively()
            mkdirs()
        }
        val img = File(dir, "demo.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val md = "![本地](./demo.png?raw=true#gh-dark-mode-only)"
        val out = MarkdownPreprocessor.rewriteRelativeImagesToFileUri(md, dir)
        assertTrue(out.contains("file://"))
        assertFalse(out.contains("?raw=true"))
        assertTrue(out.contains("demo.png"))
    }

    @Test
    fun decodePercentEncodedPath_keepsPlusLiteralAndIgnoresInvalidEscape() {
        assertEquals("a+b 中文.svg", MarkdownPreprocessor.decodePercentEncodedPath("a+b%20%E4%B8%AD%E6%96%87.svg"))
        assertEquals("bad%ZZ.png", MarkdownPreprocessor.decodePercentEncodedPath("bad%ZZ.png"))
    }

    @Test
    fun rewriteRelativeImagesToFileUri_keepsHttp() {
        val dir = File(context.cacheDir, "img_rewrite_http").apply { mkdirs() }
        val md = "![net](https://example.com/a.png)"
        val out = MarkdownPreprocessor.rewriteRelativeImagesToFileUri(md, dir)
        assertEquals(md, out)
    }
}
