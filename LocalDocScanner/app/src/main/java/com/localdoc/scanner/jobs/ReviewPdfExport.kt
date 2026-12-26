package com.localdoc.scanner.jobs

import android.content.Context
import com.localdoc.scanner.export.*
import com.localdoc.scanner.ocr.OcrTextBox
import com.localdoc.scanner.pdf.PdfTextLayer
import com.localdoc.scanner.output.OutputHistoryStore
import com.localdoc.scanner.util.AtomicFiles
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Uses the existing receipts and their exact source geometry, never silently re-runs OCR. */
internal object ReviewPdfExport {
    fun boxes(page:ReviewPage, corrected:List<String>?):List<OcrTextBox> {
        val boxes=page.sourceBoxes.orEmpty()
        if(corrected==null) return boxes
        val original=page.raw.lines()
        require(corrected.size==original.size) { "校订行数与原回执不同，请重新打开校订页" }
        val changed=corrected!=original
        if(!changed) return boxes
        require(boxes.size==original.size && boxes.map {it.text}==original) { "原回执没有可对应的逐行坐标，本页只能导出文字副本" }
        return boxes.mapIndexed { i,box -> box.copy(text=corrected[i]) }
    }
    fun export(context:Context,job:String,keys:List<String>,edits:Map<String,List<String>>):File {
        val root=File(context.filesDir,"ocr-reviews/${UUID.randomUUID()}").apply {mkdirs()}
        val groups=keys.map {it to OcrReviewStore.load(context,job,it)}.groupBy {it.second.source}
        val outputs=mutableListOf<File>()
        groups.entries.forEachIndexed { groupIndex,(path,values) ->
            val source=File(path); require(source.isFile) { "原文件已缺失，不能重新生成文字层" }
            val target=File(root,"校订_${groupIndex+1}.pdf")
            if(source.extension.equals("pdf",true)) {
                val layers=values.associate { (key,page) -> page.page to boxes(page,edits[key]) }
                val consent=runCatching {ToolTasks.gson.fromJson(ToolTasks.spec(context,job).parameters["signatureConsent"] ?: "false",Boolean::class.java)}.getOrDefault(false)
                AtomicFiles.write(target) {PdfTextLayer.append(context,source,it,layers,consent)}
            } else {
                val pages=values.map { (key,page) -> SearchablePdfPage(source,(edits[key] ?: page.raw.lines()).joinToString("\n"),boxes(page,edits[key])) }
                AtomicFiles.write(target) { temp -> temp.outputStream().use {check(SearchablePdfExporter.export(context,pages,it,PdfExporter.PageSize.FIT_IMAGE)) { "PDF文字层生成失败" }} }
            }
            outputs+=target
        }
        require(outputs.isNotEmpty()) { "没有可导出的识别页" }
        val result=if(outputs.size==1) outputs.first() else File(root,"校订PDF合集.zip").also {zip ->
            AtomicFiles.write(zip) { part -> ZipOutputStream(part.outputStream()).use { out -> outputs.forEach { file -> out.putNextEntry(ZipEntry(file.name));file.inputStream().use {it.copyTo(out)};out.closeEntry() } } }
        }
        OutputHistoryStore.recordGenerated(context,result,OutputHistoryStore.mimeFor(result))
        return result
    }
}
