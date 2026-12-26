package com.localdoc.scanner.tokenizer

import java.io.Closeable

/** Google SentencePiece v0.2.1; UTF-8 bytes avoid JNI modified UTF-8 changing supplementary characters. */
class SentencePieces(path: String) : Closeable {
    private var handle = open(path)
    init { check(handle != 0L) { "分词模型加载失败" } }
    @Synchronized fun encode(text: String): List<String> {
        check(handle != 0L)
        return encode(handle, text.toByteArray(Charsets.UTF_8)).map { it.toString(Charsets.UTF_8) }
    }
    @Synchronized override fun close() { if (handle != 0L) { release(handle); handle = 0 } }
    private external fun open(path: String): Long
    private external fun encode(handle: Long, text: ByteArray): Array<ByteArray>
    private external fun release(handle: Long)
    companion object { init { System.loadLibrary("shiyespm") } }
}
