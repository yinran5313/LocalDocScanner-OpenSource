package com.localdoc.scanner.jobs

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import com.localdoc.scanner.model.TOOL_ENTRIES
import com.localdoc.scanner.ocr.*
import com.localdoc.scanner.ui.ToolRequest
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class V521PdfEdgeAuditTest {
    private val app get()=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun scannedPageWithOnlyExistingPageNumberStillNeedsBodyOcr()=runBlocking<Unit> {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(app)
        val id=UUID.randomUUID().toString()
        val source=File(app.cacheDir,"TEST-scan-footer-$id.pdf")
        val bitmap=Bitmap.createBitmap(600,800,Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {drawColor(Color.WHITE);drawText("SCANNED BODY",60f,180f,Paint(Paint.ANTI_ALIAS_FLAG).apply {color=Color.BLACK;textSize=36f})}
        try {PDDocument().use {doc ->val page=PDPage(PDRectangle(600f,800f));doc.addPage(page);val image=JPEGFactory.createFromImage(doc,bitmap)
            PDPageContentStream(doc,page).use {stream ->stream.drawImage(image,0f,0f,600f,800f);stream.beginText();stream.setFont(PDType1Font.HELVETICA,10f);stream.newLineAtOffset(300f,20f);stream.showText("1");stream.endText()};doc.save(source)
        }} finally {bitmap.recycle()}
        val proof=File(app.filesDir,"v521-audit").apply {mkdirs()};source.copyTo(File(proof,"scan-footer-source.pdf"),overwrite=true)
        var calls=0
        val engine=object:OcrEngine {override val available=true;override val label="TEST";override suspend fun recognize(bitmap:Bitmap,precise:Boolean):OcrOutcome {calls++;return OcrOutcome("SCANNED BODY",1,0,0,listOf(OcrTextBox("SCANNED BODY",.1f,.17f,.7f,.24f)))}}
        try {
            val hash=ToolCheckpoints.hash(source)
            val spec=ToolTaskSpec(id,ToolRequest(TOOL_ENTRIES.first {it.id=="pdf_text_layer"},listOf(source),listOf("TEST扫描正文加页码.pdf")),emptyMap(),emptyMap())
            val result=ToolTaskProcessor(app,spec,null) {_,_,_->}.also {it.recognizerForTest=engine}.run()
            result.files.single().copyTo(File(proof,"scan-footer-output.pdf"),overwrite=true)
            val text=PDDocument.load(result.files.single()).use {PDFTextStripper().getText(it)}
            File(proof,"scan-footer-result.txt").writeText("OCR calls=$calls\nExtracted=$text\nOriginal unchanged=${hash==ToolCheckpoints.hash(source)}")
            assertTrue("A page number must not hide the scanned body: OCR calls=$calls; extracted=$text",calls>0 && text.contains("SCANNED BODY"))
            assertEquals(hash,ToolCheckpoints.hash(source))
        } finally {source.delete();ToolTasks.dir(app,id).deleteRecursively()}
    }
}
