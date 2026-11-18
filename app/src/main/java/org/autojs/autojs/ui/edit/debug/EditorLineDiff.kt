package org.autojs.autojs.ui.edit.debug

import kotlin.math.min

/**
 * Where the lines of a text went after an edit (3-Probe Debugger ROADMAP P8.5, E4, T284): lines before [firstChanged] keep
 * their numbers, the lines after the changed region move by [delta], and each line of the changed region goes to the line
 * that holds its content now, or to -1 when its content is gone. Lines are 0-based.
 * zh-CN: 一次编辑之后文本各行的去向 (3-Probe Debugger ROADMAP P8.5, E4, T284): [firstChanged] 之前的行号不变, 改动区之后的行移动 [delta],
 * 改动区内的每一行去往现在承载其内容的行, 内容已不存在时为 -1. 行号从 0 开始.
 */
class EditorLineMap internal constructor(
    /** The first line the edit touched. zh-CN: 编辑触及的第一行. */
    val firstChanged: Int,
    /** The first old line after the changed region. zh-CN: 改动区之后的第一个旧行. */
    private val oldTail: Int,
    /** How far the lines after the changed region move. zh-CN: 改动区之后各行移动的行数. */
    val delta: Int,
    /** The new line of each old line of the changed region, or -1. zh-CN: 改动区内各旧行的新行号, 或 -1. */
    private val middle: IntArray,
) {

    /** The new line of the old [line], -1 when its content is gone. zh-CN: 旧行 [line] 的新行号, 内容已不存在时为 -1. */
    fun map(line: Int): Int = when {
        line < 0 -> -1
        line < firstChanged -> line
        line < oldTail -> middle[line - firstChanged]
        else -> line + delta
    }

    /** No line moved or went away. zh-CN: 没有行移动或消失. */
    val isIdentity: Boolean
        get() = delta == 0 && middle.indices.all { middle[it] == firstChanged + it }

    override fun toString() = "EditorLineMap(first=$firstChanged, tail=$oldTail, delta=$delta, middle=${middle.contentToString()})"

    companion object {
        @JvmField
        val IDENTITY = EditorLineMap(0, 0, 0, IntArray(0))
    }

}

/**
 * Works out an [EditorLineMap] from the text before and after an edit (T284), the way editors keep breakpoints on their lines:
 * the common head and tail are found by characters, the lines between them are matched by content (longest common
 * subsequence), and a line that is not matched goes to the line that now holds its content (the same text with other
 * indentation, a line that contains it after a join, the first part of it after a split); the first line of a replaced block
 * stays where the edit started, the others are gone.
 * zh-CN: 由编辑前后的文本得出 [EditorLineMap] (T284), 做法与编辑器让断点跟随所在行相同: 按字符找出相同的头部与尾部, 中间的行按内容匹配 (最长公共子序列),
 * 未匹配的行去往现在承载其内容的行 (缩进不同的同一文本, 合并后包含它的行, 拆分后它的前半段); 被替换的一段里第一行留在编辑开始处, 其余的行视为已删除.
 */
object EditorLineDiff {

    /** Above this many line pairs the changed region is matched by its order only. zh-CN: 行对数超过此值时改动区只按顺序对应. */
    const val MAX_MATCH_CELLS = 250_000

    @JvmStatic
    fun between(old: CharSequence, new: CharSequence): EditorLineMap {
        val oldLen = old.length
        val newLen = new.length
        val shorter = min(oldLen, newLen)
        var head = 0
        while (head < shorter && old[head] == new[head]) head++
        if (head == oldLen && head == newLen) return EditorLineMap.IDENTITY
        var tail = 0
        while (tail < shorter - head && old[oldLen - 1 - tail] == new[newLen - 1 - tail]) tail++

        val firstLine = countLines(old, 0, head)
        val oldLastLine = firstLine + countLines(old, head, oldLen - tail)
        val newLastLine = firstLine + countLines(new, head, newLen - tail)
        val start = lineStart(old, head)
        val oldLines = lines(old, start, lineEnd(old, oldLen - tail))
        val newLines = lines(new, start, lineEnd(new, newLen - tail))
        val middle = matchLines(oldLines, newLines)
        for (i in middle.indices) if (middle[i] >= 0) middle[i] += firstLine
        return EditorLineMap(firstLine, oldLastLine + 1, newLastLine - oldLastLine, middle)
    }

    /** The new index (in [new]) of each line of [old], or -1. zh-CN: [old] 中每一行在 [new] 中的下标, 或 -1. */
    internal fun matchLines(old: List<String>, new: List<String>): IntArray {
        val result = IntArray(old.size) { -1 }
        // Equal lines at both ends need no table. zh-CN: 两端相同的行无需计算表格.
        var lead = 0
        while (lead < old.size && lead < new.size && old[lead] == new[lead]) {
            result[lead] = lead
            lead++
        }
        var trail = 0
        while (trail < old.size - lead && trail < new.size - lead && old[old.size - 1 - trail] == new[new.size - 1 - trail]) {
            result[old.size - 1 - trail] = new.size - 1 - trail
            trail++
        }
        val a = old.size - lead - trail
        val b = new.size - lead - trail
        if (a == 0) return result
        if (b == 0) return result
        val pairs = if (a.toLong() * b <= MAX_MATCH_CELLS) commonLines(old, lead, a, new, lead, b) else emptyList()
        // Hunks between the matched pairs. zh-CN: 已匹配行对之间的区块.
        var i = lead
        var j = lead
        for ((pi, pj) in pairs + (lead + a to lead + b)) {
            hunk(old, i, pi, new, j, pj, result)
            if (pi < lead + a) result[pi] = pj
            i = pi + 1
            j = pj + 1
        }
        return result
    }

    // The longest common subsequence of old[oi, oi + a) and new[ni, ni + b), as pairs of indices.
    // zh-CN: old[oi, oi + a) 与 new[ni, ni + b) 的最长公共子序列, 以下标对给出.
    private fun commonLines(old: List<String>, oi: Int, a: Int, new: List<String>, ni: Int, b: Int): List<Pair<Int, Int>> {
        val table = Array(a + 1) { IntArray(b + 1) }
        for (x in a - 1 downTo 0) {
            for (y in b - 1 downTo 0) {
                table[x][y] = if (old[oi + x] == new[ni + y]) table[x + 1][y + 1] + 1 else maxOf(table[x + 1][y], table[x][y + 1])
            }
        }
        val pairs = ArrayList<Pair<Int, Int>>()
        var x = 0
        var y = 0
        while (x < a && y < b) {
            when {
                old[oi + x] == new[ni + y] -> {
                    pairs += (oi + x) to (ni + y)
                    x++
                    y++
                }
                table[x + 1][y] >= table[x][y + 1] -> x++
                else -> y++
            }
        }
        return pairs
    }

    // Old lines [i1, i2) were replaced by new lines [j1, j2). zh-CN: 旧行 [i1, i2) 被新行 [j1, j2) 替换.
    private fun hunk(old: List<String>, i1: Int, i2: Int, new: List<String>, j1: Int, j2: Int, result: IntArray) {
        if (i1 >= i2 || j1 >= j2) return
        if (i2 - i1 == j2 - j1) {
            for (k in 0 until i2 - i1) result[i1 + k] = j1 + k
            return
        }
        val trimmed = (j1 until j2).map { new[it].trim() }
        for (i in i1 until i2) {
            val text = old[i].trim()
            result[i] = when {
                text.isEmpty() -> if (i - i1 < j2 - j1) j1 + (i - i1) else -1
                else -> {
                    val same = trimmed.indexOfFirst { it == text }
                    val holder = if (same >= 0) same else trimmed.indexOfFirst { it.contains(text) }
                    val head = if (holder >= 0) holder else trimmed.indexOfFirst { it.isNotEmpty() && text.startsWith(it) }
                    when {
                        head >= 0 -> j1 + head
                        i == i1 -> j1
                        else -> -1
                    }
                }
            }
        }
    }

    private fun countLines(text: CharSequence, from: Int, to: Int): Int {
        var count = 0
        for (k in from until to) if (text[k] == '\n') count++
        return count
    }

    private fun lineStart(text: CharSequence, at: Int): Int {
        var k = at - 1
        while (k >= 0 && text[k] != '\n') k--
        return k + 1
    }

    private fun lineEnd(text: CharSequence, at: Int): Int {
        var k = at
        while (k < text.length && text[k] != '\n') k++
        return k
    }

    private fun lines(text: CharSequence, from: Int, to: Int): List<String> {
        val result = ArrayList<String>()
        var begin = from
        for (k in from until to) {
            if (text[k] == '\n') {
                result += text.subSequence(begin, k).toString().removeSuffix("\r")
                begin = k + 1
            }
        }
        result += text.subSequence(begin, to).toString().removeSuffix("\r")
        return result
    }

}
