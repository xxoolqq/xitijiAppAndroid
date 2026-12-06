package org.teyoo.xitijiapp

import org.junit.Test
import org.teyoo.xitijiapp.export.DocxExporter
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

class DocxExporterTest {
    @Test
    fun writesValidDocxWithImages() {
        fun jpeg(width: Int, height: Int, color: Color): ByteArray {
            val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
            val g = image.createGraphics()
            g.color = color
            g.fillRect(0, 0, width, height)
            g.dispose()
            return ByteArrayOutputStream().use { out ->
                ImageIO.write(image, "jpg", out)
                out.toByteArray()
            }
        }

        val items = listOf(
            DocxExporter.Item(jpeg(120, 80, Color.BLUE), 120, 80, "数学 · 单题", "12月6日 19:31"),
            DocxExporter.Item(jpeg(80, 120, Color.RED), 80, 120, "语文 · 单题", "12月6日 19:32")
        )
        val file = File("build/docx-test.docx")
        file.parentFile?.mkdirs()
        file.outputStream().use { out ->
            DocxExporter.write(out, items, "我的错题")
        }
        assert(file.length() > 0)
    }
}
