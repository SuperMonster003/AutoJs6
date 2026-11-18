package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Button
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/plugin-center/ROADMAP.md appendix A Q92 and T49: a cell narrower than 260dp is narrow (180dp cells of a phone with 2
 * fixed columns are, the 300dp cells and wider of P9.4 are not), the "Update" button shows only beside the whole new
 * version text, and the update entries of a row (button, version lines, badge, item of "More") say and do what the button
 * says and does in each download state; the install item of a narrow cell says what its download button stands for.
 * zh-CN: docs/plugin-center/ROADMAP.md 附录 A Q92 与 T49: 窄于 260dp 的单元格为窄单元格 (手机固定 2 列的 180dp 单元格是, P9.4 的 300dp
 * 及以上不是), "更新" 按钮只在完整的新版本文字之后放得下时显示, 行的各更新入口 (按钮, 版本两行, 提示文字, "更多" 菜单项) 在各下载状态下的文字与
 * 作用同按钮; 窄单元格的安装项文字表达其下载按钮的含义.
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
class PluginCenterRowCompactionTest {

    @Test
    fun cellsNarrowerThan260dpAreNarrow() {
        listOf(1f, 2f, 2.75f, 3f).forEach { density ->
            fun narrow(dp: Int) = PluginCenterRowCompaction.narrow((dp * density).toInt(), density)
            assertTrue("180dp at $density", narrow(180))
            assertTrue("259dp at $density", narrow(259))
            assertFalse("260dp at $density", narrow(260))
            listOf(300, 320, 360, 393, 457).forEach { assertFalse("${it}dp at $density is not narrow", narrow(it)) }
        }
        assertFalse("A width not known yet is not narrow", PluginCenterRowCompaction.narrow(0, 2.75f))
    }

    @Test
    fun theUpdateButtonShowsOnlyBesideTheWholeVersionText() {
        assertTrue(PluginCenterRowCompaction.updateButtonFits(available = 200, text = 150, gap = 4, button = 46))
        assertFalse("One unit short", PluginCenterRowCompaction.updateButtonFits(available = 199, text = 150, gap = 4, button = 46))
        assertFalse("A narrow line has no button", PluginCenterRowCompaction.updateButtonFits(available = 70, text = 150, gap = 4, button = 46))
        assertTrue("A width not known yet lets it show", PluginCenterRowCompaction.updateButtonFits(available = -1, text = 150, gap = 4, button = 46))
    }

    @Test
    fun theUpdateEntriesFollowTheButton() {
        val item = PluginCenterItem(
            title = "Fixture", packageName = "org.example.fixture", versionName = "1.0.0", versionCode = 10L, isInstalled = true,
            updatableVersionName = "2.0.0", updatableVersionCode = 20L, updatableApkUrl = "https://example.com/fixture-20.apk",
        )
        assertTrue(PluginCenterRowUpdateEntries.applies(item))
        assertFalse("No update", PluginCenterRowUpdateEntries.applies(item.copy(updatableVersionCode = null)))
        assertFalse("Not installed", PluginCenterRowUpdateEntries.applies(item.copy(isInstalled = false)))
        val labels = Button.entries.associateWith { PluginCenterRowUpdateEntries.labelOf(item, it) }
        assertEquals(
            mapOf(
                Button.DOWNLOAD to R.string.text_update,
                Button.CANCEL to R.string.dialog_button_cancel_download,
                Button.INSTALL to R.string.text_install,
                Button.INSTALLING to R.string.text_plugin_download_installing,
                Button.FAILURE to R.string.text_update,
            ),
            labels,
        )
        assertEquals("Only an installation in progress cannot be tapped", listOf(Button.INSTALLING), Button.entries.filterNot(PluginCenterRowUpdateEntries::enabled))
        assertEquals(
            "The item of More and the accessibility actions say Cancel download in full",
            labels + (Button.CANCEL to R.string.text_cancel_download),
            Button.entries.associateWith { PluginCenterRowUpdateEntries.actionLabelOf(item, it) },
        )
        assertEquals(
            "A downgrade says Reinstall",
            listOf(R.string.text_reinstall, R.string.text_reinstall),
            listOf(Button.DOWNLOAD, Button.INSTALL).map { PluginCenterRowUpdateEntries.labelOf(item.copy(requiresDowngradeReinstall = true), it) },
        )
    }

    @Test
    fun theInstallItemOfANarrowCellFollowsTheDownloadButton() {
        assertEquals(
            mapOf(
                Button.DOWNLOAD to R.string.text_install,
                Button.CANCEL to R.string.text_cancel_download,
                Button.INSTALL to R.string.text_install,
                Button.INSTALLING to R.string.text_plugin_download_installing,
                Button.FAILURE to R.string.text_plugin_download_failed_show_reason,
            ),
            Button.entries.associateWith(PluginCenterRowUpdateEntries::installLabelOf),
        )
    }
}
