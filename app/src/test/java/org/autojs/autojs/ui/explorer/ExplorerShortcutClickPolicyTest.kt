package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.ExplorerShortcutClickAction
import org.autojs.autojs.ui.explorer.ExplorerShortcutClickPolicy.Choice
import org.autojs.autojs.ui.explorer.ExplorerShortcutClickPolicy.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [ExplorerShortcutClickPolicy] (docs/explorer/ROADMAP.md P6.4, D17 / T21, appendix B Q24 (a)): the tap on a favorite or
 * a recent item for each setting, directories and files, the root and missing entries, the choices of the question and
 * what "Don't ask again" stores.
 *
 * zh-CN: [ExplorerShortcutClickPolicy] (ROADMAP P6.4, D17 / T21, 附录 B Q24 (a)): 各设置下点按收藏或最近访问条目的结果 (文件夹与
 * 文件, 根目录与不存在的条目), 询问框的选项, 以及 "不再询问" 写入的设置.
 */
class ExplorerShortcutClickPolicyTest {

    private val folder = "/storage/emulated/0/Scripts/lib"
    private val file = "/storage/emulated/0/Scripts/main.js"

    @Test
    fun theSettingDecidesForFoldersAndFiles() {
        assertEquals(Outcome.ASK, ExplorerShortcutClickPolicy.resolve(ExplorerShortcutClickAction.ASK, folder, directory = true, missing = false))
        assertEquals(Outcome.ASK, ExplorerShortcutClickPolicy.resolve(ExplorerShortcutClickAction.ASK, file, directory = false, missing = false))
        assertEquals(Outcome.ENTER_DIRECTORY, ExplorerShortcutClickPolicy.resolve(ExplorerShortcutClickAction.DEFAULT, folder, directory = true, missing = false))
        assertEquals(Outcome.OPEN_FILE, ExplorerShortcutClickPolicy.resolve(ExplorerShortcutClickAction.DEFAULT, file, directory = false, missing = false))
        assertEquals(Outcome.LOCATE, ExplorerShortcutClickPolicy.resolve(ExplorerShortcutClickAction.LOCATE, folder, directory = true, missing = false))
        assertEquals(Outcome.LOCATE, ExplorerShortcutClickPolicy.resolve(ExplorerShortcutClickAction.LOCATE, file, directory = false, missing = false))
    }

    @Test
    fun missingEntriesOnlyNoteItAndTheRootTakesTheDefault() {
        ExplorerShortcutClickAction.entries.forEach { action ->
            assertEquals(Outcome.MISSING, ExplorerShortcutClickPolicy.resolve(action, folder, directory = true, missing = true))
            assertEquals(Outcome.ENTER_DIRECTORY, ExplorerShortcutClickPolicy.resolve(action, "/", directory = true, missing = false))
        }
    }

    @Test
    fun theQuestionOffersTheDefaultAndTheLocationAndRemembersOnlyWhenAsked() {
        assertEquals(listOf(Choice.DEFAULT, Choice.LOCATE), ExplorerShortcutClickPolicy.choices)
        assertEquals(Outcome.ENTER_DIRECTORY, ExplorerShortcutClickPolicy.outcomeOf(Choice.DEFAULT, directory = true))
        assertEquals(Outcome.OPEN_FILE, ExplorerShortcutClickPolicy.outcomeOf(Choice.DEFAULT, directory = false))
        assertEquals(Outcome.LOCATE, ExplorerShortcutClickPolicy.outcomeOf(Choice.LOCATE, directory = false))
        assertNull(ExplorerShortcutClickPolicy.remembered(Choice.LOCATE, dontAskAgain = false))
        assertEquals(ExplorerShortcutClickAction.DEFAULT, ExplorerShortcutClickPolicy.remembered(Choice.DEFAULT, dontAskAgain = true))
        assertEquals(ExplorerShortcutClickAction.LOCATE, ExplorerShortcutClickPolicy.remembered(Choice.LOCATE, dontAskAgain = true))
    }

    @Test
    fun theParentIsTheDirectoryThatHoldsTheEntry() {
        assertEquals("/storage/emulated/0/Scripts", ExplorerShortcutClickPolicy.parentOf(file))
        assertEquals("/storage/emulated/0/Scripts", ExplorerShortcutClickPolicy.parentOf("$folder/"))
        assertEquals("/", ExplorerShortcutClickPolicy.parentOf("/sdcard"))
        assertNull(ExplorerShortcutClickPolicy.parentOf("/"))
        assertNull(ExplorerShortcutClickPolicy.parentOf(""))
    }
}
