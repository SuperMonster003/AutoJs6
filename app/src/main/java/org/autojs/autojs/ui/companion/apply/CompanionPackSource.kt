package org.autojs.autojs.ui.companion.apply

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.autojs.autojs.core.companion.CompanionPackReader
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/**
 * Where a companion pack is read from (docs/companion/ROADMAP.md P3.1, T3): a document `Uri` (the system page "open
 * document", "Open with AutoJs6") or a file (the scan of the setup wizards, a `file:` Uri). Every [open] gives a new
 * stream from the first byte, so [reader] can make its passes; a source that cannot be opened throws an
 * [IOException], which the reader reports as `IO_ERROR`. [toText] / [fromText] keep it with the state of a page.
 *
 * zh-CN: 伴生包的读取来源 (ROADMAP P3.1, T3): 文档 `Uri` (系统 "打开文档" 页面, "用 AutoJs6 打开") 或文件 (设置向导的扫描, `file:` Uri).
 * 每次 [open] 都从第一个字节开始给出新的流, 因此 [reader] 可以多遍读取; 无法打开的来源抛出 [IOException], 读取器报告为 `IO_ERROR`.
 * [toText] / [fromText] 用于把来源保存在页面状态中.
 */
class CompanionPackSource private constructor(val uri: Uri?, val file: File?) {

    /**
     * The name and the size shown for the source; the size is null when the provider does not tell it.
     * zh-CN: 来源显示用的名称与大小; 提供方不提供大小时为 null.
     */
    data class Description(val name: String, val sizeBytes: Long?)

    @Throws(IOException::class)
    fun open(context: Context): InputStream {
        file?.let { return FileInputStream(it) }
        val uri = uri!!
        return try {
            context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("No stream for the document")
        } catch (e: SecurityException) {
            // Access to the document was revoked (another process, a provider that forgets its grants).
            throw IOException("No access to the document: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw IOException("Not a readable document: ${e.message}", e)
        }
    }

    /** A reader whose passes reopen this source with the application context. zh-CN: 每一遍都以应用 Context 重新打开本来源的读取器. */
    fun reader(context: Context): CompanionPackReader {
        val app = context.applicationContext
        return CompanionPackReader({ open(app) })
    }

    /** Queries the name and size; call it off the main thread. zh-CN: 查询名称与大小, 在主线程以外调用. */
    fun describe(context: Context): Description {
        file?.let { return Description(it.name, it.length().takeIf { _ -> it.isFile }) }
        val uri = uri!!
        var name: String? = null
        var size: Long? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !c.isNull(it) }?.let { name = c.getString(it) }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it).takeIf { s -> s >= 0 } }
                }
            }
        }
        return Description(name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: uri.toString(), size)
    }

    fun toText(): String = file?.let { FILE_PREFIX + it.path } ?: uri.toString()

    override fun equals(other: Any?): Boolean = other is CompanionPackSource && other.toText() == toText()

    override fun hashCode(): Int = toText().hashCode()

    override fun toString(): String = "CompanionPackSource(${if (file != null) "file" else "document"})"

    companion object {

        private const val FILE_PREFIX = "path:"

        /** A `file:` Uri becomes a file source, any other a document source. zh-CN: `file:` Uri 视为文件来源, 其他为文档来源. */
        @JvmStatic
        fun of(uri: Uri): CompanionPackSource {
            val path = uri.path
            return if (uri.scheme.equals("file", ignoreCase = true) && !path.isNullOrEmpty()) CompanionPackSource(null, File(path)) else CompanionPackSource(uri, null)
        }

        @JvmStatic
        fun of(file: File): CompanionPackSource = CompanionPackSource(null, file)

        @JvmStatic
        fun fromText(text: String?): CompanionPackSource? = when {
            text.isNullOrEmpty() -> null
            text.startsWith(FILE_PREFIX) -> of(File(text.substring(FILE_PREFIX.length)))
            else -> of(Uri.parse(text))
        }
    }
}
