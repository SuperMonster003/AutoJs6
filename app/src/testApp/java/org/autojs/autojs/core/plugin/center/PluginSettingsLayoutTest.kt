package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.accessibility.AdvancedProtectionNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The sections of the plugin settings page (plugin-center P15, T50 - T53), read from the two preference XMLs. */
class PluginSettingsLayoutTest {

    // The plugin settings pages moved to the app flavor (inrt-slim P6.15).
    private val xml = listOf("src/app/res/xml", "app/src/app/res/xml").map(::File).first { it.isDirectory }
    private val app = "http://schemas.android.com/apk/res-auto"

    private fun categories(name: String): List<Element> {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val root = factory.newDocumentBuilder().parse(File(xml, name)).documentElement
        return (0 until root.childNodes.length).map { root.childNodes.item(it) }.filterIsInstance<Element>()
    }

    private fun Element.attr(name: String): String? = getAttributeNS(app, name).takeIf { it.isNotEmpty() }

    private fun Element.rows(): List<Element> = (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>()

    private fun keys(name: String) = categories(name).map { it.attr("key") }

    @Test
    fun officialSectionsFollowT50WithUpdatesAndAboutLast() {
        assertEquals(
            listOf(
                PluginSettingsFragment.KEY_CATEGORY_LAUNCH, PluginSettingsFragment.KEY_CATEGORY_SHOW, "category_variant_priority",
                "category_bun_host_capabilities", PluginSettingsFragment.KEY_CATEGORY_SECURITY,
                PluginSettingsFragment.KEY_CATEGORY_UPDATES, PluginSettingsFragment.KEY_CATEGORY_ABOUT,
            ),
            keys("fragment_plugin_settings_preferences_official.xml"),
        )
    }

    @Test
    fun thirdPartySectionsFollowT50WithUpdatesAndAboutLast() {
        assertEquals(
            listOf(
                PluginSettingsFragment.KEY_CATEGORY_LAUNCH, PluginSettingsFragment.KEY_CATEGORY_SHOW, "category_auto_mount",
                PluginSettingsFragment.KEY_CATEGORY_SECURITY, PluginSettingsFragment.KEY_CATEGORY_UPDATES,
                PluginSettingsFragment.KEY_CATEGORY_ABOUT,
            ),
            keys("fragment_plugin_settings_preferences_third_party.xml"),
        )
    }

    @Test
    fun theShowSectionHasTheLauncherIconAndTheShowPluginSwitch() {
        for (name in listOf("fragment_plugin_settings_preferences_official.xml", "fragment_plugin_settings_preferences_third_party.xml")) {
            val show = categories(name).single { it.attr("key") == PluginSettingsFragment.KEY_CATEGORY_SHOW }
            val rows = show.rows()
            assertEquals(listOf("plugin_launcher_icon", "plugin_visibility"), rows.map { it.attr("key") })
            assertEquals("@string/text_show_plugin", rows[1].attr("title"))
            assertEquals("@string/summary_plugin_visibility_shown", rows[1].attr("summary"))
        }
    }

    @Test
    fun theSecuritySectionHoldsOnlyTheAdvancedProtectionRowWithoutStaticSummary() {
        // The summary is the current status, set by the fragment (maintainer 2026-11-18), never a fixed text in the XML.
        for (name in listOf("fragment_plugin_settings_preferences_official.xml", "fragment_plugin_settings_preferences_third_party.xml")) {
            val security = categories(name).single { it.attr("key") == PluginSettingsFragment.KEY_CATEGORY_SECURITY }
            assertEquals("@string/text_security", security.attr("title"))
            val row = security.rows().single()
            assertEquals(PluginSettingsFragment.KEY_ADVANCED_PROTECTION, row.attr("key"))
            assertEquals("@string/a11y_advanced_protection_title_android_17", row.attr("title"))
            assertNull(row.attr("summary"))
        }
    }

    @Test
    fun theUpdatesSectionEndsWithTheReleaseHistoryRowAfterTheIgnoredUpdates() {
        // P17.1 (R6): "Release history" right below "Manage ignored updates".
        for (name in listOf("fragment_plugin_settings_preferences_official.xml", "fragment_plugin_settings_preferences_third_party.xml")) {
            val updates = categories(name).single { it.attr("key") == PluginSettingsFragment.KEY_CATEGORY_UPDATES }
            val rows = updates.rows()
            assertEquals(
                listOf("plugin_auto_check_updates", "plugin_ignored_versions", PluginSettingsFragment.KEY_PLUGIN_RELEASE_HISTORY),
                rows.map { it.attr("key") },
            )
            assertEquals("@string/text_release_history", rows[2].attr("title"))
            assertEquals("@string/summary_plugin_release_history", rows[2].attr("summary"))
        }
    }

    @Test
    fun theAboutSectionHasTheInstructionThenTheAboutPluginRow() {
        // P17.2 (R10): "About plugin and developer" after "Plugin instruction", without a summary like the host's own row.
        for (name in listOf("fragment_plugin_settings_preferences_official.xml", "fragment_plugin_settings_preferences_third_party.xml")) {
            val about = categories(name).single { it.attr("key") == PluginSettingsFragment.KEY_CATEGORY_ABOUT }
            val rows = about.rows()
            assertEquals(listOf("plugin_instruction_view", PluginSettingsFragment.KEY_PLUGIN_ABOUT), rows.map { it.attr("key") })
            assertEquals("@string/text_about_plugin_and_developer", rows[1].attr("title"))
            assertNull(rows[1].attr("summary"))
        }
    }

    @Test
    fun advancedProtectionAppliesOnlyTo3AdaptA11yFromAndroid17() {
        val a11y = AdvancedProtectionNotice.PACKAGE_NAME
        assertEquals("io.github.supermonster003.autojs6.plugin.three.adapt.a11y", a11y)
        assertTrue(AdvancedProtectionNotice.appliesTo(a11y, 37))
        assertTrue(AdvancedProtectionNotice.appliesTo(a11y, 38))
        assertFalse(AdvancedProtectionNotice.appliesTo(a11y, 36))
        assertFalse(AdvancedProtectionNotice.appliesTo(a11y, 33))
        assertFalse(AdvancedProtectionNotice.appliesTo("io.github.supermonster003.autojs6.plugin.pinyin", 37))
        assertFalse(AdvancedProtectionNotice.appliesTo("", 37))
    }
}
