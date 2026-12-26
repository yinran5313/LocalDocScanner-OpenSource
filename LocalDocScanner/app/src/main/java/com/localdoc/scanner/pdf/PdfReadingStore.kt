package com.localdoc.scanner.pdf

import android.content.Context
import com.google.gson.Gson
import java.io.File
import java.security.MessageDigest

data class PdfReadingPosition(val page:Int=0,val fraction:Float=0f,val zoom:Float=1f,val panFraction:Float=0f)
data class PdfBookmark(val page:Int,val title:String,val created:Long=System.currentTimeMillis())

/** Content identity survives file rename/import copies; old state cannot attach to changed bytes. */
class PdfReadingStore(context:Context,file:File) {
    private val prefs=context.getSharedPreferences("pdf_reading_v522",Context.MODE_PRIVATE)
    private val gson=Gson()
    private val key=file.inputStream().buffered().use {input -> val hash=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(65536);while(true) {val n=input.read(buffer);if(n<0) break;hash.update(buffer,0,n)};hash.digest().joinToString("") {"%02x".format(it)}}
    fun position():PdfReadingPosition = runCatching {gson.fromJson(prefs.getString("$key:position",null),PdfReadingPosition::class.java)}.getOrNull()?.takeIf {it.page>=0 && it.fraction.isFinite() && it.fraction in 0f..1f && it.zoom.isFinite() && it.zoom in 1f..5f && it.panFraction.isFinite() && it.panFraction in -3f..3f} ?: PdfReadingPosition()
    fun save(position:PdfReadingPosition) {prefs.edit().putString("$key:position",gson.toJson(position)).apply()}
    fun bookmarks():List<PdfBookmark> = runCatching {gson.fromJson(prefs.getString("$key:bookmarks","[]"),Array<PdfBookmark>::class.java).toList().filter {it.page>=0 && it.title.isNotBlank()}}.getOrDefault(emptyList())
    fun saveBookmarks(values:List<PdfBookmark>) {prefs.edit().putString("$key:bookmarks",gson.toJson(values.take(1000))).apply()}
}
