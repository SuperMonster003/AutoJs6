package org.autojs.autojs.core.plugin.center

/**
 * The fenced code blocks of a usage instruction, for "Copy code" of the instruction page (plugin-center P16.2, D35).
 * A line-based reading of the fences: backtick and tilde fences of at least three characters, an opening fence at any
 * indentation (instructions put examples into list items) whose indentation is removed from the content lines, a closing
 * fence of the same character and at least the same length, and an unclosed fence running to the end of the text, as in
 * CommonMark. The language is the first word of the info string; blank blocks are left out since they have nothing to copy.
 *
 * zh-CN: 使用说明中的围栏代码块, 供使用说明页 "复制代码" 使用 (plugin-center P16.2, D35). 按行读取围栏: 至少三个字符的反引号与波浪线围栏,
 * 开围栏可以有任意缩进 (说明里的示例常在列表项中), 内容行去掉同等缩进; 闭围栏为同一字符且长度不小于开围栏; 未闭合的围栏延续到文末,
 * 与 CommonMark 一致. 语言取信息串的第一个词; 空白代码块没有可复制的内容, 不列出.
 */
object PluginInstructionCodeBlocks {

    data class CodeBlock(
        /** The first word of the info string, empty when the fence has none. zh-CN: 信息串的第一个词, 没有时为空. */
        val language: String,
        val code: String,
    ) {
        val lineCount: Int get() = code.lines().size

        /** The first line that is not blank, without its indentation. zh-CN: 第一个非空白行, 去掉缩进. */
        val firstLine: String get() = code.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }

    private val openingFence = Regex("""^([ \t]*)(`{3,}|~{3,})(.*)$""")

    fun extract(markdown: String): List<CodeBlock> {
        if (markdown.isBlank()) return emptyList()
        val blocks = mutableListOf<CodeBlock>()
        val lines = markdown.lines()
        var i = 0
        while (i < lines.size) {
            val match = openingFence.matchEntire(lines[i])
            if (match == null) {
                i++
                continue
            }
            val (indent, fence, info) = match.destructured
            // A backtick fence whose info string has a backtick is an inline code span, not a fence.
            // zh-CN: 反引号围栏的信息串含反引号时是行内代码, 不是围栏.
            if (fence.first() == '`' && info.contains('`')) {
                i++
                continue
            }
            val content = mutableListOf<String>()
            i++
            while (i < lines.size && !isClosingFence(lines[i], fence)) {
                content += removeIndent(lines[i], indent.length)
                i++
            }
            i++ // The closing fence, or past the end. zh-CN: 闭围栏, 或已越过文末.
            val code = content.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }.joinToString("\n") { it.trimEnd() }
            if (code.isNotBlank()) {
                blocks += CodeBlock(language = info.trim().substringBefore(' ').substringBefore('\t'), code = code)
            }
        }
        return blocks
    }

    /** Joins the chosen blocks with two line breaks, in the order given. zh-CN: 按给定顺序以两个换行拼合所选代码块. */
    fun join(blocks: List<CodeBlock>): String = blocks.joinToString("\n\n") { it.code }

    private fun isClosingFence(line: String, opening: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.length < opening.length) return false
        return trimmed.all { it == opening.first() }
    }

    private fun removeIndent(line: String, width: Int): String {
        var removed = 0
        while (removed < width && removed < line.length && (line[removed] == ' ' || line[removed] == '\t')) removed++
        return line.substring(removed)
    }
}
