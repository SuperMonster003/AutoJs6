package org.autojs.autojs.core.plugin.camera

/**
 * The host's frame queue of one analysis run, depth 1 (3-Prism Camera roadmap D27, appendix C steps 4 and 5): at most
 * one frame waits while the script handles another. A new frame replaces the waiting one, which the caller releases at
 * once and which counts as a host drop; a frame whose block the host holds already, whose `seq` does not follow, or
 * that arrives after [close] is rejected. Pure Kotlin, so the JVM tests drive it with fake frames.
 * zh-CN: 一次分析的宿主帧队列, 深度 1 (3-Prism Camera 路线图 D27, 附录 C 第 4, 5 步): 脚本处理一帧时至多一帧等待. 新帧替换等待中的帧, 被替换的帧由
 * 调用方立即归还并计为一次宿主丢帧; 块已被宿主持有, `seq` 未递增或在 [close] 之后到达的帧被拒绝. 纯 Kotlin 实现, JVM 测试用假帧驱动.
 */
class CameraFrameSlot<T : Any>(
    private val bufferIndexOf: (T) -> Int,
    private val seqOf: (T) -> Long,
) {

    /** The outcome of [offer]. zh-CN: [offer] 的结果. */
    sealed class Offer<out T> {

        /** Queued; [replaced] is the frame it replaced (release it, it was counted as a drop). zh-CN: 已入队; [replaced] 是被替换的帧 (须归还, 已计为丢帧). */
        data class Accepted<T>(val replaced: T?) : Offer<T>()

        /** Not queued; the caller releases the frame when its block index is valid. zh-CN: 未入队; 块序号有效时由调用方归还该帧. */
        data class Rejected(val reason: String) : Offer<Nothing>()
    }

    private var waiting: T? = null
    private var inHand: T? = null
    private var lastSeq = 0L
    private var closed = false

    /** Frames the host replaced in this run. zh-CN: 本次分析中宿主替换掉的帧数. */
    var hostDropped: Long = 0L
        @Synchronized get
        private set

    /** The highest `seq` accepted so far, 0 before the first frame. zh-CN: 迄今接受的最大 `seq`, 首帧之前为 0. */
    val lastAcceptedSeq: Long
        @Synchronized get() = lastSeq

    @Synchronized
    fun offer(frame: T): Offer<T> {
        if (closed) return Offer.Rejected("the analysis has stopped")
        val index = bufferIndexOf(frame)
        val seq = seqOf(frame)
        if (seq <= lastSeq) return Offer.Rejected("seq $seq does not follow $lastSeq")
        if (waiting?.let(bufferIndexOf) == index || inHand?.let(bufferIndexOf) == index) {
            return Offer.Rejected("buffer $index is still held by the host")
        }
        lastSeq = seq
        val replaced = waiting
        waiting = frame
        if (replaced != null) hostDropped++
        return Offer.Accepted(replaced)
    }

    /** Hands the waiting frame to the script; null when none waits, the script still holds one, or after [close]. zh-CN: 把等待中的帧交给脚本; 没有等待帧, 脚本仍持有一帧或 [close] 之后为 null. */
    @Synchronized
    fun take(): T? {
        if (closed || inHand != null) return null
        val frame = waiting ?: return null
        waiting = null
        inHand = frame
        return frame
    }

    /**
     * Ends the script's use of [frame]; true when the caller must release it to the plugin (false after [close], when
     * the plugin has dropped the blocks, or for a frame that is not the one in hand).
     * zh-CN: 结束脚本对 [frame] 的使用; 调用方须把它归还给插件时为 true ([close] 之后插件已丢弃这些块, 或该帧不是当前持有的帧时为 false).
     */
    @Synchronized
    fun finish(frame: T): Boolean {
        if (inHand !== frame) return false
        inHand = null
        return !closed
    }

    /**
     * Whether the host holds block [bufferIndex] (waiting or in the script's hands): a frame rejected while its block is
     * held must not be released, the release would free the block the host still reads.
     * zh-CN: 宿主是否持有块 [bufferIndex] (等待中或在脚本手中): 块被持有时被拒的帧不得归还, 否则会释放宿主仍在读取的块.
     */
    @Synchronized
    fun holds(bufferIndex: Int): Boolean = waiting?.let(bufferIndexOf) == bufferIndex || inHand?.let(bufferIndexOf) == bufferIndex

    /** Whether a frame waits for the script. zh-CN: 是否有帧在等待脚本. */
    val hasWaiting: Boolean
        @Synchronized get() = !closed && waiting != null

    /** Stops the run; returns the waiting frame, which is dropped without a release. zh-CN: 停止本次分析; 返回等待中的帧, 该帧被丢弃且不归还. */
    @Synchronized
    fun close(): T? {
        if (closed) return null
        closed = true
        val frame = waiting
        waiting = null
        return frame
    }

    val isClosed: Boolean
        @Synchronized get() = closed
}
