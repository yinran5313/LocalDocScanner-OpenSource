package com.localdoc.scanner.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.gestures.snapping.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.localdoc.scanner.pdf.*
import com.localdoc.scanner.ui.components.ResultFileActions
import kotlinx.coroutines.*
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class,ExperimentalLayoutApi::class)
@Composable
internal fun PdfContinuousPages(session:PdfReadSession, listState:LazyListState, snapPages:Boolean, onPageChanged:(Int)->Unit, modifier:Modifier=Modifier, query:String="", initial:PdfReadingPosition=PdfReadingPosition(), onPosition:(PdfReadingPosition)->Unit={}) {
    var zoom by remember(session) { mutableFloatStateOf(initial.zoom) }
    var pan by remember(session) { mutableFloatStateOf(0f) }
    val context=androidx.compose.ui.platform.LocalContext.current
    val clipboard=androidx.compose.ui.platform.LocalClipboardManager.current
    val scope=rememberCoroutineScope()
    var selection by remember(session) {mutableStateOf<PdfSelectedText?>(null)}
    var marked by remember(session) {mutableStateOf<java.io.File?>(null)}
    var status by remember {mutableStateOf("")}
    var marking by remember {mutableStateOf(false)}
    fun mark(underline:Boolean) {
        val value=selection ?: return
        if(marking) return
        marking=true
        scope.launch {
            try {marked=withContext(Dispatchers.IO) {
                val target=java.io.File(context.filesDir,"reading-marks/${java.util.UUID.randomUUID()}/标记副本.pdf")
                com.localdoc.scanner.util.AtomicFiles.write(target) {PdfSelectionMarkup.write(session.sourceFile,it,value.page,value.model.selected(value.first,value.last),underline)}
                com.localdoc.scanner.output.OutputHistoryStore.recordGenerated(context,target,"application/pdf");target
            }} catch(e:Exception) {if(e is CancellationException) throw e;status=e.message.orEmpty()} finally {marking=false}
        }
    }
    val density=LocalDensity.current
    var ratiosReady by remember(session) {mutableStateOf(false)}
    var viewportWidth by remember(session) {mutableFloatStateOf(1f)}
    var ratios by remember(session) { mutableStateOf(List(session.pageCount) { 0.707f }) }
    LaunchedEffect(session) {
        try { ratios = withContext(Dispatchers.IO) { session.pageAspectRatios() };ratiosReady=true }
        catch (e: Exception) { if (e is CancellationException) throw e }
    }
    val positionCallback by rememberUpdatedState(onPosition)
    LaunchedEffect(listState,session) {
        snapshotFlow {
            val size=listState.layoutInfo.visibleItemsInfo.firstOrNull {it.index==listState.firstVisibleItemIndex}?.size ?: 0
            PdfReadingPosition(listState.firstVisibleItemIndex,if(size>0) (listState.firstVisibleItemScrollOffset.toFloat()/size).coerceIn(0f,1f) else 0f,zoom,pan/viewportWidth.coerceAtLeast(1f))
        }.collect {positionCallback(it)}
    }
    val pageCallback by rememberUpdatedState(onPageChanged)
    LaunchedEffect(listState,session,snapPages) { snapshotFlow {
        val first = listState.firstVisibleItemIndex
        val size = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == first }?.size ?: 0
        PdfViewportMath.resizedAnchor(first,listState.firstVisibleItemScrollOffset,size,size,snapPages && zoom==1f,session.pageCount).first
    }.collect { pageCallback(it) } }
    LaunchedEffect(listState, snapPages, zoom == 1f) {
        if (!snapPages || zoom != 1f) return@LaunchedEffect
        snapshotFlow { listState.isScrollInProgress }.collect { moving ->
            if (!moving && listState.firstVisibleItemScrollOffset > 0) {
                val first = listState.firstVisibleItemIndex
                val size = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == first }?.size ?: 0
                val next = if (size > 0 && listState.firstVisibleItemScrollOffset >= size / 2) first + 1 else first
                listState.animateScrollToItem(next.coerceIn(0, session.pageCount - 1))
            }
        }
    }
    val snap=rememberSnapFlingBehavior(listState,SnapPosition.Start)
    val normal=ScrollableDefaults.flingBehavior()
    BoxWithConstraints(modifier.clipToBounds().background(MaterialTheme.colorScheme.surfaceContainer).testTag("pdf-pages").semantics {stateDescription="缩放${(zoom*100).toInt()}%"}) {
        val viewWidth=with(density) { maxWidth.toPx() }
        SideEffect {viewportWidth=viewWidth}
        val viewHeight=maxHeight
        val geometry = Triple(maxWidth,maxHeight,snapPages && zoom==1f)
        var previousGeometry by remember(session) { mutableStateOf(geometry) }
        if (previousGeometry != geometry) {
            // Capture before LazyColumn remeasures. Pixel offsets from the old
            // viewport otherwise land one page early when a search bar closes.
            val index=listState.firstVisibleItemIndex
            val oldSize=listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index==index }?.size ?: 0
            val newSize=with(density) { (if(snapPages && zoom==1f) maxHeight else (maxWidth-16.dp)*zoom/ratios.getOrElse(index) { .707f }).roundToPx() }
            val anchor=PdfViewportMath.resizedAnchor(index,listState.firstVisibleItemScrollOffset,oldSize,newSize,snapPages && zoom==1f,session.pageCount)
            SideEffect { previousGeometry=geometry; listState.requestScrollToItem(anchor.first,anchor.second) }
        }
        var restored by remember(session) {mutableStateOf(false)}
        LaunchedEffect(ratiosReady,maxWidth,maxHeight) {
            if(!restored && ratiosReady && ratios.isNotEmpty()) {
                restored=true;pan=PdfViewportMath.pan(initial.panFraction*viewWidth,viewWidth,zoom)
                val index=initial.page.coerceIn(0,session.pageCount-1)
                val height=with(density) {((maxWidth-16.dp)*zoom/ratios[index]).toPx()}
                listState.scrollToItem(index,(height*initial.fraction).toInt())
            }
        }
        val latestZoom by rememberUpdatedState(zoom)
        val latestPan by rememberUpdatedState(pan)
        val hasSelection by rememberUpdatedState(selection!=null)
        val transform by rememberUpdatedState<(Float,Offset,Offset)->Unit>({ factor,center,movement ->
            val next=PdfViewportMath.zoom(zoom*factor)
            val ratio=next/zoom
            val origin=center.x-viewWidth/2f
            pan=PdfViewportMath.pan((pan-origin)*ratio+origin+movement.x,viewWidth,next)
            val index=listState.firstVisibleItemIndex
            val offset=PdfViewportMath.offset(listState.firstVisibleItemScrollOffset,ratio,center.y,movement.y)
            zoom=next
            listState.requestScrollToItem(index,offset)
        })
        val gestures=Modifier.pointerInput(session) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                var distance=Offset.Zero
                var horizontal=false
                do {
                    val event=awaitPointerEvent(PointerEventPass.Initial)
                    if(event.changes.count { it.pressed }>=2) {
                        transform(event.calculateZoom(),event.calculateCentroid(useCurrent=false),event.calculatePan())
                        event.changes.forEach { it.consume() }
                    } else if(latestZoom>1f && !hasSelection) {
                        val change=event.changes.firstOrNull { it.pressed }
                        if(change!=null) {
                            val delta=change.positionChange()
                            distance+=delta
                            if(!horizontal && abs(distance.x)>viewConfiguration.touchSlop && abs(distance.x)>abs(distance.y)*1.25f) horizontal=true
                            if(horizontal) { pan=PdfViewportMath.pan(latestPan+delta.x,viewWidth,latestZoom); change.consume() }
                        }
                    }
                } while(event.changes.any { it.pressed })
            }
        }.pointerInput(session) { detectTapGestures(onDoubleTap={ position -> transform(if(latestZoom>1.05f) 1f/latestZoom else 2f,position,Offset.Zero) }) }
        LazyColumn(state=listState,modifier=Modifier.fillMaxSize().then(gestures),
            contentPadding=if(snapPages && zoom==1f) PaddingValues(0.dp) else PaddingValues(top=8.dp,bottom=8.dp+(viewHeight-(maxWidth-16.dp)*zoom/ratios.last()).coerceAtLeast(0.dp)),
            verticalArrangement=Arrangement.spacedBy(if(snapPages && zoom==1f) 0.dp else 8.dp),
            flingBehavior=if(snapPages && zoom==1f) snap else normal) {
            items(session.pageCount,key={ it }) { index ->
                val width=maxWidth-16.dp
                val itemHeight=if(snapPages && zoom==1f) viewHeight else width*zoom/ratios.getOrElse(index) { 0.707f }
                Box(Modifier.fillMaxWidth().height(itemHeight).clipToBounds().testTag("pdf-page-$index"),contentAlignment=Alignment.Center) {
                    PdfRenderedPage(session,index,(1200*zoom).toInt().coerceIn(1200,2800),
                        Modifier.requiredWidth(width*zoom).fillMaxHeight().graphicsLayer { translationX=pan },query,selection,{selection=it},{status="此页没有文字层，请使用PDF添加文字层工具"})
                }
            }
        }
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
            if(selection!=null) Surface(tonalElevation=6.dp) {
                androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center) {
                    TextButton({clipboard.setText(androidx.compose.ui.text.AnnotatedString(selection!!.model.copy(selection!!.first,selection!!.last)));status="已复制"}) {Text("复制")}
                    TextButton({mark(false)},enabled=!marking) {Text("高亮副本")}
                    TextButton({mark(true)},enabled=!marking) {Text("下划线副本")}
                    TextButton({selection=null}) {Text("取消选字")}
                }
            }
            if(status.isNotBlank()) Surface {TextButton({status=""}) {Text(status)}}
        }
    }
    marked?.let {file -> androidx.compose.ui.window.Dialog(onDismissRequest={marked=null},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)) {
        Scaffold(topBar={com.localdoc.scanner.ui.components.ScannerTopBar("标记副本",{marked=null})}) {padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(12.dp)) {FilePreview(listOf(file),"标记结果",Modifier.weight(1f));ResultFileActions(file)}
        }
    } }
}

@Composable
private fun PdfRenderedPage(session:PdfReadSession,index:Int,resolution:Int,modifier:Modifier,query:String,selection:PdfSelectedText?,onSelection:(PdfSelectedText?)->Unit,onEmpty:()->Unit) {
    var text by remember(session,index) {mutableStateOf(PdfPageText("",emptyList()))}
    LaunchedEffect(session,index) {try {text=withContext(Dispatchers.IO) {session.pageSelection(index)}} catch(e:Exception) {if(e is CancellationException) throw e}}
    var error by remember(session,index) {mutableStateOf("")}
    val tier=(resolution/200)*200
    val bitmap by com.localdoc.scanner.ui.components.rememberDisplayBitmap(session to index,tier,onError={error="页面读取失败：${it.message}"}) {
        delay(120)
        session.render(index,tier).also {if(it==null) error="无法显示第${index+1}页"}
    }
    val value=bitmap
    if(value!=null && !value.isRecycled) BoxWithConstraints(modifier,contentAlignment=Alignment.Center) {
        val ratio=value.width.toFloat()/value.height
        val imageWidth=minOf(maxWidth,maxHeight*ratio)
        Box(Modifier.size(imageWidth,imageWidth/ratio)) {
            Image(value.asImageBitmap(),"第${index+1}页",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
            PdfTextSelection(index,text,selection,query,onSelection,onEmpty,Modifier.fillMaxSize())
        }
    }
    else Box(modifier,contentAlignment=Alignment.Center) { if(error.isBlank()) CircularProgressIndicator() else Text(error) }
}
