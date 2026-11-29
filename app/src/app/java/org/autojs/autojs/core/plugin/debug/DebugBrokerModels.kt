package org.autojs.autojs.core.plugin.debug

import org.autojs.plugin.debug.adapter.api.DebugAdapterContract

/**
 * Plain models of the broker (3-Probe P2.2): the Binder layer turns Bundles into these, so the broker itself runs in JVM
 * tests without android.os.Bundle.
 * zh-CN: broker 的纯数据模型 (3-Probe P2.2): Binder 层把 Bundle 转成这些对象, broker 本身因此能在不含 android.os.Bundle
 * 的 JVM 测试里运行.
 */
data class DebugBrokerRequest(
    val requestId: Long,
    val sessionId: Int,
    val method: String,
    /** Inline arguments; null means `{}` unless [argumentsReader] is set. zh-CN: 内联参数; 为 null 且没有 [argumentsReader] 时视为 `{}`. */
    val argumentsJson: String? = null,
    val clientName: String? = null,
    /**
     * Reads arguments that came through a pipe; called on the session's lane so the order of requests is kept.
     * zh-CN: 读取经管道传来的参数; 在会话的执行通道上调用, 以保持请求顺序.
     */
    val argumentsReader: (() -> String)? = null,
)

data class DebugBrokerResponse(
    val requestId: Long,
    val ok: Boolean,
    val resultJson: String? = null,
    val errorCode: String? = null,
    val errorMessage: String? = null,
) {
    companion object {
        fun success(requestId: Long, resultJson: String) = DebugBrokerResponse(requestId, true, resultJson)
        fun failure(requestId: Long, code: String, message: String) = DebugBrokerResponse(requestId, false, null, code, message)
    }
}

data class DebugBrokerEvent(
    val type: String,
    val targetId: String?,
    val sessionId: Int?,
    val sequence: Long,
    val timestamp: Long,
    val bodyJson: String,
    val droppedCount: Int = 0,
)

data class DebugBrokerInfo(
    val brokerId: String,
    val hostVersionCode: Long,
    val hostVersionName: String,
    val methods: List<String>,
    val engines: List<String>,
    val features: List<String>,
    val exceptionFilters: List<String>,
    val evaluateContexts: List<String>,
    val maxSessions: Int = DebugAdapterContract.MAX_SESSIONS,
    val maxConcurrentCalls: Int = DebugAdapterContract.MAX_CONCURRENT_CALLS_PER_SESSION,
    val maxInlineJsonBytes: Int = DebugAdapterContract.MAX_INLINE_JSON_BYTES,
    val maxPayloadBytes: Int = DebugAdapterContract.MAX_PAYLOAD_BYTES,
    val contractVersion: Int = DebugAdapterContract.CONTRACT_VERSION,
)

/**
 * Options of `target.attach` / `target.launch`, shaped after `DebugAttachOptions` of debug-core-interfaces section 9.2.
 * zh-CN: `target.attach` / `target.launch` 的选项, 按 debug-core-interfaces 第 9.2 节的 `DebugAttachOptions` 设计.
 */
data class DebugBrokerAttachOptions(
    val stopAllThreads: Boolean = true,
    val justMyCode: Boolean = true,
    val uiThreadPauseTimeoutMs: Long = DebugAdapterContract.DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS,
    val debugChildScripts: Boolean = true,
    val childSessions: Boolean = false,
)

/** What `target.launch` starts. zh-CN: `target.launch` 启动的对象. */
sealed class DebugBrokerProgram {
    /** A device file. zh-CN: 设备上的文件. */
    data class File(val path: String) : DebugBrokerProgram()

    /** A script text; [name] names it. zh-CN: 脚本文本, [name] 是它的名字. */
    data class Text(val content: String, val name: String?) : DebugBrokerProgram()

    /** A device project directory started from its entry. zh-CN: 从入口启动的设备项目目录. */
    data class Project(val path: String) : DebugBrokerProgram()
}

/**
 * The inspector of a Node.js debug launch is listening (3-Probe T59, P2.6).
 * zh-CN: Node.js 调试启动的 Inspector 已在监听 (3-Probe T59, P2.6).
 */
data class DebugNodeWaiting(
    val executionId: String,
    val host: String,
    val port: Int,
    val entryUrl: String?,
    val remoteRoot: String?,
    val waitForFrontendTimeoutMs: Long,
    val waitTimeoutAction: String,
)

/**
 * How a Node.js debug launch ended. [errorCode] is the runtime's code (for example `ERR_AUTOJS6_NODE_INSPECTOR_OPEN_FAILED`).
 * zh-CN: Node.js 调试启动的结束情况. [errorCode] 是运行时的错误码 (例如 `ERR_AUTOJS6_NODE_INSPECTOR_OPEN_FAILED`).
 */
data class DebugNodeOutcome(
    val ok: Boolean,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val exitCode: Int? = null,
)

/**
 * Starts Node.js scripts with the inspector for `target.launch` engine `node` (3-Probe P2.6). The real one goes through
 * `NodeJsRuntimePluginBridge`; JVM tests use a fake.
 * zh-CN: 为 `target.launch` 引擎 `node` 启动带 Inspector 的 Node.js 脚本 (3-Probe P2.6). 真实实现经
 * `NodeJsRuntimePluginBridge`; JVM 测试用假实现.
 */
interface DebugNodeLauncher {

    /**
     * Runs [program] until it ends. [onWaiting] is called once the inspector listens; [onStarted] gets the runtime's
     * execution id before that, so the broker can cancel it. Failures come back as [DebugNodeOutcome], not as throws.
     * [waitForFrontendTimeoutMs] is how long the script waits for a front end; null is the default of 30 s (Q53, Q236).
     * zh-CN: 运行 [program] 直到结束. Inspector 开始监听时调用 [onWaiting]; [onStarted] 先拿到运行时的执行 id, 供 broker
     * 取消. 失败以 [DebugNodeOutcome] 返回, 不抛出. [waitForFrontendTimeoutMs] 是脚本等待前端的时长, null 表示缺省的 30 秒 (Q53, Q236).
     */
    fun run(
        program: DebugBrokerProgram,
        stopOnEntry: Boolean,
        onStarted: (String) -> Unit,
        onWaiting: (DebugNodeWaiting) -> Unit,
        waitForFrontendTimeoutMs: Long? = null,
    ): DebugNodeOutcome

    /** Stops the execution [executionId]. zh-CN: 停止执行 [executionId]. */
    fun cancel(executionId: String): Boolean

}

/** UTF-8 helpers for the contract's byte limits. zh-CN: 契约字节上限用的 UTF-8 工具. */
object DebugBrokerText {

    fun utf8Length(text: String): Int {
        var bytes = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            bytes += when {
                c.code < 0x80 -> 1
                c.code < 0x800 -> 2
                Character.isHighSurrogate(c) && i + 1 < text.length && Character.isLowSurrogate(text[i + 1]) -> {
                    i++
                    4
                }
                else -> 3
            }
            i++
        }
        return bytes
    }

    /** [text] cut to at most [maxBytes] UTF-8 bytes, never inside a character. zh-CN: 截到至多 [maxBytes] 个 UTF-8 字节, 不切断字符. */
    fun clipUtf8(text: String, maxBytes: Int): String {
        val end = prefixEnd(text, 0, maxBytes)
        return if (end == text.length) text else text.substring(0, end)
    }

    /** [text] split into pieces of at most [maxBytes] UTF-8 bytes each. zh-CN: 按每段至多 [maxBytes] 个 UTF-8 字节切分. */
    fun splitUtf8(text: String, maxBytes: Int): List<String> {
        if (text.isEmpty()) return listOf(text)
        val parts = ArrayList<String>(1)
        var start = 0
        while (start < text.length) {
            var end = prefixEnd(text, start, maxBytes)
            if (end == start) end = start + if (Character.isHighSurrogate(text[start]) && start + 1 < text.length) 2 else 1
            parts += text.substring(start, end)
            start = end
        }
        return parts
    }

    private fun prefixEnd(text: String, start: Int, maxBytes: Int): Int {
        var bytes = 0
        var i = start
        while (i < text.length) {
            val c = text[i]
            val pair = Character.isHighSurrogate(c) && i + 1 < text.length && Character.isLowSurrogate(text[i + 1])
            val size = when {
                c.code < 0x80 -> 1
                c.code < 0x800 -> 2
                pair -> 4
                else -> 3
            }
            if (bytes + size > maxBytes) return i
            bytes += size
            i += if (pair) 2 else 1
        }
        return text.length
    }

}
