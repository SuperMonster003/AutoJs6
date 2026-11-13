package org.autojs.autojs.core.image.capture

import java.util.function.BooleanSupplier
import java.util.function.LongSupplier
import java.util.function.Supplier
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * The frame slot of a synchronous screen capturer and the decision which frame a capture answers (docs/screen-capture/ROADMAP.md P7:
 * D6, T17 - T20, appendix B Q13, 6.5 Q16 (a) / Q17).
 *
 * The slot keeps the latest frame taken from the ImageReader open, with its sequence number, until a newer frame replaces it, the
 * cache is void (T19) or the capturer is released; readers copy it under the frame lock and never close it. A capture answers:
 *
 * 1. a frame queued in the reader, at once: a frame queued there is replaced by newer ones without another callback, so it is the
 *    newest composition (Q16 (a)); the slot never answers while the queue holds one;
 * 2. with a frame in the slot and an empty queue: a frame that arrives within the grace of two refresh periods (T17), else the frame
 *    in the slot (a still screen composes no new frame, D6);
 * 3. with no frame in the slot (the first capture, or the cache is void): the wait of the first phase for a real new frame, with the
 *    early healing at [HEAL_AT_MS] and the budget [CAPTURE_BUDGET_MS], and the end of the session after [FRAMELESS_CAPTURES_TO_STOP]
 *    such captures without a frame callback while the display is on (Q13).
 *
 * Probe (T18, Q17): when the frame a capture answers was composed [PROBE_AFTER_MS] or longer ago, the capture still answers it, and
 * once it has been read the slot is voided and the display refreshed. A live display composes a new frame within tens of
 * milliseconds and the next capture takes it from the queue; a display that gets no content any more gives the next captures no
 * frame, and they end the session as in the first phase. An old frame is so answered for about 1 s after the display died, and the
 * session ends about 3.5 s after it.
 *
 * The state is guarded by the frame lock of the capturer: every method runs under it (the capturer refreshes its display under the
 * frame lock in synchronous mode, and releases the slot under it). The pipeline calls may take the monitor of the capturer, so this
 * class takes no lock of its own.
 *
 * zh-CN:
 *
 * 同步屏幕采集器的帧槽, 以及一次截图返回哪一帧的判定 (docs/screen-capture/ROADMAP.md P7: D6, T17 - T20, 附录 B Q13, 6.5 节 Q16 (a) / Q17).
 *
 * 帧槽保持最近从 ImageReader 取得的一帧处于打开状态, 并记录其帧序号, 直到被更新的帧替换, 缓存作废 (T19) 或采集器释放; 读取方在帧锁内复制它, 不关闭它. 一次截图返回:
 *
 * 1. ImageReader 里已排队的帧, 立即返回: 排队的帧会被更新的帧替换而不再回调, 所以它就是最新的合成结果 (Q16 (a)); 队列里有帧时帧槽从不作答;
 * 2. 帧槽有帧且队列为空时: 两个刷新周期的宽限 (T17) 内到来的帧, 否则返回帧槽里的帧 (静止画面不合成新帧, D6);
 * 3. 帧槽无帧时 (首次截图, 或缓存已作废): 沿用第一期的等新帧路径, 在 [HEAL_AT_MS] 时提前自愈, 预算 [CAPTURE_BUDGET_MS], 连续 [FRAMELESS_CAPTURES_TO_STOP]
 *    次此类截图没有任何帧回调且显示亮屏时结束会话 (Q13).
 *
 * 探活 (T18, Q17): 一次截图返回的帧合成于 [PROBE_AFTER_MS] 或更早之前时, 本次截图照常返回它, 读取之后作废帧槽并刷新显示. 正常的显示会在几十毫秒内合成新帧,
 * 下一次截图从队列取到它; 不再获得内容的显示让之后的截图取不到帧, 按第一期的方式结束会话. 因此显示失效后旧帧最多再返回约 1 秒, 会话在约 3.5 秒后结束.
 *
 * 状态由采集器的帧锁保护: 每个方法都在帧锁内运行 (同步模式下采集器在帧锁内刷新显示, 也在帧锁内释放帧槽). 管线调用可能获取采集器的监视器, 所以本类不另设锁.
 */
class ScreenCaptureFrames<F : Any>(private val pipeline: Pipeline<F>) {

    /**
     * What the frame slot needs of the capturer; the times are in milliseconds of the uptime clock (CLOCK_MONOTONIC).
     * zh-CN: 帧槽对采集器的需求; 时间单位为 uptime 时钟 (CLOCK_MONOTONIC) 的毫秒.
     */
    interface Pipeline<F : Any> {
        fun now(): Long

        /** The image callbacks of any reader so far. zh-CN: 迄今任一 ImageReader 的图像回调次数. */
        fun imageCallbacks(): Long

        /** Forgets the signal of the frames that arrived so far. zh-CN: 忘掉此前到达的帧信号. */
        fun clearFrameSignal()

        /** Waits for a frame signal until [untilMillis]; true when one came, false on timeout or release. zh-CN: 等待帧信号直到 [untilMillis]; 收到时返回 true, 超时或释放时返回 false. */
        fun awaitFrameSignal(untilMillis: Long): Boolean

        /** The newest queued frame without waiting (older queued frames are closed), or null. zh-CN: 不等待地取最新排队帧 (更旧的排队帧被关闭), 没有时返回 null. */
        fun acquireLatest(): F?

        /** Whether [frame] has the size the display has now. zh-CN: [frame] 的尺寸是否与显示当前的尺寸一致. */
        fun fits(frame: F): Boolean

        /** When [frame] was composed, or a negative value when unknown. zh-CN: [frame] 的合成时刻, 未知时为负值. */
        fun composedAt(frame: F): Long

        fun close(frame: F)

        /** Refreshes the display with a new reader (the slot is voided first). zh-CN: 以新的 ImageReader 刷新显示 (此前帧槽已作废). */
        fun refresh()

        /** The rotation and the power state of the default display; another value voids the slot (T19). zh-CN: 默认显示的方向与亮灭状态; 值变化时帧槽作废 (T19). */
        fun displaySignature(): Int

        fun isDisplayOn(): Boolean

        /** The refresh rate of the default display in Hz, or 0 when unknown. zh-CN: 默认显示的刷新率 (Hz), 未知时为 0. */
        fun refreshRate(): Float

        fun isReleased(): Boolean

        /** Stops the projection because the display gets no content any more (Q13); releases the capturer. zh-CN: 因显示不再获得内容而停止投影 (Q13); 会释放采集器. */
        fun stopForNoFrames()
    }

    private var slot: F? = null
    private var slotSignature = 0
    private var slotComposedAt = 0L
    private var probeAfterRead = false
    private var framelessCaptures = 0

    /** Frames taken from the reader so far (T20). zh-CN: 迄今从 ImageReader 取得的帧数 (T20). */
    var sequence = 0L
        private set

    /** Refreshes of the display by this slot so far (healing, T18, T19). zh-CN: 迄今本帧槽刷新显示的次数 (自愈, T18, T19). */
    var heals = 0L
        private set

    /** Whether the slot holds a frame. zh-CN: 帧槽是否有帧. */
    val hasFrame: Boolean
        get() = slot != null

    /**
     * The frame a capture answers (see the class), or null when none came within the budget, or the session ended. The frame stays
     * owned by the slot: read it under the frame lock, do not close it, then call [afterRead].
     * zh-CN: 一次截图返回的帧 (见类说明); 预算内没有帧或会话已结束时返回 null. 帧仍归帧槽所有: 在帧锁内读取, 不要关闭, 然后调用 [afterRead].
     */
    fun capture(): F? {
        if (pipeline.isReleased()) return null
        val start = pipeline.now()
        val callbacksAtStart = pipeline.imageCallbacks()
        val signature = pipeline.displaySignature()
        if (slot != null && signature != slotSignature) {
            // T19: the display turned, or switched on or off, since the frame in the slot was taken.
            // zh-CN: T19: 取得帧槽里的帧之后显示转了方向或亮灭有变化.
            heal()
        }
        pipeline.clearFrameSignal()
        take(signature)?.let { return it }
        if (slot == null) return awaitFrame(start, callbacksAtStart, signature)

        val graceEnd = start + graceMillis(pipeline.refreshRate())
        while (pipeline.awaitFrameSignal(graceEnd)) {
            pipeline.clearFrameSignal()
            take(signature)?.let { return it }
            if (slot == null) return awaitFrame(start, callbacksAtStart, signature)
        }
        if (pipeline.isReleased()) return null
        // A callback may have been missed while the reader was being replaced; asking costs nothing.
        // zh-CN: 替换 ImageReader 期间可能漏掉回调; 再问一次没有代价.
        take(signature)?.let { return it }
        val cached = slot ?: return awaitFrame(start, callbacksAtStart, signature)
        if (pipeline.now() - slotComposedAt >= PROBE_AFTER_MS) probeAfterRead = true
        return cached
    }

    /**
     * Runs after the frame [capture] answered has been read, under the same frame lock. [accepted] false (the reader refused the frame,
     * e.g. a cleared buffer right after a resize) voids the slot, so that the next capture waits for a real new frame. Otherwise the
     * probe of T18 runs when [capture] asked for it.
     * zh-CN: 在 [capture] 返回的帧读取完毕后, 于同一帧锁内运行. [accepted] 为 false (读取方拒绝了该帧, 例如尺寸变化后立即出现的清空缓冲区) 时作废帧槽,
     * 使下一次截图等真正的新帧. 否则在 [capture] 要求时执行 T18 的探活.
     */
    fun afterRead(accepted: Boolean) {
        if (!accepted) {
            probeAfterRead = false
            dropSlot()
            return
        }
        if (probeAfterRead) {
            probeAfterRead = false
            heal()
        }
    }

    /**
     * Closes the frame in the slot; the next capture waits for a real new frame (T19). Idempotent.
     * zh-CN: 关闭帧槽里的帧; 下一次截图等真正的新帧 (T19). 可重复调用.
     */
    fun dropSlot() {
        val frame = slot ?: return
        slot = null
        pipeline.close(frame)
    }

    /**
     * Empties the slot without closing its frame, for the release of the capturer (which closes it after its reader).
     * zh-CN: 清空帧槽但不关闭其中的帧, 供采集器释放时使用 (在关闭 ImageReader 之后关闭它).
     */
    fun takeSlot(): F? = slot.also {
        slot = null
        probeAfterRead = false
    }

    private fun heal() {
        heals++
        dropSlot()
        probeAfterRead = false
        pipeline.refresh()
    }

    private fun take(signature: Int): F? {
        val frame = pipeline.acquireLatest() ?: return null
        if (!pipeline.fits(frame)) {
            // A frame of the size before a turn: drop it and refresh the display once more.
            // zh-CN: 转屏之前尺寸的帧: 丢弃并再次刷新显示.
            pipeline.close(frame)
            heal()
            return null
        }
        slot?.let { pipeline.close(it) }
        slot = frame
        slotSignature = signature
        sequence++
        framelessCaptures = 0
        val now = pipeline.now()
        val composedAt = pipeline.composedAt(frame)
        // An unknown time, or one of another clock (in the future), counts as now.
        // zh-CN: 未知时刻, 或来自其他时钟的时刻 (位于将来), 按当前时刻计.
        slotComposedAt = if (composedAt in 0..now) composedAt else now
        probeAfterRead = now - slotComposedAt >= PROBE_AFTER_MS
        return frame
    }

    // The wait of the first phase (no frame in the slot): heal early, wait in slices within the budget, and count the captures that
    // got no frame callback at all although they healed while the display is on (Q13).
    // zh-CN: 第一期的等待方式 (帧槽无帧): 提前自愈, 在预算内分片等待, 并统计已自愈却没有任何帧回调且显示亮屏的截图次数 (Q13).
    private fun awaitFrame(start: Long, callbacksAtStart: Long, signature: Int): F? {
        val deadline = start + CAPTURE_BUDGET_MS
        val healsBefore = heals
        var healed = false
        while (heals - healsBefore <= MAX_HEALS_PER_CAPTURE) {
            if (pipeline.isReleased()) return null
            val now = pipeline.now()
            if (now >= deadline) break
            if (!healed && now - start >= HEAL_AT_MS) {
                healed = true
                heal()
            }
            val phaseEnd = if (healed) deadline else min(deadline, start + HEAL_AT_MS)
            pipeline.awaitFrameSignal(min(phaseEnd, now + WAIT_SLICE_MS))
            pipeline.clearFrameSignal()
            take(signature)?.let { return it }
        }
        if (pipeline.isReleased()) return null
        if (healed && pipeline.imageCallbacks() == callbacksAtStart && pipeline.isDisplayOn()) {
            if (++framelessCaptures >= FRAMELESS_CAPTURES_TO_STOP) {
                pipeline.stopForNoFrames()
                return null
            }
        } else {
            framelessCaptures = 0
        }
        // Timed out: refresh the display once more to recover from a pipeline that gives no frame; never answer an old frame here.
        // zh-CN: 超时: 再刷新一次显示, 以从不出帧的管线中恢复; 此处绝不返回旧帧.
        heal()
        return null
    }

    companion object {

        /** The budget of a capture without a frame in the slot (the first phase). zh-CN: 帧槽无帧时一次截图的预算 (第一期). */
        const val CAPTURE_BUDGET_MS = 1200L

        /** The wait slice of such a capture. zh-CN: 此类截图的等待切片. */
        const val WAIT_SLICE_MS = 60L

        /**
         * A still screen composes no new frame: past this wait without one, a capture without a frame in the slot refreshes the display
         * once so that it composes the current content, instead of spending the whole budget.
         * zh-CN: 静止画面不会合成新帧: 帧槽无帧的截图等待超过此时长仍无新帧时, 刷新一次显示使其合成当前内容, 而不是耗尽全部预算.
         */
        const val HEAL_AT_MS = 250L

        /**
         * Captures in a row that healed but got no image callback at all while the default display is on, after which the capturer stops
         * the projection itself (P5.0, appendix B Q13): some systems (HyperOS on Android 15) silently stop the virtual display for good
         * when a screen mirroring or recording display is created or removed after it.
         * zh-CN: 已自愈却没有任何图像回调, 且默认显示亮屏的连续截图次数, 达到后采集器自行停止投影 (P5.0, 附录 B Q13): 部分系统 (Android 15 的 HyperOS)
         * 在其后有投屏或录屏显示建立或销毁时会静默且永久地停止虚拟显示.
         */
        const val FRAMELESS_CAPTURES_TO_STOP = 2

        /** The age of an answered frame from which the display is probed (T18). zh-CN: 返回的帧达到此 "年龄" 时探活显示 (T18). */
        const val PROBE_AFTER_MS = 1000L

        /** The grace bounds (T17). zh-CN: 宽限的上下限 (T17). */
        const val MIN_GRACE_MS = 20L
        const val MAX_GRACE_MS = 50L

        /** Frames of the wrong size a capture heals for at most, besides the early healing. zh-CN: 除提前自愈外, 一次截图最多为尺寸不符的帧自愈的次数. */
        private const val MAX_HEALS_PER_CAPTURE = 4

        /**
         * Retries of a whole capture that answered no frame, by `images.captureScreen` and the Node bridge (P7.4): a pause between the
         * attempts, at most [RETRY_ATTEMPTS] attempts and no new attempt past [RETRY_BUDGET_MS], so that two captures that waited for a
         * frame in vain (the budget of each, then Q13) end the retries, and quick misses (a recording without a frame yet) are retried.
         * zh-CN: `images.captureScreen` 与 Node 桥接对未取到帧的整次截图的重试 (P7.4): 两次尝试之间暂停, 最多 [RETRY_ATTEMPTS] 次,
         * 超过 [RETRY_BUDGET_MS] 后不再尝试; 因此两次白等的截图 (各自用满预算, 之后按 Q13) 即结束重试, 很快返回的空结果 (录屏尚无画面) 仍会重试.
         */
        const val RETRY_PAUSE_MS = 40L
        const val RETRY_ATTEMPTS = 8
        const val RETRY_BUDGET_MS = 2 * CAPTURE_BUDGET_MS

        /**
         * Two refresh periods of a display refreshing at [refreshRate] Hz, within [MIN_GRACE_MS] - [MAX_GRACE_MS] (T17); an unknown rate
         * gives the upper bound.
         * zh-CN: 刷新率为 [refreshRate] Hz 的显示的两个刷新周期, 限制在 [MIN_GRACE_MS] - [MAX_GRACE_MS] 之内 (T17); 刷新率未知时取上限.
         */
        @JvmStatic
        fun graceMillis(refreshRate: Float): Long {
            if (refreshRate.isNaN() || refreshRate <= 0f) return MAX_GRACE_MS
            return (2000f / refreshRate).roundToLong().coerceIn(MIN_GRACE_MS, MAX_GRACE_MS)
        }

        /**
         * Runs [attempt] until it answers a result (see [RETRY_PAUSE_MS]); [pause] waits between two attempts and answers false to stop
         * (the session ended, or the thread was interrupted). Null when no attempt answered.
         * zh-CN: 反复执行 [attempt] 直到得到结果 (见 [RETRY_PAUSE_MS]); [pause] 在两次尝试之间等待, 返回 false 时停止 (会话已结束, 或线程被中断). 都没有结果时返回 null.
         */
        @JvmStatic
        fun <T : Any> retryCapture(clock: LongSupplier, pause: BooleanSupplier, attempt: Supplier<T?>): T? {
            val deadline = clock.asLong + RETRY_BUDGET_MS
            var attempts = 0
            while (true) {
                attempt.get()?.let { return it }
                if (++attempts >= RETRY_ATTEMPTS || clock.asLong + RETRY_PAUSE_MS >= deadline || !pause.asBoolean) return null
            }
        }

    }

}
