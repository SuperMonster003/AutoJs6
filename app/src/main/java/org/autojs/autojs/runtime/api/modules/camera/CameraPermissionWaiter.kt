package org.autojs.autojs.runtime.api.modules.camera

import kotlinx.coroutines.delay

/**
 * Waits for the user on the permission screen of the camera plugin (`camera.requestPermission()`, roadmap appendix A.1):
 * the screen covers the host, so the wait ends when the host is visible again after it left, when the plugin reports
 * the permission granted, when the host never left within [leaveTimeoutMillis] (no screen came up), or after
 * [totalTimeoutMillis]. The answer is whether the plugin holds the permission then. The clock, the pause and both probes
 * are parameters for the JVM tests.
 *
 * zh-CN: 等待用户在相机插件授权页上的操作 (`camera.requestPermission()`, 路线图附录 A.1): 授权页覆盖宿主, 因此在宿主离开后重新可见, 插件报告已授权, 宿主在
 * [leaveTimeoutMillis] 内始终未离开 (没有出现授权页) 或超过 [totalTimeoutMillis] 时结束等待. 结果为此时插件是否持有权限. 时钟, 暂停与两个探测都是参数,
 * 供 JVM 测试使用.
 */
internal class CameraPermissionWaiter(
    private val visible: () -> Boolean,
    private val granted: suspend () -> Boolean,
    private val now: () -> Long = { System.nanoTime() / 1_000_000L },
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val pollMillis: Long = 300L,
    private val grantPollMillis: Long = 1_000L,
    private val leaveTimeoutMillis: Long = 5_000L,
    private val totalTimeoutMillis: Long = 120_000L,
) {

    /** How the wait ended (for the tests and the log). zh-CN: 等待的结束方式 (供测试与日志使用). */
    enum class End { RETURNED, GRANTED, NEVER_LEFT, TIMED_OUT }

    data class Outcome(val granted: Boolean, val end: End)

    suspend fun await(): Outcome {
        val start = now()
        var left = false
        var lastGrantCheck = start
        while (true) {
            pause(pollMillis)
            val time = now()
            val isVisible = visible()
            if (!left) {
                if (!isVisible) {
                    left = true
                } else if (time - start >= leaveTimeoutMillis) {
                    return Outcome(granted(), End.NEVER_LEFT)
                }
            } else if (isVisible) {
                return Outcome(granted(), End.RETURNED)
            }
            if (time - lastGrantCheck >= grantPollMillis) {
                lastGrantCheck = time
                if (granted()) return Outcome(true, End.GRANTED)
            }
            if (time - start >= totalTimeoutMillis) return Outcome(granted(), End.TIMED_OUT)
        }
    }
}
