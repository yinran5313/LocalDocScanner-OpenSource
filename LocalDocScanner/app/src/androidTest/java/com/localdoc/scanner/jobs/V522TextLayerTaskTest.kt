package com.localdoc.scanner.jobs

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import com.localdoc.scanner.model.TOOL_ENTRIES
import com.localdoc.scanner.ocr.*
import com.localdoc.scanner.ui.ToolRequest
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class V522TextLayerTaskTest {
    private val app get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture(name:String):File {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(app)
        val file=File(app.cacheDir,name)
        val bitmap=Bitmap.createBitmap(900,1200,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap);canvas.drawColor(Color.WHITE)
        val font=Typeface.createFromAsset(app.assets,"fonts/LXGWWenKai-Regular.ttf")
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=Color.BLACK;textSize=60f;typeface=font}
        canvas.drawText("拾页测试 TEST 123",60f,180f,paint);canvas.drawText("金额 40.00",60f,320f,paint)
        try {PDDocument().use {doc ->val page=PDPage(PDRectangle(600f,800f));doc.addPage(page);val image=JPEGFactory.createFromImage(doc,bitmap);PDPageContentStream(doc,page).use {it.drawImage(image,0f,0f,600f,800f)};doc.save(file)}} finally {bitmap.recycle()}
        return file
    }
    @Test fun realMediumCreatesSearchablePdfWithoutChangingVisiblePage()=runBlocking<Unit> {
        val source=fixture("layer-real-test.pdf");val hash=ToolCheckpoints.hash(source);val id=UUID.randomUUID().toString()
        try {
            val spec=ToolTaskSpec(id,ToolRequest(TOOL_ENTRIES.first {it.id=="pdf_text_layer"},listOf(source),listOf("TEST.pdf")),emptyMap(),emptyMap())
            val result=ToolTaskProcessor(app,spec,null) {_,_,_->}.run()
            val text=PDDocument.load(result.files.single()).use {PDFTextStripper().getText(it)}
            assertTrue(text,text.contains("123"));assertTrue(text,text.contains("40"));assertEquals(hash,ToolCheckpoints.hash(source))
            val proof=File(app.filesDir,"v522-proof").apply {mkdirs()};source.copyTo(File(proof,"medium-source.pdf"),overwrite=true);result.files.single().copyTo(File(proof,"medium-output.pdf"),overwrite=true)
        } finally {source.delete();ToolTasks.dir(app,id).deleteRecursively()}
    }
    @Test fun receiptResumeAndCorrectedPdfReuseOcr()=runBlocking<Unit> {
        val source=fixture("layer-resume-test.pdf");val id=UUID.randomUUID().toString();var calls=0
        val engine=object:OcrEngine {
            override val available=true;override val label="TEST"
            override suspend fun recognize(bitmap:Bitmap,precise:Boolean):OcrOutcome {calls++;return OcrOutcome("40",1,0,0,listOf(OcrTextBox("40",.1f,.2f,.3f,.3f)))}
        }
        try {
            val request=ToolRequest(TOOL_ENTRIES.first {it.id=="pdf_text_layer"},listOf(source),listOf("TEST.pdf"))
            val spec=ToolTaskSpec(id,request,emptyMap(),emptyMap())
            fun processor()=ToolTaskProcessor(app,spec,null) {_,_,_->}.also {it.recognizerForTest=engine}
            val result=processor().run();processor().run();assertEquals(1,calls)
            val original=ToolCheckpoints.hash(source)
            val reviewed=ReviewPdfExport.export(app,id,result.ocrReviewKeys,mapOf("ocr:0:0" to listOf("41")))
            PDDocument.load(reviewed).use {assertTrue(PDFTextStripper().getText(it).contains("41"))}
            assertEquals("40",OcrReviewStore.load(app,id,"ocr:0:0").raw);assertEquals(original,ToolCheckpoints.hash(source))
        } finally {source.delete();ToolTasks.dir(app,id).deleteRecursively()}
    }
    @Test fun workflowPersistsStagesAndReusesCompletedOutputs()=runBlocking<Unit> {
        val source=fixture("workflow-test.pdf");val original=ToolCheckpoints.hash(source);val id=UUID.randomUUID().toString()
        try {
            val steps=listOf(WorkflowStep("pdf_compress"),WorkflowStep("pdf_text_layer"),WorkflowStep("pdf_compress"))
            val spec=ToolTaskSpec(id,ToolRequest(TOOL_ENTRIES.first {it.id=="workflows"},listOf(source),listOf("TEST.pdf")),mapOf("workflowSteps" to ToolTasks.gson.toJson(steps),"signatureConsent" to "true"),emptyMap())
            var calls=0
            val engine=object:OcrEngine {override val available=true;override val label="TEST";override suspend fun recognize(bitmap:Bitmap,precise:Boolean):OcrOutcome {calls++;return OcrOutcome("40",1,0,0,listOf(OcrTextBox("40",.1f,.2f,.3f,.3f)))}}
            fun processor()=ToolTaskProcessor(app,spec,null) {_,_,_->}.also {it.recognizerForTest=engine}
            val result=processor().run()
            val first=result.files.single();val digest=ToolCheckpoints.hash(first);val modified=first.lastModified()
            val again=processor().run().files.single()
            assertEquals(1,calls);assertEquals(1,result.ocrReviewKeys.size)
            val corrected=ReviewPdfExport.export(app,id,result.ocrReviewKeys,mapOf(result.ocrReviewKeys.single() to listOf("41")))
            PDDocument.load(corrected).use {assertTrue(PDFTextStripper().getText(it).contains("41"))}
            assertEquals(digest,ToolCheckpoints.hash(again));assertEquals(modified,again.lastModified());assertEquals(original,ToolCheckpoints.hash(source))
            val store=SavedWorkflows(app);val recipe=SavedWorkflow(name="TEST_$id",steps=steps);store.save(recipe);assertTrue(store.all().any {it==recipe});store.delete(recipe.id)
        } finally {source.delete();ToolTasks.root(app).listFiles().orEmpty().filter {it.name.startsWith(id)}.forEach {it.deleteRecursively()}}
    }
}
