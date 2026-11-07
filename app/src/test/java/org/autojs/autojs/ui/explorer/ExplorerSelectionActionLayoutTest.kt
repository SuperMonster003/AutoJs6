package org.autojs.autojs.ui.explorer

import org.autojs.autojs.ui.explorer.ExplorerSelectionActionGroup.HOST
import org.autojs.autojs.ui.explorer.ExplorerSelectionActionGroup.PLUGIN
import org.autojs.autojs.ui.explorer.ExplorerSelectionActionLevel.PRIMARY
import org.autojs.autojs.ui.explorer.ExplorerSelectionActionLevel.SECONDARY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplorerSelectionActionLayoutTest {

    @Test
    fun secondaryActionsStayUnderMoreEvenWithFreeButtonSlots() {
        val layout = ExplorerSelectionActionLayout.of(
            listOf(
                action("copy", PRIMARY),
                action("copy-path", SECONDARY),
                action("delete", PRIMARY),
            ),
            maxButtons = 4,
        )

        assertEquals(listOf("copy", "delete"), layout.buttons.keys())
        assertEquals(listOf("copy-path"), layout.overflow.keys())
    }

    @Test
    fun primaryActionsBeyondTheButtonSlotsLeadTheMoreList() {
        val layout = ExplorerSelectionActionLayout.of(
            listOf(
                action("copy", PRIMARY),
                action("move", PRIMARY),
                action("plugin:a", PRIMARY, PLUGIN),
                action("delete", PRIMARY),
                action("rename", PRIMARY),
                action("copy-path", SECONDARY),
            ),
            maxButtons = 4,
        )

        assertEquals(listOf("copy", "move", "plugin:a", "delete"), layout.buttons.keys())
        assertEquals(listOf("rename", "copy-path"), layout.overflow.keys())
    }

    @Test
    fun moreListsHostActionsBeforePluginActionsKeepingTheirOrder() {
        val layout = ExplorerSelectionActionLayout.of(
            listOf(
                action("plugin:b", SECONDARY, PLUGIN),
                action("copy-path", SECONDARY),
                action("plugin:c", SECONDARY, PLUGIN),
                action("rename", SECONDARY),
            ),
            maxButtons = 4,
        )

        assertTrue(layout.buttons.isEmpty())
        assertEquals(listOf("copy-path", "rename", "plugin:b", "plugin:c"), layout.overflow.keys())
    }

    // Q44 (ROADMAP appendix B): plugin actions never take a button, so the toolbar keeps exit, copy to, move to,
    // delete and more whatever plugins match the selection; they follow the host actions in "More", flat.
    @Test
    fun pluginActionsGoUnderMoreAndTheToolbarKeepsItsFixedButtons() {
        val plugins = listOf("plugin:a", "plugin:b").map { key -> ExplorerSelectionAction.plugin(key, "Title of $key") {} }
        val layout = ExplorerSelectionActionLayout.of(
            listOf(action("copy", PRIMARY), action("move", PRIMARY)) + plugins + listOf(action("delete", PRIMARY), action("copy-path", SECONDARY)),
            maxButtons = 4,
        )

        assertEquals(listOf("copy", "move", "delete"), layout.buttons.keys())
        assertEquals(listOf("copy-path", "plugin:a", "plugin:b"), layout.overflow.keys())
        plugins.forEach { plugin ->
            assertEquals(SECONDARY, plugin.level)
            assertEquals(PLUGIN, plugin.group)
            assertEquals("Title of ${plugin.key}", plugin.label)
        }
    }

    // Q35: two plugins offering the same title are told apart by the plugin's menu name; unique titles stay as they are.
    @Test
    fun pluginActionsWithTheSameTitleShowThePluginName() {
        val labels = ExplorerSelectionAction.pluginLabels(
            listOf("Compress..." to "Archive Manager", "Compress..." to "3-Stack Archive", "Batch rename" to "Batch Rename"),
        )
        assertEquals(listOf("Compress... (Archive Manager)", "Compress... (3-Stack Archive)", "Batch rename"), labels)
        assertEquals(listOf("Compress..."), ExplorerSelectionAction.pluginLabels(listOf("Compress..." to "Archive Manager")))
        assertEquals(listOf("A", "A"), ExplorerSelectionAction.pluginLabels(listOf("A" to "", "A" to " ")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun primaryActionsNeedAnIcon() {
        ExplorerSelectionAction(key = "copy", label = "Copy to", iconRes = null, level = PRIMARY) {}
    }

    private fun action(
        key: String,
        level: ExplorerSelectionActionLevel,
        group: ExplorerSelectionActionGroup = HOST,
    ) = ExplorerSelectionAction(
        key = key,
        label = key,
        iconRes = if (level == PRIMARY) 1 else null,
        level = level,
        group = group,
    ) {}

    private fun List<ExplorerSelectionAction>.keys() = map { it.key }
}
