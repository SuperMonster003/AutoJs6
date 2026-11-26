package org.autojs.autojs.core.plugin.center

import android.app.Activity
import android.content.Context
import android.content.Intent
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.lang.ref.WeakReference

/**
 * Between the plugin settings page of AutoJs6 and a plugin's own settings page (plugin-center T58, T66): each side goes
 * back to a page of the other that is already open in the same task, closing the pages above it, instead of stacking a
 * new instance. Without one in the task the page opens as usual.
 *
 * zh-CN: AutoJs6 的插件通用设置页与插件自定义设置页之间的跳转 (plugin-center T58, T66): 同一任务中已打开对方的页面时回到那一页并关闭其上的页面,
 * 不再叠加新的实例; 任务中没有时照常打开.
 */
internal object PluginSettingsNavigation {

    /**
     * Brings an instance already in the current task back (and closes the pages above it) instead of starting another one.
     * zh-CN: 当前任务中已有实例时回到该实例 (并关闭其上的页面), 不再启动新的实例.
     */
    const val RETURN_FLAGS = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP

    /**
     * The intent of the plugin's own settings page, or null when the plugin has none.
     * zh-CN: 插件自定义设置页的 Intent, 插件没有自定义设置页时为 null.
     */
    fun ownSettingsIntent(context: Context, packageName: String): Intent? =
        PluginSettingsEntryResolver.resolve(packageName, AndroidPluginEntryQueries(context)).settings?.toIntent()?.addFlags(RETURN_FLAGS)

    /**
     * Opens the plugin's own settings page (the "Open plugin settings" row). Returns false, after a message,
     * when the plugin has none or it cannot be started.
     * zh-CN: 打开插件的自定义设置页 ("打开插件设置页" 一行). 插件没有自定义设置页或无法启动时提示并返回 false.
     */
    fun openOwnSettingsPage(context: Context, packageName: String): Boolean {
        val intent = ownSettingsIntent(context, packageName)
        if (intent == null) {
            ViewUtils.showToast(context, R.string.text_unavailable, true)
            return false
        }
        return intent.startSafely(context, true) { error ->
            ViewUtils.showToast(context, error.message ?: context.getString(R.string.text_unavailable), true)
        }
    }

    // The plugin settings pages that are created and not destroyed, oldest first (main thread only).
    // zh-CN: 已创建且未销毁的插件设置页, 按创建先后排列 (仅主线程访问).
    private val openPages = ArrayList<Pair<WeakReference<Activity>, String>>()

    fun onPageCreated(page: Activity, packageName: String) {
        openPages.removeAll { it.first.get().let { activity -> activity == null || activity === page } }
        openPages.add(WeakReference(page) to packageName)
    }

    fun onPageDestroyed(page: Activity) {
        openPages.removeAll { it.first.get().let { activity -> activity == null || activity === page } }
    }

    /**
     * Whether the latest plugin settings page still open in task [taskId] belongs to [packageName], so that a request for
     * it can return to that page.
     * zh-CN: 任务 [taskId] 中最近打开且仍未关闭的插件设置页是否属于 [packageName], 若是, 请求该页时可回到那一页.
     */
    fun latestPageInTaskIs(taskId: Int, packageName: String): Boolean = openPages
        .lastOrNull { (ref, _) -> ref.get()?.let { !it.isFinishing && it.taskId == taskId } == true }
        ?.second == packageName
}
