package com.localdoc.scanner.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.*
import com.localdoc.scanner.pdf.*

internal data class PdfSelectedText(val page:Int,val model:PdfPageText,val first:Int,val last:Int)

@Composable
internal fun PdfTextSelection(page:Int,model:PdfPageText,selection:PdfSelectedText?,query:String,onSelection:(PdfSelectedText?)->Unit,onEmpty:()->Unit,modifier:Modifier=Modifier) {
    var measured by remember {mutableStateOf(IntSize.Zero)}
    val current by rememberUpdatedState(selection)
    val change by rememberUpdatedState(onSelection)
    fun nearest(point:Offset)=model.nearest(point.x/measured.width.coerceAtLeast(1),point.y/measured.height.coerceAtLeast(1))
    Box(modifier.onSizeChanged {measured=it}.testTag("pdf-text-layer-$page")) {
        Canvas(Modifier.fillMaxSize().pointerInput(model,page) {
            detectDragGesturesAfterLongPress(onDragStart={point ->
                val index=nearest(point)
                if(index==null) onEmpty() else change(PdfSelectedText(page,model,index,index))
            },onDrag={event,_ ->
                val selected=current
                if(selected?.page==page) nearest(event.position)?.let {change(selected.copy(last=it));event.consume()}
            })
        }) {
            fun paint(g:PdfGlyph,color:Color) {drawRect(color,Offset(g.left*size.width,g.top*size.height),Size((g.right-g.left)*size.width,(g.bottom-g.top)*size.height))}
            model.matches(query).forEach {paint(it,Color(0x66FFC107))}
            if(selection?.page==page) model.selected(selection.first,selection.last).forEach {paint(it,Color(0x66357DE8))}
        }
        if(selection?.page==page) {
            listOf(true,false).forEach {start ->
                val selected=model.selected(selection.first,selection.last)
                val glyph=if(start) selected.firstOrNull() else selected.lastOrNull()
                if(glyph!=null) {
                    val x=(if(start) glyph.left else glyph.right)*measured.width
                    val y=glyph.bottom*measured.height
                    val handlePosition by rememberUpdatedState(Offset(x,y))
                    var pointer by remember(page,start) {mutableStateOf(Offset.Zero)}
                    Canvas(Modifier.offset {IntOffset(x.toInt()-22.dp.roundToPx(),y.toInt()-22.dp.roundToPx())}.size(44.dp).testTag(if(start) "pdf-selection-start" else "pdf-selection-end").pointerInput(model,page,start) {
                        detectDragGestures(onDragStart={pointer=handlePosition},onDrag={event,delta ->
                            pointer+=delta
                            val index=nearest(pointer);val active=current
                            if(index!=null && active?.page==page) {
                                val lo=minOf(active.first,active.last);val hi=maxOf(active.first,active.last)
                                change(if(start) active.copy(first=minOf(index,hi),last=hi) else active.copy(first=lo,last=maxOf(index,lo)))
                            }
                            event.consume()
                        })
                    }) {drawCircle(Color(0xFF357DE8),8.dp.toPx())}
                }
            }
        }
    }
}
