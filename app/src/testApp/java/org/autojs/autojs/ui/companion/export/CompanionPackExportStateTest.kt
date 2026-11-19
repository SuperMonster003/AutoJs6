package org.autojs.autojs.ui.companion.export

import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Failure
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Mode
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.SettingsPart
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Step
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Written
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The state of the export wizard of a companion pack (ROADMAP P2.4): every choice survives the text the page saves
 * (a recreated page keeps the step and the choices), every page can go back, the plugin selection starts with every
 * plugin and follows what is offered, and the estimate follows the choices.
 * zh-CN: 伴生包导出向导的状态 (ROADMAP P2.4): 每个选择都能经页面保存的文本往返 (页面重建后步骤与选择保持), 每页都可以返回, 插件勾选初始为全部插件并
 * 跟随当前提供的插件, 预计大小随选择变化.
 */
class CompanionPackExportStateTest {

    private val full = CompanionPackExportState(
        step = Step.FILES,
        plugins = linkedMapOf("b.plugin.x" to Mode.MANIFEST, "a.plugin.x" to Mode.EMBED),
        settings = SettingsWizardState(
            SettingsWizardState.Kind.EXPORT,
            SettingsWizardState.Step.SET_PASSWORD,
            selected = listOf("general", "credentials"),
            credentialsConfirmed = true,
            password = "token-1",
            refine = mapOf("scripts" to listOf("e1")),
            plugins = listOf("io.github.x.p"),
        ),
        settingsPart = SettingsPart("/cache/companion-export/settings.zip", 20480, 24, 2, sealed = true, passwordSlot = true),
        permissions = listOf("post_notifications", "all_files_access"),
        accessibility = true,
        files = listOf("projects/demo", "hello.js"),
        filesCount = 12,
        filesBytes = 3_400_000_000L,
        includeHost = true,
        name = "测试机标准环境",
        locationRequested = true,
        document = "content://com.android.externalstorage.documents/document/primary%3ADownload%2Fx.aj6pack",
        written = Written("x.aj6pack", 123456789, 3, 1, 24, 2, 4, true, 12, 34567, true),
        failure = Failure.NO_SPACE,
        failureDetail = "1.0 GiB|200.0 MiB",
        incompleteDeleted = false,
    )

    @Test
    fun everyChoiceSurvivesTheSavedText() {
        val text = full.toText()
        val back = CompanionPackExportState.fromText(text)
        assertEquals(full, back)
        assertEquals(listOf("b.plugin.x", "a.plugin.x"), back!!.plugins!!.keys.toList())
        assertEquals(listOf("a.plugin.x"), back.embedded)
        assertEquals(listOf("b.plugin.x"), back.manifestOnly)
        assertEquals(CompanionPackExportState(), CompanionPackExportState.fromText(CompanionPackExportState().toText()))
    }

    @Test
    fun theSavedTextNeverHoldsAPassword() {
        // Only the token of the settings password is kept (SettingsPasswords), never the password.
        assertTrue(full.toText().contains("token-1"))
        assertNull(SettingsWizardState.fromText("{}"))
    }

    @Test
    fun malformedOrForeignTextResumesNothing() {
        assertNull(CompanionPackExportState.fromText(null))
        assertNull(CompanionPackExportState.fromText("not json"))
        assertNull(CompanionPackExportState.fromText("""{"step":"nowhere","settings":{}}"""))
        assertNull(CompanionPackExportState.fromText("""{"step":"plugins"}"""))
        val odd = CompanionPackExportState.fromText(
            full.toText().replace("\"embed\"", "\"bogus\"").replace("\"NO_SPACE\"", "\"GONE\""),
        )!!
        assertEquals(mapOf("b.plugin.x" to Mode.MANIFEST), odd.plugins)
        assertNull(odd.failure)
        val long = CompanionPackExportState.fromText(full.copy(name = "n".repeat(300)).toText())!!
        assertEquals(CompanionPackExportState.MAX_NAME_LENGTH, long.name.length)
    }

    @Test
    fun everyPageCanGoBackAndThePagesAreNumbered() {
        assertEquals(6, Step.PAGES)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 0, 0, 0, 0), Step.entries.map { it.number })
        assertEquals(
            listOf(Step.SETTINGS, Step.PERMISSIONS, Step.FILES, Step.HOST, Step.NAME, Step.LOCATION, Step.WRITE, null, null, null),
            Step.entries.map { it.next },
        )
        assertEquals(
            listOf(null, Step.PLUGINS, Step.SETTINGS, Step.PERMISSIONS, Step.FILES, Step.HOST, Step.NAME, Step.NAME, null, Step.NAME),
            Step.entries.map { it.previous },
        )
        Step.entries.filter { it.number > 1 }.forEach { assertEquals(it, it.previous!!.next) }
    }

    @Test
    fun thePluginSelectionStartsWithEveryPluginAndFollowsWhatIsOffered() {
        val embeddable = setOf("a", "c")::contains
        assertEquals(linkedMapOf("a" to Mode.EMBED, "b" to Mode.MANIFEST, "c" to Mode.EMBED), CompanionPackExportState.initialPlugins(listOf("a", "b", "c"), embeddable))
        val normalized = CompanionPackExportState.normalizePlugins(linkedMapOf("c" to Mode.MANIFEST, "gone" to Mode.EMBED, "b" to Mode.EMBED), listOf("a", "b", "c"), embeddable)
        assertEquals(listOf("b", "c"), normalized.keys.toList())
        assertEquals(Mode.MANIFEST, normalized["b"])
        assertEquals(Mode.MANIFEST, normalized["c"])
    }

    @Test
    fun theEstimateFollowsTheChoices() {
        val empty = CompanionPackExportState.estimate(emptyList(), null, null, 0, 0, 0)
        val plugins = CompanionPackExportState.estimate(listOf(10_000_000, 2_000_000), null, null, 0, 0, 1)
        val withHost = CompanionPackExportState.estimate(listOf(10_000_000, 2_000_000), 40_000_000, null, 0, 0, 1)
        val all = CompanionPackExportState.estimate(listOf(10_000_000, 2_000_000), 40_000_000, 20480, 12, 34567, 1)
        assertTrue(empty in 1..4096)
        assertTrue(plugins - empty >= 12_000_000)
        assertEquals(40_000_000L + 268, withHost - plugins)
        assertTrue(all - withHost >= 20480 + 34567)
        assertTrue(all - withHost < 20480 + 34567 + 12 * 1024)
    }
}
