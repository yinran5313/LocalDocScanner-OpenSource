package com.localdoc.scanner.ui.tools

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.localdoc.scanner.pdf.*
import com.localdoc.scanner.ui.components.ScannerTopBar
import kotlinx.coroutines.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PdfNavigation(session:PdfReadSession,store:PdfReadingStore,page:Int,revision:Int,onRevision:()->Unit,onJump:(Int)->Unit,onClose:()->Unit) {
    var tab by remember {mutableIntStateOf(0)}
    var outline by remember(session) {mutableStateOf<List<Triple<String,Int,Int>>>(emptyList())}
    var bookmarks by remember(revision) {mutableStateOf(store.bookmarks())}
    var name by remember(page) {mutableStateOf("第${page+1}页")}
    var error by remember {mutableStateOf("")}
    LaunchedEffect(session) {try {outline=withContext(Dispatchers.IO) {session.outline()}} catch(e:Exception) {if(e is CancellationException) throw e;error="目录读取失败：${e.message}"}}
    Dialog(onClose,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Scaffold(topBar={ScannerTopBar("阅读导航",onClose)}) {padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=12.dp)) {
                FlowRow {listOf("目录","书签","缩略图").forEachIndexed {i,title ->TextButton({tab=i}) {Text(if(tab==i) "✓ $title" else title)}}}
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
                when(tab) {
                    0 -> LazyColumn(Modifier.weight(1f)) {
                        if(outline.isEmpty()) item {Text("此文件没有内置目录。可以添加个人书签，或用缩略图找页。",Modifier.padding(12.dp))}
                        items(outline) {item -> ListItem(headlineContent={Text(item.first)},supportingContent={Text("第${item.second+1}页")},modifier=Modifier.fillMaxWidth().padding(start=(item.third*12).dp).clickable {onJump(item.second)})}
                    }
                    1 -> {
                        OutlinedTextField(name,{name=it.take(80)},label={Text("当前第${page+1}页的书签名称")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                        TextButton({bookmarks=(bookmarks.filterNot {it.page==page}+PdfBookmark(page,name.trim())).sortedBy {it.page};store.saveBookmarks(bookmarks);onRevision()},enabled=name.isNotBlank()) {Text("保存当前页书签")}
                        LazyColumn(Modifier.weight(1f)) {
                            if(bookmarks.isEmpty()) item {Text("还没有书签。")}
                            items(bookmarks,key={it.page}) {mark -> ListItem(headlineContent={Text(mark.title)},supportingContent={Text("第${mark.page+1}页")},trailingContent={TextButton({bookmarks=bookmarks-mark;store.saveBookmarks(bookmarks);onRevision()}) {Text("删除")}},modifier=Modifier.clickable {onJump(mark.page.coerceIn(0,session.pageCount-1))})}
                        }
                    }
                    2 -> LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        items((0 until session.pageCount).chunked(3)) {row ->
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                row.forEach {index ->
                                    Column(Modifier.weight(1f).clickable {onJump(index)}) {
                                        val bitmap by com.localdoc.scanner.ui.components.rememberDisplayBitmap(session,index) {session.render(index,300)}
                                        bitmap?.let {Image(it.asImageBitmap(),"跳转第${index+1}页",Modifier.fillMaxWidth().height(130.dp))}
                                        Text("第${index+1}页${if(index==page) " · 当前" else ""}")
                                    }
                                }
                                repeat(3-row.size) {Spacer(Modifier.weight(1f))}
                            }
                        }
                    }
                }
            }
        }
    }
}
