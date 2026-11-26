package org.autojs.autojs

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CoroutineScope
import org.autojs.autojs.core.accessibility.NodeInfo
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.inrt.LogActivity
import java.io.File

/**
 * Host pages and the floating button as the code shared with packaged applications reaches them
 * (docs/inrt-slim/ROADMAP.md S2, P4.2). The shared source set holds only [Delegate], whose defaults ([PACKAGED_APP]) are
 * what a packaged application did before: those pages are not declared there, so opening them did nothing, and it has
 * no floating button. The app flavor registers the host pages at start-up ([register], called from
 * `FlavorRegistrations` before anything else), so no host page is referenced from the main source set.
 *
 * zh-CN: 打包应用与宿主共用的代码所用到的宿主页面与悬浮按钮 (docs/inrt-slim/ROADMAP.md S2, P4.2). 共用源集只有 [Delegate],
 * 其默认值 ([PACKAGED_APP]) 即打包应用原来的行为: 这些页面没有在打包应用中声明, 打开它们没有效果, 打包应用也没有悬浮按钮.
 * app 风味在启动时注册宿主页面 ([register], 由 `FlavorRegistrations` 最先调用), 因此 main 源集不引用任何宿主页面.
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
object HostUi {

    interface Delegate {

        /**
         * The page opened by the notifications of the foreground services: the host main page, or the log page of a
         * packaged application.
         * zh-CN: 前台服务通知所打开的页面: 宿主主页面, 或打包应用的日志页.
         */
        val homeActivity: Class<out Activity>
            get() = LogActivity::class.java

        /** The host log page (console.launch). zh-CN: 宿主日志页 (console.launch). */
        fun openLog(context: Context) = Unit

        /** The documentation page at [urlSuffix] of the documentation site. zh-CN: 文档站 [urlSuffix] 处的文档页. */
        fun openDocumentation(context: Context, urlSuffix: String) = Unit

        /** The memory diagnostics page. zh-CN: 内存诊断页. */
        fun openMemoryDiagnostics(context: Context) = Unit

        /** The release history of AutoJs6. zh-CN: AutoJs6 的发行历史. */
        fun openReleaseHistory(context: Context) = Unit

        /** The release history of a plugin from its changelog. zh-CN: 按更新日志显示的插件发行历史. */
        fun openPluginReleaseHistory(context: Context, title: String, version: String?, changelogText: String?, changelogUrl: String?) = Unit

        /** The release history of the plugin [packageName]. zh-CN: 插件 [packageName] 的发行历史. */
        fun openPluginPackageReleaseHistory(context: Context, packageName: String, title: String, source: PluginIndexSource?) = Unit

        /** The intent of the settings export and import page, or null. zh-CN: 设置导出与导入页面的 intent, 没有时为 null. */
        fun settingsTransferIntent(context: Context): Intent? = null

        /** Opens [path] in the editor; false when it cannot be opened. zh-CN: 在编辑器中打开 [path]; 无法打开时为 false. */
        fun editFile(context: Context, name: String?, path: String?, newTask: Boolean) = false

        /** As [editFile], at a zero-based line and column. zh-CN: 同 [editFile], 定位到从 0 开始的行与列. */
        fun editFileAt(context: Context, name: String?, path: String?, lineNumber: Int, columnNumber: Int, newTask: Boolean) = false

        /** The plugin install wizard. zh-CN: 插件安装向导. */
        fun showPluginInstallWizard(context: Context, scope: CoroutineScope, preselect: Set<String>) = Unit

        /**
         * The plugin center, limited to the plugins of [sourceScope] and searching [initialQuery] when they are given
         * (docs/inrt-slim/ROADMAP.md P6.15, D35).
         * zh-CN: 插件中心, 给出 [sourceScope] 与 [initialQuery] 时只列出该来源的插件并搜索 [initialQuery] (docs/inrt-slim/ROADMAP.md P6.15, D35).
         */
        fun openPluginCenter(context: Context, sourceScope: PluginIndexSource? = null, initialQuery: String? = null) = Unit

        /**
         * The plugin center with the plugin install wizard on top, [packageNames] selected.
         * zh-CN: 打开插件中心并在其上打开插件安装向导, 预选 [packageNames].
         */
        fun openPluginInstallWizard(context: Context, packageNames: Collection<String>) = Unit

        /**
         * The intent of [openPluginInstallWizard] for a notification, or null when there is no plugin center.
         * zh-CN: 供通知使用的 [openPluginInstallWizard] 的 intent, 没有插件中心时为 null.
         */
        fun pluginInstallWizardIntent(context: Context, packageNames: Collection<String>): Intent? = null

        /** The settings page of the installed plugin [packageName]. zh-CN: 已安装插件 [packageName] 的设置页. */
        fun openPluginSettings(context: Context, packageName: String, title: String, source: PluginIndexSource) = Unit

        /** The APK information dialog of [apkFile]. zh-CN: [apkFile] 的 APK 信息对话框. */
        fun showApkInfoDialog(context: Context, apkFile: File, builderApplier: (MaterialDialog.Builder.() -> Unit)?) = Unit

        /** Keeps the floating button in place when the screen configuration changes. zh-CN: 屏幕配置变化时保持悬浮按钮的位置. */
        fun saveFloatingButtonPosition(newConfig: Configuration) = Unit

        /** Hides the floating button before AutoJs6 exits, remembering whether it was shown. zh-CN: 退出前隐藏悬浮按钮, 并记住其是否显示. */
        fun hideFloatingButtonAndSaveState() = Unit

        /**
         * "Generate code" of the layout inspection, or null when it is not offered: a packaged application leaves the item
         * out of the inspection menus (docs/inrt-slim/ROADMAP.md D23).
         * zh-CN: 布局分析的 "生成代码", 不提供时为 null: 打包应用的布局分析菜单里没有这一项 (docs/inrt-slim/ROADMAP.md D23).
         */
        val layoutCodeGeneration: LayoutCodeGeneration?
            get() = null

    }

    /**
     * The code generation of the layout inspection, opened on the selected node (docs/inrt-slim/ROADMAP.md D23).
     * zh-CN: 布局分析的代码生成, 针对选中的节点打开 (docs/inrt-slim/ROADMAP.md D23).
     */
    fun interface LayoutCodeGeneration {

        /**
         * Shows the options for [target] of the capture [root]; [onPreview] shows the nodes a generated selector matches
         * in the inspector and calls its second argument when the user returns from the preview.
         * zh-CN: 为捕获 [root] 中的 [target] 显示选项; [onPreview] 在分析窗口中显示生成的选择器所匹配的节点,
         * 用户从预览返回时调用其第二个参数.
         */
        fun start(context: Context, root: NodeInfo, target: NodeInfo, onPreview: (List<NodeInfo>, () -> Unit) -> Unit): LayoutCodeGenerationSession

    }

    /** Dialogs of one [LayoutCodeGeneration.start]. zh-CN: 一次 [LayoutCodeGeneration.start] 的对话框. */
    fun interface LayoutCodeGenerationSession {

        /** Cancels the generation in flight and closes the dialogs, for good. zh-CN: 取消进行中的生成并关闭对话框, 之后不再显示. */
        fun dispose()

    }

    /** A packaged application: no host page, no floating button. zh-CN: 打包应用: 没有宿主页面与悬浮按钮. */
    @JvmField
    val PACKAGED_APP: Delegate = object : Delegate {}

    @Volatile
    private var current: Delegate = PACKAGED_APP

    /** The registered host pages, [PACKAGED_APP] in a packaged application. zh-CN: 已注册的宿主页面, 打包应用中为 [PACKAGED_APP]. */
    @JvmStatic
    val delegate: Delegate
        get() = current

    /** Called by the app flavor with the host pages. zh-CN: 由 app 风味以宿主页面调用. */
    @JvmStatic
    fun register(delegate: Delegate) {
        current = delegate
    }

}
