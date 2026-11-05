package org.autojs.autojs.core.pref.plugin

import org.autojs.autojs.core.plugin.center.PluginAuthorizedState
import org.autojs.autojs.core.pref.plugin.PluginSettingsDiscovery.Application
import org.autojs.autojs.core.pref.plugin.PluginSettingsDiscovery.Plugin
import org.autojs.autojs.core.pref.plugin.PluginSettingsDiscovery.Provider
import org.autojs.autojs.core.pref.plugin.PluginSettingsDiscovery.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * Which plugins take part in settings archives (docs/settings/ROADMAP.md D26, T25): meta-data, provider, official
 * signer, enabled in the plugin center, over fake system facts.
 */
class PluginSettingsDiscoveryTest {

    private class FakeFacts : PluginSettingsDiscovery.Facts {

        val applications = linkedMapOf<String, Application>()
        val providers = linkedMapOf<String, Provider>()
        val authorizedStates = linkedMapOf<String, PluginAuthorizedState>()
        val enabled = linkedSetOf<String>()
        val pluginServices = mutableListOf<String>()
        val enableReads = mutableListOf<String>()

        /** A plugin that takes part; the arguments break one condition each. */
        fun add(
            packageName: String,
            label: String = "Label of $packageName",
            applicationEnabled: Boolean = true,
            protocolVersion: Int? = 1,
            provider: Provider? = Provider(packageName, true, Contract.PLUGIN_PERMISSION, Contract.PLUGIN_PERMISSION),
            authorizedState: PluginAuthorizedState? = PluginAuthorizedState.OFFICIAL,
            pluginEnabled: Boolean = true,
        ) {
            pluginServices.add(packageName)
            applications[packageName] = Application(packageName, label, applicationEnabled, protocolVersion)
            provider?.let { providers[Contract.authorityOf(packageName)] = it }
            authorizedState?.let { authorizedStates[packageName] = it }
            if (pluginEnabled) enabled.add(packageName)
        }

        override fun pluginPackages(): Collection<String> = pluginServices

        override fun application(packageName: String) = applications[packageName]

        override fun provider(authority: String) = providers[authority]

        override fun authorizedState(packageName: String) = authorizedStates[packageName]

        override fun isPluginEnabled(packageName: String, authorizedState: PluginAuthorizedState): Boolean {
            enableReads.add(packageName)
            return packageName in enabled
        }
    }

    private val facts = FakeFacts()
    private val discovery = PluginSettingsDiscovery(facts)

    @Test
    fun anOfficialEnabledPluginWithMetaDataAndProviderIsListed() {
        facts.add(SAMPLE, label = "Sample")
        assertEquals(listOf(Plugin(SAMPLE, "Sample", 1)), discovery.plugins())
        assertEquals(Plugin(SAMPLE, "Sample", 1), discovery.plugin(SAMPLE))
        assertEquals(Status.AVAILABLE, discovery.status(SAMPLE))
    }

    @Test
    fun aPluginThatIsNotOfficialIsNotListed() {
        listOf(PluginAuthorizedState.TRUSTED, PluginAuthorizedState.USER_GRANTED, PluginAuthorizedState.REQUIRED, null).forEachIndexed { index, state ->
            facts.add("org.autojs.plugin.unofficial$index", authorizedState = state)
        }
        assertEquals(emptyList<Plugin>(), discovery.plugins())
        (0..3).forEach { assertEquals(Status.NOT_ADMITTED, discovery.status("org.autojs.plugin.unofficial$it")) }
        // The enable store, which may switch a plugin off as it reads it, is not read for them.
        assertEquals(emptyList<String>(), facts.enableReads)
    }

    @Test
    fun aPluginDisabledInThePluginCenterIsNotListed() {
        facts.add(SAMPLE, pluginEnabled = false)
        assertEquals(emptyList<Plugin>(), discovery.plugins())
        assertNull(discovery.plugin(SAMPLE))
        assertEquals(Status.PLUGIN_DISABLED, discovery.status(SAMPLE))
    }

    @Test
    fun aDisabledApplicationIsNotListed() {
        facts.add(SAMPLE, applicationEnabled = false)
        assertEquals(emptyList<Plugin>(), discovery.plugins())
        assertEquals(Status.APPLICATION_DISABLED, discovery.status(SAMPLE))
    }

    @Test
    fun aPluginWithoutTheMetaDataIsNotListed() {
        facts.add("org.autojs.plugin.none", protocolVersion = null)
        facts.add("org.autojs.plugin.zero", protocolVersion = 0)
        assertEquals(emptyList<Plugin>(), discovery.plugins())
        assertEquals(Status.UNSUPPORTED, discovery.status("org.autojs.plugin.none"))
        assertEquals(Status.UNSUPPORTED, discovery.status("org.autojs.plugin.zero"))
    }

    @Test
    fun aPluginWithoutItsOwnProtectedProviderIsNotListed() {
        val cases = mapOf(
            "org.autojs.plugin.missing" to null,
            "org.autojs.plugin.foreign" to Provider("org.autojs.plugin.other", true, Contract.PLUGIN_PERMISSION, Contract.PLUGIN_PERMISSION),
            "org.autojs.plugin.private" to Provider("org.autojs.plugin.private", false, Contract.PLUGIN_PERMISSION, Contract.PLUGIN_PERMISSION),
            "org.autojs.plugin.open" to Provider("org.autojs.plugin.open", true, null, null),
            "org.autojs.plugin.half" to Provider("org.autojs.plugin.half", true, Contract.PLUGIN_PERMISSION, null),
            "org.autojs.plugin.other" to Provider("org.autojs.plugin.other", true, "android.permission.INTERNET", "android.permission.INTERNET"),
        )
        cases.forEach { (packageName, provider) -> facts.add(packageName, provider = provider) }
        assertEquals(emptyList<Plugin>(), discovery.plugins())
        cases.keys.forEach { assertEquals(it, Status.UNSUPPORTED, discovery.status(it)) }
    }

    @Test
    fun anUninstalledPackageIsNotInstalled() {
        assertEquals(Status.NOT_INSTALLED, discovery.status(SAMPLE))
        assertNull(discovery.plugin(SAMPLE))
        // Listed as a plugin service but gone by the time of the check.
        facts.pluginServices.add(SAMPLE)
        assertEquals(emptyList<Plugin>(), discovery.plugins())
    }

    @Test
    fun theHostSpeaksTheLowerProtocolVersion() {
        facts.add(SAMPLE, protocolVersion = 3)
        assertEquals(1, discovery.plugin(SAMPLE)!!.protocolVersion)
    }

    @Test
    fun pluginsAreListedOnceByPackageName() {
        facts.add("org.autojs.plugin.b")
        facts.add("org.autojs.plugin.a")
        facts.add("org.autojs.plugin.c", pluginEnabled = false)
        facts.pluginServices.add("org.autojs.plugin.b")
        assertEquals(listOf("org.autojs.plugin.a", "org.autojs.plugin.b"), discovery.plugins().map { it.packageName })
    }

    @Test
    fun onlyOfficialSignersAreAdmitted() {
        assertTrue(PluginSettingsDiscovery.admits(PluginAuthorizedState.OFFICIAL))
        PluginAuthorizedState.entries.filter { it != PluginAuthorizedState.OFFICIAL }.forEach { assertFalse(it.name, PluginSettingsDiscovery.admits(it)) }
    }

    @Test
    fun eachCallReadsTheCurrentState() {
        facts.add(SAMPLE)
        assertEquals(1, discovery.plugins().size)
        facts.enabled.remove(SAMPLE)
        assertEquals(0, discovery.plugins().size)
        facts.enabled.add(SAMPLE)
        facts.applications.remove(SAMPLE)
        assertEquals(Status.NOT_INSTALLED, discovery.status(SAMPLE))
    }

    private companion object {
        const val SAMPLE = "org.autojs.plugin.sample"
    }
}
