package org.autojs.autojs.app.tool

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.VisibleForTesting
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginLocalNetworkPermission
import org.autojs.autojs.core.plugin.center.PluginSettingsActivity
import org.autojs.autojs.core.plugin.center.PluginWakeManager
import org.autojs.autojs.ui.main.drawer.SocketItemHelper
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import org.autojs.plugin.debug.adapter.api.DebugAdapterActions
import org.autojs.plugin.debug.adapter.api.DebugAdapterIds

/**
 * The drawer facade of the debug service (3-Probe P2.3, T20), after `McpServerTool`: the switch opens and closes the
 * 3-Probe Debugger listener through the process-level [DebugAdapterOwner], and an unavailable plugin leads the user to the
 * install wizard, its app details or Plugin Center. The drawer hides the item where [RemoteDebugEntry][org.autojs.autojs.core.plugin.RemoteDebugEntry]
 * is not supported (packaged apps).
 * zh-CN: 调试服务的抽屉门面 (3-Probe P2.3, T20), 仿 `McpServerTool`: 开关经进程级的 [DebugAdapterOwner] 打开与关闭 3-Probe Debugger
 * 的监听, 插件不可用时把用户引到安装向导, 应用详情或插件中心. 不支持 `RemoteDebugEntry` 的地方 (打包应用) 抽屉隐藏此项.
 */
class DebugAdapterTool(override val context: Context) : SocketItemHelper {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val owner = DebugAdapterOwner.get(context)
    private var inspectionJob: Job? = null
    private var dialog: MaterialDialog? = null

    /** The guide dialog on screen, for device tests. zh-CN: 当前显示的引导对话框, 供设备测试读取. */
    @VisibleForTesting
    internal val guideDialog: MaterialDialog? get() = dialog
    val state = owner.state
    override val isInMainThread = true
    override val isConnected get() = DebugAdapterUiPolicy.checked(state.value.state)
    override var isNormallyClosed: Boolean
        get() = owner.isNormallyClosed
        set(value) { owner.isNormallyClosed = value }

    override fun connect() = requestConnect(automatic = false)

    /** Restores a switch the user left on; never shows a dialog. zh-CN: 恢复用户留为开的开关; 从不弹出对话框. */
    fun connectIfNotNormallyClosed() {
        if (owner.isSupported && !isNormallyClosed && !isConnected) requestConnect(automatic = true)
    }

    private fun requestConnect(automatic: Boolean) {
        if (isConnected || state.value.state == DebugAdapterUiState.STOPPING || inspectionJob?.isActive == true) return
        inspectionJob = scope.launch {
            val inspection = owner.inspect() ?: DebugAdapterInspection(DebugAdapterUiState.FAILED)
            owner.showAvailability(inspection.state)
            when {
                inspection.state == DebugAdapterUiState.AVAILABLE -> {
                    owner.connect(automatic)
                    val result = state.first { it.state in SETTLED }
                    if (!automatic && result.state == DebugAdapterUiState.FAILED) showGuide(inspection.copy(state = result.state), result.lastError)
                }
                // A restored switch never prompts: it stays off until the user turns it on.
                // zh-CN: 恢复的开关从不提示: 保持关闭, 直到用户打开.
                automatic -> owner.isNormallyClosed = true
                else -> showGuide(inspection, null)
            }
        }
    }

    private fun showGuide(inspection: DebugAdapterInspection, detail: String?) {
        val body = when (inspection.state) {
            DebugAdapterUiState.NOT_INSTALLED -> context.getString(R.string.prompt_debug_adapter_install)
            DebugAdapterUiState.APPLICATION_DISABLED -> context.getString(R.string.prompt_debug_adapter_application_disabled)
            DebugAdapterUiState.ACTIVATION_REQUIRED -> context.getString(R.string.prompt_debug_adapter_activate)
            DebugAdapterUiState.PLUGIN_DISABLED -> context.getString(R.string.prompt_debug_adapter_enable)
            DebugAdapterUiState.AUTHORIZATION_REQUIRED -> context.getString(R.string.prompt_debug_adapter_authorize)
            DebugAdapterUiState.INCOMPATIBLE -> if (inspection.requiredHostVersion > BuildConfig.VERSION_CODE)
                context.getString(R.string.prompt_debug_adapter_incompatible, inspection.requiredHostVersion)
                else context.getString(R.string.prompt_debug_adapter_failed)
            else -> context.getString(R.string.prompt_debug_adapter_failed)
        }.let { text -> detail?.takeIf { it.isNotBlank() }?.let { "$text\n\n$it" } ?: text }
        val positive = when (inspection.state) {
            DebugAdapterUiState.NOT_INSTALLED -> R.string.text_plugin_install_wizard
            DebugAdapterUiState.ACTIVATION_REQUIRED -> R.string.dialog_button_activate
            DebugAdapterUiState.PLUGIN_DISABLED -> R.string.text_enable_plugin
            DebugAdapterUiState.APPLICATION_DISABLED -> R.string.text_go_to_settings
            else -> R.string.text_plugin_center
        }
        dialog = MaterialDialog.Builder(context)
            .title(R.string.text_debug_adapter).content(body)
            .negativeText(R.string.dialog_button_cancel)
            .positiveText(positive)
            .onPositive { _, _ ->
                when (inspection.state) {
                    DebugAdapterUiState.NOT_INSTALLED -> PluginCenterActivity.launchInstallWizard(context, listOf(DebugAdapterIds.DEFAULT_PACKAGE_NAME))
                    DebugAdapterUiState.APPLICATION_DISABLED -> IntentUtils.launchAppDetailsSettings(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME)
                    DebugAdapterUiState.ACTIVATION_REQUIRED -> {
                        if (PluginWakeManager.buildWakeIntent(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME)?.startSafely(context, true) == true) {
                            // A plugin suspended while it was unreachable is wanted again once the user activates it.
                            // zh-CN: 因无法连接而被挂起的插件, 在用户激活后视为重新需要.
                            PluginEnableStore.restoreIfSuspended(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME)
                            scope.launch { delay(500); requestConnect(false) }
                        }
                    }
                    DebugAdapterUiState.PLUGIN_DISABLED -> {
                        PluginLocalNetworkPermission.runBeforeEnable(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME, PLUGIN_TITLE) {
                            PluginEnableStore.setEnabled(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME, true)
                            requestConnect(false)
                        }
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
        const val PLUGIN_TITLE = "3-Probe Debugger"

        private val SETTLED = setOf(
            DebugAdapterUiState.RUNNING, DebugAdapterUiState.HOST_UNAVAILABLE, DebugAdapterUiState.INCOMPATIBLE,
            DebugAdapterUiState.FAILED, DebugAdapterUiState.STOPPED,
        )

        fun openPluginCenter(context: Context) = PluginCenterActivity.launch(context, sourceScope = PluginIndexSource.OFFICIAL, initialQuery = PLUGIN_TITLE)

        /**
         * The "Settings" button of the drawer item: the install wizard while the plugin is missing, the plugin's own
         * settings activity once it has one (T98), else its page in Plugin Center.
         * zh-CN: 抽屉项的 "设置" 按钮: 插件未安装时是安装向导, 插件有自己的设置活动后 (T98) 打开它, 否则打开它在插件中心的页面.
         */
        @Suppress("DEPRECATION")
        fun openSettings(context: Context) {
            if (runCatching { context.packageManager.getPackageInfo(DebugAdapterIds.DEFAULT_PACKAGE_NAME, 0) }.isFailure) {
                PluginCenterActivity.launchInstallWizard(context, listOf(DebugAdapterIds.DEFAULT_PACKAGE_NAME))
                return
            }
            val query = Intent(DebugAdapterActions.OPEN_SETTINGS).addCategory(Intent.CATEGORY_DEFAULT).setPackage(DebugAdapterIds.DEFAULT_PACKAGE_NAME)
            val entry = context.packageManager.queryIntentActivities(query, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo }
                .filter { it.packageName == DebugAdapterIds.DEFAULT_PACKAGE_NAME && it.exported && it.enabled &&
                    it.applicationInfo.enabled && it.permission == DebugAdapterActions.PLUGIN_PERMISSION }
                .map { ComponentName(it.packageName, it.name) }.distinct().singleOrNull()
            if (entry?.let { query.setComponent(it).startSafely(context, true) } == true) return
            PluginSettingsActivity.launch(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME, PLUGIN_TITLE, source = PluginIndexSource.OFFICIAL)
        }

        fun subtitle(context: Context, value: DebugAdapterToolState): String? = when (value.state) {
            DebugAdapterUiState.NOT_INSTALLED -> context.getString(R.string.debug_adapter_state_not_installed)
            DebugAdapterUiState.APPLICATION_DISABLED, DebugAdapterUiState.PLUGIN_DISABLED -> context.getString(R.string.debug_adapter_state_disabled)
            DebugAdapterUiState.ACTIVATION_REQUIRED -> context.getString(R.string.debug_adapter_state_activation)
            DebugAdapterUiState.AUTHORIZATION_REQUIRED -> context.getString(R.string.debug_adapter_state_authorization)
            DebugAdapterUiState.INCOMPATIBLE -> context.getString(R.string.debug_adapter_state_incompatible)
            DebugAdapterUiState.CHECKING, DebugAdapterUiState.STARTING -> context.getString(R.string.debug_adapter_state_starting)
            DebugAdapterUiState.RUNNING -> if (value.dapPort > 0) context.getString(R.string.debug_adapter_state_running_port, value.dapPort)
                else context.getString(R.string.debug_adapter_state_running)
            DebugAdapterUiState.HOST_UNAVAILABLE -> context.getString(R.string.debug_adapter_state_host_unavailable)
            DebugAdapterUiState.STOPPING -> context.getString(R.string.debug_adapter_state_stopping)
            DebugAdapterUiState.FAILED -> context.getString(R.string.debug_adapter_state_failed)
            else -> null
        }
    }
}
