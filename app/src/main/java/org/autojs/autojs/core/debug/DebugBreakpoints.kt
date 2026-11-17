package org.autojs.autojs.core.debug

import org.mozilla.javascript.CompilerEnvirons
import org.mozilla.javascript.Context
import org.mozilla.javascript.ErrorReporter
import org.mozilla.javascript.EvaluatorException
import org.mozilla.javascript.Parser
import org.mozilla.javascript.Script
import java.util.concurrent.atomic.AtomicInteger

/**
 * A line breakpoint as the frontend asks for it (DAP `SourceBreakpoint`). [hitCondition] is `>= N` (also a bare `N`),
 * `> N`, `== N` (also `= N`), `< N`, `<= N` or `% N`; [logMessage] makes a log point, where `{expression}` is replaced by
 * its value and `\{` / `\}` are literal braces.
 * zh-CN: 前端请求的行断点 (DAP `SourceBreakpoint`). [hitCondition] 为 `>= N` (也可只写 `N`), `> N`, `== N` (也可写 `= N`), `< N`, `<= N` 或
 * `% N`; [logMessage] 使之成为日志点, 其中 `{表达式}` 替换为表达式的值, `\{` / `\}` 为字面花括号.
 */
data class BreakpointRequest(
    val line: Int,
    val condition: String? = null,
    val hitCondition: String? = null,
    val logMessage: String? = null,
)

/** Why a breakpoint is not verified. The frontend chooses the text. zh-CN: 断点未通过校验的原因. 文案由前端决定. */
enum class BreakpointProblem(val code: String) {
    /** The source has not been loaded yet; the breakpoint is checked when it is. zh-CN: 源尚未加载; 加载时再校验. */
    PENDING("pending"),

    /** No code at or after the line. zh-CN: 该行及之后没有代码. */
    NO_CODE("no_code"),

    INVALID_CONDITION("invalid_condition"),
    INVALID_HIT_CONDITION("invalid_hit_condition"),
    INVALID_LOG_MESSAGE("invalid_log_message"),
}

/**
 * The state of a breakpoint (DAP `Breakpoint`). [line] is where it stops, which moves to the next line with code when the
 * source is loaded (P1.3); [detail] is the parser message of an invalid condition or log message.
 * zh-CN: 断点的状态 (DAP `Breakpoint`). [line] 是它停下的行, 源加载后移到下一个有代码的行 (P1.3); [detail] 是无效条件或日志消息的解析器信息.
 */
data class BreakpointInfo(
    val id: Int,
    val sourceName: String,
    val requestedLine: Int,
    val line: Int,
    val verified: Boolean,
    val problem: BreakpointProblem? = null,
    val detail: String? = null,
)

/**
 * A hit count condition (P1.3). A breakpoint counts a hit when its condition holds (or it has none), then stops (or logs)
 * when the count matches.
 * zh-CN: 命中次数条件 (P1.3). 断点在条件成立 (或没有条件) 时计一次命中, 计数满足时停下 (或输出日志).
 */
internal class HitCondition private constructor(private val operator: String, private val value: Int) {

    fun matches(count: Int) = when (operator) {
        ">=" -> count >= value
        ">" -> count > value
        "==" -> count == value
        "<" -> count < value
        "<=" -> count <= value
        "%" -> count % value == 0
        else -> false
    }

    /**
     * Whether a count in [from]..[to] matches: a data breakpoint counts the writes since the last line at once (P10.2b, T227).
     * zh-CN: [from]..[to] 中是否有计数满足条件: 数据断点一次计入自上一行以来的全部写入 (P10.2b, T227).
     */
    fun matchesAny(from: Int, to: Int) = when (operator) {
        ">=" -> to >= value
        ">" -> to > value
        "==" -> value in from..to
        "<" -> from < value
        "<=" -> from <= value
        "%" -> to / value * value >= from
        else -> false
    }

    override fun toString() = "$operator $value"

    companion object {

        private val PATTERN = Regex("^\\s*(>=|<=|===|==|=|>|<|%)?\\s*(\\d+)\\s*$")

        /** Parses [text], throwing [IllegalArgumentException] when it is not a hit count condition. zh-CN: 解析 [text], 不是命中次数条件时抛 [IllegalArgumentException]. */
        fun parse(text: String): HitCondition {
            val match = PATTERN.matchEntire(text) ?: throw IllegalArgumentException(text)
            val value = match.groupValues[2].toIntOrNull() ?: throw IllegalArgumentException(text)
            val operator = when (val op = match.groupValues[1]) {
                "" -> ">="
                "=", "===" -> "=="
                else -> op
            }
            require(operator != "%" || value > 0) { text }
            return HitCondition(operator, value)
        }

    }

}

/**
 * The text of a log point split into literal text and expressions (P1.3).
 * zh-CN: 日志点文本, 拆分为字面文本与表达式 (P1.3).
 */
internal class LogMessageTemplate private constructor(val parts: List<Part>) {

    sealed class Part {
        data class Text(val text: String) : Part()
        data class Expression(val source: String) : Part()
    }

    val expressions: List<String> get() = parts.filterIsInstance<Part.Expression>().map { it.source }

    companion object {

        /**
         * Parses [message]. An expression ends at the brace that closes it, skipping braces in nested braces, string literals
         * and template literals. Throws [IllegalArgumentException] for an unclosed or empty expression.
         * zh-CN: 解析 [message]. 表达式在与之匹配的右花括号处结束, 跳过嵌套花括号, 字符串字面量与模板字面量里的花括号. 未闭合或为空的表达式抛
         * [IllegalArgumentException].
         */
        fun parse(message: String): LogMessageTemplate {
            val parts = ArrayList<Part>()
            val text = StringBuilder()
            var i = 0
            while (i < message.length) {
                val c = message[i]
                when {
                    c == '\\' && i + 1 < message.length && message[i + 1] in "{}\\" -> {
                        text.append(message[i + 1])
                        i += 2
                    }
                    c == '{' -> {
                        val end = closingBrace(message, i + 1)
                        require(end >= 0) { "unclosed expression at ${i + 1}" }
                        val source = message.substring(i + 1, end)
                        require(source.isNotBlank()) { "empty expression at ${i + 1}" }
                        if (text.isNotEmpty()) {
                            parts += Part.Text(text.toString())
                            text.setLength(0)
                        }
                        parts += Part.Expression(source)
                        i = end + 1
                    }
                    else -> {
                        text.append(c)
                        i++
                    }
                }
            }
            if (text.isNotEmpty()) parts += Part.Text(text.toString())
            return LogMessageTemplate(parts)
        }

        // The index of the brace that closes an expression starting at [start], or -1.
        // zh-CN: 闭合从 [start] 开始的表达式的花括号下标, 没有时为 -1.
        private fun closingBrace(s: String, start: Int): Int {
            var depth = 0
            var i = start
            while (i < s.length) {
                when (val c = s[i]) {
                    '\'', '"' -> i = skipQuoted(s, i + 1, c)
                    '`' -> i = skipTemplate(s, i + 1)
                    '{' -> depth++
                    '}' -> if (depth == 0) return i else depth--
                }
                if (i < 0) return -1
                i++
            }
            return -1
        }

        // Returns the index of the closing quote, or -1. zh-CN: 返回闭合引号的下标, 没有时为 -1.
        private fun skipQuoted(s: String, start: Int, quote: Char): Int {
            var i = start
            while (i < s.length) {
                when (s[i]) {
                    '\\' -> i++
                    quote -> return i
                }
                i++
            }
            return -1
        }

        // Returns the index of the closing backtick, or -1. zh-CN: 返回闭合反引号的下标, 没有时为 -1.
        private fun skipTemplate(s: String, start: Int): Int {
            var i = start
            while (i < s.length) {
                when (s[i]) {
                    '\\' -> i++
                    '`' -> return i
                    '$' -> if (i + 1 < s.length && s[i + 1] == '{') {
                        i = closingBrace(s, i + 2)
                        if (i < 0) return -1
                    }
                }
                i++
            }
            return -1
        }

    }

}

/**
 * A breakpoint of the controlling session. Its state ([line], [verified], [problem]) changes when its source is loaded;
 * the compiled scripts of its expressions are cached on first use.
 * zh-CN: 控制会话的一个断点. 其状态 ([line], [verified], [problem]) 在源加载时变化; 表达式编译后的脚本在首次使用时缓存.
 */
internal class Breakpoint(
    @JvmField val id: Int,
    val sourceName: String,
    val request: BreakpointRequest,
    private val hitCondition: HitCondition?,
    @JvmField val logMessage: LogMessageTemplate?,
    private val invalid: BreakpointProblem?,
    private val detail: String?,
) {

    // Guarded by the lock of the breakpoint state of the target. zh-CN: 由目标断点状态的锁保护.
    var line = request.line

    // The line of the running source where it stops: [line] itself, or a generated line for one on an original source (P1.6).
    // zh-CN: 在实际运行的源中停下的行: 即 [line], 或者原始源上的断点对应的生成行 (P1.6).
    var stopLine = -1
    var verified = false
    var problem: BreakpointProblem? = invalid ?: BreakpointProblem.PENDING

    /** A breakpoint whose text is invalid never becomes verified. zh-CN: 文本无效的断点永远不会通过校验. */
    val isInvalid: Boolean get() = invalid != null

    /** The condition, null when blank. zh-CN: 条件, 为空白时为 null. */
    @JvmField
    val condition: String? = request.condition?.takeIf { it.isNotBlank() }

    private val hits = AtomicInteger()

    @JvmField
    @Volatile
    var conditionScript: Script? = null

    @Volatile
    var logScripts: Array<Script>? = null

    /** Counts a hit and tells whether it matches the hit count condition. zh-CN: 计一次命中, 并返回是否满足命中次数条件. */
    fun hit(): Boolean {
        val count = hits.incrementAndGet()
        return hitCondition?.matches(count) ?: true
    }

    fun info() = BreakpointInfo(id, sourceName, request.line, line, verified, problem, detail)

    companion object {

        /**
         * Checks the texts of [request] and makes a breakpoint, unverified until its source is loaded.
         * zh-CN: 检查 [request] 中的文本并创建断点, 源加载前未通过校验.
         */
        fun create(id: Int, sourceName: String, request: BreakpointRequest): Breakpoint {
            var problem: BreakpointProblem? = null
            var detail: String? = null
            val hitCondition = request.hitCondition?.takeIf { it.isNotBlank() }?.let {
                runCatching { HitCondition.parse(it) }.getOrElse {
                    problem = BreakpointProblem.INVALID_HIT_CONDITION
                    null
                }
            }
            val condition = request.condition?.takeIf { it.isNotBlank() }
            if (problem == null && condition != null) {
                syntaxError(expressionSource(condition))?.let {
                    problem = BreakpointProblem.INVALID_CONDITION
                    detail = it
                }
            }
            val logMessage = request.logMessage?.takeIf { it.isNotEmpty() }?.let { message ->
                runCatching { LogMessageTemplate.parse(message) }.getOrElse {
                    if (problem == null) {
                        problem = BreakpointProblem.INVALID_LOG_MESSAGE
                        detail = it.message
                    }
                    null
                }
            }
            if (problem == null && logMessage != null) {
                for (expression in logMessage.expressions) {
                    val error = syntaxError(expressionSource(expression)) ?: continue
                    problem = BreakpointProblem.INVALID_LOG_MESSAGE
                    detail = error
                    break
                }
            }
            return Breakpoint(id, sourceName, request, hitCondition, logMessage, problem, detail)
        }

        /**
         * The source compiled for an expression: parenthesized, so a condition is an expression and not a statement list.
         * zh-CN: 表达式编译时使用的源: 加上括号, 使条件只能是表达式而不是语句列表.
         */
        fun expressionSource(expression: String) = "(\n$expression\n)"

        /** The first syntax error of [source], or null. zh-CN: [source] 的第一个语法错误, 没有时为 null. */
        fun syntaxError(source: String): String? {
            val env = CompilerEnvirons().apply {
                languageVersion = Context.VERSION_ES6
                isClassSyntaxEnabled = true
                isAsyncSyntaxEnabled = true
            }
            var first: String? = null
            val reporter = object : ErrorReporter {
                override fun warning(message: String?, sourceName: String?, line: Int, lineSource: String?, lineOffset: Int) = Unit
                override fun error(message: String?, sourceName: String?, line: Int, lineSource: String?, lineOffset: Int) {
                    if (first == null) first = message ?: "syntax error"
                    throw EvaluatorException(message, sourceName, line, lineSource, lineOffset)
                }

                override fun runtimeError(message: String?, sourceName: String?, line: Int, lineSource: String?, lineOffset: Int) =
                    EvaluatorException(message, sourceName, line, lineSource, lineOffset)
            }
            return try {
                Parser(env, reporter).parse(source, "<expression>", 0)
                first
            } catch (e: RuntimeException) {
                first ?: e.message ?: e.toString()
            }
        }

    }

}

/**
 * The breakpoints of one source, by the line where they stop. Immutable: a change makes a new table.
 * zh-CN: 一个源的断点, 按停下的行组织. 不可变: 变化时生成新表.
 */
internal class BreakpointTable private constructor(private val lines: IntArray, private val byLine: Array<Array<Breakpoint>>) {

    // A plain loop: on a debuggable build Arrays.binarySearch of the boot class path may run interpreted.
    // zh-CN: 直接写循环: 可调试构建中启动类路径的 Arrays.binarySearch 可能以解释方式运行.
    fun at(line: Int): Array<Breakpoint>? {
        var low = 0
        var high = lines.size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val value = lines[mid]
            if (value < line) low = mid + 1 else if (value > line) high = mid - 1 else return byLine[mid]
        }
        return null
    }

    companion object {

        /** The table of the verified breakpoints among [breakpoints], or null when there is none. zh-CN: [breakpoints] 中已通过校验者的表, 没有时为 null. */
        fun of(breakpoints: Collection<Breakpoint>): BreakpointTable? {
            val grouped = breakpoints.filter { it.verified && it.stopLine > 0 }.groupBy { it.stopLine }.toSortedMap()
            if (grouped.isEmpty()) return null
            return BreakpointTable(grouped.keys.toIntArray(), grouped.values.map { it.toTypedArray() }.toTypedArray())
        }

    }

}
