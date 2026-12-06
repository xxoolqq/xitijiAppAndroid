package org.teyoo.xitijiapp.export

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 轻量 DOCX 生成器：把图片按顺序写入 Word 文档（每张图一页）。 */
object DocxExporter {

    data class Item(
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
        val title: String,
        val subtitle: String
    )

    fun write(out: OutputStream, items: List<Item>, documentTitle: String) {
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, content: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }

            entry("[Content_Types].xml", contentTypes().toByteArray(Charsets.UTF_8))
            entry("_rels/.rels", rootRels().toByteArray(Charsets.UTF_8))
            entry("word/document.xml", documentXml(items, documentTitle).toByteArray(Charsets.UTF_8))
            entry(
                "word/_rels/document.xml.rels",
                documentRels(items.size).toByteArray(Charsets.UTF_8)
            )
            items.forEachIndexed { index, item ->
                entry("word/media/image${index + 1}.jpg", item.bytes)
            }
        }
    }

    private fun contentTypes(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
          <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
          <Default Extension="xml" ContentType="application/xml"/>
          <Default Extension="jpg" ContentType="image/jpeg"/>
          <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
        </Types>
    """.trimIndent()

    private fun rootRels(): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
        </Relationships>
    """.trimIndent()

    private fun documentRels(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..count) {
            append(
                """<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image$i.jpg"/>"""
            )
        }
        append("</Relationships>")
    }

    private fun documentXml(items: List<Item>, title: String): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append(
            """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" """ +
                """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" """ +
                """xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" """ +
                """xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" """ +
                """xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">""" +
                """<w:body>"""
        )
        append(
            """<w:p><w:pPr><w:jc w:val="center"/><w:spacing w:after="240"/></w:pPr>""" +
                """<w:r><w:rPr><w:b/><w:sz w:val="36"/><w:szCs w:val="36"/></w:rPr>""" +
                """<w:t>${escape(title)}</w:t></w:r></w:p>"""
        )

        items.forEachIndexed { index, item ->
            val (cx, cy) = imageSize(item.width, item.height)
            append(
                """<w:p><w:pPr><w:spacing w:before="160" w:after="80"/></w:pPr>""" +
                    """<w:r><w:rPr><w:b/><w:sz w:val="28"/><w:szCs w:val="28"/></w:rPr>""" +
                    """<w:t>${escape(item.title)}</w:t></w:r>""" +
                    """<w:r><w:rPr><w:sz w:val="20"/><w:szCs w:val="20"/><w:color w:val="777777"/></w:rPr>""" +
                    """<w:t xml:space="preserve">  ${escape(item.subtitle)}</w:t></w:r></w:p>"""
            )
            append(
                """<w:p><w:pPr><w:jc w:val="center"/></w:pPr><w:r><w:drawing>""" +
                    """<wp:inline distT="0" distB="0" distL="0" distR="0">""" +
                    """<wp:extent cx="$cx" cy="$cy"/>""" +
                    """<wp:docPr id="${index + 1}" name="Picture ${index + 1}"/>""" +
                    """<wp:cNvGraphicFramePr/>""" +
                    """<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">""" +
                    """<pic:pic><pic:nvPicPr>""" +
                    """<pic:cNvPr id="${index + 1}" name="image${index + 1}.jpg"/><pic:cNvPicPr/>""" +
                    """</pic:nvPicPr><pic:blipFill>""" +
                    """<a:blip r:embed="rId${index + 1}"/><a:stretch><a:fillRect/></a:stretch>""" +
                    """</pic:blipFill><pic:spPr>""" +
                    """<a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm>""" +
                    """<a:prstGeom prst="rect"><a:avLst/></a:prstGeom>""" +
                    """</pic:spPr></pic:pic></a:graphicData></a:graphic>""" +
                    """</wp:inline></w:drawing></w:r></w:p>"""
            )
            if (index < items.size - 1) {
                append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
            }
        }

        append(
            """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>""" +
                """<w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="720" w:footer="720" w:gutter="0"/>""" +
                """</w:sectPr></w:body></w:document>"""
        )
    }

    private fun imageSize(width: Int, height: Int): Pair<Long, Long> {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val maxW = 6_100_000L
        val maxH = 8_500_000L
        var cx = maxW
        var cy = cx * h / w
        if (cy > maxH) {
            cy = maxH
            cx = cy * w / h
        }
        return cx to cy
    }

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
