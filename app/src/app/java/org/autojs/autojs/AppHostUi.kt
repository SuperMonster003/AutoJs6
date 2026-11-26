package org.autojs.autojs

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CoroutineScope
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginSettingsActivity
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardDialog
import org.autojs.autojs.ui.doc.DocumentationActivity
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.ui.floating.CircularMenuManager
import org.autojs.autojs.ui.floating.codegen.LayoutCodeGenerator
import org.autojs.autojs.ui.log.LogActivity
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.main.scripts.ApkInfoDialogManager
import org.autojs.autojs.ui.settings.DisplayReleaseHistoryActivity
import org.autojs.autojs.ui.settings.memory.MemoryDiagnosticsActivity
import org.autojs.autojs.ui.settings.transfer.SettingsTransferActivity
import org.autojs.autojs.util.DocsUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import java.io.File

/**
 * The host pages and the floating button behind [HostUi] (docs/inrt-slim/ROADMAP.md S2, P4.2), registered by
 * [FlavorRegistrations.install]. Each entry does what its caller did before P4.2; "generate code" of the layout inspection
 * is only offered here (D23).
 * zh-CN: [HostUi] 背后的宿主页面与悬浮按钮 (docs/inrt-slim/ROADMAP.md S2, P4.2), 由 [FlavorRegistrations.install] 注册.
 * 每个入口的行为与 P4.2 之前其调用方的做法相同; 布局分析的 "生成代码" 只在这里提供 (D23).
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
object AppHostUi : HostUi.Delegate {

    override val homeActivity: Class<out Activity>
        get() = MainActivity::class.java

    override fun openLog(context: Context) = LogActivity.launch(context)

    override fun openDocumentation(context: Context, urlSuffix: String) {
        Intent(context, DocumentationActivity::class.java)
            .putExtra(DocumentationActivity.EXTRA_URL, DocsUtils.getUrl(urlSuffix))
            .startSafely(context)
    }

    override fun openMemoryDiagnostics(context: Context) {
        val intent = Intent(context, MemoryDiagnosticsActivity::class.java)
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    override fun openReleaseHistory(context: Context) = DisplayReleaseHistoryActivity.launch(context)

    override fun openPluginReleaseHistory(context: Context, title: String, version: String?, changelogText: String?, changelogUrl: String?) =
        DisplayReleaseHistoryActivity.launchPlugin(context, title, version, changelogText, changelogUrl)

    override fun openPluginPackageReleaseHistory(context: Context, packageName: String, title: String, source: PluginIndexSource?) =
        DisplayReleaseHistoryActivity.launchPluginPackage(context, packageName, title, source)

    override fun settingsTransferIntent(context: Context): Intent = Intent(context, SettingsTransferActivity::class.java)

    override fun editFile(context: Context, name: String?, path: String?, newTask: Boolean) =
        EditActivity.editFile(context, name, path, newTask)

    override fun editFileAt(context: Context, name: String?, path: String?, lineNumber: Int, columnNumber: Int, newTask: Boolean) =
        EditActivity.editFileAt(context, name, path, lineNumber, columnNumber, newTask)

    override fun showPluginInstallWizard(context: Context, scope: CoroutineScope, preselect: Set<String>) =
        PluginInstallWizardDialog.show(context, scope, preselect = preselect)

    override fun openPluginCenter(context: Context, sourceScope: PluginIndexSource?, initialQuery: String?) =
        PluginCenterActivity.launch(context, sourceScope, initialQuery)

    override fun openPluginInstallWizard(context: Context, packageNames: Collection<String>) =
        PluginCenterActivity.launchInstallWizard(context, packageNames)

    override fun pluginInstallWizardIntent(context: Context, packageNames: Collection<String>): Intent =
        PluginCenterActivity.installWizardIntent(context, packageNames)

    override fun openPluginSettings(context: Context, packageName: String, title: String, source: PluginIndexSource) =
        PluginSettingsActivity.launch(context, packageName, title, source)

    override fun showApkInfoDialog(context: Context, apkFile: File, builderApplier: (MaterialDialog.Builder.() -> Unit)?) {
        ApkInfoDialogManager.showApkInfoDialog(context, apkFile, builderApplier)
    }

    override fun saveFloatingButtonPosition(newConfig: Configuration) {
        CircularMenuManager.getCircularMenu()?.savePosition(newConfig)
    }

    override fun hideFloatingButtonAndSaveState() = CircularMenuManager.hideCircularMenuAndSaveState()

    override val layoutCodeGeneration: HostUi.LayoutCodeGeneration
        get() = LayoutCodeGenerator

}
