package com.localdoc.scanner.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.localdoc.scanner.pdf.*
import com.localdoc.scanner.ui.theme.LocalDocScannerTheme
import com.localdoc.scanner.ui.tools.PdfReader
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class V522ReaderTest {
    @get:Rule val compose=createComposeRule()
    private val app get()=InstrumentationRegistry.getInstrumentation().targetContext
    private fun fixture():File {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(app)
        val file=File(app.cacheDir,"reader-${UUID.randomUUID()}.pdf")
        PDDocument().use {doc ->repeat(3) {index ->val page=PDPage(PDRectangle(600f,800f));doc.addPage(page);PDPageContentStream(doc,page).use {it.beginText();it.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA,36f);it.newLineAtOffset(40f,680f);it.showText("TARGET${index+1}");it.endText()}}
            val outline=com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline();doc.documentCatalog.documentOutline=outline
            outline.addLast(com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem().apply {title="TEST第三章";setDestination(doc.getPage(2))});doc.save(file)}
        return file
    }
    @Test fun pageLongPressHandlesCopyAndRealHighlightExport() {
        val file=fixture();val before=com.localdoc.scanner.jobs.ToolCheckpoints.hash(file)
        try {
            compose.setContent {LocalDocScannerTheme {PdfReader(file,Modifier.fillMaxSize())}}
            compose.waitUntil(20000) {compose.onAllNodesWithTag("pdf-text-layer-0").fetchSemanticsNodes().isNotEmpty()}
            compose.waitForIdle()
            compose.onNodeWithTag("pdf-text-layer-0").performTouchInput {longClick(Offset(width*.12f,height*.14f))}
            compose.waitUntil(10000) {compose.onAllNodesWithText("复制").fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithTag("pdf-selection-start").assertExists();compose.onNodeWithTag("pdf-selection-end").assertExists()
            compose.onNodeWithTag("pdf-selection-end").performTouchInput {swipe(center,center+Offset(90f,0f),600)}
            val proof=File(app.filesDir,"v522-proof/reader-selection.png").apply {parentFile!!.mkdirs()}
            proof.outputStream().use {compose.onNodeWithTag("pdf-pages").captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
            compose.onNodeWithText("复制").performClick()
            compose.onNodeWithText("已复制").assertExists()
            val clip=(app.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.text.toString().trim()
            assertTrue(clip,clip.isNotBlank() && "TARGET1".contains(clip))
            compose.onNodeWithText("高亮副本").performClick()
            compose.waitUntil(15000) {compose.onAllNodesWithText("标记副本").fetchSemanticsNodes().isNotEmpty()}
            assertEquals(before,com.localdoc.scanner.jobs.ToolCheckpoints.hash(file))
        } finally {file.delete()}
    }
    @Test fun outlineBookmarkAndReadingPositionSurviveReaderReopen() {
        val file=fixture();var show by mutableStateOf(true)
        try {
            compose.setContent {LocalDocScannerTheme {if(show) PdfReader(file,Modifier.fillMaxSize())}}
            compose.waitUntil(20000) {compose.onAllNodesWithText("1 / 3 页").fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithContentDescription("目录 / 书签").performClick()
            compose.waitUntil(10000) {compose.onAllNodesWithText("TEST第三章").fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithText("TEST第三章").performClick()
            compose.waitUntil(10000) {compose.onAllNodesWithText("3 / 3 页").fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithContentDescription("目录 / 书签").performClick();compose.onNodeWithText("书签",substring=false).performClick();compose.onNodeWithText("保存当前页书签").performClick()
            compose.waitUntil(5000) {PdfReadingStore(app,file).bookmarks().any {it.page==2}}
            compose.onNodeWithText("缩略图",substring=false).performClick();compose.onNodeWithContentDescription("跳转第3页").performClick()
            compose.waitUntil(5000) {PdfReadingStore(app,file).position().page==2}
            compose.onNodeWithTag("pdf-pages").performTouchInput {pinch(Offset(center.x-40,center.y),Offset(center.x+40,center.y),Offset(center.x-90,center.y),Offset(center.x+90,center.y),600)}
            compose.waitUntil(5000) {PdfReadingStore(app,file).position().zoom>1.5f}
            val expected=PdfReadingStore(app,file).position()
            compose.runOnIdle {show=false};compose.waitForIdle();compose.runOnIdle {show=true}
            compose.waitUntil(20000) {compose.onAllNodesWithText("3 / 3 页").fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithTag("pdf-pages").assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription,"缩放${(expected.zoom*100).toInt()}%"))
        } finally {file.delete()}
    }
}
