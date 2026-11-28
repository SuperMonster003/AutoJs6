package org.autojs.autojs.ui.explorer

import android.os.Environment
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.ExplorerKeys.PaneStartDirectory
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.ui.widget.MultiColumnGroup
import org.autojs.autojs.ui.widget.MultiColumnMode
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The settings before each real cold start of tools/explorer/device_cold_start_check.py (docs/multi-column/ROADMAP.md
 * P5.4 and P8.1, appendix A Q2): the script stops the app, runs this class, starts the app from the launcher and reads
 * the directory of each pane from the path rows. Skipped without the argument `coldStart.choice`.
 *
 *   - `coldStart.root` (default mc-cold-start): the fixture under the shared storage, made here when missing: work
 *     (the working directory), alpha with sub-a, bravo with sub-b;
 *   - `coldStart.panes` (default 3): "Split" with that many panes in both orientations;
 *   - `coldStart.choice working|last|custom`: "Start directory of panes 2 and up"; `coldStart.dirs` (custom only) the
 *     custom directories of panes 2 and up, names under the root separated by commas;
 *   - `coldStart.forgetLast true`: the last directories of the panes are removed first (the first case of a run).
 *
 * The script saves and restores the preferences of the app around the whole run; nothing is restored here.
 *
 * zh-CN: tools/explorer/device_cold_start_check.py 每次真实冷启动之前的设置 (docs/multi-column/ROADMAP.md P5.4 与 P8.1,
 * 附录 A Q2): 脚本停止应用, 运行本类, 从桌面启动应用, 再从各栏的路径行读出各栏的目录. 没有参数 `coldStart.choice` 时跳过.
 *
 *   - `coldStart.root` (默认 mc-cold-start): 共享存储下的样本目录, 缺失时在此创建: work (工作目录), 含 sub-a 的 alpha, 含 sub-b 的 bravo;
 *   - `coldStart.panes` (默认 3): 两个方向都设为 "分栏" 并分为该栏数;
 *   - `coldStart.choice working|last|custom`: "第 2 栏起的启动目录"; `coldStart.dirs` (仅 custom) 第 2 栏起各栏的自定义目录, 以逗号
 *     分隔的根目录下的名称;
 *   - `coldStart.forgetLast true`: 先清除各栏上次的目录 (一次运行的第一个场景).
 *
 * 脚本在整个运行前后保存与还原应用的偏好设置, 本类不做还原.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerColdStartSetupDeviceTest {

    private val arguments = InstrumentationRegistry.getArguments()

    @Test
    fun prepareTheNextColdStart() {
        val choice = arguments.getString("coldStart.choice")
        assumeTrue("Run by tools/explorer/device_cold_start_check.py (-e coldStart.choice working|last|custom)", choice != null)
        @Suppress("DEPRECATION")
        val root = File(Environment.getExternalStorageDirectory(), arguments.getString("coldStart.root") ?: "mc-cold-start")
        val panes = arguments.getString("coldStart.panes")?.toInt() ?: 3
        listOf("work/w.js", "alpha/a.js", "alpha/sub-a/a1.js", "bravo/b.js", "bravo/sub-b/b1.js").forEach { path ->
            val file = File(root, path)
            val directory = file.parentFile!!
            assertTrue("$directory exists (all files access)", directory.isDirectory || directory.mkdirs())
            file.writeText("// ${file.name}")
        }

        val store = ExplorerKeys.MULTI_COLUMN
        store.setMode(MultiColumnMode.SPLIT)
        store.write(MultiColumnGroup.PANES, false, panes)
        store.write(MultiColumnGroup.PANES, true, panes)
        WorkingDirectoryUtils.setAbsolutePath(File(root, "work").absolutePath)
        if (arguments.getString("coldStart.forgetLast").toBoolean()) MiscStateKeys.EXPLORER_VIEW_PANE_LAST_DIRECTORIES.remove()
        when (choice) {
            "working" -> ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.WORKING)
            "last" -> ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.LAST)
            "custom" -> {
                val dirs = arguments.getString("coldStart.dirs").orEmpty().split(',').filter { it.isNotBlank() }
                ExplorerKeys.setPaneStartDirectory(PaneStartDirectory.CUSTOM)
                ExplorerKeys.setPaneStartDirectories(dirs.map { File(root, it.trim()).absolutePath })
            }
            else -> throw IllegalArgumentException("coldStart.choice: $choice")
        }
        // A commit last, which waits for the writes applied before it: the process ends with the instrumentation.
        // zh-CN: 最后一次以 commit 写入, 它会等待之前 apply 的写入完成: 进程随插桩结束.
        MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true, commit = true)
        assertEquals(File(root, "work").absolutePath, WorkingDirectoryUtils.path)
        assertEquals(MultiColumnMode.SPLIT, store.mode())
    }
}
