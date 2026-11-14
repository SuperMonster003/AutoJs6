package org.autojs.autojs.core.accessibility.control

import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings.Secure
import android.util.Log
import org.autojs.autojs.core.accessibility.AccessibilityTool
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Channel
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.ChannelKind
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Output
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Probe
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.UnlockResult
import org.autojs.autojs.runtime.api.ProcessShell
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.util.RootUtils
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku

/**
 * The shell channels of [RestrictedSettings] on this device (docs/feedback-680/ROADMAP.md P8.4): Shizuku when it is
 * running and AutoJs6 holds its permission (no prompt), then Root when su is available (the root manager may prompt).
 * Every function blocks: call them off the main thread (binding the Shizuku user service may take seconds, su may wait
 * for the prompt of the root manager).
 *
 * zh-CN: 本机上 [RestrictedSettings] 的 shell 通道 (docs/feedback-680/ROADMAP.md P8.4): Shizuku 正在运行且 AutoJs6 已获其授权时优先
 * (不会弹窗), 其次是 su 可用时的 Root (Root 管理器可能弹窗). 所有函数都会阻塞, 须在主线程之外调用 (绑定 Shizuku 用户服务可能耗时数秒,
 * su 可能等待 Root 管理器的弹窗).
 */
object RestrictedSettingsChannels {

    private val TAG = RestrictedSettingsChannels::class.java.simpleName
    private val operationLock = Any()

    /** The channels usable now, in preference order. zh-CN: 当前可用的通道, 按优先顺序. */
    fun available(context: Context): List<Channel> = buildList {
        // Shizuku.checkSelfPermission caches successful grants. Ask the server again so a revoked
        // grant cannot be reused through an already bound user service.
        if (runCatching { WrappedShizuku.isRunning() &&
                IShizukuService.Stub.asInterface(Shizuku.getBinder())?.checkSelfPermission() == true }.getOrDefault(false)) add(shizuku(context))
        if (runCatching { RootUtils.isRootAvailable() }.getOrDefault(false)) add(root(context))
    }

    fun shizuku(context: Context) = Channel(ChannelKind.SHIZUKU,
        shell = { command -> WrappedShizuku.execCommand(context, command).let { Output(it.result, it.error) } },
        queryEcm = { queryEcmWithShizuku(context.packageName) })

    @JvmOverloads
    fun root(context: Context? = null): Channel {
        val app = context?.applicationContext
        return Channel(ChannelKind.ROOT, shell = { command ->
            ProcessShell.execCommand(command, true).let { Output(it.result, it.error) }
        }, queryEcm = app?.let { ctx -> {
            val command = RestrictedSettingsEcmProbe.command(ctx.applicationInfo.sourceDir, ctx.packageName, Process.myUid() / 100_000)
            RestrictedSettingsEcmProbe.parse(ProcessShell.execCommand(command, true).result)
        } })
    }

    /** [RestrictedSettings.probe] for this app on this device; null when no channel decides. zh-CN: 针对本机上的本应用的 [RestrictedSettings.probe]; 没有通道能判定时为 null. */
    fun probe(context: Context): Probe? = synchronized(operationLock) {
        if (Build.VERSION.SDK_INT < RestrictedSettings.MIN_SDK) return null
        RestrictedSettings.probe(Build.VERSION.SDK_INT, context.packageName, RestrictedSettings.packageSourceOf(context), available(context), Process.myUid() / 100_000)
    }

    fun unlock(context: Context, channel: Channel): UnlockResult {
        return RestrictedSettings.unlock(Build.VERSION.SDK_INT, context.packageName, RestrictedSettings.packageSourceOf(context), channel, Process.myUid() / 100_000)
    }

    fun checkAndUnlock(context: Context): RestrictedSettings.CheckResult = synchronized(operationLock) {
        if (Build.VERSION.SDK_INT < RestrictedSettings.MIN_SDK) return RestrictedSettings.CheckResult(null)
        RestrictedSettings.checkAndUnlock(Build.VERSION.SDK_INT, context.packageName, RestrictedSettings.packageSourceOf(context), available(context), Process.myUid() / 100_000)
    }

    private fun queryEcmWithShizuku(packageName: String): Boolean? {
        if (Build.VERSION.SDK_INT < RestrictedSettings.ECM_SDK) return null
        return runCatching {
            val binder = SystemServiceHelper.getSystemService("ecm_enhanced_confirmation") ?: return null
            RestrictedSettingsEcmProbe.query(ShizukuBinderWrapper(binder), packageName, Process.myUid() / 100_000)
        }.onFailure { Log.d(TAG, "ECM restriction state is unavailable", it) }.getOrNull()
    }

    /**
     * Enables the service by writing the secure setting through [channel] (the system switch is not involved) and waits
     * for the service to connect. The user asked for it by tapping the unlock button, so the "enable with Shizuku / Root"
     * switches of the service manager are not consulted.
     * zh-CN: 经 [channel] 写入安全设置来启用服务 (不经过系统开关), 并等待服务连接. 这是用户点按解除按钮发起的, 因此不看服务管理器中
     * "使用 Shizuku / Root 启用" 开关.
     */
    fun enableService(context: Context, channel: Channel): Boolean {
        val controller = AccessibilityTool.controller
        if (controller.isRunning()) return true
        val log: (String) -> Unit = { Log.d(TAG, it) }
        val resolver = context.contentResolver
        val strategy = SettingsStoreStartStrategy(
            name = "restricted settings (${channel.kind.label})",
            serviceName = controller.serviceName,
            store = when (channel.kind) {
                ChannelKind.SHIZUKU -> ShizukuEnabledServicesStore(context, log)
                ChannelKind.ROOT -> RootEnabledServicesStore(log)
            },
            available = { true },
            readBack = { Secure.getString(resolver, Secure.ENABLED_ACCESSIBILITY_SERVICES) },
            log = log,
        )
        return strategy.enable() && controller.waitForStarted()
    }

}
