package org.autojs.autojs.core.console

/**
 * Picks the newest log lines that fit a byte budget for the clipboard (docs/feedback-680/ROADMAP.md P15.1).
 *
 * The clipboard text travels through Binder, whose buffer is about 1 MB per process and is shared by every transaction
 * in flight, and the clipboard service sends it again to each reader (the clipboard overlay of Android 13+, input
 * methods). Android 11+ writes the text as UTF-8 and earlier versions as UTF-16, so every char is counted with the
 * larger of the two encodings: 2 bytes up to U+07FF, 3 bytes for the rest of the BMP, 4 bytes for a surrogate pair.
 * The line separator counts like any other char. Lines are taken from the newest one backwards and stay contiguous;
 * when the newest line alone exceeds the budget, its beginning is kept without splitting a surrogate pair.
 *
 * zh-CN: 为剪贴板挑选不超过字节预算的最新日志行 (docs/feedback-680/ROADMAP.md P15.1).
 * 剪贴板文本经 Binder 传递, 每个进程的 Binder 缓冲约 1 MB 且由所有进行中的事务共用, 剪贴板服务还会把文本再发给每个读者 (Android 13+ 的剪贴板浮层, 输入法).
 * Android 11+ 以 UTF-8 写入文本, 更早的版本以 UTF-16 写入, 因此每个字符按两种编码中较大者计: U+07FF 及以下 2 字节, BMP 其余字符 3 字节, 代理对 4 字节.
 * 行分隔符与其他字符同样计入. 从最新一行往回取, 所取各行保持连续; 最新一行单独就超出预算时保留其开头部分, 不拆开代理对.
 */
object ConsoleClipBudget {

    /**
     * About a quarter of the Binder buffer: measured on API 33, a single clipboard write of 994 KB in UTF-8 succeeded
     * and 1.3 MB failed (docs/feedback-680/evidence/p15.1-*.md).
     * zh-CN: 约为 Binder 缓冲的四分之一: API 33 实测单次写入剪贴板 994 KB (UTF-8) 成功, 1.3 MB 失败 (docs/feedback-680/evidence/p15.1-*.md).
     */
    const val DEFAULT_MAX_BYTES = 256 * 1024

    const val SEPARATOR = "\n"

    /**
     * @property text the lines joined with [SEPARATOR]. zh-CN: 以 [SEPARATOR] 连接的各行.
     * @property includedCount how many of the newest lines are in [text], a truncated one included. zh-CN: [text] 包含的最新行数 (含被截断的一行).
     * @property totalCount how many lines were offered. zh-CN: 提供的总行数.
     * @property isNewestTruncated whether [text] is only the beginning of the newest line. zh-CN: [text] 是否只是最新一行的开头部分.
     */
    data class Result(
        val text: String,
        val includedCount: Int,
        val totalCount: Int,
        val isNewestTruncated: Boolean,
    ) {
        /** Whether every offered line is in [text] in full. zh-CN: 是否所有行都完整地包含在 [text] 中. */
        val isComplete: Boolean
            get() = includedCount == totalCount && !isNewestTruncated
    }

    /** Budget bytes of [text]. zh-CN: [text] 计入预算的字节数. */
    @JvmStatic
    fun bytesOf(text: CharSequence): Long {
        var bytes = 0L
        var i = 0
        val length = text.length
        while (i < length) {
            val step = charStep(text, i)
            bytes += stepBytes(text, i, step)
            i += step
        }
        return bytes
    }

    /**
     * Takes the newest [items] that fit [maxBytes] once rendered; older items are not rendered at all, so a full console
     * of long entries costs only what fits.
     * zh-CN: 取渲染后不超过 [maxBytes] 的最新 [items]; 更早的条目根本不渲染, 因此满载长条目的控制台只付出放得下的那部分开销.
     */
    @JvmStatic
    @JvmOverloads
    fun <T> takeLatest(items: List<T>, maxBytes: Int = DEFAULT_MAX_BYTES, render: (T) -> CharSequence): Result {
        require(maxBytes > 0) { "maxBytes must be positive: $maxBytes" }
        val total = items.size
        if (total == 0) return Result("", 0, 0, false)
        val separatorBytes = bytesOf(SEPARATOR)
        val chosen = ArrayList<CharSequence>()
        var used = 0L
        for (index in total - 1 downTo 0) {
            val line = render(items[index])
            val cost = bytesOf(line) + if (chosen.isEmpty()) 0 else separatorBytes
            if (used + cost > maxBytes) {
                if (chosen.isEmpty()) {
                    return Result(head(line, maxBytes.toLong()), 1, total, true)
                }
                break
            }
            used += cost
            chosen.add(line)
        }
        val builder = StringBuilder()
        for (index in chosen.indices.reversed()) {
            builder.append(chosen[index])
            if (index > 0) builder.append(SEPARATOR)
        }
        return Result(builder.toString(), chosen.size, total, false)
    }

    /** The longest beginning of [text] within [maxBytes], never ending inside a surrogate pair. zh-CN: [text] 不超过 [maxBytes] 的最长开头, 不会停在代理对中间. */
    private fun head(text: CharSequence, maxBytes: Long): String {
        var bytes = 0L
        var i = 0
        val length = text.length
        while (i < length) {
            val step = charStep(text, i)
            val cost = stepBytes(text, i, step)
            if (bytes + cost > maxBytes) break
            bytes += cost
            i += step
        }
        return text.subSequence(0, i).toString()
    }

    private fun charStep(text: CharSequence, index: Int): Int {
        val c = text[index]
        return if (Character.isHighSurrogate(c) && index + 1 < text.length && Character.isLowSurrogate(text[index + 1])) 2 else 1
    }

    private fun stepBytes(text: CharSequence, index: Int, step: Int): Int = when {
        step == 2 -> 4
        text[index].code < 0x800 -> 2
        else -> 3
    }

}
