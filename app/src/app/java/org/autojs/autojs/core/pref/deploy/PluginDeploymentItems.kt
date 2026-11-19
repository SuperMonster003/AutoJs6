package org.autojs.autojs.core.pref.deploy

import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.archive.ImportPlan

/**
 * The state of the official plugin of a plugin directory on this device (docs/settings/ROADMAP.md D29 / T27, P16.5),
 * which decides its deployment item ([DeploymentPlanner.withPlugins]): [State.NOT_INSTALLED] gets [InstallPluginItem],
 * [State.DISABLED] gets [EnablePluginItem]; [State.ENABLED] and [State.UNOFFICIAL] get none (appendix C Q55). Injected:
 * `AndroidPluginDeployer` reads the plugin center (official signature, enable switch), tests pass fakes.
 *
 * zh-CN: 插件目录对应的官方插件在本机的状态 (ROADMAP D29 / T27, P16.5), 决定其部署项 ([DeploymentPlanner.withPlugins]): 未安装
 * 产出 [InstallPluginItem], 已安装未启用产出 [EnablePluginItem]; 已启用与非官方签名不产出 (附录 C Q55). 可注入: 应用中由
 * `AndroidPluginDeployer` 读取插件中心 (官方签名, 启用开关), 测试传入替身.
 */
fun interface PluginStates {

    fun stateOf(packageName: String): State

    enum class State {
        /** No package of this name is installed. zh-CN: 未安装该包名. */
        NOT_INSTALLED,

        /** Installed with the official signature, its plugin center switch is off. zh-CN: 已安装且为官方签名, 插件中心开关关闭. */
        DISABLED,

        /** Installed with the official signature and enabled. zh-CN: 已安装, 官方签名且已启用. */
        ENABLED,

        /**
         * A package of this name is installed with another signature: no settings provider can come from it (D26).
         * zh-CN: 已安装同名包但签名不是官方签名: 不会有设置提供方 (D26).
         */
        UNOFFICIAL,
    }
}

/**
 * What the plugin items need from the device: the [stateOf] of a plugin, its [label] for the confirm step, and [deploy],
 * which takes the user to the plugin center to install or enable it and returns once the plugin is enabled or the user
 * came back without that. The app's implementation is `AndroidPluginDeployer`.
 *
 * zh-CN: 插件部署项需要的设备能力: 插件状态 [stateOf], 确认页显示的名称 [label], 以及 [deploy]: 带用户到插件中心安装或启用插件,
 * 插件启用或用户未完成就返回时返回. 应用中的实现为 `AndroidPluginDeployer`.
 */
interface PluginDeployer : PluginStates {

    /** The name shown for [packageName]: the plugin title, else the package name. zh-CN: [packageName] 的显示名称. */
    fun label(packageName: String): String

    /**
     * Opens the plugin center for [packageName] and suspends until the plugin is enabled or the user leaves the plugin
     * center (giving the item up); reports `null` to [progress] while waiting. Cancellation stops the waiting.
     * zh-CN: 为 [packageName] 打开插件中心, 挂起直到插件已启用或用户离开插件中心 (放弃该项); 等待期间向 [progress] 报告 `null`.
     * 协程取消时停止等待.
     */
    suspend fun deploy(packageName: String, progress: (Float?) -> Unit)
}

/**
 * The deployment item of a plugin directory (D29 / T27): the official plugin of [ImportPlan.Deployment.value] (the
 * package name) has to be installed, or enabled, before its directory is imported. The confirm step shows the plugin
 * name and one shared hint; [run] goes through [PluginDeployer.deploy] and checks the state again: a plugin still not
 * enabled is [DeploymentException.Reason.DECLINED] (the user came back without finishing, appendix C Q54), a package
 * with another signature is [DeploymentException.Reason.UNAVAILABLE].
 *
 * zh-CN: 插件目录的部署项 (D29 / T27): 导入该目录之前, [ImportPlan.Deployment.value] (包名) 对应的官方插件需要先安装或启用. 确认页显示
 * 插件名称与一条共用说明; [run] 经 [PluginDeployer.deploy] 完成后重新检查状态: 仍未启用计为 `DECLINED` (用户未完成就返回, 附录 C
 * Q54), 签名不是官方签名计为 `UNAVAILABLE`.
 */
abstract class PluginDeploymentItem(
    final override val deployment: ImportPlan.Deployment,
    private val plugins: PluginDeployer,
) : DeploymentItem {

    protected val packageName: String
        get() = deployment.value as String

    override fun describe() = DeploymentItem.Description(kind, plugins.label(packageName))

    override fun check(): Boolean = plugins.stateOf(packageName) == PluginStates.State.ENABLED

    override suspend fun run(progress: (Float?) -> Unit) {
        when (plugins.stateOf(packageName)) {
            PluginStates.State.ENABLED -> return progress(1f)
            PluginStates.State.UNOFFICIAL -> throw unofficial()
            PluginStates.State.NOT_INSTALLED, PluginStates.State.DISABLED -> Unit
        }
        plugins.deploy(packageName, progress)
        when (plugins.stateOf(packageName)) {
            PluginStates.State.ENABLED -> progress(1f)
            PluginStates.State.UNOFFICIAL -> throw unofficial()
            PluginStates.State.NOT_INSTALLED -> throw DeploymentException(DeploymentException.Reason.DECLINED, "$packageName was not installed")
            PluginStates.State.DISABLED -> throw DeploymentException(DeploymentException.Reason.DECLINED, "$packageName was not enabled")
        }
    }

    private fun unofficial() = DeploymentException(DeploymentException.Reason.UNAVAILABLE, "$packageName is not signed with the official signature")
}

/** The official plugin is not installed: install it through the plugin center (D29 / T27). zh-CN: 官方插件未安装: 经插件中心安装. */
class InstallPluginItem(deployment: ImportPlan.Deployment, plugins: PluginDeployer) : PluginDeploymentItem(deployment, plugins) {

    init {
        require(deployment.kind == DeploymentKind.INSTALL_PLUGIN) { "Not an install deployment: ${deployment.kind}" }
    }
}

/** The official plugin is installed but not enabled: enable it in the plugin center (D29 / T27). zh-CN: 官方插件已安装未启用: 在插件中心启用. */
class EnablePluginItem(deployment: ImportPlan.Deployment, plugins: PluginDeployer) : PluginDeploymentItem(deployment, plugins) {

    init {
        require(deployment.kind == DeploymentKind.ENABLE_PLUGIN) { "Not an enable deployment: ${deployment.kind}" }
    }
}
