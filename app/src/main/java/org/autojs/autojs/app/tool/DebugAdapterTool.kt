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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.autojs.autojs.core.plugin.PluginActivationWake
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

    /**
     * Restores a switch the user left on and reads the warnings of the listener again (Q148 A); never shows a dialog.
     * zh-CN: 恢复用户留为开的开关, 并重新读取监听的警告 (Q148 A); 从不弹出对话框.
     */
    fun connectIfNotNormallyClosed() {
        if (!owner.isSupported) return
        owner.refreshWarnings()
        if (!isNormallyClosed && !isConnected) requestConnect(automatic = true)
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
                // A plugin force-stopped while the switch was on (D20 of MCP Server) is recovered or explained; a restored
                // switch never prompts otherwise: it stays off until the user turns it on.
                // zh-CN: 开关为开时被强行停止的插件 (MCP Server 的 D20) 会被恢复或说明原因; 除此之外恢复的开关从不提示: 保持关闭, 直到用户打开.
                automatic -> if (!owner.recoverStopped(inspection.state)) owner.isNormallyClosed = true
                else -> showGuide(inspection, null)
            }
        }
    }

    private fun showGuide(inspection: DebugAdapterInspection, detail: String?) {
        val stoppedBySystem = inspection.state == DebugAdapterUiState.ACTIVATION_REQUIRED && state.value.stoppedBySystem
        val body = when (inspection.state) {
            DebugAdapterUiState.NOT_INSTALLED -> context.getString(R.string.prompt_debug_adapter_install)
            DebugAdapterUiState.APPLICATION_DISABLED -> context.getString(R.string.prompt_debug_adapter_application_disabled)
            DebugAdapterUiState.ACTIVATION_REQUIRED -> context.getString(
                if (stoppedBySystem) R.string.prompt_debug_adapter_stopped_by_system else R.string.prompt_debug_adapter_activate,
            )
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
            .apply {
                if (stoppedBySystem) {
                    // The plugin's app info page leads to the auto-launch and background settings of most systems.
                    // zh-CN: 插件的应用信息页可通往多数系统的自启动与后台运行设置.
                    neutralText(R.string.text_go_to_settings)
                    onNeutral { _, _ -> IntentUtils.launchAppDetailsSettings(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME) }
                }
            }
            .onPositive { _, _ ->
                when (inspection.state) {
                    DebugAdapterUiState.NOT_INSTALLED -> PluginCenterActivity.launchInstallWizard(context, listOf(DebugAdapterIds.DEFAULT_PACKAGE_NAME))
                    DebugAdapterUiState.APPLICATION_DISABLED -> IntentUtils.launchAppDetailsSettings(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME)
                    DebugAdapterUiState.ACTIVATION_REQUIRED -> {
                        if (PluginWakeManager.buildWakeIntent(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME)?.startSafely(context, true) == true) {
                            // A plugin suspended while it was unreachable is wanted again once the user activates it.
                            // zh-CN: 因无法连接而被挂起的插件, 在用户激活后视为重新需要.
                            PluginEnableStore.restoreIfSuspended(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME)
                            // A plugin still stopped about 1 s later is woken once more (docs/issues/ROADMAP.md D31).
                            // zh-CN: 约 1 秒后仍处于停止状态的插件会被再唤醒一次 (docs/issues/ROADMAP.md D31).
                            scope.launch { PluginActivationWake.settle(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME); requestConnect(false) }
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

    /**
     * The description dialog of the drawer item (a tap on its title, built by the item): the warnings of the running
     * listener follow the description, and a warning about the background adds "Go to Settings" for the app info of the
     * plugin (Q148 A).
     * zh-CN: 抽屉项的说明对话框 (点按其标题, 由抽屉项构建): 运行中的监听的警告接在说明之后, 有关于后台的警告时增加 "去设置",
     * 打开插件的应用信息 (Q148 A).
     */
    fun describe(builder: MaterialDialog.Builder) {
        builder.neutralText(R.string.text_settings)
        val current = state.value
        val warnings = current.warnings.takeIf { DebugAdapterWarnings.keptIn(current.state) }.orEmpty()
        if (warnings.isNotEmpty()) {
            val background = warnings.any { it.aboutBackground }
            val paragraphs = listOfNotNull(
                context.getString(R.string.description_debug_adapter),
                warnings.joinToString("\n") { warningLine(context, it, full = true) },
                context.getString(R.string.prompt_debug_adapter_keep_running).takeIf { background },
            )
            builder.content(paragraphs.joinToString("\n\n"))
            if (background) {
                builder.positiveText(R.string.text_go_to_settings)
                builder.onPositive { d, _ ->
                    d.dismiss()
                    IntentUtils.launchAppDetailsSettings(context, DebugAdapterIds.DEFAULT_PACKAGE_NAME)
                }
            }
        }
        builder.showListener { descriptionDialog = it as? MaterialDialog }
    }

    /** The description dialog last shown, for device tests. zh-CN: 最近显示的说明对话框, 供设备测试读取. */
    @VisibleForTesting
    internal var descriptionDialog: MaterialDialog? = null
        private set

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

        /** Longest text of an unknown warning in the subtitle and the toast. zh-CN: 副标题与 toast 中未知警告文本的最大长度. */
        private const val SHORT_TEXT_MAX = 120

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

        /**
         * The subtitle of the drawer item: the state, followed by one line per warning of the running listener (Q148 A).
         * zh-CN: 抽屉项的副标题: 状态, 之后每条运行中监听的警告一行 (Q148 A).
         */
        fun subtitle(context: Context, value: DebugAdapterToolState): String? = when (value.state) {
            DebugAdapterUiState.NOT_INSTALLED -> context.getString(R.string.debug_adapter_state_not_installed)
            DebugAdapterUiState.APPLICATION_DISABLED, DebugAdapterUiState.PLUGIN_DISABLED -> context.getString(R.string.debug_adapter_state_disabled)
            DebugAdapterUiState.ACTIVATION_REQUIRED -> context.getString(
                if (value.stoppedBySystem) R.string.debug_adapter_state_stopped_by_system else R.string.debug_adapter_state_activation,
            )
            DebugAdapterUiState.AUTHORIZATION_REQUIRED -> context.getString(R.string.debug_adapter_state_authorization)
            DebugAdapterUiState.INCOMPATIBLE -> context.getString(R.string.debug_adapter_state_incompatible)
            DebugAdapterUiState.CHECKING, DebugAdapterUiState.STARTING -> context.getString(R.string.debug_adapter_state_starting)
            DebugAdapterUiState.RUNNING -> if (value.dapPort > 0) context.getString(R.string.debug_adapter_state_running_port, value.dapPort)
                else context.getString(R.string.debug_adapter_state_running)
            DebugAdapterUiState.HOST_UNAVAILABLE -> context.getString(R.string.debug_adapter_state_host_unavailable)
            DebugAdapterUiState.STOPPING -> context.getString(R.string.debug_adapter_state_stopping)
            DebugAdapterUiState.FAILED -> context.getString(R.string.debug_adapter_state_failed)
            else -> null
        }?.let { text ->
            val warnings = value.warnings.takeIf { DebugAdapterWarnings.keptIn(value.state) }.orEmpty()
            (listOf(text) + warnings.map { warningLine(context, it) }).joinToString("\n")
        }

        /**
         * One warning in the language of the app; an unknown one as the plugin wrote it, shortened unless [full].
         * zh-CN: 以应用的语言显示一条警告; 未知的警告按插件原文显示, 除非 [full] 否则截短.
         */
        fun warningLine(context: Context, warning: DebugAdapterWarning, full: Boolean = false): String = when (warning.kind) {
            DebugAdapterWarning.Kind.BACKGROUND_RESTRICTED -> context.getString(R.string.debug_adapter_warning_background_restricted)
            DebugAdapterWarning.Kind.FOREGROUND_SERVICE_NOT_STARTED -> context.getString(R.string.debug_adapter_warning_foreground_service)
            DebugAdapterWarning.Kind.RELAY_PORT_UNAVAILABLE -> context.getString(R.string.debug_adapter_warning_relay_port, warning.port)
            DebugAdapterWarning.Kind.ADDRESS_BLOCKED -> context.getString(R.string.debug_adapter_warning_address_blocked, warning.address, warning.seconds)
            DebugAdapterWarning.Kind.OTHER -> warning.text.orEmpty().let { text ->
                if (full || text.length <= SHORT_TEXT_MAX) text else text.take(SHORT_TEXT_MAX - 3).trimEnd() + "..."
            }
        }
    }
}
