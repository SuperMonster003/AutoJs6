package org.autojs.autojs.core.image.capture

import java.util.Locale

/**
 * Optional segment timing of the screen capture path (docs/screen-capture/ROADMAP.md P6.1), off by default. While [isEnabled], each
 * capture of a participant (`images.captureScreen` of Rhino, `image.captureScreen` of Node / Bun) is one [Shot] that records how long
 * it waited for the frame lock of the session at each of its short steps ([Shot.lockNanos], P8: the lock covers no wait any more), for a
 * new frame ([Shot.waitNanos], outside the lock), for the self-healing refreshes of the display ([Shot.healNanos]), how long copying the
 * pixels out of the Image took ([Shot.copyNanos], outside the lock, in parallel with other participants copying the same frame), how long the
 * reader of the participant took with its copy ([Shot.wrapNanos]: wrapping it, checking it), how long it slept before or between
 * attempts ([Shot.sleepNanos]), and its whole duration ([Shot.totalNanos]). The log of the session the capture asked keeps the shot (at
 * most [MAX_SHOTS] per session), so nothing outlives the session. Internal diagnostics for
 * tools/screen-capture/device_shared_capture_check.py: no script API and no setting, the probes switch it through Java interop. While
 * off, a timing point costs one volatile read; the timing points never change what a lock covers (appendix B Q4 (a)).
 *
 * zh-CN: 截图路径的可选分段计时 (docs/screen-capture/ROADMAP.md P6.1), 默认关闭. [isEnabled] 为 true 时, 参与者的每次截图 (Rhino 的 `images.captureScreen`,
 * Node / Bun 的 `image.captureScreen`) 是一个 [Shot], 记录每个短步骤等待会话帧锁 ([Shot.lockNanos], P8 起帧锁内不再等帧), 等待新帧 ([Shot.waitNanos], 在帧锁之外),
 * 显示自愈刷新 ([Shot.healNanos]) 的时长, 从 Image 复制像素 ([Shot.copyNanos], 在帧锁之外, 与复制同一帧的其他参与者并行) 与参与者的读取方处理其副本
 * ([Shot.wrapNanos]: 包装, 检查) 的时长, 尝试之前或之间睡眠的时长 ([Shot.sleepNanos]), 以及整次截图的时长 ([Shot.totalNanos]). 截图向哪个会话请求,
 * 就由该会话的日志保存这一次 (每个会话至多 [MAX_SHOTS] 次), 因此不会比会话活得更久.
 * 这是供 tools/screen-capture/device_shared_capture_check.py 使用的内部诊断: 没有脚本 API, 没有设置项, 由探针经 Java 互操作开关. 关闭时每个计时点只多一次 volatile 读取;
 * 计时点从不改变任何锁的范围 (附录 B Q4 (a)).
 */
class ScreenCaptureTiming {

    private val shots = ArrayList<Shot>()
    private var dropped = 0

    internal fun add(shot: Shot) = synchronized(shots) {
        if (shots.size < MAX_SHOTS) shots.add(shot) else dropped++
    }

    /** Shots kept so far, oldest first. zh-CN: 目前保存的截图记录, 最早的在前. */
    fun shots(): List<Shot> = synchronized(shots) { ArrayList(shots) }

    /** Shots left out after [MAX_SHOTS]. zh-CN: 超过 [MAX_SHOTS] 后未保存的截图记录数. */
    fun dropped(): Int = synchronized(shots) { dropped }

    /** Forgets every shot. zh-CN: 清空全部截图记录. */
    fun clear() = synchronized(shots) {
        shots.clear()
        dropped = 0
        frame = null
    }

    @Volatile
    private var frame: String? = null

    /**
     * The layout of the last frame a timed capture of this session copied and the way it was copied (P9.1), for example
     * `1800x2880 pixelStride 4 rowStride 7424 padding 224 copy rows`; null before the first one. See [COPY_ROWS], [COPY_WHOLE], [COPY_CROP].
     * zh-CN: 本会话最近一次计时截图所复制的帧的布局与复制方式 (P9.1), 例如 `1800x2880 pixelStride 4 rowStride 7424 padding 224 copy rows`; 第一次之前为 null.
     * 见 [COPY_ROWS], [COPY_WHOLE], [COPY_CROP].
     */
    fun frame(): String? = frame

    internal fun noteFrame(width: Int, height: Int, pixelStride: Int, rowStride: Int, way: String) {
        frame = "${width}x$height pixelStride $pixelStride rowStride $rowStride padding ${rowStride - pixelStride * width} copy $way"
    }

    /**
     * One JSON object per owner, in the order of their first shot, without the first [skipFirst] shots of each owner (the warm-up), or
     * one object of all owners together when [merged]; see [summarize] and [Summary.toJson].
     * zh-CN: 每个持有者一个 JSON 对象, 按其第一次截图的顺序, 不含每个持有者最初的 [skipFirst] 次 (暖机); [merged] 为 true 时为全部持有者合并的一个对象;
     * 见 [summarize] 与 [Summary.toJson].
     */
    fun summaries(skipFirst: Int, merged: Boolean): Array<String> = summarize(shots(), skipFirst, merged).map { it.toJson() }.toTypedArray()

    /**
     * One capture of a participant. zh-CN: 参与者的一次截图.
     */
    class Shot(
        /** Who captured (the owner name of the lease, for example `runtime@1234`). zh-CN: 截图者 (租约的持有者名称, 例如 `runtime@1234`). */
        @JvmField var owner: String = "?",
    ) {
        @JvmField var startNanos = 0L
        @JvmField var lockNanos = 0L
        @JvmField var waitNanos = 0L
        @JvmField var healNanos = 0L
        @JvmField var copyNanos = 0L

        /** The reader of the participant with its copy (wrapping it, checking it). zh-CN: 参与者的读取方处理其副本 (包装, 检查). */
        @JvmField var wrapNanos = 0L
        @JvmField var sleepNanos = 0L
        @JvmField var totalNanos = 0L

        /** Captures asked of a session (the retries of P7.4 count each). zh-CN: 向会话请求截图的次数 (P7.4 的重试各计一次). */
        @JvmField var attempts = 0

        internal var log: ScreenCaptureTiming? = null

        /** Durations of [SEGMENTS], in that order. zh-CN: [SEGMENTS] 各分段的时长, 顺序相同. */
        fun segments() = longArrayOf(lockNanos, waitNanos, healNanos, copyNanos, wrapNanos, sleepNanos)
    }

    /** Percentiles and mean of one measure, in milliseconds. zh-CN: 某项度量的百分位数与均值, 单位毫秒. */
    data class Stats(val p50: Double, val p95: Double, val mean: Double) {
        companion object {
            fun of(nanos: LongArray): Stats {
                if (nanos.isEmpty()) return Stats(0.0, 0.0, 0.0)
                val ordered = nanos.sortedArray()
                return Stats(percentile(ordered, 0.5) / 1e6, percentile(ordered, 0.95) / 1e6, nanos.average() / 1e6)
            }
        }
    }

    /**
     * The shots of one owner: [total] of the whole captures, [segments] per name of [SEGMENTS] plus `other` (the part of a capture no
     * segment covers: orientation checks, bookkeeping), [shares] the mean of each segment over the mean total, and [coverage] the sum of
     * the segment means (without `other`) over the mean total.
     * zh-CN: 一个持有者的截图: [total] 为整次截图, [segments] 按 [SEGMENTS] 的名称再加 `other` (没有分段覆盖的部分: 方向检查, 记账), [shares] 为各分段均值占
     * 平均总时长的比例, [coverage] 为各分段均值之和 (不含 `other`) 占平均总时长的比例.
     */
    data class Summary(
        val owner: String,
        val count: Int,
        val attempts: Int,
        val total: Stats,
        val segments: Map<String, Stats>,
        val shares: Map<String, Double>,
        val coverage: Double,
    ) {
        /**
         * `{"owner":..,"n":..,"attempts":..,"coverage":..,"total":{"p50":..,"p95":..,"mean":..},"segments":{"lock":{"p50":..,"p95":..,"mean":..,"share":..},..}}`,
         * milliseconds with 3 decimals, shares and coverage as fractions.
         * zh-CN: 毫秒保留 3 位小数, 占比与覆盖率为小数.
         */
        fun toJson(): String = buildString {
            append("{\"owner\":").append(quote(owner)).append(",\"n\":").append(count).append(",\"attempts\":").append(attempts)
            append(",\"coverage\":").append(number(coverage)).append(",\"total\":").append(stats(total, null)).append(",\"segments\":{")
            segments.entries.forEachIndexed { index, (name, value) ->
                if (index > 0) append(',')
                append(quote(name)).append(':').append(stats(value, shares[name]))
            }
            append("}}")
        }

        private fun stats(value: Stats, share: Double?) = buildString {
            append("{\"p50\":").append(number(value.p50)).append(",\"p95\":").append(number(value.p95)).append(",\"mean\":").append(number(value.mean))
            if (share != null) append(",\"share\":").append(number(share))
            append('}')
        }
    }

    companion object {

        /** Shots a session keeps at most. zh-CN: 每个会话至多保存的截图记录数. */
        const val MAX_SHOTS = 4096

        /** Segment names in the order of [Shot.segments]. zh-CN: 分段名称, 顺序与 [Shot.segments] 相同. */
        @JvmField
        val SEGMENTS = arrayOf("lock", "wait", "heal", "copy", "wrap", "sleep")

        @Volatile
        private var enabled = false

        private val current = ThreadLocal<Shot>()

        /** Whether captures are timed; false by default. zh-CN: 是否为截图计时; 默认 false. */
        @JvmStatic
        fun isEnabled() = enabled

        /** Switches the timing on or off (the probes of the check script). zh-CN: 打开或关闭计时 (由检查脚本的探针调用). */
        @JvmStatic
        fun setEnabled(value: Boolean) {
            enabled = value
            if (!value) current.remove()
        }

        /**
         * Starts timing a capture of [owner] on this thread; null while the timing is off or when a capture of this thread is already timed
         * (the outer one keeps the time). Pass the result to [end].
         * zh-CN: 开始为本线程上 [owner] 的一次截图计时; 计时关闭, 或本线程已有正在计时的截图时返回 null (由外层截图计时). 把结果交给 [end].
         */
        @JvmStatic
        fun begin(owner: String): Shot? {
            if (!enabled || current.get() != null) return null
            return Shot(owner).also {
                it.startNanos = System.nanoTime()
                current.set(it)
            }
        }

        /**
         * Ends [shot] (null is ignored) and hands it to the log of the session it asked for a capture ([attempt]); a shot that never
         * asked one (no lease, a recording frame) is dropped.
         * zh-CN: 结束 [shot] (null 时忽略) 并交给其请求截图的会话 ([attempt]) 的日志; 从未请求截图的截图 (没有租约, 录制画面) 被丢弃.
         */
        @JvmStatic
        fun end(shot: Shot?) {
            shot ?: return
            shot.totalNanos = System.nanoTime() - shot.startNanos
            if (current.get() === shot) current.remove()
            shot.log?.add(shot)
        }

        /**
         * The start of a timed segment: [System.nanoTime] while a capture of this thread is timed, otherwise 0 (and the matching `add`
         * call does nothing).
         * zh-CN: 计时分段的起点: 本线程有正在计时的截图时为 [System.nanoTime], 否则为 0 (对应的 `add` 调用什么也不做).
         */
        @JvmStatic
        fun mark(): Long = if (enabled && current.get() != null) System.nanoTime() else 0L

        /**
         * The capture of this thread asks [log]'s session for a frame (once per attempt); the shot belongs to that session.
         * zh-CN: 本线程的截图向 [log] 所属会话请求一帧 (每次尝试一次); 本次截图记录属于该会话.
         */
        @JvmStatic
        fun attempt(log: ScreenCaptureTiming) {
            if (!enabled) return
            val shot = current.get() ?: return
            shot.attempts++
            shot.log = log
        }

        /**
         * The frame lock was taken after waiting since [since] (each short step of a capture takes it once).
         * zh-CN: 自 [since] 起等待后取得了帧锁 (截图的每个短步骤各取一次).
         */
        @JvmStatic
        fun addLock(since: Long) {
            shotSince(since)?.let { it.lockNanos += System.nanoTime() - since }
        }

        @JvmStatic
        fun addWait(since: Long) {
            shotSince(since)?.let { it.waitNanos += System.nanoTime() - since }
        }

        @JvmStatic
        fun addHeal(since: Long) {
            shotSince(since)?.let { it.healNanos += System.nanoTime() - since }
        }

        @JvmStatic
        fun addCopy(since: Long) {
            shotSince(since)?.let { it.copyNanos += System.nanoTime() - since }
        }

        /**
         * The copy segment, plus the layout of the copied frame and the way it was copied ([COPY_ROWS], [COPY_WHOLE], [COPY_CROP]) for
         * [frame] of the session's log.
         * zh-CN: 复制段, 另把所复制帧的布局与复制方式 ([COPY_ROWS], [COPY_WHOLE], [COPY_CROP]) 记入会话日志的 [frame].
         */
        @JvmStatic
        fun addCopy(since: Long, width: Int, height: Int, pixelStride: Int, rowStride: Int, way: String) {
            val shot = shotSince(since) ?: return
            shot.copyNanos += System.nanoTime() - since
            shot.log?.noteFrame(width, height, pixelStride, rowStride, way)
        }

        /** Padded rows copied one by one into the bitmap (one copy, P9.1). zh-CN: 带填充的行逐行复制进位图 (一次复制, P9.1). */
        const val COPY_ROWS = "rows"

        /** Rows without padding copied in one block (one copy). zh-CN: 不带填充的行整块复制 (一次复制). */
        const val COPY_WHOLE = "whole"

        /** Padded plane copied whole and cropped (two copies; without the native library). zh-CN: 带填充的平面整块复制后裁剪 (两次复制; 原生库不可用时). */
        const val COPY_CROP = "crop"

        @JvmStatic
        fun addWrap(since: Long) {
            shotSince(since)?.let { it.wrapNanos += System.nanoTime() - since }
        }

        @JvmStatic
        fun addSleep(since: Long) {
            shotSince(since)?.let { it.sleepNanos += System.nanoTime() - since }
        }

        private fun shotSince(since: Long): Shot? = if (since == 0L) null else current.get()

        /** Owner name of the summary of all owners together. zh-CN: 全部持有者合并汇总时的持有者名称. */
        const val ALL_OWNERS = "*"

        /**
         * Groups [shots] by owner (in the order of each owner's first shot), leaves out the first [skipFirst] shots of each owner and
         * sums up the rest, per owner or, when [merged], all owners together as [ALL_OWNERS]; owners with no shot left are left out.
         * zh-CN: 按持有者分组 [shots] (按各持有者第一次截图的顺序), 去掉每个持有者最初的 [skipFirst] 次后汇总其余部分, 按持有者汇总, 或在 [merged] 为 true 时
         * 把全部持有者合并为 [ALL_OWNERS]; 没有剩余截图的持有者不出现.
         */
        @JvmStatic
        fun summarize(shots: List<Shot>, skipFirst: Int, merged: Boolean = false): List<Summary> {
            val groups = LinkedHashMap<String, MutableList<Shot>>()
            shots.forEach { groups.getOrPut(it.owner) { ArrayList() }.add(it) }
            val kept = groups.mapValues { (_, all) -> all.drop(skipFirst.coerceAtLeast(0)) }.filterValues { it.isNotEmpty() }
            val parts = if (merged) mapOf(ALL_OWNERS to kept.values.flatten()).filterValues { it.isNotEmpty() } else kept
            return parts.map { (owner, list) -> summaryOf(owner, list) }
        }

        private fun summaryOf(owner: String, kept: List<Shot>): Summary {
            val totals = LongArray(kept.size) { kept[it].totalNanos }
            val perSegment = SEGMENTS.indices.map { index -> LongArray(kept.size) { kept[it].segments()[index] } }
            val others = LongArray(kept.size) { (kept[it].totalNanos - kept[it].segments().sum()).coerceAtLeast(0L) }
            val total = Stats.of(totals)
            val segments = LinkedHashMap<String, Stats>()
            val shares = LinkedHashMap<String, Double>()
            SEGMENTS.forEachIndexed { index, name ->
                segments[name] = Stats.of(perSegment[index])
                shares[name] = ratio(perSegment[index].average(), totals.average())
            }
            segments["other"] = Stats.of(others)
            shares["other"] = ratio(others.average(), totals.average())
            val coverage = ratio(perSegment.sumOf { it.average() }, totals.average())
            return Summary(owner, kept.size, kept.sumOf { it.attempts }, total, segments, shares, coverage)
        }

        private fun ratio(part: Double, whole: Double) = if (whole > 0.0) part / whole else 0.0

        // Nearest rank on the sorted values, as the check script does.
        // zh-CN: 在已排序的值上取最近秩, 与检查脚本相同.
        private fun percentile(ordered: LongArray, q: Double): Double {
            val index = Math.round(q * (ordered.size - 1)).toInt().coerceIn(0, ordered.size - 1)
            return ordered[index].toDouble()
        }

        private fun number(value: Double) = String.format(Locale.ROOT, "%.3f", value)

        private fun quote(text: String) = buildString {
            append('"')
            text.forEach { c ->
                when {
                    c == '"' || c == '\\' -> append('\\').append(c)
                    c < ' ' -> append(String.format(Locale.ROOT, "\\u%04x", c.code))
                    else -> append(c)
                }
            }
            append('"')
        }
    }
}
