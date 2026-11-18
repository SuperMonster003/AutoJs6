package org.autojs.autojs.external.open

import org.autojs.autojs.ui.edit.EditorView
import org.autojs.plugin.common.api.AutoJs6CreateScriptContract
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Pure part of [CreateScriptActivity] (3-Slate Studio roadmap D19, P1.4): size limits, file name and clash numbering.
 * The char limit is checked first: it is the cheap one, and the one mostly ASCII code reaches. The URI mode of P1.7
 * (board Q28 (C)) copies the shared content into a private file with a byte cap instead (see [resolveUri]).
 *
 * zh-CN: [CreateScriptActivity] 的纯逻辑部分 (3-Slate Studio 路线图 D19, P1.4): 大小上限, 文件名与重名序号. 先检查字符数上限: 它开销小,
 * 以 ASCII 为主的代码也先触及它. P1.7 的 URI 模式 (看板 Q28 (C)) 则按字节上限把共享内容复制为私有文件 (见 [resolveUri]).
 */
object CreateScriptRequest {

    const val DEFAULT_BASE_NAME = "script"
    const val DEFAULT_EXTENSION = ".js"

    /** Longest file name base kept from a suggestion. zh-CN: 建议文件名主体保留的最大长度. */
    const val MAX_BASE_CHARS = 96

    /** Longest source label shown in the hint. zh-CN: 提示中来源名称的最大长度. */
    const val MAX_SOURCE_CHARS = 64

    private const val MAX_SEQUENCE = 9999

    /** Subdirectory of the cache directory holding the copies of URI mode. zh-CN: 缓存目录中存放 URI 模式副本的子目录. */
    const val CONTENT_DIRECTORY = EditorView.CREATE_SCRIPT_CONTENT_DIRECTORY

    /** Copies older than this are left over by an editor that never closed normally. zh-CN: 早于此时长的副本是未正常关闭的编辑器遗留的. */
    const val STALE_CONTENT_MILLIS = 7L * 24 * 60 * 60 * 1000

    private const val COPY_BUFFER_BYTES = 64 * 1024

    private val ILLEGAL_NAME_CHARS = Regex("[\\u0000-\\u001F\\u007F<>:\"|?*]")

    sealed interface Outcome {
        data class Accepted(val target: File, val code: String, val source: String?) : Outcome

        /** URI mode: the shared content, copied to [contentFile]. zh-CN: URI 模式: 共享内容已复制到 [contentFile]. */
        data class AcceptedFile(val target: File, val contentFile: File, val bytes: Long, val source: String?) : Outcome
        data class TooLarge(val bytes: Long, val limit: Int) : Outcome
        data class TooLong(val chars: Int, val limit: Int) : Outcome

        /** URI mode: the content went over [limit] while it was read. zh-CN: URI 模式: 读取中超过 [limit]. */
        data class UriTooLarge(val limit: Int) : Outcome

        /** URI mode: no read grant, or a provider of the host itself. zh-CN: URI 模式: 没有读取授权, 或为宿主自己的 provider. */
        data class UriDenied(val reason: String) : Outcome

        /** URI mode: the content is missing or the read failed. zh-CN: URI 模式: 内容不存在或读取失败. */
        data class UriUnreadable(val reason: String) : Outcome

        /** A malformed request. zh-CN: 格式不对的请求. */
        data class Invalid(val reason: String) : Outcome
    }

    fun resolve(
        code: String?,
        suggestedName: String?,
        source: String?,
        directory: File,
        exists: (File) -> Boolean = File::exists,
    ): Outcome {
        val text = code ?: ""
        if (text.length > AutoJs6CreateScriptContract.MAX_CODE_CHARS) {
            return Outcome.TooLong(text.length, AutoJs6CreateScriptContract.MAX_CODE_CHARS)
        }
        val bytes = utf8Length(text)
        if (bytes > AutoJs6CreateScriptContract.MAX_CODE_BYTES) {
            return Outcome.TooLarge(bytes, AutoJs6CreateScriptContract.MAX_CODE_BYTES)
        }
        return Outcome.Accepted(uniqueFile(directory, fileName(suggestedName), exists), text, sourceLabel(source))
    }

    /**
     * URI mode (3-Slate Studio roadmap P1.7, board Q28 (C) / Q31): checks the request, then copies at most [limit] bytes of
     * the content into a new file under [contentDirectory]. The bytes are copied as they are, so the editor detects their
     * charset as for any file. A size the provider reports refuses early; the copy stops at [limit] + 1 bytes either way,
     * since a provider may report no size or a wrong one. A partial copy is deleted on every failure.
     *
     * zh-CN: URI 模式 (3-Slate Studio 路线图 P1.7, 看板 Q28 (C) / Q31): 检查请求, 然后把内容的至多 [limit] 字节复制为 [contentDirectory] 下的新文件.
     * 字节原样复制, 编辑器像对待任何文件一样检测字符集. provider 报告的大小用于提前拒绝; 由于 provider 可能不报告或报错大小, 复制在任何情况下都止于
     * [limit] + 1 字节. 任何失败都会删除部分副本.
     */
    fun resolveUri(
        scheme: String?,
        authority: String?,
        hasCode: Boolean,
        suggestedName: String?,
        source: String?,
        directory: File,
        contentDirectory: File,
        ownsAuthority: (String) -> Boolean,
        size: () -> Long?,
        open: () -> InputStream?,
        exists: (File) -> Boolean = File::exists,
        limit: Int = AutoJs6CreateScriptContract.MAX_CODE_URI_BYTES,
        id: () -> String = { UUID.randomUUID().toString() },
    ): Outcome {
        if (hasCode) {
            return Outcome.Invalid("${AutoJs6CreateScriptContract.EXTRA_CODE} and ${AutoJs6CreateScriptContract.EXTRA_CODE_URI} are both set")
        }
        if (!scheme.equals("content", ignoreCase = true)) {
            return Outcome.Invalid("${AutoJs6CreateScriptContract.EXTRA_CODE_URI} must be a content URI, got scheme ${scheme ?: "none"}")
        }
        if (authority.isNullOrEmpty()) {
            return Outcome.Invalid("${AutoJs6CreateScriptContract.EXTRA_CODE_URI} has no authority")
        }
        // A "userId@" prefix addresses the same provider in another user. zh-CN: "userId@" 前缀指向另一用户中的同一 provider.
        val bare = authority.substringAfterLast('@')
        if (bare.isEmpty()) {
            return Outcome.Invalid("${AutoJs6CreateScriptContract.EXTRA_CODE_URI} has no authority")
        }
        if (ownsAuthority(bare)) {
            return Outcome.UriDenied("$authority is a provider of the host")
        }
        val reported = try {
            size()
        } catch (e: SecurityException) {
            return Outcome.UriDenied(e.message ?: e.javaClass.simpleName)
        } catch (_: Exception) {
            null
        }
        if (reported != null && reported > limit) {
            return Outcome.TooLarge(reported, limit)
        }
        val target = uniqueFile(directory, fileName(suggestedName), exists)
        val contentFile = File(contentDirectory, "${id()}$DEFAULT_EXTENSION")
        var kept = false
        try {
            val input = open() ?: return Outcome.UriUnreadable("the provider returned no stream")
            val bytes = input.use { stream ->
                if (!contentDirectory.isDirectory && !contentDirectory.mkdirs()) {
                    throw IOException("cannot create ${contentDirectory.path}")
                }
                contentFile.outputStream().use { output -> copyAtMost(stream, output, limit.toLong() + 1) }
            }
            if (bytes > limit) {
                return Outcome.UriTooLarge(limit)
            }
            kept = true
            return Outcome.AcceptedFile(target, contentFile, bytes, sourceLabel(source))
        } catch (e: SecurityException) {
            return Outcome.UriDenied(e.message ?: e.javaClass.simpleName)
        } catch (e: Exception) {
            // FileNotFoundException, IOException, or a provider failing with a runtime exception.
            // zh-CN: FileNotFoundException, IOException, 或 provider 以运行时异常失败.
            return Outcome.UriUnreadable(e.message ?: e.javaClass.simpleName)
        } finally {
            if (!kept) contentFile.delete()
        }
    }

    /** Copies until EOF or [cap] bytes, and returns the count. zh-CN: 复制到 EOF 或 [cap] 字节为止, 返回字节数. */
    fun copyAtMost(input: InputStream, output: OutputStream, cap: Long): Long {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var total = 0L
        while (total < cap) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), cap - total).toInt())
            if (read < 0) break
            output.write(buffer, 0, read)
            total += read
        }
        return total
    }

    /**
     * Deletes the copies older than [STALE_CONTENT_MILLIS], left over when an editor process died. An open editor keeps
     * its copy until it closes or saves.
     *
     * zh-CN: 删除早于 [STALE_CONTENT_MILLIS] 的副本, 它们是编辑器进程意外结束时遗留的. 打开的编辑器保留其副本, 直到关闭或保存.
     */
    fun pruneStale(contentDirectory: File, now: Long): Int =
        contentDirectory.listFiles()?.count { it.isFile && now - it.lastModified() > STALE_CONTENT_MILLIS && it.delete() } ?: 0

    /** UTF-8 length without encoding the text; a lone surrogate counts as the 3 bytes of U+FFFD. zh-CN: 不实际编码的 UTF-8 长度; 孤立代理按 U+FFFD 的 3 字节计. */
    fun utf8Length(text: CharSequence): Long {
        var bytes = 0L
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            when {
                c.code < 0x80 -> bytes += 1
                c.code < 0x800 -> bytes += 2
                Character.isHighSurrogate(c) && i + 1 < n && Character.isLowSurrogate(text[i + 1]) -> {
                    bytes += 4
                    i++
                }
                else -> bytes += 3
            }
            i++
        }
        return bytes
    }

    /** The sanitized file name (last path segment, `.js` added when there is no extension). zh-CN: 清理后的文件名 (取最后一段, 无扩展名时补 `.js`). */
    fun fileName(suggestedName: String?): String {
        val segment = suggestedName.orEmpty().substringAfterLast('/').substringAfterLast('\\')
        val cleaned = ILLEGAL_NAME_CHARS.replace(segment, "_").trim().trimEnd('.').trim()
        val dot = cleaned.lastIndexOf('.')
        val (base, extension) = when {
            dot <= 0 -> cleaned to DEFAULT_EXTENSION
            else -> cleaned.substring(0, dot).trim() to cleaned.substring(dot)
        }
        val safeBase = truncate(base.ifBlank { DEFAULT_BASE_NAME }, MAX_BASE_CHARS)
        return safeBase + extension.ifBlank { DEFAULT_EXTENSION }
    }

    /** `name.js`, then `name (1).js`, `name (2).js`, ... zh-CN: 依次为 `name.js`, `name (1).js`, `name (2).js`, ... */
    fun uniqueFile(directory: File, fileName: String, exists: (File) -> Boolean = File::exists): File {
        val first = File(directory, fileName)
        if (!exists(first)) return first
        val dot = fileName.lastIndexOf('.').takeIf { it > 0 } ?: fileName.length
        val base = fileName.substring(0, dot)
        val extension = fileName.substring(dot)
        for (sequence in 1..MAX_SEQUENCE) {
            val candidate = File(directory, "$base ($sequence)$extension")
            if (!exists(candidate)) return candidate
        }
        return File(directory, "$base-${System.currentTimeMillis()}$extension")
    }

    /** One line, trimmed and shortened; blank means no source. zh-CN: 单行, 去空白并截短; 空白视为无来源. */
    fun sourceLabel(source: String?): String? {
        val line = source?.replace(Regex("\\s+"), " ")?.trim()
        return line?.takeIf { it.isNotEmpty() }?.let { truncate(it, MAX_SOURCE_CHARS) }
    }

    private fun truncate(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val end = if (Character.isHighSurrogate(text[maxChars - 1])) maxChars - 1 else maxChars
        return text.substring(0, end)
    }
}
