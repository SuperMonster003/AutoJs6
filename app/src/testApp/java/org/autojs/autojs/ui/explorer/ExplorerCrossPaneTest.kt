package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.PrivilegedAccessMode
import org.autojs.autojs.ui.explorer.ExplorerCrossPane.Plan
import org.autojs.autojs.ui.explorer.ExplorerCrossPane.Restriction
import org.autojs.autojs.ui.explorer.ExplorerCrossPane.Route
import org.autojs.autojs.ui.explorer.ExplorerCrossPane.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Rules of "Copy to other pane" and "Move to other pane" (docs/multi-column/ROADMAP.md P6.1, P6.2, D4, T13, T50 - T54, T60).
 * zh-CN: "复制到另一栏" 与 "移动到另一栏" 的规则 (docs/multi-column/ROADMAP.md P6.1, P6.2, D4, T13, T50 - T54, T60).
 */
class ExplorerCrossPaneTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun restriction(
        navigating: Boolean = false,
        loadFailed: Boolean = false,
        inArchive: Boolean = false,
        inSampleFolder: Boolean = false,
        privileged: Boolean = false,
        writable: Boolean = true,
    ) = ExplorerCrossPane.restrictionOf(navigating, loadFailed, inArchive, inSampleFolder, privileged, writable)

    private fun target(index: Int, restriction: Restriction? = null, mode: PrivilegedAccessMode? = null) =
        Target(index, "/storage/emulated/0/pane$index", mode, restriction)

    @Test
    fun `a writable directory that finished loading takes files`() {
        assertNull(restriction())
    }

    @Test
    fun `each restricted state of the target pane has its own reason`() {
        assertEquals(Restriction.NAVIGATING, restriction(navigating = true))
        assertEquals(Restriction.LOAD_FAILED, restriction(loadFailed = true))
        assertEquals(Restriction.ARCHIVE, restriction(inArchive = true))
        assertEquals(Restriction.SAMPLE, restriction(inSampleFolder = true))
        assertEquals(Restriction.NOT_WRITABLE, restriction(writable = false))
    }

    @Test
    fun `the earlier reason wins when several hold`() {
        assertEquals(Restriction.NAVIGATING, restriction(navigating = true, loadFailed = true, inArchive = true, inSampleFolder = true, writable = false))
        assertEquals(Restriction.LOAD_FAILED, restriction(loadFailed = true, inArchive = true, inSampleFolder = true, writable = false))
        assertEquals(Restriction.ARCHIVE, restriction(inArchive = true, inSampleFolder = true, writable = false))
        // The sample folder is read-only by nature; it is named as such rather than as "not writable".
        // zh-CN: 示例目录本来就是只读的; 说明为示例目录, 而不是 "不可写入".
        assertEquals(Restriction.SAMPLE, restriction(inSampleFolder = true, writable = false))
    }

    @Test
    fun `a privileged pane is not restricted for being unwritable to normal access (T53)`() {
        assertNull(restriction(privileged = true, writable = false))
        // Opening, a failed load and archives still restrict it.
        // zh-CN: 正在打开, 加载失败与压缩包仍然使其受限.
        assertEquals(Restriction.NAVIGATING, restriction(navigating = true, privileged = true))
        assertEquals(Restriction.LOAD_FAILED, restriction(loadFailed = true, privileged = true))
        assertEquals(Restriction.ARCHIVE, restriction(inArchive = true, privileged = true))
    }

    @Test
    fun `every reason has a text`() {
        val texts = Restriction.entries.map { it.reasonRes }
        assertEquals(Restriction.entries.size, texts.toSet().size)
        assertTrue(texts.all { it != 0 })
    }

    @Test
    fun `a single pane offers no cross-pane action`() {
        assertEquals(Plan.None, ExplorerCrossPane.plan(emptyList()))
        assertFalse(ExplorerCrossPane.isEnabled(emptyList()))
    }

    @Test
    fun `two panes go straight to the other pane, or explain why they cannot (D4, T50)`() {
        val other = target(1)
        assertEquals(Plan.Direct(other), ExplorerCrossPane.plan(listOf(other)))
        assertTrue(ExplorerCrossPane.isEnabled(listOf(other)))

        val restricted = target(1, Restriction.ARCHIVE)
        assertEquals(Plan.Unavailable(Restriction.ARCHIVE), ExplorerCrossPane.plan(listOf(restricted)))
        assertFalse(ExplorerCrossPane.isEnabled(listOf(restricted)))
    }

    @Test
    fun `three or more panes let the user pick, restricted ones included with their reason (D4, T50)`() {
        val targets = listOf(target(0), target(2, Restriction.LOAD_FAILED))
        assertEquals(Plan.Choose(targets), ExplorerCrossPane.plan(targets))
        assertTrue(ExplorerCrossPane.isEnabled(targets))
        assertTrue(targets[0].isAvailable)
        assertFalse(targets[1].isAvailable)

        val allRestricted = listOf(target(0, Restriction.NAVIGATING), target(2, Restriction.SAMPLE), target(3, Restriction.NOT_WRITABLE))
        assertEquals(Plan.Choose(allRestricted), ExplorerCrossPane.plan(allRestricted))
        assertFalse(ExplorerCrossPane.isEnabled(allRestricted))
    }

    @Test
    fun `normal access on both sides keeps the normal route`() {
        assertEquals(Route.Normal, ExplorerCrossPane.route(null, null))
    }

    @Test
    fun `privileged access on either side takes the privileged route, the target mode performing (T53)`() {
        assertEquals(Route.Privileged(PrivilegedAccessMode.ROOT, PrivilegedAccessMode.ROOT), ExplorerCrossPane.route(PrivilegedAccessMode.ROOT, null))
        assertEquals(Route.Privileged(PrivilegedAccessMode.SHIZUKU, PrivilegedAccessMode.SHIZUKU), ExplorerCrossPane.route(null, PrivilegedAccessMode.SHIZUKU))
        assertEquals(Route.Privileged(PrivilegedAccessMode.ROOT, PrivilegedAccessMode.SHIZUKU), ExplorerCrossPane.route(PrivilegedAccessMode.ROOT, PrivilegedAccessMode.SHIZUKU))
        assertEquals(Route.Privileged(PrivilegedAccessMode.SHIZUKU, PrivilegedAccessMode.ROOT), ExplorerCrossPane.route(PrivilegedAccessMode.SHIZUKU, PrivilegedAccessMode.ROOT))
    }

    @Test
    fun `a folder cannot go into itself or below itself (T51)`() {
        assertTrue(ExplorerCrossPane.isSameOrInside("/sdcard/a", "/sdcard/a"))
        assertTrue(ExplorerCrossPane.isSameOrInside("/sdcard/a/", "/sdcard/a"))
        assertTrue(ExplorerCrossPane.isSameOrInside("/sdcard/a/b/c", "/sdcard/a"))
        assertTrue(ExplorerCrossPane.isSameOrInside("/sdcard/a/b", "/sdcard/a/"))
        assertTrue(ExplorerCrossPane.isSameOrInside("/sdcard", "/"))
        // A sibling that only shares the name prefix, and the parent, are fine.
        // zh-CN: 只是名称前缀相同的同级目录与上级目录不受影响.
        assertFalse(ExplorerCrossPane.isSameOrInside("/sdcard/ab", "/sdcard/a"))
        assertFalse(ExplorerCrossPane.isSameOrInside("/sdcard", "/sdcard/a"))
        assertFalse(ExplorerCrossPane.isSameOrInside("/sdcard/b", "/sdcard/a"))
    }

    @Test
    fun `the folder check resolves links and dots, and never matches plain files (T51)`() {
        val root = temp.newFolder("root")
        val folder = File(root, "a").apply { mkdirs() }
        val child = File(folder, "b").apply { mkdirs() }
        val plain = File(root, "a.txt").apply { writeText("x") }
        val sibling = File(root, "ab").apply { mkdirs() }

        assertTrue(ExplorerCrossPane.isSameOrInside(folder, folder))
        assertTrue(ExplorerCrossPane.isSameOrInside(child, folder))
        assertTrue(ExplorerCrossPane.isSameOrInside(File(child, ".."), folder))
        assertFalse(ExplorerCrossPane.isSameOrInside(sibling, folder))
        assertFalse(ExplorerCrossPane.isSameOrInside(root, folder))
        assertFalse(ExplorerCrossPane.isSameOrInside(root, plain))
    }

    @Test
    fun `modification times listed in milliseconds match the whole seconds of the privileged engine (T53)`() {
        assertTrue(ExplorerCrossPane.sameSecond(1_700_000_000_123L, 1_700_000_000_000L))
        assertTrue(ExplorerCrossPane.sameSecond(1_700_000_000_999L, 1_700_000_000_000L))
        assertTrue(ExplorerCrossPane.sameSecond(1_700_000_000_000L, 1_700_000_000_000L))
        assertFalse(ExplorerCrossPane.sameSecond(1_700_000_001_000L, 1_700_000_000_000L))
        assertFalse(ExplorerCrossPane.sameSecond(1_699_999_999_999L, 1_700_000_000_000L))
        assertTrue(ExplorerCrossPane.sameSecond(-1L, -1_000L))
    }

    @Test
    fun `every end of an extraction tells the panes that its destination changed (T54)`() {
        // A real archive needs the 3-Stack plugin: ExplorerArchiveExtractionPaneRefreshDeviceTest extracts one where it is
        // installed, and the ends it does not reach (failure, cancellation, a declined question) are checked in the source.
        // zh-CN: 真实的压缩包需要 3-Stack 插件: 已安装时由 ExplorerArchiveExtractionPaneRefreshDeviceTest 实际解压一次,
        // 它走不到的结束 (失败, 取消, 拒绝询问) 在这里核对源码.
        val source = File("src/app/java/org/autojs/autojs/ui/explorer/ExplorerArchiveCoordinator.kt").readText().replace("\r\n", "\n")
        fun body(name: String) = source.substringAfter("    private fun $name(").substringBefore("\n    }\n")
        val notify = "notifyDestinationChanged(uiState)"
        assertEquals(1, source.split(notify).size - 1)
        val finish = body("finishExtractionUi")
        assertTrue(finish, finish.contains("uiState.close()\n        $notify\n        stateChanged()"))
        // The directory as picked and as its canonical path (T60): the panes compare paths as strings.
        // zh-CN: 选中时的目录与其规范路径都告知 (T60): 各栏按字符串比较路径.
        val told = body("notifyDestinationChanged")
        assertTrue(told, told.contains("listOf(uiState.destinationDirectory.path, uiState.chosenDirectoryPath).distinct().forEach { path ->"))
        assertTrue(told, told.contains("Explorers.workspace().notifyChildrenChanged(ExplorerDirPage(ScriptFile(path), null))"))
        assertTrue(source.contains("ArchiveExtractionUiState(provider, selectedItems, destination, directory.path)"))
        // A completion, a failure and a cancellation all end through it, as does a declined question (password and so on).
        // zh-CN: 完成, 失败与取消都经它结束, 拒绝询问 (密码等) 时也一样.
        assertTrue(body("completeExtraction").contains("finishExtractionUi(uiState)"))
        val fail = body("failExtraction")
        assertTrue(fail, fail.indexOf("finishExtractionUi(uiState)") in 0 until fail.indexOf("EXTRACTION_ERROR_CANCELLED ->"))
        listOf("showExtractionPasswordDialog", "showExtractionConfirmation").forEach { name ->
            val declined = body(name).substringAfter(".onNegative {", "").substringBefore(".show()")
            assertTrue(name, "finishExtractionUi(uiState)" in declined)
        }
    }
}
