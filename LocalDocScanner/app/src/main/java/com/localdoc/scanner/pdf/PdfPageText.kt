package com.localdoc.scanner.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlin.math.*

data class PdfGlyph(val start:Int,val end:Int,val left:Float,val top:Float,val right:Float,val bottom:Float)
data class PdfPageText(val text:String,val glyphs:List<PdfGlyph>) {
    fun nearest(x:Float,y:Float):Int? = glyphs.indices.minByOrNull { i -> val g=glyphs[i]
        val dx=maxOf(g.left-x,0f,x-g.right);val dy=maxOf(g.top-y,0f,y-g.bottom);dx*dx+dy*dy }
    fun selected(first:Int,last:Int):List<PdfGlyph> = if(glyphs.isEmpty()) emptyList() else glyphs.subList(minOf(first,last).coerceIn(glyphs.indices),maxOf(first,last).coerceIn(glyphs.indices)+1)
    fun copy(first:Int,last:Int):String {val range=selected(first,last);return if(range.isEmpty()) "" else text.substring(range.first().start,range.last().end)}
    fun matches(query:String):List<PdfGlyph> {
        if(query.isBlank()) return emptyList()
        val found=mutableListOf<PdfGlyph>();var from=0
        while(from<text.length) {val at=text.indexOf(query,from,true);if(at<0) break;found+=glyphs.filter {it.end>at && it.start<at+query.length};from=at+query.length}
        return found
    }
}

/** PDFBox's page-rotation-adjusted baseline plus text-direction advance, normalized to the CropBox. */
internal fun extractPageText(doc:PDDocument,index:Int):PdfPageText {
    require(doc.currentAccessPermission.canExtractContent()) { "此PDF限制文字提取" }
    val page=doc.getPage(index);val geometry=PdfPageGeometry(page)
    val text=StringBuilder();val glyphs=mutableListOf<PdfGlyph>()
    val stripper=object:PDFTextStripper() {
        override fun writeString(value:String,positions:List<TextPosition>) {
            positions.forEach { position ->
                val word=position.unicode.orEmpty();if(word.isEmpty()) return@forEach
                val angle=Math.toRadians((((page.rotation-position.dir)%360+360)%360).toDouble())
                val advanceX=cos(angle).toFloat()*position.widthDirAdj
                val advanceY=sin(angle).toFloat()*position.widthDirAdj
                val upX=sin(angle).toFloat()*position.heightDir.coerceAtLeast(1f)
                val upY=-cos(angle).toFloat()*position.heightDir.coerceAtLeast(1f)
                val xs=listOf(position.x,position.x+advanceX,position.x+upX,position.x+advanceX+upX)
                val ys=listOf(position.y,position.y+advanceY,position.y+upY,position.y+advanceY+upY)
                val start=text.length;text.append(word)
                val l=(xs.min()/geometry.width).coerceIn(0f,1f);val r=(xs.max()/geometry.width).coerceIn(0f,1f)
                val t=(ys.min()/geometry.height).coerceIn(0f,1f);val b=(ys.max()/geometry.height).coerceIn(0f,1f)
                if(r>l && b>t) glyphs+=PdfGlyph(start,text.length,l,t,r,b)
            }
        }
        override fun writeWordSeparator() {text.append(' ')}
        override fun writeLineSeparator() {text.append('\n')}
    }
    stripper.sortByPosition=true;stripper.startPage=index+1;stripper.endPage=index+1;stripper.getText(doc)
    return PdfPageText(text.toString(),glyphs)
}
