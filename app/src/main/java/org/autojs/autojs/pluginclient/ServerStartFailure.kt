package org.autojs.autojs.pluginclient

import io.reactivex.exceptions.CompositeException
import java.net.BindException

/**
 * Why server mode last failed to start, or stopped on its own while listening (docs/feedback-680/ROADMAP.md F19).
 * The drawer explains it in a dialog and the server mode manager shows it as the last error.
 * zh-CN: 服务端模式最近一次启动失败, 或监听期间自行停止的原因 (docs/feedback-680/ROADMAP.md F19).
 * 抽屉用对话框说明它, 服务端模式管理器把它显示为最近错误.
 *
 * @property detail The exception text, for [Kind.OTHER] and the manager. zh-CN: 异常文本, 供 [Kind.OTHER] 与管理器使用.
 * @property whileRunning The listener had been open and stopped later. zh-CN: 监听曾经打开, 之后才停止.
 */
data class ServerStartFailure(
    val kind: Kind,
    val port: Int,
    val detail: String,
    val at: Long,
    val whileRunning: Boolean = false,
) {

    enum class Kind {
        /** ACCESS_LOCAL_NETWORK (Android 17+) is not granted. zh-CN: 未授予 ACCESS_LOCAL_NETWORK (Android 17+). */
        PERMISSION,

        /** Another listener holds the port. zh-CN: 端口被另一个监听占用. */
        PORT_IN_USE,

        OTHER,
    }

    companion object {

        private const val MAX_CAUSE_DEPTH = 16

        /**
         * [permissionGranted] decides [Kind.PERMISSION]: without the permission a start cannot succeed, whatever the
         * exception says. A port conflict is recognized anywhere in the cause chain (RxJava may wrap it).
         * zh-CN: [permissionGranted] 决定是否为 [Kind.PERMISSION]: 缺少权限时无论异常内容如何都无法启动.
         * 端口冲突在整个原因链中识别 (RxJava 可能包装它).
         */
        @JvmStatic
        fun classify(
            error: Throwable,
            port: Int,
            permissionGranted: Boolean,
            whileRunning: Boolean = false,
            at: Long = System.currentTimeMillis(),
        ): ServerStartFailure {
            val chain = causes(error)
            val kind = when {
                !permissionGranted -> Kind.PERMISSION
                chain.any { isPortInUse(it) } -> Kind.PORT_IN_USE
                else -> Kind.OTHER
            }
            return ServerStartFailure(kind, port, describe(chain), at, whileRunning)
        }

        @JvmStatic
        fun permissionDenied(port: Int, detail: String, at: Long = System.currentTimeMillis()) =
            ServerStartFailure(Kind.PERMISSION, port, detail, at)

        private fun isPortInUse(t: Throwable): Boolean {
            if (t is BindException) return true
            val message = t.message ?: return false
            return message.contains("EADDRINUSE") || message.contains("Address already in use", ignoreCase = true)
        }

        /** The error first, then its causes and the members of a CompositeException, without repeats. */
        private fun causes(error: Throwable): List<Throwable> {
            val result = ArrayList<Throwable>()
            val queue = ArrayDeque<Throwable>().apply { add(error) }
            while (queue.isNotEmpty() && result.size < MAX_CAUSE_DEPTH) {
                val t = queue.removeFirst()
                if (result.any { it === t }) continue
                result += t
                if (t is CompositeException) queue.addAll(t.exceptions)
                else t.cause?.let { queue.add(it) }
            }
            return result
        }

        private fun describe(chain: List<Throwable>): String {
            // A CompositeException only says how many errors it holds; prefer the first real one.
            // zh-CN: CompositeException 只说明包含几个异常; 优先取第一个实际异常.
            val t = chain.firstOrNull { it !is CompositeException && !it.message.isNullOrBlank() }
                ?: chain.firstOrNull { it !is CompositeException }
                ?: chain.first()
            val message = t.message?.trim()
            return if (message.isNullOrEmpty()) t.javaClass.simpleName else "${t.javaClass.simpleName}: $message"
        }

    }

}
