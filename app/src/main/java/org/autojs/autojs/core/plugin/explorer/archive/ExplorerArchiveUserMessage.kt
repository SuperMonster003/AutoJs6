package org.autojs.autojs.core.plugin.explorer.archive

import org.autojs.plugin.explorer.api.ExplorerActionProtocol

// The optional sentence that an archive plugin sends for the user with a failure (`errorUserMessage` in the open, extraction
// and mutation failure Bundles, 3-Tally Sheet Q288 (c), docs/dev/explorer-archive-user-message-v1.md). The host reads it
// whenever it is present, regardless of the protocol version the plugin declares, and shows it instead of its own text for
// the failure reason; the English diagnostic (`errorMessage`) still goes to the log only.
// zh-CN: 压缩包插件随失败发来的给用户看的一句话 (打开, 解压与变更失败 Bundle 中的 `errorUserMessage`, 3-Tally Sheet Q288 (c),
// docs/dev/explorer-archive-user-message-v1.md). 宿主只要收到就读取, 不看插件声明的协议版本, 显示它而不是按原因的自身文字;
// 英文诊断信息 (`errorMessage`) 仍只写进日志.
//
// Created by Claude (Opus 5.5) on Nov 22, 2026.

internal object ExplorerArchiveUserMessage {

    /** At most this many lines of a text toast. zh-CN: 文字 toast 中最多占的行数. */
    const val MAX_TOAST_LINES = 2

    /** Width of one toast line in the units of [advance]. zh-CN: toast 一行的宽度, 单位同 [advance]. */
    private const val TOAST_LINE_WIDTH = 1_751

    private val separators = Regex("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]+")
    private val spaces = Regex("\\s+")

    /**
     * The sentence to show, or null to show the host's own text: control, format and line or paragraph separator characters
     * become spaces, runs of white space collapse and the ends are trimmed; an empty sentence, one longer than
     * [ExplorerActionProtocol.MAX_ARCHIVE_USER_MESSAGE_LENGTH] code points, or one that would take more than [MAX_TOAST_LINES]
     * lines of a toast is ignored rather than cut.
     * zh-CN: 要显示的句子, 为 null 时显示宿主自己的文字: 控制, 格式与行 / 段分隔字符换成空格, 连续空白合并, 去掉首尾空白; 清洗后为空,
     * 超过 [ExplorerActionProtocol.MAX_ARCHIVE_USER_MESSAGE_LENGTH] 个码点或在 toast 中超过 [MAX_TOAST_LINES] 行时整句不用, 不截断.
     */
    fun sanitize(value: String?): String? {
        val text = value
            ?.replace(separators, " ")
            ?.replace(spaces, " ")
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?: return null
        if (text.codePointCount(0, text.length) > ExplorerActionProtocol.MAX_ARCHIVE_USER_MESSAGE_LENGTH) return null
        return text.takeIf { toastLines(it) <= MAX_TOAST_LINES }
    }

    /**
     * Lines that [text] takes in a text toast of Android 12 and later on a phone: greedy breaks at spaces and between East
     * Asian wide letters, letter widths of the system fonts (Roboto, Noto Sans CJK, Noto Naskh Arabic) at size 100 put into a
     * few classes, [TOAST_LINE_WIDTH] per line. The same model as ExplorerActionFailureTextTest, which was checked against an
     * API 33 emulator.
     * zh-CN: [text] 在手机上 Android 12 起的文字 toast 中所占的行数: 在空格处与东亚宽字符之间贪心换行, 字宽取系统字体在 100 号字下的宽度并归为几类,
     * 每行容纳 [TOAST_LINE_WIDTH]. 与 ExplorerActionFailureTextTest 的模型相同, 已对照 API 33 模拟器.
     */
    fun toastLines(text: String): Int {
        var lines = 1
        var width = 0
        tokens(text).forEach { token ->
            val advance = token.sumOf(::advance)
            when {
                token == " " -> width += advance
                width > 0 && width + advance > TOAST_LINE_WIDTH -> width = advance.also { lines += 1 }
                else -> width += advance
            }
        }
        return lines
    }

    /** Words, spaces and single East Asian wide letters. zh-CN: 单词, 空格与单个东亚宽字符. */
    private fun tokens(text: String): List<String> {
        val tokens = mutableListOf<String>()
        val word = StringBuilder()
        text.forEach { char ->
            if (char == ' ' || isWide(char)) {
                if (word.isNotEmpty()) tokens += word.toString().also { word.clear() }
                tokens += char.toString()
            } else {
                word.append(char)
            }
        }
        if (word.isNotEmpty()) tokens += word.toString()
        return tokens
    }

    private fun isWide(char: Char): Boolean = char.code in 0x1100..0x115F || char.code in 0x2E80..0xA4CF ||
            char.code in 0xAC00..0xD7A3 || char.code in 0xF900..0xFAFF || char.code in 0xFF00..0xFF60

    private fun advance(char: Char): Int = when {
        isWide(char) -> 100
        char == ' ' -> 25
        char in NARROW_LETTERS -> 27
        char.code in WIDE_LETTERS -> 82
        char.code in 0x0600..0x06FF -> 60
        char.isUpperCase() -> 64
        char.isDigit() -> 56
        else -> 54
    }

    /** Letters about half as wide as a lower-case Latin letter. zh-CN: 约为拉丁小写字母一半宽的字符. */
    private const val NARROW_LETTERS = "ijlfrtI.,:;'\"!|()-"

    /** Latin and Cyrillic letters about one and a half times as wide. zh-CN: 约为一倍半宽的拉丁与西里尔字母. */
    private val WIDE_LETTERS = setOf(
        'm'.code, 'w'.code, 'M'.code, 'W'.code,
        0x0436, 0x043C, 0x0448, 0x0449, 0x044B, 0x044E, 0x0416, 0x041C, 0x0428, 0x0429, 0x042B, 0x042E,
    )
}
