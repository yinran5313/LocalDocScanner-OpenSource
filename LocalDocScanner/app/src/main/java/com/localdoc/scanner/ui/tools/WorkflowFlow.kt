package com.localdoc.scanner.ui.tools

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.localdoc.scanner.ui.components.*
import com.localdoc.scanner.data.rememberToolState
import com.localdoc.scanner.jobs.*
import com.localdoc.scanner.model.FileKind
import com.localdoc.scanner.ui.AppViewModel
import com.localdoc.scanner.ui.ToolRequest

@Composable
internal fun WorkflowFlow(request:ToolRequest,vm:AppViewModel,onBack:()->Unit,onOpenDoc:(String)->Unit,modifier:Modifier) {
    val context=LocalContext.current;val store=remember {SavedWorkflows(context)}
    var saved by remember {mutableStateOf(store.all())}
    var id by rememberToolState(request,"workflow-id") {java.util.UUID.randomUUID().toString()}
    var name by rememberToolState(request,"workflow-name") {"我的处理方案"}
    val kind=if(request.files.all {it.extension.equals("pdf",true)}) FileKind.PDF else if(request.files.none {it.extension.equals("pdf",true)}) FileKind.IMAGE else FileKind.ANY
    var steps by rememberToolState(request,"workflow-steps") {if(kind==FileKind.PDF) listOf(WorkflowStep("pdf_text_layer"),WorkflowStep("pdf_compress")) else listOf(WorkflowStep("image_edit"),WorkflowStep("images_to_pdf"),WorkflowStep("pdf_text_layer"))}
    var consent by rememberToolState(request,"workflow-consent") {false}
    var review by remember {mutableStateOf<FlowOutcome?>(null)}
    var adding by remember {mutableStateOf(false)};var message by remember {mutableStateOf("")}
    val validation=runCatching {WorkflowRules.validate(kind,steps);require(kind!=FileKind.ANY) {"请分别选择图片或PDF，不能混合"}}
    ToolFlow(request,vm,onBack,onOpenDoc,modifier,runLabel="运行方案 · ${steps.size}步",runEnabled=validation.isSuccess && consent,
        resultExtra={outcome ->if(outcome.ocrReviewKeys.isNotEmpty()) TextButton({review=outcome}) {Text("对照原图校订并导出PDF")}},
        extraParameters={mapOf("workflowSteps" to ToolTasks.gson.toJson(steps),"workflowName" to ToolTasks.gson.toJson(name),"signatureConsent" to ToolTasks.gson.toJson(consent))},config={
            Text("连续处理会保留原件，每步有断点。运行前确认步骤，完成后预览并另存；需要手工签名或票据字段复核的操作请用对应工具。")
            Text("范围：本次所选全部文件，PDF默认全部页。输出可用设置中的默认目录，也可在结果页另存到指定位置。",style=MaterialTheme.typography.bodySmall)
            if(saved.isNotEmpty()) {
                Text("已保存的方案")
                saved.forEach {recipe -> Row(Modifier.fillMaxWidth()) {
                    TextButton({id=recipe.id;name=recipe.name;steps=recipe.steps;consent=false},Modifier.weight(1f)) {Text(recipe.name)}
                    TextButton({store.delete(recipe.id);saved=store.all()}) {Text("删除")}
                } }
            }
            OutlinedTextField(name,{name=it.take(60)},label={Text("方案名称")},modifier=Modifier.fillMaxWidth(),singleLine=true)
            steps.forEachIndexed {index,step ->
                Card(Modifier.fillMaxWidth()) {Column(Modifier.padding(10.dp)) {
                    Text("${index+1}. ${WorkflowRules.labels[step.toolId]}")
                    AdaptiveActions(listOf(
                        DockAction("上移",{steps=steps.toMutableList().apply {java.util.Collections.swap(this,index,index-1)}},style=ActionStyle.TEXT,enabled=index>0),
                        DockAction("下移",{steps=steps.toMutableList().apply {java.util.Collections.swap(this,index,index+1)}},style=ActionStyle.TEXT,enabled=index<steps.lastIndex),
                        DockAction("移除",{steps=steps.filterIndexed {i,_->i!=index}},style=ActionStyle.TEXT)))
                    if(step.toolId=="image_edit") {
                        AdaptiveActions(listOf("AUTO" to "自动","GRAY" to "灰度","BLACK_WHITE" to "黑白").map {(value,label) ->DockAction(if(step.filter==value) "✓ $label" else label,{steps=steps.toMutableList().apply {set(index,step.copy(filter=value))}},style=ActionStyle.TEXT)})
                    }
                    if(step.toolId=="pdf_compress") {
                        Text("压缩档：${listOf("小体积","均衡","清晰","高清")[step.quality]}")
                        Slider(step.quality.toFloat(),{value ->steps=steps.toMutableList().apply {set(index,step.copy(quality=value.toInt()))}},valueRange=0f..3f,steps=2)
                    }
                }}
            }
            Box {TextButton({adding=true},enabled=steps.size<8) {Text("＋ 添加步骤")}
                DropdownMenu(adding,{adding=false}) {WorkflowRules.labels.forEach {(key,label) -> DropdownMenuItem(text={Text(label)},onClick={steps=steps+WorkflowStep(key);consent=false;adding=false})}}
            }
            TextButton({runCatching {store.save(SavedWorkflow(id,name,steps));saved=store.all();message="方案已保存，下次选文件后可复用"}.onFailure {message=it.message.orEmpty()}},enabled=name.isNotBlank() && validation.isSuccess) {Text("保存方案")}
            Row {Checkbox(consent,{consent=it});Text("已核对步骤与参数；若含签名PDF，我了解修改副本会影响签名。")}
            validation.exceptionOrNull()?.let {Text(it.message ?: "步骤类型不兼容",color=MaterialTheme.colorScheme.error)}
            if(message.isNotBlank()) Text(message)
        })
    review?.let {outcome ->OcrReviewDialog(request,outcome.ocrReviewTaskId!!,outcome.ocrReviewKeys) {review=null}}
}
