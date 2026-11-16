package org.autojs.autojs.core.companion.unattended

import org.autojs.autojs.ui.settings.transfer.SettingsPluginChoice
import org.autojs.autojs.ui.settings.transfer.SettingsPluginChoice.State
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * docs/companion/ROADMAP.md appendix C Q38 B: the `plugins` extra of `apply` chooses the plugin settings on its own;
 * without it the import wizard's ticks stay (T34).
 *
 * zh-CN: ROADMAP 附录 C Q38 B: `apply` 的 `plugins` extra 单独选择插件设置; 省略时保持导入向导的默认勾选 (T34).
 */
class CompanionUnattendedSelectionTest {

    private val mcp = "io.github.supermonster003.autojs6.plugin.mcp.server"
    private val macaw = "io.github.supermonster003.autojs6.plugin.three.macaw.speech"
    private val stove = "io.github.supermonster003.autojs6.plugin.three.stove.agent"
    private val locked = "io.github.supermonster003.autojs6.plugin.three.probe.debugger"

    // Rows in label order: MCP Server (sealed, opened), 3-Macaw Speech (plain), 3-Probe (sealed, another device), 3-Stove (plain).
    private val choices = listOf(
        SettingsPluginChoice(mcp, "MCP Server", 20, sensitive = true),
        SettingsPluginChoice(macaw, "3-Macaw Speech", 5),
        SettingsPluginChoice(locked, "3-Probe Debugger", 2, sensitive = true, state = State.PASSWORD),
        SettingsPluginChoice(stove, "3-Stove Agent", 7),
    )

    @Test
    fun withoutARequestTheImportTicksStay() {
        assertEquals(listOf(macaw, stove), CompanionUnattendedSelection.plugins(null, choices, withPassword = false).selected)
        // A password file brings the sealed plugins it opened in as well.
        val withPassword = CompanionUnattendedSelection.plugins(null, choices, withPassword = true)
        assertEquals(listOf(mcp, macaw, stove), withPassword.selected)
        assertEquals(emptyList<String>(), withPassword.ignored)
    }

    @Test
    fun anEmptyRequestImportsNoPluginSettings() {
        val none = CompanionUnattendedSelection.plugins(emptyList(), choices, withPassword = true)
        assertEquals(emptyList<String>(), none.selected)
        assertEquals(emptyList<String>(), none.ignored)
    }

    @Test
    fun aRequestTakesItsPluginsThatCanBeTickedInRowOrder() {
        val other = "org.example.not.in.the.archive"
        val chosen = CompanionUnattendedSelection.plugins(listOf(stove, mcp, other, locked, stove), choices, withPassword = false)
        // A sealed plugin this device opens can be asked for; a locked one cannot, nor one the archive does not have.
        assertEquals(listOf(mcp, stove), chosen.selected)
        assertEquals(listOf(other, locked), chosen.ignored)
    }
}
