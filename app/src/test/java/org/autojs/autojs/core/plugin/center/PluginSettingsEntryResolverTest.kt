package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.terminal.ThreeShellTerminalOfficialPlugin
import org.autojs.autojs6.R
import org.autojs.plugin.mcp.server.api.McpServerActions
import org.autojs.plugin.mcp.server.api.McpServerIds
import org.autojs.plugin.terminal.api.TerminalActions
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Resolution order of the plugin's own settings page on the plugin settings page (feedback-680 P12.1, D15). */
class PluginSettingsEntryResolverTest {

    private val plugin = PluginSettingsEntryResolver.PLUGIN_PERMISSION

    private class FakeQueries(
        val metaData: Map<String, String?> = emptyMap(),
        val activities: Map<Pair<String, String>, List<PluginEntryCandidate>> = emptyMap(),
        val launchers: Map<String, PluginEntryComponent> = emptyMap(),
        val failing: Boolean = false,
    ) : PluginEntryQueries {
        val askedActions = mutableListOf<String>()

        override fun settingsActionMetaData(packageName: String): String? {
            if (failing) throw IllegalStateException("package manager died")
            return metaData[packageName]
        }

        override fun activitiesFor(packageName: String, action: String): List<PluginEntryCandidate> {
            askedActions += action
            if (failing) throw IllegalStateException("package manager died")
            return activities[packageName to action].orEmpty()
        }

        override fun launcher(packageName: String): PluginEntryComponent? {
            if (failing) throw IllegalStateException("package manager died")
            return launchers[packageName]
        }
    }

    private fun component(packageName: String, name: String) = PluginEntryComponent(packageName, "$packageName.$name")

    private fun candidate(
        packageName: String,
        name: String,
        exported: Boolean = true,
        enabled: Boolean = true,
        permission: String? = plugin,
    ) = PluginEntryCandidate(component(packageName, name), exported, enabled, permission)

    @Test
    fun metaDataActionComesFirstEvenForAnOfficialPlugin() {
        val pkg = McpServerIds.DEFAULT_PACKAGE_NAME
        val queries = FakeQueries(
            metaData = mapOf(pkg to "  org.example.SETTINGS  "),
            activities = mapOf(
                (pkg to "org.example.SETTINGS") to listOf(candidate(pkg, "NewSettings")),
                (pkg to McpServerActions.OPEN_SETTINGS) to listOf(candidate(pkg, "ui.McpServerSettingsActivity")),
            ),
        )
        val result = PluginSettingsEntryResolver.resolve(pkg, queries)
        assertEquals(PluginSettingsEntry(component(pkg, "NewSettings"), "org.example.SETTINGS", PluginSettingsEntryOrigin.META_DATA), result.settings)
        assertEquals(listOf("org.example.SETTINGS"), queries.askedActions)
    }

    @Test
    fun officialContractIsTheFallbackOfMcpServerWithoutMetaData() {
        val pkg = McpServerIds.DEFAULT_PACKAGE_NAME
        val queries = FakeQueries(
            activities = mapOf((pkg to McpServerActions.OPEN_SETTINGS) to listOf(candidate(pkg, "ui.McpServerSettingsActivity"))),
        )
        val result = PluginSettingsEntryResolver.resolve(pkg, queries)
        assertEquals(PluginSettingsEntryOrigin.OFFICIAL, result.settings?.origin)
        assertEquals(McpServerActions.OPEN_SETTINGS, result.settings?.action)
        assertNull(result.launcher)
        assertTrue(result.showsSettingsRow)
        assertFalse("MCP Server has no launcher, so only the settings row is listed", result.showsLaunchRow)
        assertEquals(R.string.summary_plugin_settings_page_mcp_server, PluginSettingsEntryResolver.summaryOf(pkg))
    }

    @Test
    fun unresolvedMetaDataFallsBackToTheOfficialContract() {
        val pkg = ThreeShellTerminalOfficialPlugin.PACKAGE_NAME
        val queries = FakeQueries(
            metaData = mapOf(pkg to "org.example.MISSING"),
            activities = mapOf((pkg to TerminalActions.OPEN_SETTINGS) to listOf(candidate(pkg, "ui.settings.SettingsActivity"))),
            launchers = mapOf(pkg to component(pkg, "launcher.AdaptiveAutoIconAlias")),
        )
        val result = PluginSettingsEntryResolver.resolve(pkg, queries)
        assertEquals(listOf("org.example.MISSING", TerminalActions.OPEN_SETTINGS), queries.askedActions)
        assertEquals(PluginSettingsEntryOrigin.OFFICIAL, result.settings?.origin)
        assertTrue(result.showsSettingsRow)
        assertTrue("the terminal keeps its launch page row", result.showsLaunchRow)
        assertTrue(result.launchRowEnabled)
        assertEquals(R.string.summary_plugin_settings_page_terminal, PluginSettingsEntryResolver.summaryOf(pkg))
    }

    @Test
    fun officialContractMustBeProtectedByThePluginPermission() {
        val pkg = McpServerIds.DEFAULT_PACKAGE_NAME
        val queries = FakeQueries(
            activities = mapOf((pkg to McpServerActions.OPEN_SETTINGS) to listOf(candidate(pkg, "ui.McpServerSettingsActivity", permission = null))),
        )
        val result = PluginSettingsEntryResolver.resolve(pkg, queries)
        assertNull(result.settings)
        assertTrue(result.showsLaunchRow)
        assertFalse(result.launchRowEnabled)
    }

    @Test
    fun stoveWithoutMetaDataKeepsOnlyItsLauncher() {
        val pkg = ThreeStoveAgentIds.DEFAULT_PACKAGE_NAME
        val queries = FakeQueries(launchers = mapOf(pkg to component(pkg, "launcher.AdaptiveAutoIconAlias")))
        val result = PluginSettingsEntryResolver.resolve(pkg, queries)
        assertNull(result.settings)
        assertTrue(queries.askedActions.isEmpty())
        assertFalse(result.showsSettingsRow)
        assertTrue(result.showsLaunchRow)
        assertTrue(result.launchRowEnabled)
    }

    @Test
    fun stoveWithMetaDataListsBothRows() {
        val pkg = ThreeStoveAgentIds.DEFAULT_PACKAGE_NAME
        val action = "org.autojs.plugin.THREE_STOVE_AGENT_SETTINGS"
        val queries = FakeQueries(
            metaData = mapOf(pkg to action),
            activities = mapOf((pkg to action) to listOf(candidate(pkg, "ui.HostSettingsEntry"))),
            launchers = mapOf(pkg to component(pkg, "launcher.AdaptiveAutoIconAlias")),
        )
        val result = PluginSettingsEntryResolver.resolve(pkg, queries)
        assertEquals(PluginSettingsEntryOrigin.META_DATA, result.settings?.origin)
        assertTrue(result.showsSettingsRow)
        assertTrue(result.showsLaunchRow)
        assertEquals(R.string.summary_plugin_settings_page_three_stove_agent, PluginSettingsEntryResolver.summaryOf(pkg))
    }

    @Test
    fun thirdPartyMetaDataMayBeUnprotectedOrUseThePluginPermission() {
        val pkg = "org.example.plugin"
        for (permission in listOf(null, plugin)) {
            val queries = FakeQueries(
                metaData = mapOf(pkg to "org.example.plugin.SETTINGS"),
                activities = mapOf((pkg to "org.example.plugin.SETTINGS") to listOf(candidate(pkg, "Settings", permission = permission))),
            )
            assertEquals(PluginSettingsEntryOrigin.META_DATA, PluginSettingsEntryResolver.resolve(pkg, queries).settings?.origin)
        }
        val other = FakeQueries(
            metaData = mapOf(pkg to "org.example.plugin.SETTINGS"),
            activities = mapOf((pkg to "org.example.plugin.SETTINGS") to listOf(candidate(pkg, "Settings", permission = "org.example.permission.OTHER"))),
        )
        assertNull(PluginSettingsEntryResolver.resolve(pkg, other).settings)
        assertEquals(R.string.summary_plugin_settings_page_default, PluginSettingsEntryResolver.summaryOf(pkg))
    }

    @Test
    fun actionNeedsExactlyOneExportedEnabledActivityOfThePluginItself() {
        val pkg = "org.example.plugin"
        val action = "org.example.plugin.SETTINGS"
        val rejected = listOf(
            listOf(candidate(pkg, "Settings", exported = false)),
            listOf(candidate(pkg, "Settings", enabled = false)),
            listOf(candidate("org.example.other", "Settings")),
            listOf(candidate(pkg, "SettingsA"), candidate(pkg, "SettingsB")),
            emptyList(),
        )
        for (activities in rejected) {
            val queries = FakeQueries(metaData = mapOf(pkg to action), activities = mapOf((pkg to action) to activities))
            assertNull(activities.toString(), PluginSettingsEntryResolver.resolve(pkg, queries).settings)
        }
        val duplicated = FakeQueries(
            metaData = mapOf(pkg to action),
            activities = mapOf((pkg to action) to listOf(candidate(pkg, "Settings"), candidate(pkg, "Settings"))),
        )
        assertEquals(component(pkg, "Settings"), PluginSettingsEntryResolver.resolve(pkg, duplicated).settings?.component)
    }

    @Test
    fun blankMetaDataIsIgnored() {
        val pkg = "org.example.plugin"
        val queries = FakeQueries(metaData = mapOf(pkg to "   "), launchers = mapOf(pkg to component(pkg, "Main")))
        val result = PluginSettingsEntryResolver.resolve(pkg, queries)
        assertNull(result.settings)
        assertTrue(queries.askedActions.isEmpty())
        assertTrue(result.showsLaunchRow)
        assertTrue(result.launchRowEnabled)
    }

    @Test
    fun settingsActivityThatIsAlsoTheLauncherIsListedOnce() {
        val pkg = "org.example.plugin"
        val action = "org.example.plugin.SETTINGS"
        val queries = FakeQueries(
            metaData = mapOf(pkg to action),
            activities = mapOf((pkg to action) to listOf(candidate(pkg, "Main"))),
            launchers = mapOf(pkg to component(pkg, "Main")),
        )
        val result = PluginSettingsEntryResolver.resolve(pkg, queries)
        assertTrue(result.showsSettingsRow)
        assertFalse(result.showsLaunchRow)
    }

    @Test
    fun pluginWithoutAnyEntryKeepsTheDisabledLaunchRow() {
        val result = PluginSettingsEntryResolver.resolve("org.example.plugin", FakeQueries())
        assertFalse(result.showsSettingsRow)
        assertTrue(result.showsLaunchRow)
        assertFalse(result.launchRowEnabled)
    }

    @Test
    fun packageManagerFailuresLeaveTheDisabledLaunchRow() {
        val result = PluginSettingsEntryResolver.resolve(McpServerIds.DEFAULT_PACKAGE_NAME, FakeQueries(failing = true))
        assertNull(result.settings)
        assertNull(result.launcher)
        assertTrue(result.showsLaunchRow)
        assertFalse(result.launchRowEnabled)
    }

    @Test
    fun officialContractsCoverMcpServerAndTerminal() {
        assertEquals(
            setOf(McpServerIds.DEFAULT_PACKAGE_NAME, ThreeShellTerminalOfficialPlugin.PACKAGE_NAME),
            PluginSettingsEntryResolver.officialContracts.keys,
        )
        assertEquals("org.autojs.plugin.SETTINGS_ACTION", PluginSettingsEntryResolver.META_DATA_SETTINGS_ACTION)
    }
}
