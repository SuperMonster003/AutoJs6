package org.autojs.autojs.ui.companion.apply

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.fragment.app.FragmentActivity
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.autojs.autojs.ui.wizard.permission.PermissionWizardStates
import org.autojs.autojs.util.DialogUtils.choiceWidgetThemeColor
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import java.io.File
import java.util.Date
import java.util.UUID

/**
 * Finding companion packs on the device for the setup wizards (docs/companion/ROADMAP.md P4.2, T12, D8): the agreed
 * folders ([locations]: the download folder, the working directory and the storage root once storage access is
 * there, and the app folder `Android/data/<package>/files/companion/`, readable without it), the dismissed packs
 * ([MiscStateKeys.COMPANION_PACK_DISMISSED]), and the dialog "Companion pack found" that lists them. Discovery only
 * prompts (D8, R1): opening a pack shows its overview first.
 *
 * zh-CN: 为设置向导在设备上查找伴生包 (ROADMAP P4.2, T12, D8): 约定目录 ([locations]: 有存储权限时为下载目录, 工作目录与存储根目录,
 * 另有无需权限即可读取的应用专属目录 `Android/data/<包名>/files/companion/`), 已关掉的伴生包 ([MiscStateKeys.COMPANION_PACK_DISMISSED]),
 * 以及列出它们的 "发现伴生包" 对话框. 发现只提示 (D8, R1): 打开伴生包时先显示概览.
 */
object CompanionPackDiscovery {

    /** Dismissed keys kept at most; the oldest go first. zh-CN: 至多保留的已关掉键数, 最早的先移除. */
    const val MAX_DISMISSED = 50

    /** The subfolder of the app folder that is scanned (its `inbox/` is the unattended entry's, T13, and is not scanned). */
    private const val APP_SUBFOLDER = "companion"

    enum class Folder(@StringRes val labelRes: Int) {
        DOWNLOAD(R.string.companion_pack_folder_download),
        WORKING_DIRECTORY(R.string.companion_pack_folder_working_directory),
        STORAGE_ROOT(R.string.companion_pack_folder_storage_root),
        APP(R.string.companion_pack_folder_app),
    }

    data class Location(val folder: Folder, val dir: File)

    /** Whether the shared storage can be read (all files access, or the storage permission before Android 11). */
    @JvmStatic
    fun isStorageReady(context: Context): Boolean = PermissionWizardStates.isGranted(context, PermissionWizardEntry.ALL_FILES_ACCESS)

    /**
     * The folders of T12 in this order; without storage access only the app folder, which needs none.
     * zh-CN: T12 的目录, 按此顺序; 没有存储权限时只有无需权限的应用专属目录.
     */
    @JvmStatic
    fun locations(context: Context, storageReady: Boolean = isStorageReady(context)): List<Location> = buildList {
        if (storageReady) {
            @Suppress("DEPRECATION")
            add(Location(Folder.DOWNLOAD, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)))
            runCatching { WorkingDirectoryUtils.path }.getOrNull()?.takeIf { it.isNotBlank() }?.let { add(Location(Folder.WORKING_DIRECTORY, File(it))) }
            @Suppress("DEPRECATION")
            add(Location(Folder.STORAGE_ROOT, Environment.getExternalStorageDirectory()))
        }
        context.getExternalFilesDir(null)?.let { add(Location(Folder.APP, File(it, APP_SUBFOLDER))) }
    }

    /**
     * The packs to prompt for: the newest of the agreed folders, without the dismissed ones. Reads the file system:
     * call it off the main thread.
     * zh-CN: 要提示的伴生包: 约定目录中最新的几个, 去掉已关掉的. 会读文件系统, 在主线程以外调用.
     */
    @JvmStatic
    fun scan(context: Context): List<CompanionPackScanner.Found> =
        CompanionPackScanner.scan(locations(context).map { it.dir }, dismissed().toSet())

    suspend fun scanInBackground(context: Context): List<CompanionPackScanner.Found> {
        val app = context.applicationContext
        return withContext(Dispatchers.IO) { runCatching { scan(app) }.getOrDefault(emptyList()) }
    }

    @JvmStatic
    fun dismissed(): List<String> = runCatching { MiscStateKeys.stringList(MiscStateKeys.COMPANION_PACK_DISMISSED) }.getOrDefault(emptyList())

    /**
     * Remembers [found] as dismissed, so they are not prompted again (T12); the list keeps the latest [MAX_DISMISSED].
     * zh-CN: 把 [found] 记为已关掉, 不再提示 (T12); 列表保留最新的 [MAX_DISMISSED] 个.
     */
    @JvmStatic
    fun dismiss(found: Collection<CompanionPackScanner.Found>) {
        if (found.isEmpty()) return
        MiscStateKeys.setLinkedSet(MiscStateKeys.COMPANION_PACK_DISMISSED, merge(dismissed(), found.map { it.key }))
    }

    /** [current] with [added] moved or appended at the end, the oldest dropped beyond [MAX_DISMISSED]. Pure. */
    @JvmStatic
    fun merge(current: List<String>, added: List<String>, max: Int = MAX_DISMISSED): List<String> {
        val result = LinkedHashSet(current)
        added.forEach { result.remove(it); result.add(it) }
        return result.toList().takeLast(max)
    }

    /** The folder label of [found]: the first location whose folder holds it. zh-CN: [found] 所在目录的名称. */
    @JvmStatic
    fun folderLabel(context: Context, found: CompanionPackScanner.Found): String {
        val folder = Folder.entries.firstOrNull { f -> locations(context, storageReady = true).any { it.folder == f && it.dir.path == found.folder } }
        return folder?.let { context.getString(it.labelRes) } ?: found.folder
    }

    /** "name", then "size · time · folder". zh-CN: 第一行文件名, 第二行 "大小 · 时间 · 目录". */
    @JvmStatic
    fun describe(context: Context, found: CompanionPackScanner.Found): String {
        val date = Date(found.lastModified)
        val time = "${DateFormat.getMediumDateFormat(context).format(date)} ${DateFormat.getTimeFormat(context).format(date)}"
        return "${found.name}\n${Formatter.formatFileSize(context, found.sizeBytes)} · $time · ${folderLabel(context, found)}"
    }

    /**
     * The dialog "Companion pack found" (T12): the packs as a single choice, the newest chosen; "View" opens the
     * overview of the chosen one, "Other file" the system page "open document", "Close" ends it. Every explicit answer
     * (also the back key) dismisses the listed packs; a dialog that ends with its page (rotation) does not, so it comes
     * back. [onFinished] runs once the dialog, or the page it opened, has ended.
     * zh-CN: "发现伴生包" 对话框 (T12): 以单选列出伴生包, 默认选中最新的; "查看" 打开所选伴生包的概览, "其他文件" 打开系统 "打开文档" 页面,
     * "关闭" 结束. 任何明确的回答 (包括返回键) 都把列出的伴生包记为已关掉; 随页面结束的对话框 (旋转屏幕) 不记录, 之后会再出现.
     * 对话框或它打开的页面结束后调用 [onFinished].
     */
    @JvmStatic
    fun showFound(activity: FragmentActivity, found: List<CompanionPackScanner.Found>, onFinished: () -> Unit) {
        if (found.isEmpty() || activity.isFinishing || activity.isDestroyed) {
            onFinished()
            return
        }
        var handedOver = false
        MaterialDialog.Builder(activity)
            .title(R.string.companion_pack_found_title)
            .content(R.string.companion_pack_found_content)
            .items(found.map { describe(activity, it) })
            .itemsCallbackSingleChoice(0) { _, _, _, _ -> true }
            .choiceWidgetThemeColor()
            .widgetThemeColor()
            .canceledOnTouchOutside(false)
            .neutralText(R.string.companion_pack_other_file)
            .neutralColorRes(R.color.dialog_button_default)
            .negativeText(R.string.dialog_button_close)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.text_view)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { dialog, _ ->
                dismiss(found)
                handedOver = true
                val chosen = found.getOrNull(dialog.selectedIndex) ?: found.first()
                open(activity, CompanionPackApplyActivity.intent(activity, File(chosen.path)), onFinished)
            }
            .onNeutral { _, _ ->
                dismiss(found)
                handedOver = true
                open(activity, CompanionPackApplyActivity.intent(activity), onFinished)
            }
            .onNegative { _, _ -> dismiss(found) }
            .cancelListener { dismiss(found) }
            .dismissListener { if (!handedOver) onFinished() }
            .show()
    }

    /**
     * Opens "Apply companion pack" with [intent] and calls [onFinished] once it has ended, so the next setup wizard
     * waits for it.
     * zh-CN: 以 [intent] 打开 "应用伴生包", 页面结束后调用 [onFinished], 使下一个设置向导等待它.
     */
    @JvmStatic
    fun open(activity: FragmentActivity, intent: Intent, onFinished: () -> Unit) {
        var launcher: ActivityResultLauncher<Intent>? = null
        launcher = activity.activityResultRegistry.register("companion_pack_apply_${UUID.randomUUID()}", ActivityResultContracts.StartActivityForResult()) {
            launcher?.unregister()
            onFinished()
        }
        try {
            launcher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            launcher.unregister()
            ViewUtils.showToast(activity, e.message ?: e.javaClass.simpleName, true)
            onFinished()
        }
    }
}
