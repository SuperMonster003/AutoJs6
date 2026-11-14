package org.autojs.autojs.core.plugin.debug

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugServerHost
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.PluginAutoWake
import org.autojs.autojs.core.plugin.debug.CoreDebugBrokerBackend.Companion.toCore
import org.autojs.autojs.engine.NodePluginJavaScriptEngine
import org.autojs.autojs6.BuildConfig
import org.autojs.plugin.debug.adapter.api.DebugAdapterIds
import org.autojs.plugin.debug.adapter.api.IDebugAdapterCallback
import org.autojs.plugin.debug.adapter.api.IDebugAdapterSession
import org.autojs.plugin.debug.adapter.api.IDebugHostBroker
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * Lifecycle owner of the 3-Probe Debugger listener on the host side (3-Probe P2.2, T93), after
 * [org.autojs.autojs.core.plugin.mcp.McpServerSessionController].
 *
 * Every open creates a fresh [DebugHostBroker] behind a [DebugHostBrokerStub] that only the plugin's UID may call, opens the
 * server on a dedicated binding lease and watches the session binder. When the plugin process dies the broker is destroyed
 * (stopped threads continue, held targets are released, launched scripts keep running) and, while the listener should
 * still run, the controller rebinds after 1 s, 3 s and 9 s ([DebugAdapterRebindPolicy]). A user [close] or a plugin that
 * is no longer available (force-stopped, disabled, uninstalled) suppresses rebinding. [shutdown] tells the plugin that
 * the host is going away.
 *
 * The drawer switch and settings (P2.3) live in `app/tool/DebugAdapterOwner.kt` and the dev connection tunnel (P2.4) in
 * `pluginclient`; both reach this class only through [org.autojs.autojs.core.plugin.RemoteDebugEntry], and their entries
 * here are [open], [acquire], [Listener.onTunnelFrame] and [sendTunnelFrame].
 *
 * zh-CN: 3-Probe Debugger 监听在宿主侧的生命周期持有者 (3-Probe P2.2, T93), 仿 [org.autojs.autojs.core.plugin.mcp.McpServerSessionController].
 * 每次打开都在只允许插件 UID 调用的 [DebugHostBrokerStub] 之后新建一个 [DebugHostBroker], 在专用绑定租约上打开服务并监视会话 binder.
 * 插件进程死亡时销毁 broker (停下的线程继续, held 目标放行, 启动的脚本继续运行); 监听仍应运行时按 1 s, 3 s, 9 s 重绑
 * ([DebugAdapterRebindPolicy]). 用户 [close] 或插件已不可用 (被强行停止, 停用, 卸载) 时不重绑. [shutdown] 通知插件宿主即将离开.
 * 抽屉开关与设置 (P2.3) 在 `app/tool/DebugAdapterOwner.kt`, 开发连接隧道 (P2.4) 在 `pluginclient`; 两者都只经
 * [org.autojs.autojs.core.plugin.RemoteDebugEntry] 到达本类, 在这里的入口是 [open], [acquire], [Listener.onTunnelFrame] 与 [sendTunnelFrame].
 *
 * [brokerFactory], [openServer], [linkDeath] / [unlinkDeath] and [sleep] default to the real broker, plugin binding, death
 * notification and [delay]; instrumentation tests replace them to drive the controller with a fake plugin.
 * zh-CN: [brokerFactory], [openServer], [linkDeath] / [unlinkDeath] 与 [sleep] 默认为真实的 broker, 插件绑定, 死亡通知与 [delay];
 * instrumentation 测试替换它们, 以假插件驱动控制器.
 */
class DebugAdapterSessionController(
    context: Context,
    private val listener: Listener,
    private val brokerFactory: (sessionId: String, relayPort: () -> Int) -> DebugHostBrokerStub = { _, relayPort ->
        defaultBroker(context.applicationContext, relayPort)
    },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val pluginAvailable: () -> Boolean = { isPluginRunnable(context.applicationContext) },
    private val openServer: suspend (Context, DebugAdapterConfig, IDebugHostBroker, IDebugAdapterCallback) -> AidlPluginHost.LeasedCall<IDebugAdapterSession> =
        DebugAdapterPluginHost::openServer,
    private val linkDeath: (IBinder, IBinder.DeathRecipient) -> Unit = { binder, recipient -> binder.linkToDeath(recipient, 0) },
    private val unlinkDeath: (IBinder, IBinder.DeathRecipient) -> Unit = { binder, recipient -> binder.unlinkToDeath(recipient, 0) },
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {

    interface Listener {
        fun onStatus(status: DebugAdapterStatus)
        fun onEvent(event: DebugAdapterEvent)

        /** A dev connection tunnel frame (P2.4). zh-CN: 开发连接隧道帧 (P2.4). */
        fun onTunnelFrame(frame: Bundle) = Unit
    }

    private inner class Active(
        val sessionId: String,
        val config: DebugAdapterConfig,
        val leased: AidlPluginHost.LeasedCall<IDebugAdapterSession>,
        val broker: DebugHostBrokerStub,
        val deathRecipient: IBinder.DeathRecipient,
        val callback: SessionCallback,
    ) {
        val session: IDebugAdapterSession get() = leased.value
    }

    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private val closedByUser = AtomicBoolean(true)
    private val statusFlow = MutableStateFlow(DebugAdapterStatus.stopped())

    @Volatile
    private var active: Active? = null

    @Volatile
    private var currentSessionId: String? = null

    @Volatile
    private var desiredConfig: DebugAdapterConfig? = null

    private var rebindAttempt = 0
    private var rebindJob: Job? = null

    private val holdLock = Any()

    // Guarded by holdLock: holders of the debugging service, and whether the open listener was opened for them.
    // zh-CN: 由 holdLock 保护: 调试服务的持有数, 以及当前监听是否为它们而打开.
    private var holds = 0
    private var openedByHold = false

    val status: StateFlow<DebugAdapterStatus> = statusFlow.asStateFlow()

    val isOpen: Boolean get() = active != null

    /** The broker of the open session, for tests and the editor indicator. zh-CN: 当前会话的 broker, 供测试与编辑器指示使用. */
    val broker: DebugHostBroker? get() = active?.broker?.broker

    /**
     * Opens the listener with [config]; throws when one is already open or the plugin refuses. A listener that was opened
     * for holders ([acquire]) is adopted instead: it stays open when the last holder leaves (3-Probe P2.3, T102).
     * zh-CN: 以 [config] 打开监听; 已打开或插件拒绝时抛出. 为持有者 ([acquire]) 打开的监听改为被接管: 最后一个持有者离开时不再关闭
     * (3-Probe P2.3, T102).
     */
    suspend fun open(config: DebugAdapterConfig): DebugAdapterStatus = mutex.withLock {
        val adopted = active?.takeIf { synchronized(holdLock) { openedByHold.also { if (it) openedByHold = false } } }
        if (adopted != null) return@withLock statusFlow.value
        check(active == null) { "${C.ERROR_ALREADY_OPEN}: the debug adapter is already open" }
        config.validate()?.let { throw IllegalArgumentException("${it.code}: ${it.message}") }
        closedByUser.set(false)
        desiredConfig = config
        rebindAttempt = 0
        rebindJob?.cancel()
        rebindJob = null
        synchronized(holdLock) { openedByHold = false }
        try {
            openLocked(config)
        } catch (error: Throwable) {
            closedByUser.set(true)
            throw error
        }
    }

    suspend fun updateConfig(config: DebugAdapterConfig): Unit = mutex.withLock {
        config.validate()?.let { throw IllegalArgumentException("${it.code}: ${it.message}") }
        val current = checkNotNull(active) { "the debug adapter is not open" }
        current.session.updateConfig(DebugAdapterBundles.configToBundle(config))
        desiredConfig = config
        active = Active(current.sessionId, config, current.leased, current.broker, current.deathRecipient, current.callback)
    }

    /** Forwards a dev connection tunnel frame (P2.4). zh-CN: 转发开发连接隧道帧 (P2.4). */
    suspend fun sendTunnelFrame(frame: Bundle): Unit = mutex.withLock {
        checkNotNull(active) { "the debug adapter is not open" }.session.sendTunnelFrame(frame)
    }

    /** Asks the plugin to stop listening but keeps the session; [close] releases everything. zh-CN: 请插件停止监听但保留会话. */
    suspend fun stop(reasonCode: String = C.REASON_USER_REQUEST, message: String? = null): Unit = mutex.withLock {
        val current = active ?: return@withLock
        runCatching { current.session.stop(DebugAdapterBundles.reasonBundle(reasonCode, message)) }
            .onFailure { Log.w(TAG, "stop failed for ${current.sessionId}: ${it.message}") }
    }

    /**
     * Stops and closes the session, releases the lease, destroys the broker and cancels rebinding.
     * zh-CN: 停止并关闭会话, 释放租约, 销毁 broker, 取消重绑.
     */
    suspend fun close(reasonCode: String = C.REASON_USER_REQUEST, message: String? = null): Unit = mutex.withLock {
        closedByUser.set(true)
        synchronized(holdLock) { openedByHold = false }
        rebindJob?.cancel()
        rebindJob = null
        val current = active
        if (current != null) {
            runCatching { current.session.stop(DebugAdapterBundles.reasonBundle(reasonCode, message)) }
            runCatching { current.session.close() }
            releaseLocked(current, reasonCode, message)
        }
        publish(DebugAdapterStatus.stopped(reasonCode, message))
    }

    /** [close] because the host is going away. zh-CN: 因宿主即将离开而 [close]. */
    suspend fun shutdown(message: String? = null) = close(C.REASON_HOST_SHUTDOWN, message)

    suspend fun refreshStatus(): DebugAdapterStatus = mutex.withLock {
        val current = active ?: return@withLock statusFlow.value
        pullStatus(current) ?: statusFlow.value
    }

    /**
     * Makes this controller the debugging service of [core] (debug-core-interfaces 9.8): while the "debug run" entry waits
     * it calls [DebugServerHost.acquire], which opens the listener with [configOf] when it is closed, and the last release
     * closes a listener opened that way (a listener the user opened stays). Closing the returned handle uninstalls it.
     * zh-CN: 让本控制器成为 [core] 的调试服务 (debug-core-interfaces 9.8): "调试运行" 等待期间调用 [DebugServerHost.acquire],
     * 监听未打开时以 [configOf] 打开, 最后一次释放时关闭这样打开的监听 (用户打开的监听保持). 关闭返回的句柄即卸下.
     */
    fun installAsDebugServerHost(
        core: DebugCore = DebugCore.instance,
        configOf: (startReason: String) -> DebugAdapterConfig = { DebugAdapterConfig(startReason = it) },
    ): AutoCloseable {
        val host = ServerHost(configOf)
        core.serverHost = host
        return AutoCloseable { if (core.serverHost === host) core.serverHost = null }
    }

    /**
     * Holds the debugging service for [startReason] (`debug_run`, or `dev_connection` for a dev connection, 3-Probe P2.4):
     * every acquire opens the listener with [configOf] when it is closed and not rebinding, so a holder that arrives after
     * the user stopped the listener starts it again; the last release closes a listener opened that way with
     * `host_shutdown`, which the plugin does not record as the user's stop (T97, T101). Closing the handle releases it.
     * zh-CN: 为 [startReason] 持有调试服务 (`debug_run`, 开发连接为 `dev_connection`, 3-Probe P2.4): 每次 acquire 在监听关闭且不在重绑时以
     * [configOf] 打开它, 因此用户停止监听之后到来的持有者会再次启动它; 最后一次释放以 `host_shutdown` 关闭这样打开的监听, 插件不把它记为
     * 用户的停止 (T97, T101). 关闭返回的句柄即释放.
     */
    fun acquire(
        startReason: String,
        configOf: (startReason: String) -> DebugAdapterConfig = { DebugAdapterConfig(startReason = it) },
    ): AutoCloseable {
        val reason = startReason.takeIf { it in C.START_REASONS } ?: C.START_REASON_DEBUG_RUN
        synchronized(holdLock) { holds++ }
        scope.launch { openForHold(configOf(reason)) }
        val released = AtomicBoolean(false)
        return AutoCloseable { if (released.compareAndSet(false, true)) releaseHold() }
    }

    private inner class ServerHost(private val configOf: (String) -> DebugAdapterConfig) : DebugServerHost {

        override val isRunning: Boolean get() = statusFlow.value.state == C.STATE_RUNNING

        override fun acquire(reason: String): AutoCloseable = this@DebugAdapterSessionController.acquire(reason, configOf)

    }

    private suspend fun openForHold(config: DebugAdapterConfig) = mutex.withLock {
        // Open, rebinding, or released meanwhile. zh-CN: 已打开, 正在重绑, 或期间已释放.
        if (active != null || rebindJob?.isActive == true) return@withLock
        if (synchronized(holdLock) { holds == 0 }) return@withLock
        if (config.validate() != null) return@withLock
        closedByUser.set(false)
        desiredConfig = config
        rebindAttempt = 0
        synchronized(holdLock) { openedByHold = true }
        try {
            openLocked(config)
        } catch (error: Throwable) {
            closedByUser.set(true)
            synchronized(holdLock) { openedByHold = false }
            Log.w(TAG, "the debug run could not open the debug adapter: ${error.message}")
        }
    }

    private fun releaseHold() {
        val last = synchronized(holdLock) {
            holds = (holds - 1).coerceAtLeast(0)
            (holds == 0 && openedByHold).also { if (it) openedByHold = false }
        }
        // Not user_request: the plugin would record that as the user's stop and skip later automatic starts (T97, T101).
        // zh-CN: 不用 user_request: 插件会把它记为用户的停止, 之后的自动开启都会跳过 (T97, T101).
        if (last) scope.launch { close(C.REASON_HOST_SHUTDOWN, HOLDS_RELEASED_MESSAGE) }
    }

    private suspend fun openLocked(config: DebugAdapterConfig, rebinding: Boolean = false): DebugAdapterStatus {
        val sessionId = "debug-" + UUID.randomUUID().toString()
        currentSessionId = sessionId
        val broker = brokerFactory(sessionId) { statusFlow.value.relayPort ?: config.relayPort ?: C.DEFAULT_RELAY_PORT }
        val callback = SessionCallback(sessionId)
        publish(DebugAdapterStatus.starting())
        val leased = try {
            openServer(appContext, config, broker, callback)
        } catch (error: Throwable) {
            broker.broker.destroy(C.ERROR_INTERNAL)
            currentSessionId = null
            if (!rebinding) publish(DebugAdapterStatus.failed(codeOf(error), error.message ?: error.javaClass.name))
            throw error
        }
        val deathRecipient = IBinder.DeathRecipient { onSessionDied(sessionId) }
        try {
            linkDeath(leased.value.asBinder(), deathRecipient)
        } catch (error: RemoteException) {
            runCatching { leased.bindingLease.close() }
            broker.broker.destroy(C.REASON_PLUGIN_DIED)
            currentSessionId = null
            if (!rebinding) publish(DebugAdapterStatus.failed(C.REASON_PLUGIN_DIED, "the debug adapter died while opening"))
            throw IllegalStateException("the debug adapter died while opening", error)
        }
        val current = Active(sessionId, config, leased, broker, deathRecipient, callback)
        active = current
        return pullStatus(current) ?: DebugAdapterStatus.starting()
    }

    /**
     * Pulls `getStatus()` unless a status callback arrived meanwhile: the plugin may report `running` before the pulled
     * snapshot, which must not roll the flow back. Returns null when the pull failed.
     * zh-CN: 拉取 `getStatus()`, 期间收到状态回调时不发布: 插件可能先于快照报告 `running`, 快照不能把状态回退. 拉取失败时返回 null.
     */
    private fun pullStatus(current: Active): DebugAdapterStatus? {
        val callback = current.callback
        val before = callback.statusCount
        val snapshot = runCatching { DebugAdapterBundles.statusFromBundle(current.session.getStatus()) }.getOrNull() ?: return null
        synchronized(callback) {
            if (callback.statusCount == before) {
                // openServer queues the listener start; a first snapshot may still say stopped.
                // zh-CN: openServer 只是排队启动监听; 第一个快照可能仍是 stopped.
                if (before == 0 && snapshot.state == C.STATE_STOPPED) return statusFlow.value
                publish(snapshot)
                return snapshot
            }
        }
        return statusFlow.value
    }

    private fun releaseLocked(current: Active, reasonCode: String, message: String?) {
        runCatching { unlinkDeath(current.leased.value.asBinder(), current.deathRecipient) }
        runCatching { current.leased.bindingLease.close() }
        current.broker.broker.destroy(listOfNotNull(reasonCode, message).joinToString(": "))
        if (active === current) active = null
        if (currentSessionId == current.sessionId) currentSessionId = null
    }

    private fun onSessionDied(sessionId: String) {
        scope.launch {
            mutex.withLock {
                val current = active?.takeIf { it.sessionId == sessionId } ?: return@withLock
                Log.w(TAG, "debug adapter session $sessionId died")
                releaseLocked(current, C.REASON_PLUGIN_DIED, null)
                when {
                    closedByUser.get() -> publish(DebugAdapterStatus.stopped(C.REASON_PLUGIN_DIED))
                    !isPluginAvailable() -> stopForUnavailablePluginLocked()
                    else -> scheduleRebindLocked(current.config)
                }
            }
        }
    }

    private fun isPluginAvailable(): Boolean = runCatching { pluginAvailable() }.getOrDefault(true)

    private fun stopForUnavailablePluginLocked() {
        Log.w(TAG, "the debug adapter is no longer available after its process died; not rebinding")
        closedByUser.set(true)
        rebindAttempt = 0
        rebindJob?.cancel()
        rebindJob = null
        publish(DebugAdapterStatus.stopped(C.REASON_PLUGIN_DIED, "3-Probe Debugger was stopped outside AutoJs6; turn it on to start it again"))
    }

    private fun scheduleRebindLocked(config: DebugAdapterConfig) {
        val attempt = rebindAttempt + 1
        val delayMs = DebugAdapterRebindPolicy.delayForAttempt(attempt)
        if (delayMs == null) {
            rebindAttempt = 0
            closedByUser.set(true)
            publish(
                DebugAdapterStatus.stopped(
                    C.REASON_PLUGIN_DIED,
                    "3-Probe Debugger did not come back after ${DebugAdapterRebindPolicy.MAX_ATTEMPTS} rebind attempts",
                ),
            )
            return
        }
        rebindAttempt = attempt
        publish(
            DebugAdapterStatus.starting(
                C.REASON_PLUGIN_DIED,
                "3-Probe Debugger died; rebinding (attempt $attempt of ${DebugAdapterRebindPolicy.MAX_ATTEMPTS}) in $delayMs ms",
            ),
        )
        rebindJob?.cancel()
        rebindJob = scope.launch {
            sleep(delayMs)
            mutex.withLock {
                if (closedByUser.get() || active != null) return@withLock
                if (!isPluginAvailable()) {
                    stopForUnavailablePluginLocked()
                    return@withLock
                }
                val target = desiredConfig ?: config
                try {
                    withContext(PluginAutoWake.Rebind) { openLocked(target, rebinding = true) }
                    rebindAttempt = 0
                } catch (error: Throwable) {
                    Log.w(TAG, "rebind attempt $attempt failed: ${error.message}")
                    scheduleRebindLocked(target)
                }
            }
        }
    }

    private fun publish(status: DebugAdapterStatus) {
        statusFlow.value = status
        runCatching { listener.onStatus(status) }.onFailure { Log.w(TAG, "status listener failed: ${it.message}") }
    }

    private inner class SessionCallback(private val sessionId: String) : IDebugAdapterCallback.Stub() {

        /** Status callbacks accepted so far; guarded by `synchronized(this)`. zh-CN: 已接受的状态回调数. */
        @Volatile
        var statusCount = 0
            private set

        override fun onStatus(status: Bundle?) {
            if (sessionId != currentSessionId) return
            synchronized(this) {
                statusCount++
                publish(DebugAdapterBundles.statusFromBundle(status))
            }
        }

        override fun onEvent(event: Bundle?) {
            if (sessionId != currentSessionId) return
            val parsed = DebugAdapterBundles.eventFromBundle(event) ?: return
            runCatching { listener.onEvent(parsed) }.onFailure { Log.w(TAG, "event listener failed: ${it.message}") }
        }

        override fun onTunnelFrame(frame: Bundle?) {
            if (sessionId != currentSessionId || frame == null) return
            runCatching { listener.onTunnelFrame(frame) }.onFailure { Log.w(TAG, "tunnel listener failed: ${it.message}") }
        }
    }

    companion object {

        private const val TAG = "DebugAdapterSession"

        /** The message of the stop when the last holder left. zh-CN: 最后一个持有者离开时的停止消息. */
        const val HOLDS_RELEASED_MESSAGE = "no debug run or dev connection needs the debug adapter any more"

        private fun codeOf(error: Throwable): String {
            val prefix = error.message?.substringBefore(':')?.trim()
            return if (prefix != null && prefix in C.ERRORS) prefix else C.ERROR_INTERNAL
        }

        /**
         * Installed, enabled and not force-stopped. The install wizard's inspector (P2.3) can replace this.
         * zh-CN: 已安装, 已启用且未被强行停止. 安装向导的检查器 (P2.3) 可以替换它.
         */
        fun isPluginRunnable(context: Context): Boolean = runCatching {
            val info = context.packageManager.getApplicationInfo(DebugAdapterIds.DEFAULT_PACKAGE_NAME, 0)
            info.enabled && info.flags and ApplicationInfo.FLAG_STOPPED == 0
        }.getOrDefault(false)

        /**
         * The broker of the real debug core, callable only by [callerUid] (the installed plugin's UID; the conformance test
         * passes its fixture's). Node.js launches go through [BridgeDebugNodeLauncher] (P2.6).
         * zh-CN: 真实调试核心的 broker, 只允许 [callerUid] 调用 (已安装插件的 UID; 一致性测试传入其测试夹具的 UID). Node.js 启动经
         * [BridgeDebugNodeLauncher] (P2.6).
         */
        fun defaultBroker(
            context: Context,
            relayPort: () -> Int,
            callerUid: Int = context.packageManager.getApplicationInfo(DebugAdapterIds.DEFAULT_PACKAGE_NAME, 0).uid,
        ): DebugHostBrokerStub {
            val backend = CoreDebugBrokerBackend(
                core = DebugCore.instance,
                isNodeExecution = { id -> runCatching { AutoJs.instance.scriptEngineService.getScriptExecution(id)?.engine is NodePluginJavaScriptEngine }.getOrDefault(false) },
                stopExecution = ::stopExecution,
            )
            val broker = DebugHostBroker(
                backend = backend,
                hostVersionCode = BuildConfig.VERSION_CODE.toLong(),
                hostVersionName = BuildConfig.VERSION_NAME,
                relayPort = relayPort,
                engineOf = { program -> DebugCore.instance.engineOf(program.toCore()) },
                nodeLauncher = BridgeDebugNodeLauncher(context),
            )
            return DebugHostBrokerStub(broker, DebugBrokerCallerGate(callerUid))
        }

        private fun stopExecution(id: Int): Boolean {
            val engine = AutoJs.instance.scriptEngineService.getScriptExecution(id)?.engine ?: return false
            if (engine.isDestroyed) return false
            engine.forceStop()
            return true
        }

    }

}
