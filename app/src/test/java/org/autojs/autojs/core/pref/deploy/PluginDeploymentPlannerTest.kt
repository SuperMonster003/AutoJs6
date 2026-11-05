package org.autojs.autojs.core.pref.deploy

import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.pref.DeploymentKind
import org.autojs.autojs.core.pref.SettingEffect
import org.autojs.autojs.core.pref.archive.ImportEnvironment
import org.autojs.autojs.core.pref.archive.ImportPlan
import org.autojs.autojs.core.pref.archive.ImportPlan.SkipReason
import org.autojs.autojs.core.pref.deploy.PluginStates.State
import org.autojs.autojs.core.pref.store.StoreId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/settings/ROADMAP.md P16.5 (D29 / T27): a plugin directory whose official plugin is not installed gets
 * [InstallPluginItem], one installed but not enabled gets [EnablePluginItem], an enabled one (an older version without
 * a settings provider) and a package with another signature get none (appendix C Q55); a given up item skips its
 * directory as `DECLINED`, a settled or succeeded one imports it instead of writing a key; the items go through the
 * plugin center and a user who comes back without finishing gives them up (`DECLINED`, appendix C Q54).
 *
 * zh-CN: ROADMAP P16.5 (D29 / T27): 官方插件未安装的插件目录产出 [InstallPluginItem], 已安装未启用的产出 [EnablePluginItem], 已启用的
 * (没有设置提供方的旧版本) 与签名不是官方签名的不产出 (附录 C Q55); 放弃的项整目录计为 `DECLINED`, 已满足或成功的项导入该目录而不是写入
 * 键; 部署项经插件中心完成, 用户未完成就返回即放弃 (`DECLINED`, 附录 C Q54).
 */
class PluginDeploymentPlannerTest {

    private val missing = "org.autojs.plugin.missing"
    private val disabled = "org.autojs.plugin.disabled"
    private val enabled = "org.autojs.plugin.enabled"
    private val unofficial = "org.autojs.plugin.unofficial"
    private val provided = "org.autojs.plugin.provided"

    private val states = mutableMapOf(
        missing to State.NOT_INSTALLED,
        disabled to State.DISABLED,
        enabled to State.ENABLED,
        unofficial to State.UNOFFICIAL,
        provided to State.ENABLED,
    )

    private val pluginStates = PluginStates { states.getValue(it) }

    private fun skipOf(packageName: String, detail: String) = ImportPlan.Skip(ImportPlan.PLUGINS, packageName, null, SkipReason.TARGET_MISSING, detail)

    private val keySkip = ImportPlan.Skip("appearance", "default", "key_\$_unknown", SkipReason.UNKNOWN_KEY)

    private val directory = ImportPlan.Deployment(DeploymentKind.CREATE_DIRECTORY, "explorer", StoreId.DEFAULT, "key_\$_working_directory", "Projects/Imported", SettingEffect.NONE)

    /** What the planner makes without providers for four of the five directories (P13.1); [provided] has one. */
    private val plan = ImportPlan(
        listOf("appearance", "explorer"),
        emptyList(),
        emptyList(),
        listOf(
            keySkip,
            skipOf(missing, "not installed"),
            skipOf(disabled, "no settings provider"),
            skipOf(enabled, "no settings provider"),
            skipOf(unofficial, "no settings provider"),
        ),
        listOf(directory),
        listOf(provided),
    )

    private val install = DeploymentPlanner.pluginDeployment(DeploymentKind.INSTALL_PLUGIN, missing)

    private val enable = DeploymentPlanner.pluginDeployment(DeploymentKind.ENABLE_PLUGIN, disabled)

    private fun environment() = ImportEnvironment(emptySet(), false) { kind, value ->
        when (kind) {
            DeploymentKind.INSTALL_PLUGIN, DeploymentKind.ENABLE_PLUGIN -> states[value] == State.ENABLED
            else -> false
        }
    }

    private class FakeDeployer(private val states: MutableMap<String, State>, private val onDeploy: (String) -> Unit) : PluginDeployer {

        val opened = ArrayList<String>()

        override fun stateOf(packageName: String) = states.getValue(packageName)

        override fun label(packageName: String) = "Label of $packageName"

        override suspend fun deploy(packageName: String, progress: (Float?) -> Unit) {
            opened.add(packageName)
            progress(null)
            onDeploy(packageName)
        }
    }

    @Test
    fun aMissingPluginGetsAnInstallItemAndADisabledOneAnEnableItem() {
        val planned = DeploymentPlanner.withPlugins(plan, pluginStates)
        assertEquals(listOf(directory, install, enable), planned.deployments)
        // An enabled plugin without a provider and a package with another signature stay skipped as a whole.
        assertEquals(listOf(keySkip, skipOf(enabled, "no settings provider"), skipOf(unofficial, "no settings provider")), planned.skips)
        assertEquals(listOf(provided), planned.plugins)
        assertEquals(plan.categories, planned.categories)
        // The deployment of a plugin directory: the category plugins/, the package as store and value.
        assertTrue(install.isPlugin && enable.isPlugin && !directory.isPlugin)
        assertEquals(ImportPlan.PLUGINS, install.category)
        assertEquals(missing, install.store.name)
        assertEquals(missing, install.value)
        assertEquals("$missing:settings.json", DeploymentPlanner.keyOf(install))
        // Both wait for nothing on the confirm page.
        val pending = DeploymentPlanner.pending(planned, environment())
        assertEquals(listOf(directory, install, enable), pending.map { it.deployment })
        assertTrue(pending.none { it.blocked })
        assertThrows(IllegalArgumentException::class.java) { DeploymentPlanner.pluginDeployment(DeploymentKind.CREATE_DIRECTORY, missing) }
    }

    @Test
    fun anInstalledAndEnabledPluginGetsNoItem() {
        val quiet = plan.copy(skips = listOf(keySkip, skipOf(enabled, "no settings provider"), skipOf(unofficial, "no settings provider")))
        assertSame(quiet, DeploymentPlanner.withPlugins(quiet, pluginStates))
        // Once the user enabled the plugin elsewhere, the directory of a disabled one gets no item either.
        states[disabled] = State.ENABLED
        states[missing] = State.ENABLED
        val planned = DeploymentPlanner.withPlugins(plan, pluginStates)
        assertEquals(listOf(directory), planned.deployments)
        assertEquals(plan.skips, planned.skips)
    }

    @Test
    fun givenUpPluginItemsAreDeclinedAsWholeDirectories() {
        val planned = DeploymentPlanner.withPlugins(plan, pluginStates)
        // Nothing confirmed: the directories are skipped as a whole, with no name; no key is written.
        val declined = DeploymentPlanner.decide(planned, emptyList(), environment())
        assertTrue(declined.deployments.isEmpty())
        assertTrue(declined.puts.isEmpty())
        assertEquals(
            listOf(
                ImportPlan.Skip("explorer", "default", "key_\$_working_directory", SkipReason.DECLINED),
                ImportPlan.Skip(ImportPlan.PLUGINS, missing, null, SkipReason.DECLINED),
                ImportPlan.Skip(ImportPlan.PLUGINS, disabled, null, SkipReason.DECLINED),
            ),
            declined.skips.filter { it.reason == SkipReason.DECLINED },
        )
        assertEquals(listOf(provided), declined.plugins)
        // Only the install confirmed: it stays to run, the enable item is given up.
        val decided = DeploymentPlanner.decide(planned, listOf(DeploymentPlanner.keyOf(install)), environment())
        assertEquals(listOf(install), decided.deployments)
        assertEquals(listOf(directory.store.name, disabled), decided.skips.filter { it.reason == SkipReason.DECLINED }.map { it.store })
    }

    @Test
    fun aPluginSettledMeanwhileIsImportedInsteadOfWritten() {
        val planned = DeploymentPlanner.withPlugins(plan, pluginStates)
        // The user enabled the plugin in the plugin center before confirming.
        states[disabled] = State.ENABLED
        val decided = DeploymentPlanner.decide(planned, emptyList(), environment())
        assertEquals(listOf(provided, disabled), decided.plugins)
        assertTrue(decided.puts.isEmpty())
        assertEquals(listOf(directory.store.name, missing), decided.skips.filter { it.reason == SkipReason.DECLINED }.map { it.store })
        // A plugin deployment is never written as a key.
        assertThrows(IllegalStateException::class.java) { enable.toPut() }
    }

    @Test
    fun aPluginItemThatSucceededImportsItsDirectory() {
        val planned = DeploymentPlanner.withPlugins(plan, pluginStates)
        val decided = DeploymentPlanner.decide(planned, DeploymentPlanner.pending(planned, environment()).map { it.key }, environment())
        assertEquals(listOf(directory, install, enable), decided.deployments)
        val completed = DeploymentPlanner.completed(decided, listOf(directory, install))
        assertEquals(listOf(directory.toPut()), completed.puts)
        assertEquals(listOf(missing), completed.plugins)
        assertTrue(completed.removes.isEmpty() && completed.skips.isEmpty() && completed.deployments.isEmpty())
    }

    @Test
    fun thePluginItemsRunThroughThePluginCenter() = runBlocking {
        // The user installs the plugin, which the plugin center enables: the item succeeds.
        val installing = FakeDeployer(states) { states[it] = State.ENABLED }
        val installItem = DeploymentItems.of(install, deviceWith(installing))
        assertTrue(installItem is InstallPluginItem)
        assertEquals(DeploymentItem.Description(DeploymentKind.INSTALL_PLUGIN, "Label of $missing"), installItem.describe())
        assertFalse(installItem.check())
        val progress = ArrayList<Float?>()
        installItem.run { progress.add(it) }
        assertEquals(listOf(null, 1f), progress)
        assertEquals(listOf(missing), installing.opened)
        assertTrue(installItem.check())

        // The user comes back from the plugin center without enabling it: given up.
        val leaving = FakeDeployer(states) {}
        val enableItem = DeploymentItems.of(enable, deviceWith(leaving))
        assertTrue(enableItem is EnablePluginItem)
        assertEquals(DeploymentException.Reason.DECLINED, assertThrows(DeploymentException::class.java) { runBlocking { enableItem.run {} } }.reason)
        assertEquals(listOf(disabled), leaving.opened)

        // Installed but not enabled is given up too.
        states[missing] = State.NOT_INSTALLED
        val halfway = FakeDeployer(states) { states[it] = State.DISABLED }
        val again = InstallPluginItem(install, halfway)
        assertEquals(DeploymentException.Reason.DECLINED, assertThrows(DeploymentException::class.java) { runBlocking { again.run {} } }.reason)

        // Enabled meanwhile: nothing to open. Another signature: unavailable, nothing opened either.
        states[disabled] = State.ENABLED
        val idle = FakeDeployer(states) { error("The plugin center must not open") }
        val done = ArrayList<Float?>()
        EnablePluginItem(enable, idle).run { done.add(it) }
        assertEquals(listOf(1f), done)
        val foreign = InstallPluginItem(DeploymentPlanner.pluginDeployment(DeploymentKind.INSTALL_PLUGIN, unofficial), idle)
        assertEquals(DeploymentException.Reason.UNAVAILABLE, assertThrows(DeploymentException::class.java) { runBlocking { foreign.run {} } }.reason)
        assertTrue(idle.opened.isEmpty())

        assertThrows(IllegalArgumentException::class.java) { InstallPluginItem(enable, idle) }
        assertThrows(IllegalArgumentException::class.java) { EnablePluginItem(install, idle) }
        Unit
    }

    private fun deviceWith(deployer: PluginDeployer) = object : DeploymentItems.Device {
        override fun directory(stored: String) = throw UnsupportedOperationException()
        override fun hasStorageAccess() = true
        override fun hasAceEditorPlugin() = true
        override val fonts: EditorFontInstaller
            get() = throw UnsupportedOperationException()
        override val plugins: PluginDeployer = deployer
    }
}
