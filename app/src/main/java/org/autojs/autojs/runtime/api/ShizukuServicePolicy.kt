package org.autojs.autojs.runtime.api

import androidx.annotation.StringRes
import org.autojs.autojs6.R

/**
 * Why the Shizuku user service of AutoJs6 cannot be used, checked in this order (docs/feedback-680/ROADMAP.md D13):
 * the binder of the Shizuku server first, as the permission cannot be read before it is received (the permission then
 * only looks missing), then the permission, then the user service.
 * zh-CN: Shizuku 用户服务不可用的原因, 按此顺序判定 (docs/feedback-680/ROADMAP.md D13): 先看 Shizuku 服务端的 binder, 因为收到 binder 之前
 * 读不到权限 (此时权限只是看起来缺失), 再看权限, 最后看用户服务.
 */
internal enum class ShizukuUnavailability(@StringRes val messageRes: Int) {

    NOT_CONNECTED(R.string.error_shizuku_is_not_running_or_not_connected_yet),
    NO_PERMISSION(R.string.error_no_permission_to_access_shizuku),
    NO_SERVICE(R.string.error_unable_to_use_shizuku_service),
    ;

    companion object {

        @JvmStatic
        fun of(isRunning: Boolean, hasPermission: Boolean, hasService: Boolean): ShizukuUnavailability? = when {
            !isRunning -> NOT_CONNECTED
            !hasPermission -> NO_PERMISSION
            !hasService -> NO_SERVICE
            else -> null
        }

        /**
         * Whether reading the state should start binding the user service: Shizuku runs and grants AutoJs6, but the
         * service is not bound.
         * zh-CN: 读取状态时是否应发起用户服务绑定: Shizuku 正在运行且已授权 AutoJs6, 但服务尚未绑定.
         */
        @JvmStatic
        fun shouldBindOnRead(isRunning: Boolean, hasPermission: Boolean, hasService: Boolean) = isRunning && hasPermission && !hasService

    }

}

/**
 * Limits the binds that reading the Shizuku state starts in the background: one at a time, a second one (which first
 * drops the service record, as a record of an updated APK may hold new binds for 30 s) only when the first has not
 * connected after [retryAfterMillis], and none after [maxAttempts] until [reset] (the service connected or
 * disconnected, or a new binder was received). So polling the state never starts the user service process again and
 * again in one process.
 * zh-CN: 限制读取 Shizuku 状态时在后台发起的绑定: 同时只有一次; 第一次在 [retryAfterMillis] 后仍未连接时才发起第二次 (先移除服务记录, 因为已更新 APK
 * 的旧记录可能让新的绑定等待 30 秒); [maxAttempts] 次之后不再发起, 直到 [reset] (服务已连接或断开, 或收到新的 binder). 因此轮询状态不会在同一进程内
 * 反复拉起用户服务进程.
 */
internal class ShizukuServiceBindGate(private val retryAfterMillis: Long, private val maxAttempts: Int = 2) {

    enum class Attempt { BIND, REBIND }

    private var attempts = 0
    private var lastAttemptAt = 0L

    @Synchronized
    fun next(now: Long): Attempt? {
        if (attempts >= maxAttempts) return null
        if (attempts > 0 && now - lastAttemptAt < retryAfterMillis) return null
        attempts += 1
        lastAttemptAt = now
        return if (attempts == 1) Attempt.BIND else Attempt.REBIND
    }

    @Synchronized
    fun reset() {
        attempts = 0
        lastAttemptAt = 0L
    }

}
