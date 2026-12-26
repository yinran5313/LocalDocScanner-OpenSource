package com.localdoc.scanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import androidx.test.platform.app.InstrumentationRegistry
import com.localdoc.scanner.ui.home.ToolGrid
import com.localdoc.scanner.ui.theme.LocalDocScannerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Exercises the actual toolbox entry, instead of directly constructing a tool screen. */
class V521ToolEntryTest {
    @get:Rule val compose=createComposeRule()
    private fun screenshot(name:String) {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val target=File(context.filesDir,"v521-proof/$name.png").apply {parentFile!!.mkdirs()}
        target.outputStream().use {compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    @Test fun pdfDescriptionRowsHaveSeparateSpaceAndClickTheCorrectTool() {
        var selected=""
        compose.setContent {LocalDocScannerTheme {Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {ToolGrid({selected=it.id})}}}
        compose.onNodeWithText("PDF添加文字层").performScrollTo().assertIsDisplayed()
        screenshot("pdf-entries")
        compose.onNodeWithText("PDF添加文字层").performClick()
        compose.runOnIdle {assertEquals("The visible entry must open the PDF text-layer tool", "pdf_text_layer",selected)}
        compose.onNodeWithText("证书数字签名").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {assertEquals("pdf_sign",selected)}
        compose.onNodeWithText("PDF添加文字层").performScrollTo()
        val first=compose.onNodeWithText("PDF添加文字层").fetchSemanticsNode().boundsInRoot
        val second=compose.onNodeWithText("证书数字签名").fetchSemanticsNode().boundsInRoot
        assertTrue("Description rows must not overlap",first.bottom<=second.top)
    }
    @Test fun narrowDoubleFontSearchFindsClickablePdfLayerAndWorkflow() {
        var selected=""
        compose.setContent {CompositionLocalProvider(LocalDensity provides Density(1f,2f)) {LocalDocScannerTheme {
            Column(Modifier.requiredSize(280.dp,600.dp).verticalScroll(rememberScrollState())) {ToolGrid({selected=it.id})}
        }}}
        compose.onNode(hasSetTextAction()).performTextInput("文字层")
        compose.onNodeWithText("PDF添加文字层").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {assertEquals("pdf_text_layer",selected)}
        screenshot("search-layer-narrow")
        compose.onNode(hasSetTextAction()).performScrollTo().performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("快捷处理方案")
        compose.onNodeWithContentDescription("快捷处理方案").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {assertEquals("workflows",selected)}
    }
    @Test fun foldingAndReopeningPdfGroupKeepsEntryReachable() {
        var selected=""
        compose.setContent {LocalDocScannerTheme {Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {ToolGrid({selected=it.id})}}}
        compose.onNodeWithText("PDF 处理").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("PDF添加文字层").assertDoesNotExist()
        compose.onNodeWithText("PDF 处理").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("PDF添加文字层").performScrollTo().performClick()
        compose.runOnIdle {assertEquals("pdf_text_layer",selected)}
    }
}
