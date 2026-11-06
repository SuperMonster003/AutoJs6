package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerPage
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.ExplorerProjectPage
import org.autojs.autojs.model.explorer.ExplorerSamplePage
import org.autojs.autojs.model.explorer.PrivilegedAccessMode
import org.autojs.autojs.model.explorer.PrivilegedExplorerItem
import org.autojs.autojs.ui.explorer.ExplorerRecentRecordPolicy.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [ExplorerRecentRecordPolicy] (docs/explorer/ROADMAP.md P3.4, T7 / T8, appendix B Q3 (b)): only views whose host
 * records recent items record; directories only as plain directory pages that are not the working directory or the
 * page recorded last; files only as plain files; archive pages and entries and privileged items never.
 *
 * zh-CN: [ExplorerRecentRecordPolicy] (ROADMAP P3.4, T7 / T8, 附录 B Q3 (b)): 只有宿主开启记录的视图才记录; 目录只记普通目录页,
 * 且不是工作目录或上一次记录的页面; 文件只记普通文件; 压缩包页与条目, 特权项一律不记.
 */
class ExplorerRecentRecordPolicyTest {

    private val home = "/storage/emulated/0/Scripts"

    private class PrivilegedItem(path: String) : PrivilegedExplorerItem, ExplorerItem by TestExplorerItem(path) {
        override val accessMode: PrivilegedAccessMode = PrivilegedAccessMode.SHIZUKU
    }

    private fun archivePage(path: String) = ArchiveExplorerPage(
        entryId = "e", parentId = null, name = "a", parent = null, path = path, modifiedTime = 0L, size = 0L,
        canExtract = false, canDelete = false, canRename = false, canCreateChildren = false, canAddChildren = false,
    )

    // ExplorerDirPage reads android.os.Environment in its constructor, which plain JVM tests do not provide; the kind
    // depends on the class only, so these instances are allocated without running a constructor.
    // zh-CN: ExplorerDirPage 的构造函数读取 android.os.Environment, 纯 JVM 单测里没有; 种类只取决于类, 所以这些实例不经构造函数分配.
    private inline fun <reified T> allocated(): T {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        return unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, T::class.java) as T
    }

    @Test
    fun theKindsOfItems() {
        assertEquals(Kind.FILE, ExplorerRecentRecordPolicy.kindOf(TestExplorerItem("/storage/emulated/0/a.js")))
        assertEquals(Kind.DIRECTORY, ExplorerRecentRecordPolicy.kindOf(allocated<ExplorerDirPage>()))
        assertEquals(Kind.DIRECTORY, ExplorerRecentRecordPolicy.kindOf(allocated<ExplorerSamplePage>()))
        assertEquals(Kind.DIRECTORY, ExplorerRecentRecordPolicy.kindOf(allocated<ExplorerProjectPage>()))
        assertEquals(Kind.ARCHIVE, ExplorerRecentRecordPolicy.kindOf(archivePage("/storage/emulated/0/a.zip/!/dir")))
        assertEquals(Kind.PRIVILEGED, ExplorerRecentRecordPolicy.kindOf(PrivilegedItem("/storage/emulated/0/Android/data/x")))
        assertEquals(Kind.OTHER, ExplorerRecentRecordPolicy.kindOf(null))
    }

    @Test
    fun directoriesAreRecordedOnlyByRecordingHostsAsPlainPages() {
        val path = "/storage/emulated/0/Download/"
        assertEquals("/storage/emulated/0/Download", ExplorerRecentRecordPolicy.directoryToRecord(true, Kind.DIRECTORY, path, home, null))
        // File choosers and script pickers (Tasker, widgets) do not record (Q3 (b)).
        assertNull(ExplorerRecentRecordPolicy.directoryToRecord(false, Kind.DIRECTORY, path, home, null))
        // Archive pages, privileged items and other pages are not recorded (T8).
        assertNull(ExplorerRecentRecordPolicy.directoryToRecord(true, Kind.ARCHIVE, path, home, null))
        assertNull(ExplorerRecentRecordPolicy.directoryToRecord(true, Kind.PRIVILEGED, path, home, null))
        assertNull(ExplorerRecentRecordPolicy.directoryToRecord(true, Kind.OTHER, path, home, null))
        assertNull(ExplorerRecentRecordPolicy.directoryToRecord(true, Kind.FILE, path, home, null))
        // The working directory is fixed in the favorites.
        assertNull(ExplorerRecentRecordPolicy.directoryToRecord(true, Kind.DIRECTORY, "$home/", home, null))
        // An in-place refresh of the page recorded last writes nothing.
        assertNull(ExplorerRecentRecordPolicy.directoryToRecord(true, Kind.DIRECTORY, path, home, "/storage/emulated/0/Download"))
        assertNull(ExplorerRecentRecordPolicy.directoryToRecord(true, Kind.DIRECTORY, "Download", home, null))
    }

    @Test
    fun filesAreRecordedOnlyByRecordingHostsAsPlainFiles() {
        assertEquals("/storage/emulated/0/a.js", ExplorerRecentRecordPolicy.fileToRecord(true, Kind.FILE, "/storage/emulated/0/./a.js"))
        assertNull(ExplorerRecentRecordPolicy.fileToRecord(false, Kind.FILE, "/storage/emulated/0/a.js"))
        assertNull(ExplorerRecentRecordPolicy.fileToRecord(true, Kind.ARCHIVE, "/storage/emulated/0/a.zip/!/a.js"))
        assertNull(ExplorerRecentRecordPolicy.fileToRecord(true, Kind.PRIVILEGED, "/storage/emulated/0/Android/data/x/a.js"))
        assertNull(ExplorerRecentRecordPolicy.fileToRecord(true, Kind.DIRECTORY, "/storage/emulated/0/Download"))
        assertNull(ExplorerRecentRecordPolicy.fileToRecord(true, Kind.FILE, ""))
    }
}
