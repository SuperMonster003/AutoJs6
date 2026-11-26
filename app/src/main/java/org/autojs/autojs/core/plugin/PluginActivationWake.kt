package org.autojs.autojs.core.plugin

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginWakeManager

/**
 * What the "Activate" button of a drawer tool (MCP Server, Debug Adapter) does after it started the plugin's wake
 * activity, before it connects (docs/issues/ROADMAP.md D31). A plugin that is still stopped about
 * [SECOND_WAKE_DELAY_MS] after the activation is woken once more, only once: Flyme puts a permission review page in
 * front of the first start of an app that never ran and then blocks the wake activity that page starts again, so the
 * first tap used to leave the plugin stopped and the user had to tap again. A plugin the first wake started is
 * connected after [CHECK_DELAY_MS] as before. "Stopped" is [ApplicationInfo.FLAG_STOPPED], the fact the inspectors map
 * to "activation required".
 * zh-CN: 抽屉工具 (MCP Server, 调试适配器) 的 "激活" 按钮启动插件的唤醒 Activity 之后, 连接之前所做的事 (docs/issues/ROADMAP.md D31).
 * 激活约 [SECOND_WAKE_DELAY_MS] 后插件仍处于停止状态时再唤醒一次, 只一次: Flyme 在从未运行过的应用第一次启动前插入权限确认页,
 * 随后又拦下该页重新启动的唤醒 Activity, 因此第一次点按会让插件仍停在停止状态, 用户只好再点一次. 第一次唤醒就已启动的插件照旧在
 * [CHECK_DELAY_MS] 后连接. "停止状态" 即 [ApplicationInfo.FLAG_STOPPED], 各检查器据此判为 "需要激活".
 */
object PluginActivationWake {

    private const val TAG = "PluginActivationWake"

    /**
     * The pause after the activation before the plugin is checked, and after the second wake before connecting.
     * zh-CN: 激活后检查插件之前的等待, 也是第二次唤醒后连接之前的等待.
     */
    const val CHECK_DELAY_MS = 500L

    /** How long after the activation a plugin still stopped is woken again. zh-CN: 激活多久后仍处于停止状态的插件会被再次唤醒. */
    const val SECOND_WAKE_DELAY_MS = 1_000L

    enum class Outcome {
        /** The plugin is no longer stopped; no second wake. zh-CN: 插件已不在停止状态; 没有第二次唤醒. */
        RUNNING,

        /** Still stopped after [SECOND_WAKE_DELAY_MS]: woken once more. zh-CN: [SECOND_WAKE_DELAY_MS] 后仍处于停止状态: 已再唤醒一次. */
        WOKEN_AGAIN,

        /** Still stopped, and the second wake could not start. zh-CN: 仍处于停止状态, 且第二次唤醒无法启动. */
        NOT_WOKEN,
    }

    /**
     * Waits for the plugin [packageName] after the activation woke it, wakes it once more when it is still stopped
     * (see [PluginActivationWake]), and returns when the caller may connect. [context] starts the second wake the way
     * the activation started the first.
     * zh-CN: 激活唤醒插件 [packageName] 之后等待它, 仍处于停止状态时再唤醒一次 (见 [PluginActivationWake]), 在调用方可以连接时返回.
     * [context] 以激活启动第一次唤醒的方式启动第二次唤醒.
     */
    suspend fun settle(context: Context, packageName: String): Outcome {
        val appContext = context.applicationContext ?: context
        return settle(
            packageName,
            isStopped = { withContext(Dispatchers.IO) { isStopped(appContext, packageName) } },
            wake = { PluginWakeManager.tryAutoWakeIfNeeded(context, packageName) },
            pause = { delay(it) },
            log = { message, warning -> if (warning) Log.w(TAG, message) else Log.i(TAG, message) },
        )
    }

    @VisibleForTesting
    internal suspend fun settle(
        packageName: String,
        isStopped: suspend () -> Boolean,
        wake: () -> Boolean,
        pause: suspend (Long) -> Unit,
        log: (message: String, warning: Boolean) -> Unit,
    ): Outcome {
        pause(CHECK_DELAY_MS)
        if (!isStopped()) return Outcome.RUNNING
        pause(SECOND_WAKE_DELAY_MS - CHECK_DELAY_MS)
        if (!isStopped()) return Outcome.RUNNING
        if (!wake()) {
            log("could not wake $packageName again, still stopped ${SECOND_WAKE_DELAY_MS} ms after the activation", true)
            return Outcome.NOT_WOKEN
        }
        log("woke $packageName again, still stopped ${SECOND_WAKE_DELAY_MS} ms after the activation", false)
        pause(CHECK_DELAY_MS)
        return Outcome.WOKEN_AGAIN
    }

    /**
     * Whether [packageName] is in the stopped state; false when it is not installed, which the inspection reports.
     * zh-CN: [packageName] 是否处于停止状态; 未安装时为 false, 由检查报告.
     */
    private fun isStopped(context: Context, packageName: String): Boolean = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            pm.getApplicationInfo(packageName, 0)
        }
        info.flags and ApplicationInfo.FLAG_STOPPED != 0
    }.getOrDefault(false)
}
