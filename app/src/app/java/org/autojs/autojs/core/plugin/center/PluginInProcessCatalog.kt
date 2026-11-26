package org.autojs.autojs.core.plugin.center

import org.autojs.plugin.compose.api.ComposeUiIds
import org.autojs.plugin.editor.api.EditorPluginContract
import org.autojs.plugin.imagequant.api.ImageQuantPluginContract
import org.autojs.plugin.opencv.api.OpenCvPluginContract

/**
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 *
 * The plugins whose native code is loaded into the AutoJs6 process, so their package must match the ABI of the AutoJs6
 * process (docs/feedback-680/ROADMAP.md P31.2 / P31.4, Q178): the official plugins whose libraries AutoJs6 itself loads
 * (OpenCV, ImageQuant, Ace Editor and Compose UI through their own host loaders, ImGui through `Plugins.load`) and the
 * SDK plugins of the third-party index, which `plugins.load` loads into the AutoJs6 process as well. The other plugins
 * run in their own process, where the system picks any ABI the device supports. The index has no member for this, so
 * the list lives here.
 *
 * zh-CN: 原生代码加载进 AutoJs6 进程的插件, 其安装包必须与 AutoJs6 进程的 ABI 一致 (docs/feedback-680/ROADMAP.md P31.2 / P31.4, Q178):
 * 由 AutoJs6 自己加载原生库的官方插件 (OpenCV, ImageQuant, Ace Editor, Compose UI 经各自的宿主加载器, ImGui 经 `Plugins.load`),
 * 以及第三方索引的 SDK 插件 (`plugins.load` 同样把它们加载进 AutoJs6 进程). 其余插件在自己的进程中运行, 由系统在设备支持的 ABI 中挑选.
 * 索引里没有表示这一点的成员, 所以清单放在这里.
 */
object PluginInProcessCatalog {

    // The constant of ImguiModule is private; the package name is part of the plugin's contract.
    // zh-CN: ImguiModule 的常量是私有的; 包名属于插件的契约.
    private const val IMGUI_PACKAGE_NAME = "io.github.supermonster003.autojs6.plugin.imgui"

    val OFFICIAL_PACKAGE_NAMES: Set<String> = setOf(
        OpenCvPluginContract.DEFAULT_PACKAGE_NAME,
        ImageQuantPluginContract.DEFAULT_PACKAGE_NAME,
        EditorPluginContract.DEFAULT_PACKAGE_NAME,
        ComposeUiIds.PLUGIN_PACKAGE_NAME,
        IMGUI_PACKAGE_NAME,
    )

    fun isInProcess(packageName: String?, source: PluginIndexSource? = null): Boolean =
        packageName in OFFICIAL_PACKAGE_NAMES || source == PluginIndexSource.THIRD_PARTY
}
