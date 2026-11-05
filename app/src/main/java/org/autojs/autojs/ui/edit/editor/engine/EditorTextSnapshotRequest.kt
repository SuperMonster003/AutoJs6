package org.autojs.autojs.ui.edit.editor.engine

import java.util.concurrent.atomic.AtomicReference

/**
 * Thrown when an asynchronous editor engine does not deliver the text for a save or run in time (docs/feedback-680/ROADMAP.md T5).
 * The save or run is cancelled instead of silently using a possibly stale cached text.
 * zh-CN: 异步编辑器引擎未能及时交回用于保存或运行的文本时抛出 (docs/feedback-680/ROADMAP.md T5).
 * 本次保存或运行随之取消, 不再静默使用可能过期的缓存文本.
 */
class EditorEngineNotRespondingException(message: String? = null) : IllegalStateException(message)

/**
 * One text request of a save or run to an asynchronous editor engine (docs/feedback-680/ROADMAP.md T5).
 * The request waits [firstWaitMs], asks the engine once more and gives up at [totalWaitMs] after the start.
 * The first reply wins; replies arriving after the timeout only refresh the engine's cache through [onLateReply].
 * zh-CN: 一次保存或运行向异步编辑器引擎索取文本的请求 (docs/feedback-680/ROADMAP.md T5).
 * 先等 [firstWaitMs], 再向引擎补发一次请求, 自开始起满 [totalWaitMs] 仍无回复则放弃.
 * 以第一个回复为准; 超时之后到达的回复只经 [onLateReply] 刷新引擎缓存.
 */
internal class EditorTextSnapshotRequest(
    private val scheduler: Scheduler,
    private val request: (reply: (String) -> Unit) -> Unit,
    private val onDelivered: (String) -> Unit,
    private val onLateReply: (String) -> Unit,
    private val onTimedOut: () -> Unit,
    private val onRequestFailed: (Throwable) -> Unit,
    private val onFinished: (EditorTextSnapshotRequest) -> Unit = {},
    private val firstWaitMs: Long = FIRST_WAIT_MS,
    private val totalWaitMs: Long = TOTAL_WAIT_MS,
) {

    fun interface Scheduler {
        /** Runs [action] after [delayMs] and returns a handle that cancels it. zh-CN: [delayMs] 后执行 [action], 返回可取消它的句柄. */
        fun schedule(delayMs: Long, action: () -> Unit): () -> Unit
    }

    private enum class State { PENDING, DELIVERED, TIMED_OUT, FAILED, CANCELLED }

    private val state = AtomicReference(State.PENDING)

    @Volatile
    private var cancelScheduled: () -> Unit = {}

    fun start() {
        val reply: (String) -> Unit = ::handleReply
        try {
            request(reply)
        } catch (e: Throwable) {
            if (finish(State.FAILED)) onRequestFailed(e)
            return
        }
        if (state.get() != State.PENDING) return
        cancelScheduled = scheduler.schedule(firstWaitMs) { retry(reply) }
        // A reply may have arrived between the check above and the scheduling.
        // zh-CN: 回复可能在上面的检查与调度之间到达.
        if (state.get() != State.PENDING) cancelScheduled()
    }

    /** Abandons the request without any callback, e.g. when the engine is destroyed. zh-CN: 放弃请求且不回调, 例如引擎被销毁时. */
    fun cancel() {
        finish(State.CANCELLED)
    }

    private fun retry(reply: (String) -> Unit) {
        if (state.get() != State.PENDING) return
        // A failing second request leaves the first one in flight until the deadline.
        // zh-CN: 第二次请求失败时, 第一次请求仍在途, 继续等到截止时间.
        runCatching { request(reply) }
        if (state.get() != State.PENDING) return
        cancelScheduled = scheduler.schedule((totalWaitMs - firstWaitMs).coerceAtLeast(0L)) { timeout() }
        if (state.get() != State.PENDING) cancelScheduled()
    }

    private fun timeout() {
        if (finish(State.TIMED_OUT)) onTimedOut()
    }

    private fun handleReply(text: String) {
        if (finish(State.DELIVERED)) {
            onDelivered(text)
            return
        }
        if (state.get() == State.TIMED_OUT) {
            onLateReply(text)
        }
    }

    private fun finish(target: State): Boolean {
        if (!state.compareAndSet(State.PENDING, target)) return false
        cancelScheduled()
        onFinished(this)
        return true
    }

    companion object {
        const val FIRST_WAIT_MS = 750L
        const val TOTAL_WAIT_MS = 2000L
    }
}
