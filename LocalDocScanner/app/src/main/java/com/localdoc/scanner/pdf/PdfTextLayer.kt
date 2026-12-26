package com.localdoc.scanner.pdf

import android.content.Context
import com.localdoc.scanner.ocr.OcrLayout
import com.localdoc.scanner.ocr.OcrTextBox
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.InputStream

/** Append invisible text to the original pages; never rasterize their visible content. */
object PdfTextLayer {
    /** Native text protects only its occupied region, never an entire scanned page.
     * Conservatively keep an existing run when OCR overlaps it; do not guess character positions.
     */
    internal fun uncovered(existing: PdfPageText, boxes: List<OcrTextBox>): List<OcrTextBox> =
        boxes.filter(OcrLayout::valid).filter { box ->
            existing.glyphs.none { glyph ->
                val meaningful = existing.text.substring(glyph.start, glyph.end).any { !it.isWhitespace() }
                val horizontal = minOf(box.right, glyph.right) - maxOf(box.left, glyph.left)
                val vertical = minOf(box.bottom, glyph.bottom) - maxOf(box.top, glyph.top)
                meaningful && horizontal > 0f && vertical > minOf(box.bottom-box.top, glyph.bottom-glyph.top)*.25f
            }
        }

    fun append(context: Context, source: File, output: File, pages: Map<Int, List<OcrTextBox>>, signatureConsent:Boolean=false) =
        context.assets.open("fonts/LXGWWenKai-Regular.ttf").use { append(source, output, pages, it, signatureConsent) }

    internal fun append(source: File, output: File, pages: Map<Int, List<OcrTextBox>>, fontInput: InputStream, signatureConsent:Boolean=false) {
        require(source.canonicalFile != output.canonicalFile && !output.exists()) { "请使用新的副本文件" }
        PDDocument.load(source, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            require(doc.currentAccessPermission.isOwnerPermission || doc.currentAccessPermission.canModify()) { "此PDF不允许添加文字层" }
            require(doc.signatureDictionaries.isEmpty() || signatureConsent) { "此PDF有数字签名，请先确认修改副本会影响签名" }
            require(pages.keys.all { it in 0 until doc.numberOfPages }) { "文字层页码无效" }
            val font = PDType0Font.load(doc, fontInput, true)
            pages.forEach { (index, boxes) ->
                // A footer/title must not hide image-only body text. The same spatial
                // guard is used here and by the task, including on repeated processing.
                val valid=uncovered(extractPageText(doc,index),boxes)
                if(valid.isEmpty()) return@forEach
                val page=doc.getPage(index); val geometry=PdfPageGeometry(page)
                PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true).use { stream ->
                    stream.saveGraphicsState()
                    stream.transform(geometry.displayToPdf)
                    valid.forEach { line ->
                        val text=line.text.replace('\t',' ').filter { it >= ' ' && it != '\u007f' }
                        require(text.codePoints().allMatch { font.hasGlyph(it) }) { "第${index+1}页含字体不支持的字符，请先校订" }
                        if(text.isEmpty()) return@forEach
                        val height=(line.bottom-line.top)*geometry.height
                        val size=height.coerceAtLeast(1f)
                        val width=font.getStringWidth(text)/1000f*size
                        stream.beginText(); stream.setFont(font,size)
                        stream.setRenderingMode(RenderingMode.NEITHER)
                        stream.setHorizontalScaling(((line.right-line.left)*geometry.width/width.coerceAtLeast(.01f)*100f).coerceAtLeast(.01f))
                        stream.setTextMatrix(Matrix.getTranslateInstance(line.left*geometry.width,(1f-line.bottom)*geometry.height+height*.15f))
                        stream.showText(text); stream.endText()
                    }
                    stream.restoreGraphicsState()
                }
            }
            output.parentFile?.mkdirs()
            try { doc.save(output) } catch(e:Exception) { output.delete(); throw e }
        }
    }
}
