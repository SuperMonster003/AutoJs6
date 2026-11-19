package org.autojs.autojs.pluginclient

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import java.lang.ref.WeakReference

/**
 * The `script.lifecycle` feature of the dev connection (JetBrains plugin roadmap P7.4, Q31 A): a connection that declared it
 * in its hello hears, as `script` frames, when the scripts its own `run` / `rerun` / `run_project` commands and `script.run`
 * requests started begin and end, so that an IDE run session lasts as long as the script. Every execution reported gets
 * exactly one `started` followed by exactly one `ended` (reason `success`, `error` or `stopped`); a launch that started no
 * execution gets a single `ended` with a null `executionId`. Connections that did not declare the feature are not tracked at
 * all, nothing changes for them.
 *
 * - One global [ScriptExecutionListener] (registered once, on the first tracked launch) hears every execution; only the
 *   executions launched through [launch] for a declaring connection are reported.
 * - Race: a short script may start, or even end, on its thread before its launch returns the execution. While a launch is in
 *   progress the events of executions nobody claimed yet are kept (plain values, never the execution), and [launch] replays
 *   those of its own execution when it claims it; the rest are dropped when no launch is in progress.
 * - Rerun: a `started` first sends the `ended` (stopped) of every execution of the same id whose stop was requested and that
 *   has not reported its end yet, so a rerun reads "old ended, new started" even while the old thread winds down; the late
 *   end of the old one is then ignored.
 * - Process-level state (AGENTS.md, "script resources and static references"): records hold the connection weakly and are
 *   removed when their execution ends; a closed connection is dropped from its records ([connectionClosed]), the events of
 *   its scripts are then not sent (no replay) until another connection takes them over with [list].
 *
 * zh-CN: 开发连接的 `script.lifecycle` 能力 (JetBrains 插件路线图 P7.4, Q31 A): 在 hello 中声明了它的连接, 以 `script` 帧获知由它自己的
 * `run` / `rerun` / `run_project` 命令与 `script.run` 请求启动的脚本何时开始, 何时结束, IDE 的运行会话因此能持续到脚本结束. 每个被报告的执行恰好
 * 一条 `started`, 随后恰好一条 `ended` (原因为 `success`, `error` 或 `stopped`); 没有启动任何执行的启动只发一条 `executionId` 为 null 的 `ended`.
 * 未声明该能力的连接完全不登记, 行为不变.
 * - 一个全局 [ScriptExecutionListener] (在第一次登记的启动时注册, 只注册一次) 获知所有执行; 只报告经 [launch] 为声明了能力的连接启动的执行.
 * - 竞态: 短脚本可能在启动返回执行之前就已在其线程上开始甚至结束. 启动进行期间, 尚无人认领的执行的事件被暂存 (只存数值, 从不持有执行),
 *   [launch] 认领自己的执行时重放其事件; 其余的在没有启动进行时丢弃.
 * - 重新运行: 发送 `started` 之前, 先为同一 id 下已请求停止但尚未报告结束的每个执行发送 `ended` (stopped), 因此即使旧线程仍在收尾, 重新运行
 *   读到的也是 "旧的结束, 新的开始"; 之后旧执行迟到的结束被忽略.
 * - 进程级状态 (AGENTS.md "脚本资源与静态引用"): 记录以弱引用持有连接, 执行结束时移除; 连接关闭时从其记录中去掉 ([connectionClosed]),
 *   之后其脚本的事件不再发送 (不补发), 直到另一个连接经 [list] 接管它们.
 *
 * Created by SuperMonster003 on Nov 19, 2026.
 */
class RemoteScriptLifecycle @JvmOverloads constructor(
    /** Whether ScriptEngineService still has the execution (false: it ended or never ran). zh-CN: ScriptEngineService 是否仍有该执行 (false: 已结束或从未运行). */
    private val isKnown: (executionId: Int) -> Boolean,
    /** Registers [listener] as a global execution listener; called once. zh-CN: 把 [listener] 注册为全局执行监听器; 只调用一次. */
    private val register: (ScriptExecutionListener) -> Unit,
    private val nameOf: (ScriptExecution) -> String? = ::defaultNameOf,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** A connection that may hear the events. zh-CN: 可能接收事件的连接. */
    interface Peer {
        /** The peer declared `script.lifecycle` in its hello. zh-CN: 对端在 hello 中声明了 `script.lifecycle`. */
        fun acceptsScriptLifecycle(): Boolean

        /** Sends a `script` frame with [data]; dropped when the connection is not open. zh-CN: 发送 `script` 帧; 连接未打开时丢弃. */
        fun writeScriptEvent(data: JsonObject)
    }

    private class Record(val executionId: Int, val id: String, val command: String, val name: String?, peer: Peer) {
        var peer: WeakReference<Peer>? = WeakReference(peer)
        /** Time of the `started` sent, 0 before it. zh-CN: 已发送的 `started` 的时间, 发送前为 0. */
        var startedAt = 0L
        var stopRequested = false
    }

    /** What the listener heard of an execution nobody claimed yet. zh-CN: 监听器对尚无人认领的执行的所见. */
    private class Early {
        var startedAt = 0L
        var endedAt = 0L
        var reason: String? = null
        var error: String? = null
    }

    private val lock = Any()
    private val records = LinkedHashMap<Int, Record>()
    private val early = HashMap<Int, Early>()
    private var launching = 0
    private var registered = false

    /** The global listener (registered once by [launch]). zh-CN: 全局监听器 (由 [launch] 注册一次). */
    val listener: ScriptExecutionListener = object : ScriptExecutionListener {
        override fun onStart(execution: ScriptExecution) = onStarted(execution.id)
        override fun onSuccess(execution: ScriptExecution, result: Any?) = onEnded(execution.id, null)
        override fun onException(execution: ScriptExecution, e: Throwable?) = onEnded(execution.id, e ?: RuntimeException())
    }

    /** Number of tracked executions, for tests. zh-CN: 登记中的执行数, 供测试使用. */
    val size: Int
        get() = synchronized(lock) { records.size }

    /**
     * Runs [start] for a command of [peer] and returns its execution. When [peer] declared the feature the execution is
     * tracked under [id] (sent back as it came) and [command]; a launch that returns no execution (or throws) is reported
     * as a single `ended` without an execution id.
     * zh-CN: 为 [peer] 的命令运行 [start] 并返回其执行. [peer] 声明了该能力时, 以 [id] (原样回传) 与 [command] 登记该执行; 没有返回执行 (或抛出异常)
     * 的启动报告为一条不带执行 id 的 `ended`.
     */
    fun launch(peer: Peer?, id: String, command: String, start: () -> ScriptExecution?): ScriptExecution? {
        if (peer == null || !peer.acceptsScriptLifecycle()) return start()
        synchronized(lock) {
            if (!registered) {
                registered = true
                register(listener)
            }
            launching++
        }
        var execution: ScriptExecution? = null
        var failure: Throwable? = null
        try {
            execution = start()
            return execution
        } catch (e: Throwable) {
            failure = e
            throw e
        } finally {
            synchronized(lock) {
                if (execution != null) claim(peer, id, command, execution) else notStarted(peer, id, command, failure)
                if (--launching == 0) early.clear()
            }
        }
    }

    /** The dev connection stopped this execution (`stop`, `rerun`). zh-CN: 开发连接停止了该执行 (`stop`, `rerun`). */
    fun stopRequested(executionId: Int) {
        synchronized(lock) { records[executionId]?.stopRequested = true }
    }

    /** `stopAll`: every tracked execution that started. zh-CN: `stopAll`: 每个已开始的登记执行. */
    fun stopAllRequested() {
        synchronized(lock) { records.values.forEach { if (it.startedAt != 0L) it.stopRequested = true } }
    }

    /** [peer] closed: its records stay until their scripts end, without it. zh-CN: [peer] 已关闭: 其记录保留到脚本结束, 但不再指向它. */
    fun connectionClosed(peer: Peer) {
        synchronized(lock) { records.values.forEach { if (it.peer?.get() === peer) it.peer = null } }
    }

    /**
     * The `script.list` result: the scripts dev connections started that still run, with `own` telling those of [peer].
     * When [peer] declared the feature it takes over the scripts whose connection has closed: their `ended` goes to it.
     * zh-CN: `script.list` 的结果: 由开发连接启动且仍在运行的脚本, `own` 表示由 [peer] 启动的. [peer] 声明了该能力时, 它接管连接已关闭的脚本:
     * 这些脚本的 `ended` 改发给它.
     */
    fun list(peer: Peer?): JsonObject = synchronized(lock) {
        val adopts = peer != null && peer.acceptsScriptLifecycle()
        val scripts = JsonArray()
        records.values.forEach { record ->
            var owner = record.peer?.get()
            if (owner == null && adopts) {
                record.peer = WeakReference(peer)
                owner = peer
            }
            scripts.add(JsonObject().apply {
                addProperty("id", record.id)
                addProperty("command", record.command)
                addProperty("executionId", record.executionId)
                record.name?.let { addProperty("name", it) }
                if (record.startedAt != 0L) addProperty("startedAt", record.startedAt)
                addProperty("own", peer != null && owner === peer)
            })
        }
        JsonObject().apply { add("scripts", scripts) }
    }

    private fun onStarted(executionId: Int) {
        synchronized(lock) {
            val record = records[executionId]
            if (record != null) {
                if (record.startedAt == 0L) sendStarted(record, clock(), flush = true)
            } else {
                earlyOf(executionId)?.startedAt = clock()
            }
        }
    }

    private fun onEnded(executionId: Int, e: Throwable?) {
        synchronized(lock) {
            val record = records.remove(executionId)
            if (record != null) {
                val reason = reasonOf(e, record.stopRequested)
                finish(record, clock(), reason, errorOf(reason, e))
            } else {
                earlyOf(executionId)?.let {
                    val reason = reasonOf(e, false)
                    it.endedAt = clock()
                    it.reason = reason
                    it.error = errorOf(reason, e)
                }
            }
        }
    }

    /** Where to keep the events of an unclaimed execution: only while a launch is in progress. zh-CN: 未认领执行的事件暂存处: 只在启动进行期间. */
    private fun earlyOf(executionId: Int): Early? = when {
        launching == 0 -> null
        early.size >= MAX_EARLY -> early[executionId]
        else -> early.getOrPut(executionId) { Early() }
    }

    private fun claim(peer: Peer, id: String, command: String, execution: ScriptExecution) {
        val record = Record(execution.id, id, command, runCatching { nameOf(execution) }.getOrNull(), peer)
        val seen = early.remove(record.executionId)
        if (seen != null && seen.endedAt != 0L) {
            // Ended before its launch returned. zh-CN: 在启动返回之前就已结束.
            sendStarted(record, if (seen.startedAt != 0L) seen.startedAt else seen.endedAt, flush = true)
            sendEnded(record, seen.endedAt, seen.reason!!, seen.error)
            return
        }
        records[record.executionId] = record
        when {
            seen != null && seen.startedAt != 0L -> sendStarted(record, seen.startedAt, flush = true)
            // Not started and gone (a start that never came): it will not report anything. zh-CN: 未开始且已不在 (从未到来的启动): 它不会再报告.
            !isKnown(record.executionId) -> {
                records.remove(record.executionId)
                finish(record, clock(), REASON_ERROR, NOT_STARTED)
            }
        }
    }

    private fun notStarted(peer: Peer, id: String, command: String, failure: Throwable?) {
        val data = JsonObject().apply {
            addProperty("event", EVENT_ENDED)
            addProperty("id", id)
            addProperty("command", command)
            add("executionId", null)
            addProperty("reason", REASON_ERROR)
            addProperty("error", failure?.let { summaryOf(it) } ?: NOT_STARTED)
            addProperty("durationMs", 0L)
            addProperty("ts", clock())
        }
        peer.writeScriptEvent(data)
    }

    /** Sends the `started` of [record] unless sent, then its `ended`. zh-CN: 若未发送则先发 [record] 的 `started`, 再发其 `ended`. */
    private fun finish(record: Record, ts: Long, reason: String, error: String?) {
        if (record.startedAt == 0L) sendStarted(record, ts, flush = true)
        sendEnded(record, ts, reason, error)
    }

    private fun sendStarted(record: Record, ts: Long, flush: Boolean) {
        if (flush) {
            // A rerun stopped the earlier executions of this id: they end first. zh-CN: 重新运行停止了此 id 先前的执行: 它们先结束.
            val previous = records.values.filter { it !== record && it.id == record.id && it.stopRequested }
            previous.forEach { records.remove(it.executionId) }
            previous.forEach {
                if (it.startedAt == 0L) sendStarted(it, ts, flush = false)
                sendEnded(it, ts, REASON_STOPPED, null)
            }
        }
        record.startedAt = ts
        send(record, eventOf(EVENT_STARTED, record, ts))
    }

    private fun sendEnded(record: Record, ts: Long, reason: String, error: String?) {
        send(record, eventOf(EVENT_ENDED, record, ts).apply {
            addProperty("reason", reason)
            error?.let { addProperty("error", it) }
            addProperty("durationMs", (ts - record.startedAt).coerceAtLeast(0L))
        })
    }

    private fun send(record: Record, data: JsonObject) {
        val peer = record.peer?.get() ?: return
        if (peer.acceptsScriptLifecycle()) peer.writeScriptEvent(data)
    }

    private fun eventOf(event: String, record: Record, ts: Long) = JsonObject().apply {
        addProperty("event", event)
        addProperty("id", record.id)
        addProperty("command", record.command)
        addProperty("executionId", record.executionId)
        record.name?.let { addProperty("name", it) }
        addProperty("ts", ts)
    }

    companion object {

        const val COMMAND_RUN = "run"
        const val COMMAND_RERUN = "rerun"
        const val COMMAND_RUN_PROJECT = "run_project"
        const val COMMAND_SCRIPT_RUN = "script.run"

        const val EVENT_STARTED = "started"
        const val EVENT_ENDED = "ended"

        const val REASON_SUCCESS = "success"
        const val REASON_ERROR = "error"
        const val REASON_STOPPED = "stopped"

        /** The `error` of an execution that never ran. zh-CN: 从未运行的执行的 `error`. */
        const val NOT_STARTED = "Failed to start script"

        /** Longest `error` summary. zh-CN: `error` 摘要的最大长度. */
        const val MAX_ERROR_LENGTH = 300

        /** Cap of the events kept for unclaimed executions during launches. zh-CN: 启动期间为未认领执行暂存的事件上限. */
        private const val MAX_EARLY = 64

        /** `stopped` for an interruption (stop, rerun, stopAll, the script's own `exit()`) or a requested stop; else `error`. */
        @JvmStatic
        fun reasonOf(e: Throwable?, stopRequested: Boolean): String = when {
            e == null -> REASON_SUCCESS
            stopRequested || ScriptInterruptedException.causedByInterrupt(e) -> REASON_STOPPED
            else -> REASON_ERROR
        }

        private fun errorOf(reason: String, e: Throwable?): String? = if (reason == REASON_ERROR && e != null) summaryOf(e) else null

        /** First line of the message (else the class name), at most [MAX_ERROR_LENGTH] characters. zh-CN: 消息的第一行 (没有时为类名), 最多 [MAX_ERROR_LENGTH] 个字符. */
        @JvmStatic
        fun summaryOf(e: Throwable): String {
            val line = e.message?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }
            return (line ?: e.javaClass.simpleName).take(MAX_ERROR_LENGTH)
        }

        private fun defaultNameOf(execution: ScriptExecution): String? = execution.source?.elegantPath
    }

}
