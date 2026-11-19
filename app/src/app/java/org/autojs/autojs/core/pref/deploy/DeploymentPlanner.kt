package org.autojs.autojs.core.pref.deploy

import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.SettingEffect
import org.autojs.autojs.core.pref.archive.ImportEnvironment
import org.autojs.autojs.core.pref.archive.ImportPlan
import org.autojs.autojs.core.pref.archive.ImportPlan.Prerequisite
import org.autojs.autojs.core.pref.archive.ImportPlan.SkipReason
import org.autojs.autojs.core.pref.archive.SettingsArchive
import org.autojs.autojs.core.pref.store.StoreId

/**
 * The confirmations of the deployment items of an import (docs/settings/ROADMAP.md T18, D20): from what the
 * environment probe says about this device now ([ImportEnvironment]; the user may have created the directory or
 * installed the Ace editor plugin since the plan was made), [pending] lists the deployments that still need something,
 * each with its unmet prerequisites; [decide] applies the user's choice: confirmed items stay to run, given up ones and
 * those a prerequisite blocks are `DECLINED` (their keys keep the current values, R8), and those settled meanwhile are
 * written directly. [completed] is the plan that writes the keys of the items that succeeded. The plugin directories
 * whose official plugin is not installed or not enabled become deployments too ([withPlugins], D29 / T27, P16.5): once
 * settled or succeeded they are imported ([ImportPlan.plugins]) instead of written as keys, and a given up one is skipped
 * as a whole. Pure JVM (R3).
 *
 * zh-CN: 导入中部署项的确认 (ROADMAP T18, D20): 依据环境探测给出的本机现状 ([ImportEnvironment]; 生成计划之后用户可能已创建目录或安装
 * Ace 编辑器插件), [pending] 列出仍需部署的项及其未满足的前置条件; [decide] 应用用户的选择: 确认的项留待运行, 放弃的项与被前置条件
 * 阻止的项计为 `DECLINED` (其键保持当前值, R8), 期间已满足的项直接写入. [completed] 为写入成功项对应键的计划. 官方插件未安装或
 * 未启用的插件目录同样成为部署项 ([withPlugins], D29 / T27, P16.5): 已满足或成功后导入该目录 ([ImportPlan.plugins]) 而不是写入键,
 * 放弃时整目录跳过. 纯 JVM (R3).
 */
object DeploymentPlanner {

    /**
     * One confirmation: the [deployment] and the [prerequisites] it still lacks; a [blocked] one cannot run yet.
     * zh-CN: 一项确认: 部署 [deployment] 及其仍缺的前置条件 [prerequisites]; [blocked] 的项暂时无法运行.
     */
    data class Pending(val deployment: ImportPlan.Deployment, val prerequisites: Set<Prerequisite>) {

        val blocked: Boolean
            get() = prerequisites.isNotEmpty()

        /** The id the wizard state keeps for the user's choice ([keyOf]). zh-CN: 向导状态中记录用户选择所用的 id. */
        val key: String
            get() = keyOf(deployment)
    }

    /**
     * [plan] with the plugin directories it skips as `TARGET_MISSING` turned into deployments where the official plugin
     * can be installed or enabled (D29 / T27): [PluginStates.State.NOT_INSTALLED] becomes
     * [DeploymentKind.INSTALL_PLUGIN], [PluginStates.State.DISABLED] becomes [DeploymentKind.ENABLE_PLUGIN]; an enabled
     * plugin without a settings provider (an older version) and a package with another signature stay skipped
     * (appendix C Q55). The directories handed to a provider ([ImportPlan.plugins]) are left as they are.
     * zh-CN: 把 [plan] 中计为 `TARGET_MISSING` 的插件目录, 在官方插件可以安装或启用时转为部署项 (D29 / T27): 未安装转为
     * [DeploymentKind.INSTALL_PLUGIN], 已安装未启用转为 [DeploymentKind.ENABLE_PLUGIN]; 已启用但没有设置提供方 (旧版本) 与签名不是官方签名的
     * 仍然跳过 (附录 C Q55). 已交给提供方的目录 ([ImportPlan.plugins]) 不变.
     */
    @JvmStatic
    fun withPlugins(plan: ImportPlan, states: PluginStates): ImportPlan {
        val deployments = ArrayList<ImportPlan.Deployment>()
        val skips = plan.skips.filterNot { skip ->
            if (skip.category != ImportPlan.PLUGINS || skip.reason != SkipReason.TARGET_MISSING || skip.name != null) return@filterNot false
            if (deployments.any { it.store.name == skip.store }) return@filterNot true
            val kind = when (states.stateOf(skip.store)) {
                PluginStates.State.NOT_INSTALLED -> DeploymentKind.INSTALL_PLUGIN
                PluginStates.State.DISABLED -> DeploymentKind.ENABLE_PLUGIN
                PluginStates.State.ENABLED, PluginStates.State.UNOFFICIAL -> null
            }
            kind?.also { deployments.add(pluginDeployment(it, skip.store)) } != null
        }
        if (deployments.isEmpty()) return plan
        return plan.copy(skips = skips, deployments = plan.deployments + deployments)
    }

    /**
     * The deployment of the plugin directory of [packageName] (D29): the category [ImportPlan.PLUGINS], the package name
     * as store and value, the settings file as name ([keyOf] stays unique).
     * zh-CN: [packageName] 插件目录的部署 (D29): 分类为 [ImportPlan.PLUGINS], 存储与值为包名, 名称为设置文件名 ([keyOf] 仍唯一).
     */
    @JvmStatic
    fun pluginDeployment(kind: DeploymentKind, packageName: String): ImportPlan.Deployment {
        require(kind == DeploymentKind.INSTALL_PLUGIN || kind == DeploymentKind.ENABLE_PLUGIN) { "Not a plugin deployment kind: $kind" }
        return ImportPlan.Deployment(kind, ImportPlan.PLUGINS, StoreId(packageName), SettingsArchive.PLUGIN_SETTINGS_FILE, packageName, SettingEffect.NONE)
    }

    /** The deployments of [plan] that still need something on this device. zh-CN: [plan] 中本机仍需部署的项. */
    @JvmStatic
    fun pending(plan: ImportPlan, environment: ImportEnvironment): List<Pending> =
        plan.deployments.filterNot { environment.isDeployed(it.kind, it.value) }.map { Pending(it, prerequisitesOf(it.kind, environment)) }

    /**
     * [plan] after the user's choice: the deployments of [confirmed] (keys, [keyOf]) that can run stay in
     * [ImportPlan.deployments], those settled on this device meanwhile become puts (a plugin directory: imported,
     * [ImportPlan.plugins]), every other one is `DECLINED`.
     * zh-CN: 用户选择之后的 [plan]: [confirmed] (键, [keyOf]) 中可以运行的部署留在 [ImportPlan.deployments], 期间已在本机满足的转为写入
     * (插件目录: 导入, [ImportPlan.plugins]), 其余计为 `DECLINED`.
     */
    @JvmStatic
    fun decide(plan: ImportPlan, confirmed: Collection<String>, environment: ImportEnvironment): ImportPlan {
        val settled = plan.deployments.filter { environment.isDeployed(it.kind, it.value) }
        val runnable = pending(plan, environment).filter { !it.blocked && it.key in confirmed }.map { it.deployment }
        val declined = plan.deployments - settled.toSet() - runnable.toSet()
        val (settledPlugins, settledKeys) = settled.partition { it.isPlugin }
        return plan.copy(
            puts = plan.puts + settledKeys.map { it.toPut() },
            deployments = plan.deployments - settled.toSet(),
            plugins = plan.plugins + settledPlugins.map { it.value as String },
        ).decline(declined)
    }

    /**
     * The plan that writes the keys of [succeeded] once their items have run (T18), and imports the plugin directories
     * among them ([ImportPlan.plugins], D29).
     * zh-CN: 部署项运行成功之后写入 [succeeded] 对应键的计划 (T18), 其中的插件目录改为导入 ([ImportPlan.plugins], D29).
     */
    @JvmStatic
    fun completed(plan: ImportPlan, succeeded: Collection<ImportPlan.Deployment>): ImportPlan {
        val (plugins, keys) = succeeded.partition { it.isPlugin }
        return ImportPlan(plan.categories, keys.map { it.toPut() }, emptyList(), emptyList(), emptyList(), plugins.map { it.value as String })
    }

    /** The id of [deployment]: its store and name. zh-CN: [deployment] 的 id: 存储与名称. */
    @JvmStatic
    fun keyOf(deployment: ImportPlan.Deployment): String = deployment.store.name + ":" + deployment.name

    /** What [kind] needs first on this device (T18). zh-CN: [kind] 在本机需要先满足的前置条件 (T18). */
    @JvmStatic
    fun prerequisitesOf(kind: DeploymentKind, environment: ImportEnvironment): Set<Prerequisite> = when (kind) {
        DeploymentKind.CREATE_DIRECTORY, DeploymentKind.INSTALL_PLUGIN, DeploymentKind.ENABLE_PLUGIN -> emptySet()
        DeploymentKind.DOWNLOAD_EDITOR_FONT -> if (environment.aceEditorPluginInstalled) emptySet() else setOf(Prerequisite.ACE_EDITOR_PLUGIN)
    }
}
