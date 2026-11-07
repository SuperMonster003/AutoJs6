package org.autojs.autojs.model.explorer

import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.model.explorer.ExplorerFavoriteList.AddResult
import org.autojs.autojs.model.explorer.ExplorerFavoriteList.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ExplorerFavoriteList] (docs/explorer/ROADMAP.md P2.2, T5): normalized paths without duplicates, the limit of 50 that
 * pushes out the entry added first (appendix B Q6 (b)), the working directory that is never stored, renaming back to the
 * file name, moving up, pinned entries and drags within their group (P6.3, T20), undo by reset, and the JSON form with
 * its tolerance for documents that miss fields.
 *
 * zh-CN: [ExplorerFavoriteList] (ROADMAP P2.2, T5): 规范化路径与去重, 50 条上限时挤掉最早加入的一条 (附录 B Q6 (b)), 工作目录不存入,
 * 重命名为空回退文件名, 上移, 置顶与组内拖动 (P6.3, T20), 以 reset 撤销, 以及 JSON 形式与对缺字段文档的容错.
 */
class ExplorerFavoriteListTest {

    @Test
    fun pathsAreNormalizedWithoutTheFileSystem() {
        assertEquals("/storage/emulated/0/Scripts", ExplorerFavoriteList.normalizePath("/storage/emulated/0/Scripts/"))
        assertEquals("/a/b/c", ExplorerFavoriteList.normalizePath("//a/./b//c///"))
        assertEquals("/a/c", ExplorerFavoriteList.normalizePath("/a/b/../c"))
        assertEquals("/", ExplorerFavoriteList.normalizePath("/"))
        assertEquals("/", ExplorerFavoriteList.normalizePath("/a/b/../../.."))
        assertEquals("/", ExplorerFavoriteList.normalizePath("/.."))
        // Names that only look like dot segments are names.
        assertEquals("/a/.../.hidden", ExplorerFavoriteList.normalizePath("/a/.../.hidden"))
        // Symbolic links are not resolved.
        assertEquals("/sdcard/Scripts", ExplorerFavoriteList.normalizePath("/sdcard/Scripts"))
        assertNull(ExplorerFavoriteList.normalizePath(null))
        assertNull(ExplorerFavoriteList.normalizePath(""))
        assertNull(ExplorerFavoriteList.normalizePath("Scripts/a"))
        assertNull(ExplorerFavoriteList.normalizePath("/a" + Char(0) + "b"))
        assertEquals("Scripts", ExplorerFavoriteList.fileNameOf("/storage/emulated/0/Scripts"))
        assertEquals("/", ExplorerFavoriteList.fileNameOf("/"))
    }

    @Test
    fun duplicatesAreFoundAfterNormalization() {
        val list = ExplorerFavoriteList()
        assertEquals(AddResult.ADDED, list.add("/storage/emulated/0/Scripts/demo/", true, null, at = 7L))
        assertEquals(listOf(Entry("/storage/emulated/0/Scripts/demo", "demo", true, 7L)), list.entries)
        listOf(
            "/storage/emulated/0/Scripts/demo",
            "/storage/emulated/0/Scripts/demo//",
            "/storage/emulated/0/Scripts/./demo",
            "/storage/emulated/0/Scripts/demo/sub/..",
            "//storage/emulated/0/Download/../Scripts/demo",
        ).forEach { path ->
            assertEquals(path, AddResult.ALREADY_ADDED, list.add(path, true, null))
            assertTrue(path, path in list)
        }
        assertEquals(1, list.size)
        assertEquals(AddResult.INVALID_PATH, list.add("Scripts/demo", true, null))
        assertEquals(AddResult.INVALID_PATH, list.add("", false, null))
        assertEquals(1, list.size)
        // Removing works with any spelling of the path.
        assertTrue(list.remove("/storage/emulated/0/Scripts/demo/"))
        assertFalse(list.remove("/storage/emulated/0/Scripts/demo"))
        assertEquals(0, list.size)
    }

    @Test
    fun theFiftyFirstFavoritePushesOutTheOneAddedFirst() {
        val list = ExplorerFavoriteList()
        // Added in a shuffled order of time: f7 is the one added first although it is not first in the list.
        repeat(ExplorerFavoriteList.LIMIT) { index ->
            val at = if (index == 7) 1L else 100L + index
            assertEquals(AddResult.ADDED, list.add("/data/f$index", false, null, at = at))
        }
        assertEquals(50, ExplorerFavoriteList.LIMIT)
        assertTrue(list.isFull)
        // A path in the list is reported as such even when the list is full, and nothing is pushed out.
        assertEquals(AddResult.ALREADY_ADDED, list.add("/data/f0/", false, null))
        assertEquals(50, list.size)
        assertTrue("/data/f7" in list)
        // Q6 (b): the new entry goes to the end, the one with the smallest addedAt goes.
        assertEquals(AddResult.REPLACED_OLDEST, list.add("/data/f50", false, null, at = 500L))
        assertEquals(50, list.size)
        assertFalse("/data/f7" in list)
        assertEquals("/data/f50", list.entries.last().path)
        assertEquals("/data/f0", list.entries.first().path)
        // Equal addedAt: the first of them in the list goes.
        val tied = ExplorerFavoriteList((0 until ExplorerFavoriteList.LIMIT).map { ExplorerFavoriteList.Entry("/t/$it", "", true, 0L) })
        assertEquals(AddResult.REPLACED_OLDEST, tied.add("/t/new", true, null, at = 1L))
        assertEquals("/t/1", tied.entries.first().path)
        assertEquals("/t/new", tied.entries.last().path)
        // Below the limit adding is plain again.
        assertTrue(list.remove("/data/f3"))
        assertEquals(AddResult.ADDED, list.add("/data/f51", false, null, at = 501L))
        assertEquals("/data/f51", list.entries.last().path)
    }

    @Test
    fun theWorkingDirectoryIsNotStored() {
        val home = "/storage/emulated/0/Scripts"
        val list = ExplorerFavoriteList()
        assertEquals(AddResult.WORKING_DIRECTORY, list.add("$home/", true, home))
        assertEquals(AddResult.WORKING_DIRECTORY, list.add(home, true, "$home/sub/.."))
        assertEquals(0, list.size)
        // Added while it was not the working directory: kept (the favorites page lists every entry since P6.3).
        assertEquals(AddResult.ADDED, list.add(home, true, "/storage/emulated/0/Old"))
        assertEquals(AddResult.ADDED, list.add("$home/a.js", false, home))
        assertEquals(listOf(home, "$home/a.js"), list.entries.map { it.path })
        assertEquals(2, list.size)
    }

    @Test
    fun renamingToBlankRestoresTheFileName() {
        val list = ExplorerFavoriteList()
        assertEquals(AddResult.ADDED, list.add("/x/a.js", false, null, name = "  "))
        assertEquals("a.js", list.find("/x/a.js")?.name)
        assertEquals(AddResult.ADDED, list.add("/x/lib", true, null, name = "  Library  "))
        assertEquals("Library", list.find("/x/lib/")?.name)
        assertTrue(list.rename("/x/a.js", "  Main script "))
        assertEquals("Main script", list.find("/x/a.js")?.name)
        assertFalse(list.rename("/x/a.js", "Main script"))
        assertTrue(list.rename("/x/a.js", "   "))
        assertEquals("a.js", list.find("/x/a.js")?.name)
        assertFalse(list.rename("/x/a.js", null))
        assertTrue(list.rename("/x/lib", null))
        assertEquals("lib", list.find("/x/lib")?.name)
        assertFalse(list.rename("/x/missing", "Name"))
        // Renaming keeps the place, the kind and the time.
        assertEquals(listOf("/x/a.js", "/x/lib"), list.entries.map { it.path })
        assertEquals(listOf(false, true), list.entries.map { it.directory })
    }

    @Test
    fun movingUp() {
        val list = ExplorerFavoriteList()
        listOf("/a", "/b", "/c").forEach { list.add(it, true, null) }
        assertTrue(list.moveUp("/c/"))
        assertEquals(listOf("/a", "/c", "/b"), list.entries.map { it.path })
        assertTrue(list.moveUp("/c"))
        assertEquals(listOf("/c", "/a", "/b"), list.entries.map { it.path })
        assertFalse(list.moveUp("/c"))
        assertFalse(list.moveUp("/missing"))
        assertFalse(list.moveUp("relative"))
        assertEquals(listOf("/c", "/a", "/b"), list.entries.map { it.path })
    }

    @Test
    fun pinnedEntriesComeFirstAndDragsStayInTheirGroup() {
        // docs/explorer/ROADMAP.md P6.3 (D17 / T20): swiping toward the end pins to the top, dragging reorders.
        val list = ExplorerFavoriteList()
        listOf("/a", "/b", "/c", "/d").forEachIndexed { index, path -> list.add(path, true, null, at = index.toLong()) }
        assertTrue(list.setPinned("/c/", true))
        assertFalse(list.setPinned("/c", true))
        assertFalse(list.setPinned("/missing", true))
        assertEquals(listOf("/c", "/a", "/b", "/d"), list.entries.map { it.path })
        assertTrue(list.setPinned("/d", true))
        assertEquals(listOf("/d", "/c", "/a", "/b"), list.entries.map { it.path })
        assertEquals(listOf(true, true, false, false), list.entries.map { it.pinned })
        // A drag past the edge of the group stops at the edge.
        assertTrue(list.move(3, 0))
        assertEquals(listOf("/d", "/c", "/b", "/a"), list.entries.map { it.path })
        assertTrue(list.move(0, 3))
        assertEquals(listOf("/c", "/d", "/b", "/a"), list.entries.map { it.path })
        assertFalse(list.move(1, 1))
        assertFalse(list.move(9, 0))
        // Moving up stays in the group as well.
        assertFalse(list.moveUp("/b"))
        assertTrue(list.moveUp("/a"))
        assertEquals(listOf("/c", "/d", "/a", "/b"), list.entries.map { it.path })
        // Unpinning puts the entry at the top of the others.
        assertTrue(list.setPinned("/c", false))
        assertEquals(listOf("/d", "/c", "/a", "/b"), list.entries.map { it.path })
        assertEquals(listOf(true, false, false, false), list.entries.map { it.pinned })
    }

    @Test
    fun aFullListKeepsItsPinnedEntriesAndResetUndoesAChange() {
        val list = ExplorerFavoriteList()
        (0 until ExplorerFavoriteList.LIMIT).forEach { list.add("/f$it", false, null, at = it.toLong()) }
        assertTrue(list.setPinned("/f0", true))
        // The oldest entry that is not pinned goes (f1), the pinned f0 stays.
        assertEquals(AddResult.REPLACED_OLDEST, list.add("/new", true, null, at = 100L))
        assertTrue("/f0" in list)
        assertFalse("/f1" in list)
        // Undo: the copy taken before a change comes back as it was.
        val before = list.entries
        assertTrue(list.remove("/f5"))
        assertTrue(list.setPinned("/f7", true))
        list.reset(before)
        assertEquals(before, list.entries)
        assertTrue(list.clear())
        assertFalse(list.clear())
        list.reset(before)
        assertEquals(before, list.entries)
    }

    @Test
    fun pinnedEntriesTravelInTheJsonForm() {
        val list = ExplorerFavoriteList()
        list.add("/a", true, null, at = 1L)
        list.add("/b.js", false, null, at = 2L)
        list.setPinned("/b.js", true)
        val text = SettingsJson.stringify(list.toJson())
        assertEquals(
            "[{\"path\":\"/b.js\",\"name\":\"b.js\",\"directory\":false,\"addedAt\":2,\"pinned\":true}," +
                    "{\"path\":\"/a\",\"name\":\"a\",\"directory\":true,\"addedAt\":1}]",
            text,
        )
        assertEquals(list, ExplorerFavoriteList.fromJson(SettingsJson.parse(text)))
        // A document with pinned entries out of place (written by hand) reads with them first, in their order.
        val handWritten = "[{\"path\":\"/x\"},{\"path\":\"/y\",\"pinned\":true},{\"path\":\"/z\",\"pinned\":\"yes\"},{\"path\":\"/w\",\"pinned\":true}]"
        assertEquals(
            listOf("/y" to true, "/w" to true, "/x" to false, "/z" to false),
            ExplorerFavoriteList.fromJson(SettingsJson.parse(handWritten)).entries.map { it.path to it.pinned },
        )
    }

    @Test
    fun theJsonFormRoundTrips() {
        val list = ExplorerFavoriteList()
        list.add("/storage/emulated/0/Scripts/demo", true, null, at = 1_700_000_000_000L)
        list.add("/storage/emulated/0/Download/a <b> & c.js", false, null, name = "A \"quoted\" name", at = 2L)
        val text = SettingsJson.stringify(list.toJson())
        assertEquals(
            "[{\"path\":\"/storage/emulated/0/Scripts/demo\",\"name\":\"demo\",\"directory\":true,\"addedAt\":1700000000000}," +
                    "{\"path\":\"/storage/emulated/0/Download/a <b> & c.js\",\"name\":\"A \\\"quoted\\\" name\",\"directory\":false,\"addedAt\":2}]",
            text,
        )
        val decoded = ExplorerFavoriteList.fromJson(SettingsJson.parse(text))
        assertEquals(list, decoded)
        assertEquals(list.entries, ExplorerFavoriteList.CODEC.decode(ExplorerFavoriteList.CODEC.encode(list.entries)))
        assertEquals("[]", SettingsJson.stringify(ExplorerFavoriteList().toJson()))
    }

    @Test
    fun documentsThatMissFieldsAreTolerated() {
        val text = """
            [
              {"path": "/a/b/"},
              {"path": "/c", "name": "  ", "future": {"x": 1}},
              {"name": "no path"},
              {"path": "relative"},
              {"path": 42},
              "/d/",
              42,
              null,
              {"path": "/a/b", "name": "duplicate"},
              {"path": "/e", "directory": false, "addedAt": "yesterday"},
              {"path": "/f", "directory": "no", "addedAt": 9.0}
            ]
        """.trimIndent()
        assertEquals(
            listOf(
                Entry("/a/b", "b", true, 0L),
                Entry("/c", "c", true, 0L),
                Entry("/d", "d", true, 0L),
                Entry("/e", "e", false, 0L),
                Entry("/f", "f", true, 9L),
            ),
            ExplorerFavoriteList.CODEC.decode(SettingsJson.parse(text)),
        )
        // A value that is no array is refused by the codec (an import counts it as an invalid value) and read as empty.
        assertThrows(SettingsJson.SettingsJsonException::class.java) { ExplorerFavoriteList.CODEC.decode(SettingsJson.parse("{\"path\": \"/a\"}")) }
        assertThrows(SettingsJson.SettingsJsonException::class.java) { ExplorerFavoriteList.CODEC.decode(null) }
        assertEquals(0, ExplorerFavoriteList.fromJson(mapOf("path" to "/a")).size)
        // Documents over the limit keep their first 50 entries.
        val many = (0 until 60).map { mapOf("path" to "/m/$it") }
        val decoded = ExplorerFavoriteList.CODEC.decode(many)
        assertEquals(50, decoded.size)
        assertEquals("/m/49", decoded.last().path)
    }
}
