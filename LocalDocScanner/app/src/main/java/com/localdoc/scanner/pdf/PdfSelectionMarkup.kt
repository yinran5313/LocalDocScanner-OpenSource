package com.localdoc.scanner.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.color.*
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import java.io.File

internal object PdfSelectionMarkup {
    fun write(source:File,target:File,pageIndex:Int,glyphs:List<PdfGlyph>,underline:Boolean) {
        require(source.canonicalFile!=target.canonicalFile && !target.exists() && glyphs.isNotEmpty())
        PDDocument.load(source).use {doc ->
            require(doc.currentAccessPermission.canModifyAnnotations()) {"PDF限制批注修改"}
            require(doc.signatureDictionaries.isEmpty()) {"此PDF有数字签名，请先在PDF编辑中确认副本修改后再标记"}
            val page=doc.getPage(pageIndex);val geometry=PdfPageGeometry(page)
            val quads=glyphs.flatMap {g -> geometry.quad(g.left,g.top,g.right-g.left,g.bottom-g.top).toList()}.toFloatArray()
            val annotation=PDAnnotationTextMarkup(if(underline) PDAnnotationTextMarkup.SUB_TYPE_UNDERLINE else PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT).apply {
                quadPoints=quads;rectangle=geometry.rectangle(quads);color=PDColor(floatArrayOf(1f,.84f,.12f),PDDeviceRGB.INSTANCE)
                contents=if(underline) "文字下划线" else "文字高亮";setPrinted(true)
            }
            page.annotations.add(annotation);annotation.constructAppearances(doc);target.parentFile?.mkdirs();doc.save(target)
        }
    }
}
