package com.localdoc.scanner.jobs

import com.localdoc.scanner.model.FileKind
import org.junit.Assert.*
import org.junit.Test

class WorkflowRulesTest {
    @Test fun validImageAndPdfChains() {
        WorkflowRules.validate(FileKind.IMAGE,listOf(WorkflowStep("image_edit",filter="BLACK_WHITE"),WorkflowStep("images_to_pdf"),WorkflowStep("pdf_text_layer"),WorkflowStep("pdf_compress")))
        WorkflowRules.validate(FileKind.PDF,listOf(WorkflowStep("pdf_to_images"),WorkflowStep("image_edit"),WorkflowStep("images_to_pdf")))
    }
    @Test fun incompatibleAndTerminalChainsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {WorkflowRules.validate(FileKind.IMAGE,listOf(WorkflowStep("pdf_compress")))}
        assertThrows(IllegalArgumentException::class.java) {WorkflowRules.validate(FileKind.PDF,listOf(WorkflowStep("pdf_text"),WorkflowStep("pdf_compress")))}
        assertThrows(IllegalArgumentException::class.java) {WorkflowRules.validate(FileKind.PDF,List(9) {WorkflowStep("pdf_compress")})}
    }
    @Test fun correctionsNeedCorrespondingBoxesAndKeepOriginalImmutable() {
        val original=com.localdoc.scanner.ocr.OcrTextBox("40",.1f,.1f,.3f,.2f)
        val page=ReviewPage("TEST",0,"40",emptyMap(),emptyList(),sourceBoxes=listOf(original))
        assertEquals("41",ReviewPdfExport.boxes(page,listOf("41")).single().text)
        assertEquals("40",page.sourceBoxes!!.single().text)
        assertThrows(IllegalArgumentException::class.java) {ReviewPdfExport.boxes(page.copy(raw="different"),listOf("changed"))}
    }
}
