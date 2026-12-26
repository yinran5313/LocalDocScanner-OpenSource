package com.localdoc.scanner.pdf

import com.localdoc.scanner.ocr.OcrTextBox
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PdfTextLayerTest {
    @Test fun appendKeepsImagesAnnotationsCropRotationAndTextCoordinates() {
        val root=File("build/test-proof/text-layer").apply {mkdirs()}
        for(rotation in listOf(0,90,180,270)) {
            val source=File(root,"source-$rotation.pdf");val output=File(root,"output-$rotation.pdf");output.delete()
            PDDocument().use {doc ->
                val page=PDPage(PDRectangle(700f,900f));page.cropBox=PDRectangle(50f,70f,500f,700f);page.rotation=rotation;doc.addPage(page)
                val image=javaClass.getResourceAsStream("/searchable-pdf-page.jpg")!!.use {PDImageXObject(doc,it,COSName.DCT_DECODE,320,480,8,PDDeviceRGB.INSTANCE)}
                PDPageContentStream(doc,page).use {it.drawImage(image,50f,70f,500f,700f)}
                page.annotations.add(PDAnnotationText().apply {rectangle=PDRectangle(100f,100f,20f,20f);contents="TEST_NOTE"})
                doc.save(source)
            }
            val original=source.readBytes()
            val line=OcrTextBox("中文 TEST 123",.2f,.3f,.8f,.4f)
            File("src/main/assets/fonts/LXGWWenKai-Regular.ttf").inputStream().use {PdfTextLayer.append(source,output,mapOf(0 to listOf(line)),it)}
            assertArrayEquals(original,source.readBytes())
            PDDocument.load(output).use {doc ->
                val page=doc.getPage(0)
                assertEquals(rotation,page.rotation);assertEquals(50f,page.cropBox.lowerLeftX,.01f)
                assertEquals("TEST_NOTE",page.annotations.single().contents)
                assertTrue(PDFTextStripper().getText(doc).contains("中文 TEST 123"))
                val text=extractPageText(doc,0)
                assertTrue(text.text.contains("中文"));assertTrue(text.glyphs.isNotEmpty())
                assertEquals(.2f,text.glyphs.minOf {it.left},.035f)
                assertEquals(.8f,text.glyphs.maxOf {it.right},.035f)
                assertTrue(text.glyphs.all {it.top in .27f.. .43f && it.bottom in .27f.. .43f})
                val copied=text.copy(0,text.glyphs.lastIndex)
                assertTrue(copied.contains("123"))
                assertTrue(text.matches("TEST").isNotEmpty())
            }
            PDDocument.load(source).use {before -> PDDocument.load(output).use {after ->
                val a=before.getPage(0).resources.xObjectNames.first();val b=after.getPage(0).resources.xObjectNames.first()
                assertArrayEquals(before.getPage(0).resources.getXObject(a).cosObject.createRawInputStream().readBytes(),after.getPage(0).resources.getXObject(b).cosObject.createRawInputStream().readBytes())
            }}
            val repeated=File(root,"repeated-$rotation.pdf");repeated.delete()
            File("src/main/assets/fonts/LXGWWenKai-Regular.ttf").inputStream().use {PdfTextLayer.append(output,repeated,mapOf(0 to listOf(line)),it)}
            PDDocument.load(repeated).use {doc ->
                assertEquals(1,Regex("TEST 123").findAll(PDFTextStripper().getText(doc)).count())
            }
        }
    }

    @Test fun sparseNativeTextKeepsUncoveredBodyAndRepeatedRunsDoNotDuplicate() {
        // Independent fixture: does not depend on the rotation test's output.
        val dir=kotlin.io.path.createTempDirectory("layer-existing").toFile()
        try {
            val input=File(dir,"text.pdf")
            PDDocument().use {doc -> val page=PDPage();doc.addPage(page);PDPageContentStream(doc,page).use {stream ->stream.beginText();stream.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA,12f);stream.newLineAtOffset(50f,700f);stream.showText("EXISTING");stream.endText()};doc.save(input)}
            val out=File(dir,"new.pdf")
            val font=File("src/main/assets/fonts/LXGWWenKai-Regular.ttf")
            val original=input.readBytes()
            val body=OcrTextBox("NEW BODY",.1f,.4f,.6f,.48f)
            font.inputStream().use {PdfTextLayer.append(input,out,mapOf(0 to listOf(body)),it)}
            PDDocument.load(out).use {doc ->
                val text=PDFTextStripper().getText(doc)
                assertTrue(text.contains("EXISTING"));assertTrue(text.contains("NEW BODY"))
            }
            val repeated=File(dir,"repeated.pdf")
            font.inputStream().use {PdfTextLayer.append(out,repeated,mapOf(0 to listOf(body)),it)}
            PDDocument.load(repeated).use {doc ->
                val text=PDFTextStripper().getText(doc)
                assertEquals(1,Regex("NEW BODY").findAll(text).count())
                assertEquals(1,Regex("EXISTING").findAll(text).count())
            }
            assertArrayEquals(original,input.readBytes())
            assertThrows(IllegalArgumentException::class.java) {font.inputStream().use {PdfTextLayer.append(input,input,emptyMap(),it)}}
        } finally {dir.deleteRecursively()}
    }
}
