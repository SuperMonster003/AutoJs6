package org.autojs.autojs.core.plugin.center.selection

import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P25: the selection of a Plugin Center list starts with a long press, toggles with taps, ends with its last
 * plugin, keeps the plugins still listed when the list is rendered again (T122, T123) and tells every change once.
 * zh-CN: plugin-center P25: 插件中心列表的选择以长按开始, 点按切换, 取消最后一个插件时结束, 列表重新渲染时保留仍在列表中的插件 (T122, T123),
 * 每次变化通知一次.
 */
class PluginCenterSelectionTest {

    private fun item(name: String, installed: Boolean = true) =
        PluginCenterItem(title = name, packageName = "org.example.$name", versionName = "1.0", isInstalled = installed)

    private val alpha = item("alpha")
    private val bravo = item("bravo")
    private val charlie = item("charlie", installed = false)
    private val listed = listOf(alpha, bravo, charlie)

    private var changes = 0
    private val selection = PluginCenterSelection().also { it.onChanged = { changes++ } }

    @Test
    fun aLongPressStartsItAndTheLastTapEndsIt() {
        assertFalse(selection.isActive)
        selection.enter(bravo)
        assertTrue(selection.isActive)
        assertTrue(selection.isSelected(bravo.packageName))
        selection.enter(bravo)
        assertEquals("Entering with a selected plugin changes nothing", 1, changes)
        selection.toggle(alpha)
        assertEquals(listOf("bravo", "alpha"), selection.items.map { it.title })
        selection.toggle(bravo)
        selection.toggle(alpha)
        assertFalse(selection.isActive)
        assertEquals(4, changes)
    }

    @Test
    fun selectAllAddsTheOthersAndClearEndsIt() {
        selection.enter(bravo)
        assertFalse(selection.containsAll(listed))
        selection.selectAll(listed)
        assertTrue(selection.containsAll(listed))
        assertEquals(listOf("bravo", "alpha", "charlie"), selection.items.map { it.title })
        selection.selectAll(listed)
        assertEquals("Selecting all again changes nothing", 2, changes)
        assertFalse("An empty list is never all selected", selection.containsAll(emptyList()))
        selection.clear()
        selection.clear()
        assertFalse(selection.isActive)
        assertEquals(3, changes)
    }

    @Test
    fun renderingAgainKeepsTheListedPluginsWithTheirNewItems() {
        selection.selectAll(listed)
        val installed = charlie.copy(isInstalled = true)
        assertFalse("Nothing dropped, so no change is told", selection.retain(listOf(alpha, bravo, installed)))
        assertEquals(1, changes)
        assertSame(installed, selection.items.last())

        assertTrue(selection.retain(listOf(bravo)))
        assertEquals(listOf("bravo"), selection.items.map { it.title })
        assertEquals(2, changes)
        assertTrue(selection.retain(emptyList()))
        assertFalse(selection.isActive)
    }

    @Test
    fun aRecreatedPageRestoresTheListedPluginsInTheirOrder() {
        selection.toggle(charlie)
        selection.toggle(alpha)
        val saved = selection.packageNames
        assertEquals(listOf(charlie.packageName, alpha.packageName), saved)

        val recreated = PluginCenterSelection().also { it.onChanged = { changes++ } }
        changes = 0
        val installed = charlie.copy(isInstalled = true)
        assertTrue(recreated.restore(saved + "org.example.gone", listOf(alpha, bravo, installed)))
        assertEquals("Only the plugins still listed come back, in their order", listOf("charlie", "alpha"), recreated.items.map { it.title })
        assertSame(installed, recreated.items.first())
        assertEquals(1, changes)
        assertTrue(recreated.restore(saved, listOf(alpha, bravo, installed)))
        assertEquals("Restoring the same selection changes nothing", 1, changes)
        assertFalse("Nothing is listed any more", recreated.restore(saved, listOf(bravo)))
        assertFalse(recreated.isActive)
        assertEquals(2, changes)
    }
}
