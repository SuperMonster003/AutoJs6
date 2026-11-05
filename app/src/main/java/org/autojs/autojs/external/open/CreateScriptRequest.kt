package org.autojs.autojs.external.open

import org.autojs.plugin.common.api.AutoJs6CreateScriptContract
import java.io.File

/**
 * Pure part of [CreateScriptActivity] (3-Slate Studio roadmap D19, P1.4): size limits, file name and clash numbering.
 * The char limit is checked first: it is the cheap one, and the one mostly ASCII code reaches.
 *
 * zh-CN: [CreateScriptActivity] 的纯逻辑部分 (3-Slate Studio 路线图 D19, P1.4): 大小上限, 文件名与重名序号. 先检查字符数上限: 它开销小,
 * 以 ASCII 为主的代码也先触及它.
 */
object CreateScriptRequest {

    const val DEFAULT_BASE_NAME = "script"
    const val DEFAULT_EXTENSION = ".js"

    /** Longest file name base kept from a suggestion. zh-CN: 建议文件名主体保留的最大长度. */
    const val MAX_BASE_CHARS = 96

    /** Longest source label shown in the hint. zh-CN: 提示中来源名称的最大长度. */
    const val MAX_SOURCE_CHARS = 64

    private const val MAX_SEQUENCE = 9999

    private val ILLEGAL_NAME_CHARS = Regex("[\\u0000-\\u001F\\u007F<>:\"|?*]")

    sealed interface Outcome {
        data class Accepted(val target: File, val code: String, val source: String?) : Outcome
        data class TooLarge(val bytes: Long, val limit: Int) : Outcome
        data class TooLong(val chars: Int, val limit: Int) : Outcome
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
