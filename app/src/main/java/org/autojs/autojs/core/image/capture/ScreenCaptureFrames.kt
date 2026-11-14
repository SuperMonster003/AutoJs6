package org.autojs.autojs.core.image.capture

import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.BooleanSupplier
import java.util.function.LongSupplier
import java.util.function.Supplier
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * The frame slot of a synchronous screen capturer, the decision which frame a capture answers (docs/screen-capture/ROADMAP.md P7:
 * D6, T17 - T20, appendix B Q13, 6.5 Q16 (a) / Q17), and the split of the frame lock (P8: T21, T22, 6.5 Q18 (a)).
 *
 * The slot keeps the latest frame taken from the ImageReader open, with its sequence number, until a newer frame replaces it, the
 * cache is void (T19), the slot was idle for [IDLE_RELEASE_MS] (T22) or the capturer is released. A capture answers a copy of a frame
 * that the caller owns:
 *
 * 1. a frame queued in the reader, at once: a frame queued there is replaced by newer ones without another callback, so it is the
 *    newest composition (Q16 (a)); the slot never answers while the queue holds one;
 * 2. with an empty queue, the frame in the slot at once when the participant of the capture (its owner, a lease) has not had it yet:
 *    nothing newer was composed since it was taken (Q18 (a)), so participants that capture at the same time get the same frame;
 * 3. with a frame in the slot the participant had already and an empty queue: a frame that arrives within the grace of two refresh
 *    periods (T17), else the frame in the slot (a still screen composes no new frame, D6);
 * 4. with no frame in the slot (the first capture, or the cache is void): the wait of the first phase for a real new frame, with the
 *    early healing at [HEAL_AT_MS] and the budget [CAPTURE_BUDGET_MS], and the end of the session after [FRAMELESS_CAPTURES_TO_STOP]
 *    such captures without a frame callback while the display is on (Q13); captures that overlap count as one.
 *
 * A capture without an owner (a capturer used without a session) has had every frame taken before it started.
 *
 * Probe (T18, Q17): when the frame a capture answers was composed [PROBE_AFTER_MS] or longer ago, the capture still answers it, and
 * once it has been read the slot is voided and the display refreshed. A live display composes a new frame within tens of
 * milliseconds and the next capture takes it from the queue; a display that gets no content any more gives the next captures no
 * frame, and they end the session as in the first phase. An old frame is so answered for about 1 s after the display died, and the
 * session ends about 3.5 s after it.
 *
 * Locks (T21, Q18 (a)): the frame lock of the capturer guards the state of this class and covers only short steps: acquiring and
 * closing an Image, refreshing the display and switching its surface (the capturer does both under the frame lock). Waiting for a frame
 * runs outside it, on the frame signal of the pipeline, and so does copying: a capture pins the frame it answers, and every capture
 * copies its own Bitmap out of the pinned Image outside the frame lock, in parallel with the other participants. A frame that is
 * replaced or voided while it is copied is closed after its last reader. Before the capturer closes its reader (a refresh, the
 * release) it waits under the frame lock until no frame is being copied ([drain]), so no Image is read while it is closed (appendix B
 * Q4 (a)). A capture alone copies each frame once (T20).
 *
 * zh-CN:
 *
 * 同步屏幕采集器的帧槽, 一次截图返回哪一帧的判定 (docs/screen-capture/ROADMAP.md P7: D6, T17 - T20, 附录 B Q13, 6.5 节 Q16 (a) / Q17), 以及帧锁的划分
 * (P8: T21, T22, 6.5 节 Q18 (a)).
 *
 * 帧槽保持最近从 ImageReader 取得的一帧处于打开状态, 并记录其帧序号, 直到被更新的帧替换, 缓存作废 (T19), 帧槽空闲 [IDLE_RELEASE_MS] (T22) 或采集器释放.
 * 一次截图返回某一帧的副本, 副本归调用方所有:
 *
 * 1. ImageReader 里已排队的帧, 立即返回: 排队的帧会被更新的帧替换而不再回调, 所以它就是最新的合成结果 (Q16 (a)); 队列里有帧时帧槽从不作答;
 * 2. 队列为空时, 若本次截图的参与者 (其持有者, 即租约) 还没拿到过帧槽里的帧, 立即返回它: 取得它之后没有更新的合成 (Q18 (a)), 因此同时截图的参与者得到同一帧;
 * 3. 帧槽里的帧参与者已拿到过且队列为空时: 两个刷新周期的宽限 (T17) 内到来的帧, 否则返回帧槽里的帧 (静止画面不合成新帧, D6);
 * 4. 帧槽无帧时 (首次截图, 或缓存已作废): 沿用第一期的等新帧路径, 在 [HEAL_AT_MS] 时提前自愈, 预算 [CAPTURE_BUDGET_MS], 连续 [FRAMELESS_CAPTURES_TO_STOP]
 *    次此类截图没有任何帧回调且显示亮屏时结束会话 (Q13); 时间上重叠的截图只算一次.
 *
 * 没有持有者的截图 (不经会话使用的采集器) 视为已拿到在它开始之前取得的每一帧.
 *
 * 探活 (T18, Q17): 一次截图返回的帧合成于 [PROBE_AFTER_MS] 或更早之前时, 本次截图照常返回它, 读取之后作废帧槽并刷新显示. 正常的显示会在几十毫秒内合成新帧,
 * 下一次截图从队列取到它; 不再获得内容的显示让之后的截图取不到帧, 按第一期的方式结束会话. 因此显示失效后旧帧最多再返回约 1 秒, 会话在约 3.5 秒后结束.
 *
 * 锁 (T21, Q18 (a)): 采集器的帧锁保护本类的状态, 只覆盖短步骤: 取得与关闭 Image, 刷新显示与切换其 Surface (采集器在帧锁内做这两件事). 等帧在帧锁之外进行,
 * 依据管线的帧信号; 复制也在帧锁之外: 截图钉住它要返回的帧, 每次截图在帧锁之外从被钉住的 Image 复制自己的 Bitmap, 与其他参与者并行. 复制期间被替换或作废的帧在
 * 最后一个读者结束后关闭. 采集器关闭 ImageReader 之前 (刷新, 释放) 在帧锁内等到没有任何帧正在被复制 ([drain]), 因此关闭期间没有任何对 Image 的读取
 * (附录 B Q4 (a)). 只有一次截图时每帧只复制一次 (T20).
 */
class ScreenCaptureFrames<F : Any, B : Any>(private val pipeline: Pipeline<F, B>, private val lock: Any) {

    /**
     * What the frame slot needs of the capturer; the times are in milliseconds of the uptime clock (CLOCK_MONOTONIC). Unless noted,
     * the calls run under the frame lock.
     * zh-CN: 帧槽对采集器的需求; 时间单位为 uptime 时钟 (CLOCK_MONOTONIC) 的毫秒. 除非另有说明, 调用都在帧锁内进行.
     */
    interface Pipeline<F : Any, B : Any> {
        /** Any thread. zh-CN: 任意线程. */
        fun now(): Long

        /** The image callbacks of any reader so far. zh-CN: 迄今任一 ImageReader 的图像回调次数. */
        fun imageCallbacks(): Long

        /**
         * The frame signal: a count that grows with each frame callback of the current reader, each [wake] and the release.
         * zh-CN: 帧信号: 当前 ImageReader 每次帧回调, 每次 [wake] 以及释放时都会增长的计数.
         */
        fun signal(): Long

        /**
         * Outside the frame lock: waits until [signal] differs from [seen] or until [untilMillis]; true when it changed.
         * zh-CN: 在帧锁之外: 等到 [signal] 不同于 [seen] 或到达 [untilMillis]; 变化时返回 true.
         */
        fun awaitSignal(seen: Long, untilMillis: Long): Boolean

        /** Grows the signal, so that waiting captures look again. zh-CN: 增长信号, 让等待中的截图重新查看. */
        fun wake()

        /**
         * The checks of the capturer at the start of a capture, before any frame is taken (the size of the reader against the display,
         * a refresh asked by a display change).
         * zh-CN: 采集器在截图开始, 取帧之前的检查 (ImageReader 尺寸与显示是否一致, 显示变化要求的刷新).
         */
        fun prepare()

        /**
         * The newest queued frame without waiting (older queued frames are closed), or null; ready to be read by several threads at
         * once.
         * zh-CN: 不等待地取最新排队帧 (更旧的排队帧被关闭), 没有时返回 null; 取得的帧可以同时被多个线程读取.
         */
        fun acquireLatest(): F?

        /**
         * The frames the reader lets the capturer hold open at once (ImageReader maxImages). zh-CN: ImageReader 允许采集器同时持有的帧数 (maxImages).
         */
        fun maxFrames(): Int

        /** Whether [frame] has the size the display has now. zh-CN: [frame] 的尺寸是否与显示当前的尺寸一致. */
        fun fits(frame: F): Boolean

        /** When [frame] was composed, or a negative value when unknown. zh-CN: [frame] 的合成时刻, 未知时为负值. */
        fun composedAt(frame: F): Long

        fun close(frame: F)

        /**
         * Outside the frame lock, while [frame] is pinned: copies its pixels into a new buffer; other threads may copy the same frame
         * at the same time.
         * zh-CN: 在帧锁之外, [frame] 被钉住期间: 把它的像素复制进新的缓冲; 其他线程可能同时复制同一帧.
         */
        fun copyFrame(frame: F): B

        /** Refreshes the display with a new reader (the slot is voided and drained first). zh-CN: 以新的 ImageReader 刷新显示 (此前帧槽已作废并已排空). */
        fun refresh()

        /** The rotation and the power state of the default display; another value voids the slot (T19). zh-CN: 默认显示的方向与亮灭状态; 值变化时帧槽作废 (T19). */
        fun displaySignature(): Int

        fun isDisplayOn(): Boolean

        /** The refresh rate of the default display in Hz, or 0 when unknown. zh-CN: 默认显示的刷新率 (Hz), 未知时为 0. */
        fun refreshRate(): Float

        fun isReleased(): Boolean

        /** Whether a recording surface feeds the encoder instead of the reader (T7). zh-CN: 是否由录制 Surface 代替 ImageReader 向编码器供图 (T7). */
        fun isRecording(): Boolean

        /** Stops the projection because the display gets no content any more (Q13); releases the capturer. zh-CN: 因显示不再获得内容而停止投影 (Q13); 会释放采集器. */
        fun stopForNoFrames()

        /**
         * Runs [releaseIfIdle] on a thread of the capturer [delayMillis] later (T22). zh-CN: [delayMillis] 毫秒后在采集器的线程上运行 [releaseIfIdle] (T22).
         */
        fun scheduleIdleCheck(delayMillis: Long)
    }

    /**
     * What a capture answers: [copy] belongs to the caller, [sequence] is the number of the frame (captures that got the same frame have
     * the same one). Hand it to [afterRead] once it has been read.
     * zh-CN: 一次截图的结果: [copy] 归调用方所有, [sequence] 是该帧的序号 (得到同一帧的截图序号相同). 读取之后交给 [afterRead].
     */
    class Captured<B : Any> internal constructor(
        val copy: B,
        val sequence: Long,
        internal val probe: Boolean,
    )

    // A frame taken from the reader: in the slot, or replaced or voided while captures still copy it (retired). Guarded by the frame lock.
    // zh-CN: 从 ImageReader 取得的一帧: 在帧槽中, 或在仍有截图复制它时被替换或作废 (已撤下). 由帧锁保护.
    private class Held<F : Any>(val frame: F, val sequence: Long, val signature: Int, val composedAt: Long) {
        var readers = 0
        var retired = false
    }

    // One call of capture(): its steps under the frame lock, and the waits and the copy between them outside it.
    // zh-CN: 一次 capture() 调用: 帧锁内的各个步骤, 以及步骤之间在锁外的等待与复制.
    private class Attempt(val owner: Any?) {
        var started = false
        var prepared = false
        var waiting = false
        var start = 0L
        var startSequence = 0L
        var callbacksAtStart = 0L
        var healsAtStart = 0L
        var ownHeals = 0L
        var graceEnd = 0L
        var awaiting = false
        var awaitHealsBase = 0L
        var healed = false
    }

    private sealed interface Step<out F : Any>

    private object Done : Step<Nothing>

    private class Wait(val seen: Long, val until: Long) : Step<Nothing>

    private class Read<F : Any>(val held: Held<F>, val probe: Boolean) : Step<F>

    // Guarded by the frame lock. zh-CN: 由帧锁保护.
    private var slot: Held<F>? = null
    private val draining = ArrayList<Held<F>>()
    private val lastSeen = WeakHashMap<Any, Long>()
    private var taken = 0L
    private var healCount = 0L
    private var waiting = 0
    private var drains = 0
    private var framelessCaptures = 0
    private var framelessCountedAt = Long.MIN_VALUE
    private var lastHealAt = Long.MIN_VALUE
    private var lastActivity = 0L
    private var idleCheckPending = false
    private var idleReleaseCount = 0L

    /** Frames taken from the reader so far (T20). zh-CN: 迄今从 ImageReader 取得的帧数 (T20). */
    val sequence: Long
        get() = synchronized(lock) { taken }

    /** Refreshes of the display by this slot so far (healing, T18, T19). zh-CN: 迄今本帧槽刷新显示的次数 (自愈, T18, T19). */
    val heals: Long
        get() = synchronized(lock) { healCount }

    /** Whether the slot holds a frame. zh-CN: 帧槽是否有帧. */
    val hasFrame: Boolean
        get() = synchronized(lock) { slot != null }

    /** Frames held open: the slot and the frames still copied after they were replaced. zh-CN: 保持打开的帧: 帧槽, 以及被替换后仍在复制的帧. */
    val heldFrames: Int
        get() = synchronized(lock) { heldCount() }

    /** Captures that wait for their frame now. zh-CN: 当前正在等待帧的截图数. */
    val waitingCaptures: Int
        get() = synchronized(lock) { waiting }

    /** Slots released for being idle so far (T22). zh-CN: 迄今因空闲而释放帧槽的次数 (T22). */
    val idleReleases: Long
        get() = synchronized(lock) { idleReleaseCount }

    /**
     * The frame a capture of [owner] answers (see the class) as a copy the caller owns, or null when none came within the budget, the
     * session ended or a recording feeds the encoder. [owner] is the participant (its lease), null for a capturer without a session.
     * Call it without holding the frame lock, then call [afterRead] once the copy has been read.
     * zh-CN: [owner] 的一次截图返回的帧 (见类说明), 以归调用方所有的副本形式返回; 预算内没有帧, 会话已结束或录制正在向编码器供图时返回 null. [owner] 是参与者
     * (其租约), 不经会话使用的采集器为 null. 调用时不要持有帧锁, 读取副本之后调用 [afterRead].
     */
    @JvmOverloads
    fun capture(owner: Any? = null): Captured<B>? {
        if (pipeline.isReleased()) return null
        val attempt = Attempt(owner)
        try {
            while (true) {
                when (val next = timedLock { step(attempt) }) {
                    is Done -> return null
                    is Wait -> pipeline.awaitSignal(next.seen, next.until)
                    is Read -> return read(next)
                }
            }
        } finally {
            if (attempt.waiting) synchronized(lock) { leave(attempt) }
        }
    }

    /**
     * Runs after the copy [captured] has been read. [accepted] false (the reader refused the frame, e.g. a cleared buffer right after a
     * resize) voids the slot, so that the next capture waits for a real new frame. Otherwise the probe of T18 runs when the capture asked
     * for it. Nothing happens when the slot holds another frame by now.
     * zh-CN: 在副本 [captured] 读取完毕后运行. [accepted] 为 false (读取方拒绝了该帧, 例如尺寸变化后立即出现的清空缓冲区) 时作废帧槽, 使下一次截图等真正的新帧.
     * 否则在该次截图要求时执行 T18 的探活. 帧槽此时已换成另一帧时不做任何事.
     */
    fun afterRead(captured: Captured<B>, accepted: Boolean) {
        if (accepted && !captured.probe) return
        timedLock {
            if (pipeline.isReleased() || drains > 0 || slot?.sequence != captured.sequence) return
            if (accepted) heal(null) else dropSlot()
        }
    }

    /**
     * Voids the slot: its frame is closed now, or after the captures that copy it (T19). Idempotent.
     * zh-CN: 作废帧槽: 其中的帧立即关闭, 或在正在复制它的截图结束后关闭 (T19). 可重复调用.
     */
    fun dropSlot() {
        synchronized(lock) {
            val held = slot ?: return
            slot = null
            retire(held)
        }
    }

    /**
     * Under the frame lock, without holding any other monitor the copying captures could wait for: waits until no capture copies a frame
     * any more, so that the reader can be closed (appendix B Q4 (a)). The frame lock is released while waiting; captures that come
     * meanwhile take and pin no frame. The wait is not interrupted (a copy ends within milliseconds).
     * zh-CN: 在帧锁内调用, 且不得持有正在复制的截图可能等待的其他监视器: 等到没有任何截图在复制帧, 以便关闭 ImageReader (附录 B Q4 (a)). 等待期间释放帧锁;
     * 其间到来的截图不取帧也不钉帧. 等待不可中断 (一次复制在几毫秒内结束).
     */
    fun drain() {
        synchronized(lock) {
            if (!hasReaders()) return
            drains++
            var interrupted = false
            try {
                while (hasReaders()) {
                    try {
                        lockWait(DRAIN_SLICE_MS)
                    } catch (_: InterruptedException) {
                        interrupted = true
                    }
                }
            } finally {
                drains--
                if (interrupted) Thread.currentThread().interrupt()
                pipeline.wake()
            }
        }
    }

    /**
     * Empties the slot without closing its frame, for the release of the capturer (which closes it after its reader); call [drain] first.
     * zh-CN: 清空帧槽但不关闭其中的帧, 供采集器释放时使用 (在关闭 ImageReader 之后关闭它); 先调用 [drain].
     */
    fun takeSlot(): F? = synchronized(lock) {
        val held = slot ?: return null
        slot = null
        if (held.readers > 0) {
            // Still copied (no drain before): closed after its readers instead of handed over.
            // zh-CN: 仍在复制 (之前未排空): 改为在读者结束后关闭, 不交出.
            retire(held)
            return null
        }
        liveFrames.decrementAndGet()
        held.frame
    }

    /**
     * T22: releases the slot (closes its frame) when no capture ran for [IDLE_RELEASE_MS]; otherwise checks again when that time will
     * have passed. The next capture waits for a new frame and heals as the first one does.
     * zh-CN: T22: 没有任何截图超过 [IDLE_RELEASE_MS] 时释放帧槽 (关闭其中的帧); 否则在届时再检查. 之后的第一次截图与首次截图一样等新帧并自愈.
     */
    fun releaseIfIdle() {
        synchronized(lock) {
            idleCheckPending = false
            if (pipeline.isReleased() || slot == null) return
            if (waiting > 0 || drains > 0 || hasReaders()) return scheduleIdleCheck(IDLE_RELEASE_MS)
            val idle = pipeline.now() - lastActivity
            if (idle < IDLE_RELEASE_MS) return scheduleIdleCheck(IDLE_RELEASE_MS - idle)
            idleReleaseCount++
            dropSlot()
        }
    }

    private inline fun <T> timedLock(block: () -> T): T {
        // The "lock" segment of the timing (P6.1): the wait for the frame lock, at each step of a capture and before it unpins a frame.
        // zh-CN: 计时的 "lock" 段 (P6.1): 截图每一步以及解除钉住帧之前等待帧锁的时长.
        val since = ScreenCaptureTiming.mark()
        synchronized(lock) {
            ScreenCaptureTiming.addLock(since)
            return block()
        }
    }

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private fun lockWait(millis: Long) = (lock as java.lang.Object).wait(millis)

    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
    private fun lockNotifyAll() = (lock as java.lang.Object).notifyAll()

    private fun step(attempt: Attempt): Step<F> {
        if (pipeline.isReleased() || pipeline.isRecording()) return finish(attempt)
        if (!attempt.started) {
            attempt.started = true
            attempt.waiting = true
            waiting++
            attempt.start = pipeline.now()
            attempt.startSequence = taken
            attempt.callbacksAtStart = pipeline.imageCallbacks()
            attempt.healsAtStart = healCount
            lastActivity = attempt.start
        }
        // The reader is about to be closed: take and pin nothing until it is replaced.
        // zh-CN: ImageReader 即将关闭: 在它被替换之前不取帧也不钉帧.
        if (drains > 0) return Wait(pipeline.signal(), pipeline.now() + WAIT_SLICE_MS)
        if (!attempt.prepared) {
            attempt.prepared = true
            pipeline.prepare()
        }
        val signature = pipeline.displaySignature()
        if (slot.let { it != null && it.signature != signature }) {
            // T19: the display turned, or switched on or off, since the frame in the slot was taken.
            // zh-CN: T19: 取得帧槽里的帧之后显示转了方向或亮灭有变化.
            heal(attempt)
        }
        // Read before looking at the queue: a frame that arrives after the look changes the signal, so the wait below returns at once.
        // zh-CN: 在查看队列之前读取: 查看之后到达的帧会改变信号, 因此下面的等待立即返回.
        val seen = pipeline.signal()
        val blocked = heldCount() + 1 >= pipeline.maxFrames()
        if (!blocked) take(signature, attempt)
        // A frame this participant has not had: a queued one just taken, or the newest one another capture took (Q18 (a)).
        // zh-CN: 本参与者还没拿到过的帧: 刚取得的排队帧, 或另一次截图取得的最新帧 (Q18 (a)).
        if (slot.let { it != null && it.sequence > seenBy(attempt) }) return answer(attempt)
        val now = pipeline.now()
        // The frames held are still copied: wait until one is closed instead of answering a frame while a newer one may be queued.
        // zh-CN: 持有的帧仍在被复制: 等到有一帧关闭, 而不是在可能已有更新的排队帧时返回帧槽里的帧.
        if (blocked && slot != null) return Wait(seen, now + WAIT_SLICE_MS)
        if (!attempt.awaiting) {
            if (slot != null) {
                if (attempt.graceEnd == 0L) attempt.graceEnd = attempt.start + graceMillis(pipeline.refreshRate())
                // No frame within the grace: the frame in the slot (D6).
                // zh-CN: 宽限内没有新帧: 返回帧槽里的帧 (D6).
                return if (now < attempt.graceEnd) Wait(seen, attempt.graceEnd) else answer(attempt)
            }
            attempt.awaiting = true
            attempt.awaitHealsBase = attempt.ownHeals
        }
        return await(attempt, seen, now)
    }

    // The newest sequence the participant of [attempt] has had; for a capture without an owner, every frame taken before it started.
    // zh-CN: [attempt] 的参与者已拿到的最新帧序号; 没有持有者的截图视为已拿到它开始之前取得的每一帧.
    private fun seenBy(attempt: Attempt): Long {
        val owner = attempt.owner ?: return attempt.startSequence
        return lastSeen[owner] ?: Long.MIN_VALUE
    }

    // The wait of the first phase (no frame in the slot): heal early, wait in slices within the budget, and count the captures that
    // got no frame callback at all although they healed while the display is on (Q13).
    // zh-CN: 第一期的等待方式 (帧槽无帧): 提前自愈, 在预算内分片等待, 并统计已自愈却没有任何帧回调且显示亮屏的截图次数 (Q13).
    private fun await(attempt: Attempt, seen: Long, now: Long): Step<F> {
        val deadline = attempt.start + CAPTURE_BUDGET_MS
        if (now >= deadline || attempt.ownHeals - attempt.awaitHealsBase > MAX_HEALS_PER_CAPTURE) return timeout(attempt, now)
        if (!attempt.healed && now - attempt.start >= HEAL_AT_MS) {
            attempt.healed = true
            healUnlessFresh(attempt, now)
        }
        val phaseEnd = if (attempt.healed) deadline else min(deadline, attempt.start + HEAL_AT_MS)
        return Wait(seen, min(phaseEnd, now + WAIT_SLICE_MS))
    }

    private fun timeout(attempt: Attempt, now: Long): Step<F> {
        if (attempt.healed && pipeline.imageCallbacks() == attempt.callbacksAtStart && pipeline.isDisplayOn()) {
            // Captures that overlap watched the same display at the same time: only one that started after the last counted one ended
            // counts, so that participants capturing together do not end the session sooner than one participant would.
            // zh-CN: 时间上重叠的截图同时观察的是同一个显示: 只有在上一次计数的截图结束之后开始的截图才计数, 使一起截图的参与者不会比单个参与者更早结束会话.
            if (attempt.start >= framelessCountedAt) {
                framelessCountedAt = now
                if (++framelessCaptures >= FRAMELESS_CAPTURES_TO_STOP) {
                    leave(attempt)
                    pipeline.stopForNoFrames()
                    return Done
                }
            }
        } else {
            framelessCaptures = 0
        }
        // Timed out: refresh the display once more to recover from a pipeline that gives no frame; never answer an old frame here.
        // zh-CN: 超时: 再刷新一次显示, 以从不出帧的管线中恢复; 此处绝不返回旧帧.
        healUnlessFresh(attempt, now)
        return finish(attempt)
    }

    // A refresh that another capture did since this one started, less than HEAL_AT_MS ago, counts as this capture's own: captures
    // waiting together refresh the display once, not once each.
    // zh-CN: 本次截图开始之后由另一次截图做的刷新, 若距今不足 HEAL_AT_MS, 视为本次截图自己的刷新: 一起等待的截图只刷新一次显示, 而不是各刷新一次.
    private fun healUnlessFresh(attempt: Attempt, now: Long) {
        val othersHealed = healCount - attempt.healsAtStart - attempt.ownHeals > 0
        if (othersHealed && now - lastHealAt < HEAL_AT_MS) return
        heal(attempt)
    }

    private fun heal(attempt: Attempt?) {
        healCount++
        if (attempt != null) attempt.ownHeals++
        lastHealAt = pipeline.now()
        dropSlot()
        pipeline.refresh()
    }

    private fun take(signature: Int, attempt: Attempt) {
        val frame = pipeline.acquireLatest() ?: return
        if (!pipeline.fits(frame)) {
            // A frame of the size before a turn: drop it and refresh the display once more.
            // zh-CN: 转屏之前尺寸的帧: 丢弃并再次刷新显示.
            pipeline.close(frame)
            heal(attempt)
            return
        }
        liveFrames.incrementAndGet()
        val now = pipeline.now()
        val composedAt = pipeline.composedAt(frame)
        // An unknown time, or one of another clock (in the future), counts as now.
        // zh-CN: 未知时刻, 或来自其他时钟的时刻 (位于将来), 按当前时刻计.
        val held = Held(frame, ++taken, signature, if (composedAt in 0..now) composedAt else now)
        slot?.let(::retire)
        slot = held
        framelessCaptures = 0
        // Other captures wait: the frame is new to them as well.
        // zh-CN: 还有其他截图在等待: 这一帧对它们同样是新帧.
        if (waiting > 1) pipeline.wake()
    }

    private fun answer(attempt: Attempt): Step<F> {
        val held = slot!!
        val probe = pipeline.now() - held.composedAt >= PROBE_AFTER_MS
        held.readers++
        attempt.owner?.let { lastSeen[it] = held.sequence }
        leave(attempt)
        return Read(held, probe)
    }

    // Outside the frame lock: the copy of a pinned frame, in parallel with the other captures that copy it (Q18 (a)).
    // zh-CN: 在帧锁之外: 复制被钉住的帧, 与其他复制它的截图并行 (Q18 (a)).
    private fun read(step: Read<F>): Captured<B> {
        val held = step.held
        try {
            return Captured(pipeline.copyFrame(held.frame), held.sequence, step.probe)
        } finally {
            // Timed as "lock" too: with several participants the wait to unpin is as long as the wait of a step.
            // zh-CN: 同样计入 "lock": 有多个参与者时, 解除钉住前等待帧锁的时长与每一步的等待相当.
            timedLock { unpin(held) }
        }
    }

    private fun unpin(held: Held<F>) {
        if (--held.readers > 0) return
        if (held.retired) {
            draining.remove(held)
            close(held)
            // A capture may wait for a frame to be closed before it can take a new one.
            // zh-CN: 可能有截图在等某一帧关闭后才能取新帧.
            pipeline.wake()
        }
        lockNotifyAll()
    }

    private fun retire(held: Held<F>) {
        if (held.readers > 0) {
            held.retired = true
            draining += held
        } else {
            close(held)
        }
    }

    private fun close(held: Held<F>) {
        liveFrames.decrementAndGet()
        pipeline.close(held.frame)
    }

    private fun heldCount() = (if (slot != null) 1 else 0) + draining.size

    private fun hasReaders() = (slot?.readers ?: 0) > 0 || draining.isNotEmpty()

    private fun finish(attempt: Attempt): Step<F> {
        leave(attempt)
        return Done
    }

    private fun leave(attempt: Attempt) {
        if (!attempt.waiting) return
        attempt.waiting = false
        waiting--
        lastActivity = pipeline.now()
        if (slot != null) scheduleIdleCheck(IDLE_RELEASE_MS)
    }

    private fun scheduleIdleCheck(delayMillis: Long) {
        if (idleCheckPending) return
        idleCheckPending = true
        pipeline.scheduleIdleCheck(delayMillis)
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

        /**
         * T22: a slot no capture used for this long is released (its frame closed).
         * zh-CN: T22: 这么久没有任何截图使用的帧槽会被释放 (关闭其中的帧).
         */
        const val IDLE_RELEASE_MS = 5000L

        /** Frames of the wrong size a capture heals for at most, besides the early healing. zh-CN: 除提前自愈外, 一次截图最多为尺寸不符的帧自愈的次数. */
        private const val MAX_HEALS_PER_CAPTURE = 4

        /** A slice of the wait of [drain] (a copy normally ends it sooner). zh-CN: [drain] 的等待切片 (通常复制结束时提前返回). */
        private const val DRAIN_SLICE_MS = 50L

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

        // Frames held open by the frame slots of the process, for the memory gate (T22: none after a scenario).
        // zh-CN: 进程内各帧槽保持打开的帧数, 供内存门禁使用 (T22: 场景结束后为 0).
        private val liveFrames = AtomicInteger()

        /** Frames held open by the frame slots of the process (slots and frames still copied). zh-CN: 进程内各帧槽保持打开的帧数 (帧槽, 以及仍在复制的帧). */
        @JvmStatic
        fun frameCount(): Int = liveFrames.get()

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
