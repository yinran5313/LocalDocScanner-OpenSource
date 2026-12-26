package com.localdoc.scanner.ui

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import androidx.test.platform.app.InstrumentationRegistry
import com.localdoc.scanner.model.TOOL_ENTRIES
import com.localdoc.scanner.ui.theme.LocalDocScannerTheme
import com.localdoc.scanner.ui.tools.*
import com.tom_roush.pdfbox.pdmodel.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class V522LayoutTest {
    @get:Rule val compose=createComposeRule()
    private val app get()=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private fun file():File {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(app)
        return File(app.cacheDir,"layout-${UUID.randomUUID()}.pdf").also {PDDocument().use {doc->doc.addPage(PDPage());doc.save(it)}}
    }
    @Test fun pdfLayerRunActionFitsNarrowDoubleFont() {
        val file=file()
        try {
            val request=ToolRequest(TOOL_ENTRIES.first {it.id=="pdf_text_layer"},listOf(file),listOf("TEST.pdf"))
            compose.setContent {CompositionLocalProvider(LocalDensity provides Density(1f,2f)) {LocalDocScannerTheme {Box(Modifier.requiredSize(280.dp,600.dp)) {PdfTextLayerFlow(request,AppViewModel(app),{},{},Modifier.fillMaxSize())}}}}
            compose.waitUntil(15000) {compose.onAllNodesWithText("添加文字层 · 1页").fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithText("添加文字层 · 1页").assertIsDisplayed().assertIsEnabled()
            File(app.filesDir,"v522-proof/layer-narrow.png").also {it.parentFile!!.mkdirs();it.outputStream().use {out ->compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,out)}}
            val frame=compose.onRoot().fetchSemanticsNode().boundsInRoot
            val action=compose.onNodeWithText("添加文字层 · 1页").fetchSemanticsNode().boundsInRoot
            org.junit.Assert.assertTrue(action.left>=frame.left && action.right<=frame.right)
        } finally {file.delete()}
    }
    @Test fun workflowStepsStayReachableOnNarrowDoubleFont() {
        val file=file()
        try {
            val request=ToolRequest(TOOL_ENTRIES.first {it.id=="workflows"},listOf(file),listOf("TEST.pdf"))
            compose.setContent {CompositionLocalProvider(LocalDensity provides Density(1f,2f)) {LocalDocScannerTheme {Box(Modifier.requiredSize(280.dp,600.dp)) {WorkflowFlow(request,AppViewModel(app),{},{},Modifier.fillMaxSize())}}}}
            compose.onNodeWithText("运行方案 · 2步").assertIsDisplayed().assertIsNotEnabled()
            compose.onNodeWithText("保存方案").performScrollTo().assertIsDisplayed()
            File(app.filesDir,"v522-proof/workflow-narrow.png").also {it.parentFile!!.mkdirs();it.outputStream().use {out ->compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,out)}}
        } finally {file.delete()}
    }
}
