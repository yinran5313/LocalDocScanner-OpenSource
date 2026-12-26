package com.localdoc.scanner.ui.tools

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.localdoc.scanner.data.rememberToolState
import com.localdoc.scanner.jobs.ToolTasks
import com.localdoc.scanner.pdf.PdfReadSession
import com.localdoc.scanner.ui.AppViewModel
import com.localdoc.scanner.ui.ToolRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PdfTextLayerFlow(request:ToolRequest,vm:AppViewModel,onBack:()->Unit,onOpenDoc:(String)->Unit,modifier:Modifier) {
    var pages by rememberToolState(request,"layer-pages") { "" }
    var count by remember { mutableIntStateOf(0) }
    var signed by remember(request) { mutableStateOf(false) }
    var allowed by remember(request) { mutableStateOf(false) }
    var error by remember(request) { mutableStateOf("") }
    var consent by rememberToolState(request,"layer-consent") { false }
    var review by remember { mutableStateOf<com.localdoc.scanner.jobs.FlowOutcome?>(null) }
    LaunchedEffect(request) {
        try { withContext(Dispatchers.IO) { PdfReadSession.open(request.files.first()).use { signed=it.signatureCount>0;allowed=it.canCreateWorkingCopy } } }
        catch(e:Exception) { if(e is kotlinx.coroutines.CancellationException) throw e;error=e.message.orEmpty() }
    }
    ToolFlow(request,vm,onBack,onOpenDoc,modifier,runLabel="添加文字层 · ${count}页",runEnabled=allowed && count>0 && (!signed || consent),
        config={
            Text("保留原页面、尺寸和批注，只在副本里增加看不见的文字。已有有效文字的页面自动跳过，图片页使用内置medium识别。")
            PageScopePicker(request.files.first(),pages,{pages=it},{count=it})
            if(signed) { Text("此文件有数字签名。修改副本可能使签名失效，签名原件保留。",color=MaterialTheme.colorScheme.error)
                Row { Checkbox(consent,{consent=it});Text("我了解，继续生成副本") } }
            if(!allowed) Text("正在检查修改权限；权限不足时请先用有权限的密码解锁。")
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
        },extraParameters={mapOf("pages" to ToolTasks.gson.toJson(pages),"signatureConsent" to ToolTasks.gson.toJson(consent))},
        resultExtra={outcome -> if(!outcome.ocrReviewKeys.isNullOrEmpty()) TextButton({review=outcome}) {Text("对照原图校订并重新生成PDF")} })
    review?.let { result -> OcrReviewDialog(request,result.ocrReviewTaskId!!,result.ocrReviewKeys.orEmpty()) {review=null} }
}
