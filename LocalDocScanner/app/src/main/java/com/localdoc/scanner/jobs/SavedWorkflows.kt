package com.localdoc.scanner.jobs

import android.content.Context
import com.localdoc.scanner.model.FileKind
import com.localdoc.scanner.util.AtomicFiles
import java.io.File
import java.util.UUID

data class WorkflowStep(val toolId:String,val filter:String="AUTO",val quality:Int=1)
data class SavedWorkflow(val id:String=UUID.randomUUID().toString(),val name:String,val steps:List<WorkflowStep>)

object WorkflowRules {
    val labels=linkedMapOf("image_edit" to "图片增强","images_to_pdf" to "图片合并PDF","pdf_text_layer" to "PDF添加文字层","pdf_compress" to "PDF压缩","pdf_to_images" to "PDF转图片","pdf_text" to "提取文字")
    fun next(kind:FileKind,step:WorkflowStep):FileKind {
        require(step.quality in 0..3 && step.filter in setOf("ORIGINAL","AUTO","GRAY","BLACK_WHITE","COLOR_BOOST")) {"方案参数无效"}
        return when(step.toolId) {
            "image_edit" -> {require(kind==FileKind.IMAGE) {"图片增强需要图片"};FileKind.IMAGE}
            "images_to_pdf" -> {require(kind==FileKind.IMAGE) {"图片合并需要图片"};FileKind.PDF}
            "pdf_text_layer","pdf_compress" -> {require(kind==FileKind.PDF) {"${labels[step.toolId]}需要PDF"};FileKind.PDF}
            "pdf_to_images" -> {require(kind==FileKind.PDF);FileKind.IMAGE}
            "pdf_text" -> {require(kind==FileKind.PDF);FileKind.NONE}
            else -> error("方案含不支持的步骤")
        }
    }
    fun validate(kind:FileKind,steps:List<WorkflowStep>) {
        require(steps.size in 1..8) {"请设置1至8个步骤"}
        var current=kind;steps.forEach {current=next(current,it)}
    }
}

class SavedWorkflows(private val context:Context) {
    private fun root()=File(context.filesDir,"saved-workflows").apply {mkdirs()}
    fun all():List<SavedWorkflow> = root().listFiles().orEmpty().filter {it.extension=="json"}.mapNotNull {file ->runCatching {ToolTasks.gson.fromJson(file.readText(),SavedWorkflow::class.java)}.getOrNull()}.sortedBy {it.name}
    fun save(workflow:SavedWorkflow) {
        require(workflow.id.matches(Regex("[a-zA-Z0-9-]+")) && workflow.name.isNotBlank() && workflow.name.length<=60 && workflow.steps.size in 1..8)
        AtomicFiles.text(File(root(),"${workflow.id}.json"),ToolTasks.gson.toJson(workflow))
    }
    fun delete(id:String) {require(id.matches(Regex("[a-zA-Z0-9-]+")));File(root(),"$id.json").delete()}
}
