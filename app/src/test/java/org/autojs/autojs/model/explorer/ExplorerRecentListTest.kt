package org.autojs.autojs.model.explorer

import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.model.explorer.ExplorerRecentList.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExplorerRecentList] (docs/explorer/ROADMAP.md P2.3, T6): newest first, a repeated visit moves to the top, each kind
 * keeps its 10 newest entries, the switch turned off records nothing, missing paths are pruned for the caller to write
 * back, pinned entries outside the limits and drags within their group (P6.3, T20), undo by reset, and the JSON form.
 *
 * zh-CN: [ExplorerRecentList] (ROADMAP P2.3, T6): 最新的在前, 重复访问上浮, 每类保留最新的 10 条, 开关关闭时不记录, 失效路径剔除后由
 * 调用方写回, 置顶条目不计入上限与组内拖动 (P6.3, T20), 以 reset 撤销, 以及 JSON 形式.
 */
class ExplorerRecentListTest {

    @Test
    fun aRepeatedVisitMovesToTheTop() {
        val list = ExplorerRecentList()
        assertTrue(list.record("/a", true, enabled = true, at = 1L))
        assertTrue(list.record("/b/", true, enabled = true, at = 2L))
        assertTrue(list.record("/c/x.js", false, enabled = true, at = 3L))
        assertEquals(listOf("/c/x.js", "/b", "/a"), list.entries.map { it.path })
        assertTrue(list.record("/a/", true, enabled = true, at = 4L))
        assertEquals(listOf(Entry("/a", true, 4L), Entry("/c/x.js", false, 3L), Entry("/b", true, 2L)), list.entries)
        assertEquals(listOf("/a", "/b"), list.directories.map { it.path })
        assertEquals(listOf("/c/x.js"), list.files.map { it.path })
        // The same visit again changes nothing, so the caller does not write.
        assertFalse(list.record("/a", true, enabled = true, at = 4L))
        assertTrue(list.record("/a", true, enabled = true, at = 5L))
        assertEquals(Entry("/a", true, 5L), list.entries.first())
        // A path recorded as the other kind replaces its old entry.
        assertTrue(list.record("/b", false, enabled = true, at = 6L))
        assertEquals(listOf(Entry("/b", false, 6L), Entry("/a", true, 5L), Entry("/c/x.js", false, 3L)), list.entries)
        assertFalse(list.record("relative", true, enabled = true, at = 7L))
        assertEquals(3, list.size)
    }

    @Test
    fun eachKindKeepsItsTenNewestEntries() {
        val list = ExplorerRecentList()
        repeat(3) { list.record("/files/f$it.js", false, enabled = true, at = it.toLong()) }
        (0 until 12).forEach { list.record("/dirs/d$it", true, enabled = true, at = 100L + it) }
        assertEquals(10, ExplorerRecentList.LIMIT_PER_KIND)
        assertEquals((11 downTo 2).map { "/dirs/d$it" }, list.directories.map { it.path })
        // The oldest directories went; the files, older still, are another kind and stay.
        assertEquals((2 downTo 0).map { "/files/f$it.js" }, list.files.map { it.path })
        (3 until 14).forEach { list.record("/files/f$it.js", false, enabled = true, at = 200L + it) }
        assertEquals((13 downTo 4).map { "/files/f$it.js" }, list.files.map { it.path })
        assertEquals(10, list.directories.size)
        assertEquals(20, list.size)
        // Visiting an old directory again moves it up without evicting anything.
        assertTrue(list.record("/dirs/d2", true, enabled = true, at = 300L))
        assertEquals("/dirs/d2", list.directories.first().path)
        assertEquals(10, list.directories.size)
    }

    @Test
    fun nothingIsRecordedWhileTheSwitchIsOff() {
        val list = ExplorerRecentList()
        list.record("/a", true, enabled = true, at = 1L)
        val before = list.entries
        assertFalse(list.record("/b", true, enabled = false, at = 2L))
        assertFalse(list.record("/a", true, enabled = false, at = 3L))
        // The entries recorded before stay (T6).
        assertEquals(before, list.entries)
    }

    @Test
    fun pruningRemovesMissingPaths() {
        val list = ExplorerRecentList()
        listOf("/a", "/gone", "/b").forEachIndexed { i, path -> list.record(path, true, enabled = true, at = i.toLong()) }
        list.record("/gone.js", false, enabled = true, at = 9L)
        val existing = setOf("/a", "/b")
        val asked = ArrayList<String>()
        assertTrue(list.prune { asked.add(it.path); it.path in existing })
        assertEquals(listOf("/b", "/a"), list.entries.map { it.path })
        assertEquals(4, asked.size)
        assertFalse(list.prune { true })
        assertTrue(list.remove("/b/"))
        assertFalse(list.remove("/b"))
        assertTrue(list.clear())
        assertTrue(list.isEmpty)
        assertFalse(list.clear())
    }

    @Test
    fun pinnedEntriesStayInPlaceAndOutsideTheLimits() {
        // docs/explorer/ROADMAP.md P6.3 (D17 / T20): pinned recent items are never dropped by the limit of their kind.
        val list = ExplorerRecentList()
        (0 until ExplorerRecentList.LIMIT_PER_KIND).forEach { list.record("/d$it", true, enabled = true, at = it.toLong()) }
        assertEquals("/d9", list.entries.first().path)
        assertTrue(list.setPinned("/d0", true))
        assertFalse(list.setPinned("/d0", true))
        assertEquals("/d0", list.entries.first().path)
        // Two more visits: the pinned d0 stays, the oldest that is not pinned (d1) goes.
        assertTrue(list.record("/d10", true, enabled = true, at = 10L))
        assertTrue(list.record("/d11", true, enabled = true, at = 11L))
        assertEquals(listOf("/d0", "/d11", "/d10", "/d9"), list.entries.take(4).map { it.path })
        assertEquals(11, list.directories.size)
        assertFalse("/d1" in list.entries.map { it.path })
        assertTrue("/d2" in list.entries.map { it.path })
        // A pinned entry visited again keeps its place and takes the new time.
        assertTrue(list.record("/d0", true, enabled = true, at = 20L))
        assertFalse(list.record("/d0", true, enabled = true, at = 20L))
        assertEquals(Entry("/d0", true, 20L, pinned = true), list.entries.first())
        // The same visit at the top of the others writes nothing.
        assertFalse(list.record("/d11", true, enabled = true, at = 11L))
        // Unpinned again, d0 counts toward the limit: the oldest that is not pinned goes.
        assertTrue(list.setPinned("/d0", false))
        assertEquals(10, list.directories.size)
        assertEquals("/d0", list.entries.first().path)
        assertFalse("/d2" in list.entries.map { it.path })
    }

    @Test
    fun dragsStayInTheirGroupAndResetUndoesAChange() {
        val list = ExplorerRecentList()
        listOf("/a", "/b", "/c").forEachIndexed { index, path -> list.record(path, false, enabled = true, at = index.toLong()) }
        assertEquals(listOf("/c", "/b", "/a"), list.entries.map { it.path })
        assertTrue(list.setPinned("/a", true))
        assertEquals(listOf("/a", "/c", "/b"), list.entries.map { it.path })
        assertTrue(list.move(2, 0))
        assertEquals(listOf("/a", "/b", "/c"), list.entries.map { it.path })
        assertFalse(list.move(0, 2))
        // A new visit goes to the top of the entries that are not pinned.
        assertTrue(list.record("/n", false, enabled = true, at = 9L))
        assertEquals(listOf("/a", "/n", "/b", "/c"), list.entries.map { it.path })
        val before = list.entries
        assertTrue(list.remove("/b"))
        assertTrue(list.clear())
        list.reset(before)
        assertEquals(before, list.entries)
        // The JSON form marks the pinned entries only.
        assertEquals(
            "[{\"path\":\"/a\",\"directory\":false,\"at\":0,\"pinned\":true},{\"path\":\"/n\",\"directory\":false,\"at\":9}," +
                    "{\"path\":\"/b\",\"directory\":false,\"at\":1},{\"path\":\"/c\",\"directory\":false,\"at\":2}]",
            SettingsJson.stringify(list.toJson()),
        )
        assertEquals(list, ExplorerRecentList.fromJson(SettingsJson.parse(SettingsJson.stringify(list.toJson()))))
    }

    @Test
    fun theJsonFormRoundTrips() {
        val list = ExplorerRecentList()
        list.record("/storage/emulated/0/Scripts", true, enabled = true, at = 1_700_000_000_000L)
        list.record("/storage/emulated/0/Scripts/main.js", false, enabled = true, at = 1_700_000_000_500L)
        val text = SettingsJson.stringify(list.toJson())
        assertEquals(
            "[{\"path\":\"/storage/emulated/0/Scripts/main.js\",\"directory\":false,\"at\":1700000000500}," +
                    "{\"path\":\"/storage/emulated/0/Scripts\",\"directory\":true,\"at\":1700000000000}]",
            text,
        )
        assertEquals(list, ExplorerRecentList.fromJson(SettingsJson.parse(text)))
        assertEquals("[]", SettingsJson.stringify(ExplorerRecentList().toJson()))
    }

    @Test
    fun documentsThatMissFieldsAreTolerated() {
        val text = """
            [
              {"path": "/z/", "at": 30},
              {"path": "/y.js", "directory": false},
              "/x",
              {"directory": true},
              {"path": "relative"},
              {"path": "/z", "at": 1},
              {"path": "/w", "at": "now", "future": true},
              7
            ]
        """.trimIndent()
        // The order of the document stays (newest first as written), duplicates keep their first entry.
        assertEquals(
            listOf(Entry("/z", true, 30L), Entry("/y.js", false, 0L), Entry("/x", true, 0L), Entry("/w", true, 0L)),
            ExplorerRecentList.CODEC.decode(SettingsJson.parse(text)),
        )
        assertThrows(SettingsJson.SettingsJsonException::class.java) { ExplorerRecentList.CODEC.decode(SettingsJson.parse("\"/a\"")) }
        assertTrue(ExplorerRecentList.fromJson(null).isEmpty)
        // Each kind keeps its first 10 entries of the document.
        val many = (0 until 12).map { mapOf("path" to "/d/$it", "directory" to true) } + (0 until 3).map { mapOf("path" to "/f/$it", "directory" to false) }
        val decoded = ExplorerRecentList(ExplorerRecentList.CODEC.decode(many))
        assertEquals((0 until 10).map { "/d/$it" }, decoded.directories.map { it.path })
        assertEquals(3, decoded.files.size)
    }
}
