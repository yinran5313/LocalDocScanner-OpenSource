package com.localdoc.scanner.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import androidx.test.platform.app.InstrumentationRegistry
import com.localdoc.scanner.model.TOOL_ENTRIES
import com.localdoc.scanner.ui.home.ToolGrid
import com.localdoc.scanner.ui.home.shortToolLabel
import com.localdoc.scanner.ui.theme.LocalDocScannerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class V521AllToolAuditTest {
    @get:Rule val compose=createComposeRule()
    private fun audit(width:Int,height:Int,font:Float,name:String) {
        var selected=""
        compose.setContent {CompositionLocalProvider(LocalDensity provides Density(1f,font)) {LocalDocScannerTheme {
            Column(Modifier.requiredSize(width.dp,height.dp).verticalScroll(rememberScrollState())) {ToolGrid({selected=it.id})}
        }}}
        val rows=mutableListOf("tool_id,label,expected,actual,result")
        val failures=mutableListOf<String>()
        for(tool in TOOL_ENTRIES) {
            compose.runOnIdle {selected=""}
            val result=runCatching {
                compose.onNode(hasSetTextAction()).performScrollTo().performTextClearance()
                compose.onNode(hasSetTextAction()).performTextInput(tool.label)
                compose.waitForIdle()
                val matcher=(hasText(tool.label) or hasText(shortToolLabel(tool))) and !hasSetTextAction()
                compose.onNode(matcher).performScrollTo()
                compose.waitForIdle()
                compose.waitUntil(5000) {runCatching {compose.onNode(matcher).assertIsDisplayed();true}.getOrDefault(false)}
                compose.onNode(matcher).assertIsDisplayed().performClick()
                compose.runOnIdle {assertEquals(tool.id,selected)}
            }
            rows+="${tool.id},${tool.label},${tool.id},$selected,${if(result.isSuccess) "PASS" else "FAIL"}"
            result.exceptionOrNull()?.let {
                failures+="${tool.id}: ${it.message}"
                val app=InstrumentationRegistry.getInstrumentation().targetContext
                val proof=File(app.filesDir,"v521-audit/$name-${tool.id}").apply {parentFile!!.mkdirs()}
                File(proof.path+".txt").writeText(compose.onRoot().printToString())
                File(proof.path+".png").outputStream().use {out ->compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,out)}
            }
        }
        val app=InstrumentationRegistry.getInstrumentation().targetContext
        File(app.filesDir,"v521-audit/$name.csv").apply {parentFile!!.mkdirs();writeText(rows.joinToString("\n"))}
        assertTrue(failures.joinToString("\n"),failures.isEmpty())
    }
    @Test fun allEntriesPortrait()=audit(400,800,1f,"entries-portrait")
    @Test fun allEntriesNarrowDoubleFont()=audit(280,600,2f,"entries-narrow")
    @Test fun allEntriesLandscape()=audit(800,360,1f,"entries-landscape")
}
