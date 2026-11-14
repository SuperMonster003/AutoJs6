package org.autojs.autojs.app.tool

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.PluginAutoWake
import org.autojs.autojs.core.plugin.RemoteDebugEntry
import org.autojs.autojs.core.plugin.center.PluginStateChangeRegistry
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.plugin.debug.adapter.api.DebugAdapterCapabilityKeys
import org.autojs.plugin.debug.adapter.api.DebugAdapterIds
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.EmptyCoroutineContext
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/**
 * What the debug service entry shows: the [state], and the ports and last error of the listener.
 * zh-CN: 调试服务入口显示的内容: [state], 以及监听的端口与最近的错误.
 */
data class DebugAdapterToolState(
    val state: DebugAdapterUiState,
    val dapPort: Int = 0,
    val relayPort: Int = 0,
    val lastErrorCode: String? = null,
    val lastError: String? = null,
)

/**
 * The process-level owner of the 3-Probe Debugger session (3-Probe P2.3, T20, T100), after `McpServerOwner`: the only
 * production code that creates the controller, through the same-name `RemoteDebugEntry` of each flavor (Q78), so packaged
 * apps never create one. It makes the controller the debugging service of "debug run" when it is created, owns the user
 * intent of the drawer switch, and mirrors the listener whoever opened it.
 *
 * The drawer switch opens the listener with `user` and closes it with `user_request`, which the plugin records as the
 * user's stop (T97); a restored switch and a dev connection then skip a plugin the user stopped. A user open adopts a
 * listener a debug run or a dev connection opened (T102).
 *
 * zh-CN: 3-Probe Debugger 会话的进程级所有者 (3-Probe P2.3, T20, T100), 仿 `McpServerOwner`: 生产代码中唯一创建控制器的地方, 经各风味同名的
 * `RemoteDebugEntry` 创建 (Q78), 因此打包应用不会创建. 创建时让控制器成为 "调试运行" 的调试服务, 持有抽屉开关的用户意图, 并且无论监听由谁
 * 打开都同步显示.
 *
 * 抽屉开关以 `user` 打开监听, 以 `user_request` 关闭, 插件把后者记为用户的停止 (T97); 之后恢复的开关与开发连接都会跳过用户停止的插件.
 * 用户打开时接管由调试运行或开发连接打开的监听 (T102).
 */
class DebugAdapterOwner private constructor(context: Context) {

    private val context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(DebugAdapterToolState(DebugAdapterUiState.STOPPED))
    val state: StateFlow<DebugAdapterToolState> = mutableState.asStateFlow()
    private val operation = Mutex()
    private val statusSequence = AtomicLong()
    @Volatile private var expectedClose = false
    // The drawer switch is on in this process. zh-CN: 本进程中抽屉开关为开.
    @Volatile private var wanted = false
    private var startJob: Job? = null

    var isNormallyClosed: Boolean
        get() = MiscStateKeys.DEBUG_ADAPTER_NORMALLY_CLOSED.get()
        set(value) { MiscStateKeys.DEBUG_ADAPTER_NORMALLY_CLOSED.set(value) }

    private val controller: RemoteDebugEntry.Controller? = RemoteDebugEntry.newController(this.context, object : RemoteDebugEntry.Listener {
        override fun onStatus(status: Bundle) = onControllerStatus(StatusView.of(status))
        override fun onEvent(event: Bundle) = Unit
    })

    /** Whether this build has the debug service at all (not a packaged app). zh-CN: 本构建是否有调试服务 (不是打包应用). */
    val isSupported: Boolean get() = controller != null

    init {
        if (controller != null) {
            controller.installAsDebugServerHost()
            PluginStateChangeRegistry.addListener { packageName ->
                if (packageName == DebugAdapterIds.DEFAULT_PACKAGE_NAME) scope.launch { onPluginChanged() }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(this.context, object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.data?.schemeSpecificPart == DebugAdapterIds.DEFAULT_PACKAGE_NAME) scope.launch { onPluginChanged() }
                }
            }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            // A plugin installed before AutoJs6 started but never activated gets its hint without a switch attempt.
            // zh-CN: AutoJs6 启动前已安装但从未激活的插件, 不必尝试开启就显示提示.
            scope.launch { refreshGuidance() }
        }
    }

    /** The listener status the controller reports, read out of its Bundle. zh-CN: 控制器报告的监听状态, 从其 Bundle 读出. */
    private data class StatusView(
        val state: String?,
        val hostAvailable: Boolean,
        val dapPort: Int,
        val relayPort: Int,
        val lastErrorCode: String?,
        val lastError: String?,
    ) {
        fun toToolState(ui: DebugAdapterUiState) = DebugAdapterToolState(ui, dapPort, relayPort, lastErrorCode, lastError)

        companion object {
            fun of(bundle: Bundle) = StatusView(
                state = bundle.getString(C.KEY_STATUS_STATE),
                hostAvailable = bundle.getBoolean(C.KEY_STATUS_HOST_AVAILABLE, true),
                dapPort = bundle.getInt(C.KEY_STATUS_DAP_PORT, 0),
                relayPort = bundle.getInt(C.KEY_STATUS_RELAY_PORT, 0),
                lastErrorCode = bundle.getString(C.KEY_STATUS_LAST_ERROR_CODE),
                lastError = bundle.getString(C.KEY_STATUS_LAST_ERROR),
            )
        }
    }

    private fun onControllerStatus(status: StatusView) {
        if (expectedClose) return
        val sequence = statusSequence.incrementAndGet()
        scope.launch {
            if (expectedClose || sequence != statusSequence.get()) return@launch
            applyStatus(status)
        }
    }

    private suspend fun applyStatus(status: StatusView) {
        if (status.state == C.STATE_STOPPED && status.lastErrorCode == C.REASON_CONFIG_CHANGED) {
            mutableState.value = status.toToolState(DebugAdapterUiState.STARTING)
            return
        }
        val ui = DebugAdapterUiPolicy.state(status.state, status.hostAvailable)
        mutableState.value = status.toToolState(ui)
        if (ui == DebugAdapterUiState.RUNNING && wanted) isNormallyClosed = false
        if (ui !in setOf(DebugAdapterUiState.STOPPED, DebugAdapterUiState.FAILED) || !wanted) return
        // The stop button of the plugin notification and exhausted rebinds turn the switch off.
        // zh-CN: 插件通知上的停止按钮与重绑用尽都会关闭开关.
        wanted = false
        isNormallyClosed = true
        when (status.lastErrorCode) {
            // The user stopped it on the plugin notification: release the session as the switch would.
            // zh-CN: 用户在插件通知上停止了它: 与开关一样释放会话.
            C.REASON_USER_REQUEST -> closeSessionPreservingState(C.REASON_USER_REQUEST)
            // A plugin that died and is no longer available shows what the user has to do next.
            // zh-CN: 死亡后不再可用的插件显示用户下一步要做什么.
            C.REASON_PLUGIN_DIED -> inspect()?.state?.takeIf { it != DebugAdapterUiState.AVAILABLE }?.let { showAvailability(it) }
        }
    }

    private suspend fun onPluginChanged() = if (wanted) validateActivePlugin() else refreshGuidance()

    private suspend fun validateActivePlugin() {
        if (!wanted) return
        if (inspect()?.state != DebugAdapterUiState.AVAILABLE) disconnect()
    }

    /**
     * A plugin installed, enabled or updated after a refused attempt clears the drawer guidance without a restart; an
     * installed plugin that still needs activation shows that while the switch is off.
     * zh-CN: 被拒绝的尝试之后安装, 启用或更新插件, 无需重启即可清除抽屉上的引导; 仍需激活的已安装插件在开关关闭时显示这一点.
     */
    private suspend fun refreshGuidance() {
        val current = mutableState.value.state
        if (!DebugAdapterUiPolicy.guidance(current) && current != DebugAdapterUiState.STOPPED) return
        val inspection = inspect() ?: return
        if (wanted) return
        DebugAdapterUiPolicy.refreshedGuidance(mutableState.value.state, inspection.state)?.let { mutableState.value = DebugAdapterToolState(it) }
    }

    /** Shows the availability of an inspection while the switch is off. zh-CN: 开关关闭时显示检查得到的可用性. */
    fun showAvailability(state: DebugAdapterUiState) {
        if (wanted || controller?.isOpen == true) return
        mutableState.value = DebugAdapterToolState(state)
    }

    suspend fun inspect(): DebugAdapterInspection? =
        withContext(Dispatchers.IO) { runCatching { DebugAdapterInspector.inspect(context) }.getOrNull() }

    /**
     * Turns the switch on. An [automatic] start (the switch restored when the drawer opens) wakes the plugin only on demand
     * and skips a plugin the user stopped (T97).
     * zh-CN: 打开开关. [automatic] 的开启 (打开抽屉时恢复开关) 只按需唤醒插件, 并跳过用户停止的插件 (T97).
     */
    fun connect(automatic: Boolean) {
        val controller = controller ?: return
        if (wanted || startJob?.isActive == true) return
        wanted = true
        mutableState.value = DebugAdapterToolState(DebugAdapterUiState.CHECKING)
        startJob = scope.launch(if (automatic) EmptyCoroutineContext else PluginAutoWake.UserRequest) {
            try {
                if (automatic && withContext(Dispatchers.IO) { controller.capabilities() }.getBoolean(DebugAdapterCapabilityKeys.USER_STOPPED, true)) {
                    wanted = false
                    isNormallyClosed = true
                    mutableState.value = DebugAdapterToolState(DebugAdapterUiState.STOPPED)
                    return@launch
                }
                isNormallyClosed = false
                val opened = operation.withLock { withContext(Dispatchers.IO) { controller.open(userConfig()) } }
                // An adopted listener publishes no new status (T102). zh-CN: 被接管的监听不会发布新状态 (T102).
                if (mutableState.value.state == DebugAdapterUiState.CHECKING) {
                    statusSequence.incrementAndGet()
                    applyStatus(StatusView.of(opened))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "the debug service could not be started: ${error.message}")
                wanted = false
                isNormallyClosed = true
                statusSequence.incrementAndGet()
                mutableState.value = DebugAdapterToolState(
                    DebugAdapterUiState.FAILED,
                    lastErrorCode = error.message?.substringBefore(':')?.takeIf { it in C.ERRORS },
                    lastError = error.message,
                )
            }
        }
    }

    /** Turns the switch off: the plugin records the user's stop (T97). zh-CN: 关闭开关: 插件记录用户的停止 (T97). */
    fun disconnect() {
        wanted = false
        statusSequence.incrementAndGet()
        isNormallyClosed = true
        startJob?.cancel()
        if (controller == null) return
        mutableState.value = DebugAdapterToolState(DebugAdapterUiState.STOPPING)
        scope.launch {
            closeSessionPreservingState(C.REASON_USER_REQUEST)
            mutableState.value = DebugAdapterToolState(DebugAdapterUiState.STOPPED)
        }
    }

    private suspend fun closeSessionPreservingState(reasonCode: String): Unit = operation.withLock {
        val controller = controller ?: return@withLock
        expectedClose = true
        try {
            withContext(Dispatchers.IO) { runCatching { controller.close(reasonCode) }.onFailure { Log.w(TAG, "closing the debug service failed: ${it.message}") } }
        } finally {
            expectedClose = false
        }
    }

    private fun userConfig() = Bundle().apply { putString(C.KEY_SERVER_CONFIG_START_REASON, C.START_REASON_USER) }

    companion object {
        private const val TAG = "DebugAdapterOwner"

        @Volatile private var instance: DebugAdapterOwner? = null

        fun get(context: Context): DebugAdapterOwner = instance ?: synchronized(this) {
            instance ?: DebugAdapterOwner(context).also { instance = it }
        }

        /**
         * Creates the owner at start-up, so "debug run" finds the debugging service before the drawer is shown; a packaged
         * app creates none.
         * zh-CN: 启动时创建所有者, 使 "调试运行" 在抽屉显示之前就能找到调试服务; 打包应用不创建.
         */
        @JvmStatic
        fun install(context: Context) {
            if (RemoteDebugEntry.isSupported) get(context)
        }
    }
}
