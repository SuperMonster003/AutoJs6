package org.autojs.autojs.app.tool

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.plugin.PluginActivationWake
import org.autojs.autojs.core.plugin.PluginAutoWake
import org.autojs.autojs.core.plugin.center.*
import org.autojs.autojs.core.plugin.mcp.*
import org.autojs.autojs.core.pref.keys.CredentialKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.ui.main.drawer.SocketItemHelper
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs6.R
import org.autojs.autojs6.BuildConfig
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.EmptyCoroutineContext
import org.autojs.plugin.mcp.server.api.McpServerCapabilityKeys
import org.autojs.plugin.mcp.server.api.McpServerContract
import org.autojs.plugin.mcp.server.api.McpServerIds

/**
 * [stoppedBySystem] marks an [McpServerUiState.ACTIVATION_REQUIRED] plugin that was force-stopped while the switch was
 * on and could not be recovered automatically (docs/feedback-680/ROADMAP.md D20). [bindBlocked] marks an
 * [McpServerUiState.FAILED] start that the system blocked at the binding ([McpServerUiPolicy.bindBlocked], issues P20).
 * zh-CN: [stoppedBySystem] 标记开关为开时被强行停止且未能自动恢复的 [McpServerUiState.ACTIVATION_REQUIRED] 插件
 * (docs/feedback-680/ROADMAP.md D20). [bindBlocked] 标记在绑定时被系统拦截的 [McpServerUiState.FAILED] 启动
 * ([McpServerUiPolicy.bindBlocked], issues P20).
 */
data class McpServerToolState(
    val state: McpServerUiState,
    val status: McpServerStatus = McpServerStatus.stopped(),
    val stoppedBySystem: Boolean = false,
    val bindBlocked: Boolean = false,
)

/** A drawer-scoped facade. Its process-scoped owner survives rotation and drawer disposal. */
class McpServerTool(override val context: Context) : SocketItemHelper {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val owner = McpServerOwner.get(context)
    private var inspectionJob: Job? = null
    private var dialog: MaterialDialog? = null
    val state = owner.state
    override val isInMainThread = true
    override val isConnected get() = McpServerUiPolicy.checked(state.value.state)
    override var isNormallyClosed: Boolean
        get() = owner.isNormallyClosed
        set(value) { owner.isNormallyClosed = value }

    override fun connect() = requestConnect(automatic = false)

    fun connectIfNotNormallyClosed() {
        if (!isNormallyClosed && !isConnected) requestConnect(automatic = true)
    }

    private fun requestConnect(automatic: Boolean) {
        if (isConnected || state.value.state == McpServerUiState.STOPPING || inspectionJob?.isActive == true) return
        inspectionJob = scope.launch {
            val inspection = withContext(Dispatchers.IO) { runCatching { McpServerPluginInspector.inspect(context) }.getOrNull() }
                ?: McpServerInspection(McpServerUiState.FAILED)
            owner.showAvailability(inspection.state)
            when {
                inspection.state == McpServerUiState.AVAILABLE -> {
                    owner.connect(automatic)
                    val result = state.first { it.state in setOf(McpServerUiState.RUNNING, McpServerUiState.HOST_UNAVAILABLE,
                        McpServerUiState.INCOMPATIBLE, McpServerUiState.FAILED, McpServerUiState.STOPPED) }
                    if (!automatic && result.state in setOf(McpServerUiState.INCOMPATIBLE, McpServerUiState.FAILED)) {
                        showGuide(inspection.copy(state = result.state))
                    }
                }
                // A plugin force-stopped while the switch was on (D20) is recovered or explained; anything else
                // leaves the switch off until the user turns it on.
                // zh-CN: 开关为开时被强行停止的插件 (D20) 会被恢复或说明原因; 其他情况保持开关关闭, 直到用户打开.
                automatic -> if (!owner.recoverStopped(inspection.state)) owner.isNormallyClosed = true
                else -> showGuide(inspection)
            }
        }
    }

    private fun showGuide(inspection: McpServerInspection) {
        val stoppedBySystem = inspection.state == McpServerUiState.ACTIVATION_REQUIRED && state.value.stoppedBySystem
        val bindBlocked = inspection.state == McpServerUiState.FAILED && state.value.bindBlocked
        val body = when (inspection.state) {
            McpServerUiState.NOT_INSTALLED -> context.getString(R.string.prompt_mcp_server_install)
            McpServerUiState.APPLICATION_DISABLED -> context.getString(R.string.prompt_mcp_server_application_disabled)
            McpServerUiState.ACTIVATION_REQUIRED -> context.getString(
                if (stoppedBySystem) R.string.prompt_mcp_server_stopped_by_system else R.string.prompt_mcp_server_activate,
            )
            McpServerUiState.PLUGIN_DISABLED -> context.getString(R.string.prompt_mcp_server_enable)
            McpServerUiState.AUTHORIZATION_REQUIRED -> context.getString(R.string.prompt_mcp_server_authorize)
            McpServerUiState.TRUST_CONFIRMATION_REQUIRED -> context.getString(R.string.prompt_mcp_server_trust)
            McpServerUiState.INCOMPATIBLE -> if (inspection.requiredHostVersion > BuildConfig.VERSION_CODE)
                context.getString(R.string.prompt_mcp_server_incompatible, inspection.requiredHostVersion)
                else context.getString(R.string.prompt_mcp_server_settings_unavailable)
            McpServerUiState.FAILED -> context.getString(if (bindBlocked) R.string.prompt_mcp_server_bind_blocked else R.string.prompt_mcp_server_failed)
            else -> context.getString(R.string.prompt_mcp_server_failed)
        }
        val positive = when (inspection.state) {
            McpServerUiState.ACTIVATION_REQUIRED -> R.string.dialog_button_activate
            McpServerUiState.PLUGIN_DISABLED -> R.string.text_enable_plugin
            McpServerUiState.TRUST_CONFIRMATION_REQUIRED -> R.string.dialog_button_confirm
            McpServerUiState.APPLICATION_DISABLED -> R.string.text_go_to_settings
            else -> R.string.text_plugin_center
        }
        dialog = MaterialDialog.Builder(context)
            .title(R.string.text_mcp_server).content(body)
            .negativeText(R.string.dialog_button_cancel)
            .positiveText(positive)
            .apply {
                if (stoppedBySystem || bindBlocked) {
                    // Flyme's background management page (docs/issues/ROADMAP.md Q102); elsewhere the plugin's app info
                    // page, which leads to the auto-launch and background settings of most systems.
                    // zh-CN: Flyme 上为后台管理页 (docs/issues/ROADMAP.md Q102); 其他系统为插件的应用信息页, 可通往多数系统的自启动与后台运行设置.
                    neutralText(R.string.text_go_to_settings)
                    onNeutral { _, _ -> IntentUtils.launchAppBackgroundSettings(context, McpServerIds.DEFAULT_PACKAGE_NAME) }
                }
            }
            .onPositive { _, _ ->
                when (inspection.state) {
                    McpServerUiState.APPLICATION_DISABLED -> IntentUtils.launchAppDetailsSettings(context, McpServerIds.DEFAULT_PACKAGE_NAME)
                    McpServerUiState.ACTIVATION_REQUIRED -> {
                        if (PluginWakeManager.buildWakeIntent(context, McpServerIds.DEFAULT_PACKAGE_NAME)?.startSafely(context, true) == true) {
                            // A plugin suspended while it was unreachable is wanted again once the user activates it.
                            // zh-CN: 因无法连接而被挂起的插件, 在用户激活后视为重新需要.
                            PluginEnableStore.restoreIfSuspended(context, McpServerIds.DEFAULT_PACKAGE_NAME)
                            // A plugin still stopped about 1 s later is woken once more (docs/issues/ROADMAP.md D31).
                            // zh-CN: 约 1 秒后仍处于停止状态的插件会被再唤醒一次 (docs/issues/ROADMAP.md D31).
                            scope.launch { PluginActivationWake.settle(context, McpServerIds.DEFAULT_PACKAGE_NAME); requestConnect(false) }
                        }
                    }
                    McpServerUiState.PLUGIN_DISABLED -> {
                        PluginLocalNetworkPermission.runBeforeEnable(context, McpServerIds.DEFAULT_PACKAGE_NAME, "MCP Server") {
                            PluginEnableStore.setEnabled(context, McpServerIds.DEFAULT_PACKAGE_NAME, true)
                            requestConnect(false)
                        }
                    }
                    McpServerUiState.TRUST_CONFIRMATION_REQUIRED -> {
                        // Confirmation is pinned to all current signing fingerprints, never just the package name.
                        // An empty signer is never read back as confirmed (McpServerPluginInspector), so it is not written.
                        if (inspection.signer.isNotEmpty()) CredentialKeys.MCP_SERVER_TRUST_CONFIRMATION.key(inspection.signer).set(true)
                        requestConnect(false)
                    }
                    else -> openPluginCenter(context)
                }
            }
            .show()
    }

    override fun disconnect() {
        inspectionJob?.cancel()
        dialog?.dismiss()
        owner.disconnect()
    }

    override fun dispose() {
        dialog?.dismiss()
        scope.cancel()
    }

    companion object {
        fun openPluginCenter(context: Context) = PluginCenterActivity.launch(context, sourceScope = PluginIndexSource.OFFICIAL, initialQuery = "MCP Server")

        fun subtitle(context: Context, value: McpServerToolState): String? = when (value.state) {
            McpServerUiState.NOT_INSTALLED -> context.getString(R.string.mcp_server_state_not_installed)
            McpServerUiState.APPLICATION_DISABLED, McpServerUiState.PLUGIN_DISABLED -> context.getString(R.string.mcp_server_state_disabled)
            McpServerUiState.ACTIVATION_REQUIRED -> context.getString(
                if (value.stoppedBySystem) R.string.mcp_server_state_stopped_by_system else R.string.mcp_server_state_activation,
            )
            McpServerUiState.AUTHORIZATION_REQUIRED, McpServerUiState.TRUST_CONFIRMATION_REQUIRED -> context.getString(R.string.mcp_server_state_authorization)
            McpServerUiState.INCOMPATIBLE -> context.getString(R.string.mcp_server_state_incompatible)
            McpServerUiState.CHECKING, McpServerUiState.STARTING -> context.getString(R.string.mcp_server_state_starting)
            McpServerUiState.RUNNING -> value.status.endpoints.joinToString("\n").ifBlank { context.getString(R.string.mcp_server_state_running) }
            McpServerUiState.HOST_UNAVAILABLE -> context.getString(R.string.mcp_server_state_host_unavailable)
            McpServerUiState.STOPPING -> context.getString(R.string.mcp_server_state_stopping)
            McpServerUiState.FAILED -> context.getString(if (value.bindBlocked) R.string.mcp_server_state_bind_blocked else R.string.mcp_server_state_failed)
            else -> null
        }
    }
}

/** Only this process-level object owns a session and the remembered user intent. No boot receiver. */
private class McpServerOwner(context: Context) {
    private val context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(McpServerToolState(McpServerUiState.STOPPED))
    val state = mutableState.asStateFlow()
    private var startJob: Job? = null
    @Volatile private var expectedClose = false
    private val statusSequence = AtomicLong()
    private val operation = Mutex()
    private var wanted = false
    /** Recovery of a plugin force-stopped while the switch was on (D20). zh-CN: 开关为开时被强行停止的插件的恢复 (D20). */
    private val stopRecovery = McpStopRecovery(SystemClock::elapsedRealtime)
    /** A [connect] started by [recoverStopped] is running and settles its own failure. zh-CN: 由 [recoverStopped] 发起的 [connect] 正在进行, 其失败由它自己处理. */
    private var recovering = false
    var isNormallyClosed: Boolean
        get() = MiscStateKeys.MCP_SERVER_NORMALLY_CLOSED.get()
        set(value) { MiscStateKeys.MCP_SERVER_NORMALLY_CLOSED.set(value) }
    private val controller: McpServerSessionController = McpServerSessionController(this.context, object : McpServerSessionController.Listener {
        override fun onStatus(status: McpServerStatus) {
            if (expectedClose) return
            val sequence = statusSequence.incrementAndGet()
            scope.launch {
                if (expectedClose || sequence != statusSequence.get()) return@launch
                if (status.state == McpServerContract.STATE_STOPPED && status.lastErrorCode == McpServerContract.REASON_CONFIG_CHANGED) {
                    mutableState.value = McpServerToolState(McpServerUiState.STARTING, status)
                    return@launch
                }
                val ui = McpServerUiPolicy.state(status)
                mutableState.value = McpServerToolState(ui, status)
                if (ui == McpServerUiState.RUNNING) isNormallyClosed = false
                // A failed recovery attempt is settled by the connect that started it.
                // zh-CN: 恢复尝试的失败由发起它的 connect 处理.
                if (ui in setOf(McpServerUiState.STOPPED, McpServerUiState.FAILED) && wanted && !recovering) {
                    // Notification stop and exhausted rebinds close the host switch and release its broker.
                    wanted = false
                    isNormallyClosed = true
                    closeSessionPreservingState()
                    // A plugin that died and is no longer available is recovered when it was force-stopped while the
                    // switch was on (D20); otherwise it shows what the user has to do next, as a fresh install does.
                    // zh-CN: 死亡后不再可用的插件, 若是开关为开时被强行停止则自动恢复 (D20); 否则与新安装时一样显示用户下一步要做什么.
                    if (status.lastErrorCode == McpServerContract.REASON_PLUGIN_DIED) {
                        val inspected = inspect()
                        if (inspected != null && !recoverStopped(inspected) && inspected != McpServerUiState.AVAILABLE) {
                            showAvailability(inspected)
                        }
                    }
                }
            }
        }
        override fun onEvent(event: McpServerEvent) = Unit
    })

    init {
        PluginStateChangeRegistry.addListener { packageName ->
            if (packageName == McpServerIds.DEFAULT_PACKAGE_NAME) scope.launch { onPluginChanged() }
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
                if (intent?.data?.schemeSpecificPart == McpServerIds.DEFAULT_PACKAGE_NAME) scope.launch { onPluginChanged() }
            }
        }, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        // A plugin installed before AutoJs6 started but never activated gets its hint without a switch attempt.
        scope.launch { refreshGuidance() }
    }

    private suspend fun onPluginChanged() = if (wanted) validateActivePlugin() else refreshGuidance()

    private suspend fun validateActivePlugin() {
        if (!wanted) return
        val inspection = withContext(Dispatchers.IO) { runCatching { McpServerPluginInspector.inspect(context) }.getOrNull() }
        if (inspection?.state != McpServerUiState.AVAILABLE) disconnect()
    }

    /**
     * A plugin installed, enabled or updated after a refused attempt clears the drawer guidance without a host restart,
     * and an installed plugin that still needs activation shows that while the switch is off ([McpServerUiPolicy.idleGuidance]).
     */
    private suspend fun refreshGuidance() {
        val current = mutableState.value.state
        if (!McpServerUiPolicy.guidance(current) && current != McpServerUiState.STOPPED) return
        val inspection = withContext(Dispatchers.IO) { runCatching { McpServerPluginInspector.inspect(context) }.getOrNull() } ?: return
        if (wanted) return
        McpServerUiPolicy.refreshedGuidance(mutableState.value.state, inspection.state)?.let { mutableState.value = McpServerToolState(it) }
    }

    fun showAvailability(state: McpServerUiState) {
        if (wanted) return
        // A repeated inspection keeps the reason of a plugin stopped by the system. zh-CN: 再次检查时保留插件被系统停止的原因.
        val current = mutableState.value
        val stoppedBySystem = state == McpServerUiState.ACTIVATION_REQUIRED &&
                current.state == McpServerUiState.ACTIVATION_REQUIRED && current.stoppedBySystem
        mutableState.value = McpServerToolState(state, stoppedBySystem = stoppedBySystem)
    }

    private suspend fun inspect(): McpServerUiState? =
        withContext(Dispatchers.IO) { runCatching { McpServerPluginInspector.inspect(context) }.getOrNull() }?.state

    /**
     * Handles a plugin found in state [inspected] while the switch is on and was not turned off in AutoJs6 (D20): a
     * force-stopped plugin is woken and reconnected once; while the attempts back off, or while AutoJs6 could not start
     * the wake activity (in the background without the overlay permission), it is shown as stopped by the system with
     * the switch intent kept, so that a later check (the drawer resuming, the next start) recovers it. Returns false
     * for any other state.
     * zh-CN: 处理开关为开且未在 AutoJs6 中关闭时处于 [inspected] 状态的插件 (D20): 被强行停止的插件会被唤醒并重新连接一次;
     * 退避期间, 或 AutoJs6 无法启动唤醒 Activity 时 (位于后台且没有悬浮窗权限), 显示为被系统停止并保留开关意图,
     * 以便之后的检查 (抽屉恢复显示, 下次启动) 恢复它. 其他状态返回 false.
     */
    suspend fun recoverStopped(inspected: McpServerUiState): Boolean {
        if (wanted) return true
        val action = stopRecovery.decide(inspected, switchOn = true)
        if (action == McpStopRecovery.Action.NONE) return false
        isNormallyClosed = false
        if (action == McpStopRecovery.Action.RECOVER && canStartWake()) {
            stopRecovery.onAttempt()
            Log.i(TAG, "MCP Server was force-stopped while switched on; recovering (attempt ${stopRecovery.attemptCount})")
            connect(automatic = true, recovery = true)
        } else {
            mutableState.value = McpServerToolState(McpServerUiState.ACTIVATION_REQUIRED, stoppedBySystem = true)
        }
        return true
    }

    /**
     * Whether the system lets AutoJs6 start the plugin's wake activity now (PluginAutoWake): an AutoJs6 activity is
     * resumed, or AutoJs6 may draw over other apps. zh-CN: 系统现在是否允许 AutoJs6 启动插件的唤醒 Activity: 有 AutoJs6 的 Activity
     * 处于前台, 或 AutoJs6 可以显示在其他应用上层.
     */
    private fun canStartWake(): Boolean =
        runCatching { AutoJs.instance.appUtils.currentActivity != null }.getOrDefault(false) || Settings.canDrawOverlays(context)

    fun connect(automatic: Boolean) = connect(automatic, recovery = false)

    private fun connect(automatic: Boolean, recovery: Boolean) {
        if (wanted || startJob?.isActive == true) return
        if (!automatic) stopRecovery.reset()
        wanted = true
        recovering = recovery
        mutableState.value = McpServerToolState(McpServerUiState.CHECKING)
        // Switching the server on wakes the plugin even while an earlier wake that did not help backs it off (ColorOS);
        // restoring it on start only wakes on demand, and recovering a force-stopped plugin wakes it as a rebind does.
        // zh-CN: 手动打开开关时即使先前的唤醒无效处于退避期也会唤醒插件 (ColorOS); 启动时的自动恢复只按需唤醒, 恢复被强行停止的插件时按重绑方式唤醒.
        val wake = when {
            recovery -> PluginAutoWake.Rebind
            automatic -> EmptyCoroutineContext
            else -> PluginAutoWake.UserRequest
        }
        startJob = scope.launch(wake) {
            try {
                val caps = withContext(Dispatchers.IO) { McpServerPluginHost.getCapabilities(context) }
                if (caps.getInt(McpServerCapabilityKeys.SETTINGS_VERSION, 0) < McpServerContract.SETTINGS_VERSION) {
                    wanted = false
                    isNormallyClosed = true
                    mutableState.value = McpServerToolState(McpServerUiState.INCOMPATIBLE)
                    return@launch
                }
                if (automatic && caps.getBoolean(McpServerCapabilityKeys.USER_STOPPED, true)) {
                    wanted = false
                    isNormallyClosed = true
                    mutableState.value = McpServerToolState(McpServerUiState.STOPPED)
                    return@launch
                }
                isNormallyClosed = false
                operation.withLock { withContext(Dispatchers.IO) { controller.open(McpServerConfig(useSavedSettings = true)) } }
                if (recovery) Log.i(TAG, "MCP Server recovered after it was force-stopped")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                wanted = false
                if (!recovery) {
                    isNormallyClosed = true
                    mutableState.value = McpServerToolState(McpServerUiState.FAILED, bindBlocked = McpServerUiPolicy.bindBlocked(error))
                    closeSessionPreservingState()
                    return@launch
                }
                // Statuses the failed attempt published are superseded. zh-CN: 失败的尝试发布的状态作废.
                statusSequence.incrementAndGet()
                closeSessionPreservingState()
                Log.w(TAG, "MCP Server could not be recovered after it was force-stopped: ${error.message}")
                if (inspect() == McpServerUiState.ACTIVATION_REQUIRED) {
                    // Still stopped: explain it and keep the switch intent for the next check.
                    // zh-CN: 仍处于停止状态: 说明原因并保留开关意图, 留待下一次检查.
                    mutableState.value = McpServerToolState(McpServerUiState.ACTIVATION_REQUIRED, stoppedBySystem = true)
                } else {
                    isNormallyClosed = true
                    mutableState.value = McpServerToolState(McpServerUiState.FAILED, bindBlocked = McpServerUiPolicy.bindBlocked(error))
                }
            } finally {
                recovering = false
            }
        }
    }

    fun disconnect() {
        stopRecovery.reset()
        wanted = false
        statusSequence.incrementAndGet()
        isNormallyClosed = true
        startJob?.cancel()
        mutableState.value = McpServerToolState(McpServerUiState.STOPPING)
        scope.launch {
            closeSessionPreservingState()
            mutableState.value = McpServerToolState(McpServerUiState.STOPPED)
        }
    }

    private suspend fun closeSessionPreservingState(): Unit = operation.withLock {
        expectedClose = true
        try { withContext(Dispatchers.IO) { controller.close() } }
        finally { expectedClose = false }
    }

    companion object {
        private const val TAG = "McpServerTool"

        @Volatile private var instance: McpServerOwner? = null
        fun get(context: Context): McpServerOwner = instance ?: synchronized(this) {
            instance ?: McpServerOwner(context).also { instance = it }
        }
    }
}
