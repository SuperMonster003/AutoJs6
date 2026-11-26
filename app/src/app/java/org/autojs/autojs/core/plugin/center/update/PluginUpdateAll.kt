package org.autojs.autojs.core.plugin.center.update

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCenterProcessLogger
import org.autojs.autojs.core.plugin.center.PluginIndexRepository
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.batch.PluginBatchInstaller
import org.autojs.autojs.core.plugin.center.batch.PluginBatchMode
import org.autojs.autojs.core.plugin.center.download.PluginPackageKey
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallSource
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallTarget
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.util.concurrent.atomic.AtomicBoolean

/**
 * "Update all" of Plugin Center (plugin-center P5.3, D8, D15, T12): the banner and the menu item open the same checklist
 * ([PluginUpdateAllDialog]); the ticked updates run through the batch core in its update mode, one progress dialog with
 * "stop" for the rest, success judged by versionCode, and a summary in the words of an update. One run at a time per
 * process.
 *
 * zh-CN: 插件中心的 "全部更新" (plugin-center P5.3, D8, D15, T12): 横幅与菜单项打开同一个清单 ([PluginUpdateAllDialog]); 勾选的更新以更新模式经批量核心运行,
 * 一个进度对话框, 可停止其余部分, 按 versionCode 判定成功, 汇总使用 "更新" 口径. 每个进程同一时间只运行一次.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object PluginUpdateAll {

    private val running = AtomicBoolean(false)

    val isRunning: Boolean get() = running.get()

    /**
     * Opens the checklist for [entries] (see [PluginUpdatableSet]) on [activity] and returns it (the caller dismisses it with
     * its page); the update starts from its positive button. Null while a run is going on or without entries. With
     * [preselected] (the batch "Update" of a selection, plugin-center P25) only those plugins are ticked.
     * zh-CN: 在 [activity] 上为 [entries] (见 [PluginUpdatableSet]) 打开清单并返回它 (调用方随页面关闭它); 从其肯定按钮开始更新. 正在运行或没有条目时为 null.
     * 给出 [preselected] 时 (多选的批量 "更新", plugin-center P25) 只勾选这些插件.
     */
    internal fun showChecklist(
        activity: AppCompatActivity,
        entries: List<PluginUpdatableSet.Entry>,
        preselected: Set<String>? = null,
    ): PluginUpdateAllDialog? = when {
        running.get() -> null.also { ViewUtils.showToast(activity, R.string.text_plugin_update_all_updating_plugins) }
        entries.isEmpty() -> null
        else -> PluginUpdateAllDialog.show(activity, entries, preselected) { chosen -> start(activity, chosen) }
    }

    private fun start(activity: AppCompatActivity, chosen: List<PluginUpdatableSet.Entry>) {
        if (chosen.isEmpty() || !running.compareAndSet(false, true)) return
        activity.lifecycleScope.launch(Dispatchers.Main) {
            try {
                val targets = targetsOf(activity, chosen)
                PluginCenterProcessLogger.i("Plugin update all: ${targets.size} plugin(s) ticked of the checklist.")
                PluginBatchInstaller.run(
                    activity, targets,
                    PluginBatchInstaller.Options(
                        mode = PluginBatchMode.UPDATE,
                        packagesInCache = Int.MAX_VALUE,
                        showSummary = true,
                        askUnknownAppsFirst = true,
                    ),
                )
            } finally {
                running.set(false)
            }
        }
    }

    /**
     * The batch targets of [entries]: update targets (installed lower versions are updated, success by versionCode) whose
     * expectation adds the signer certificates the cached index declares for the release (T11), as a single update does.
     * The checklist was the confirmation for updates that may not fit, so the batch does not ask again.
     *
     * zh-CN: [entries] 对应的批量目标: 更新目标 (更新已安装的较低版本, 按 versionCode 判定成功), 其预期加上缓存索引为该发布声明的签名证书 (T11), 与单个更新一致.
     * 清单即是对可能不适用的更新的确认, 批量运行不再询问.
     */
    internal suspend fun targetsOf(context: Context, entries: List<PluginUpdatableSet.Entry>): List<PluginInstallTarget> {
        val signers = signersOf(context, entries)
        return entries.map { entry ->
            PluginInstallTarget(
                packageName = entry.packageName,
                title = entry.title,
                source = PluginInstallSource.Download(entry.url, entry.sha256),
                sizeBytes = entry.sizeBytes,
                versionCode = entry.versionCode,
                declaredSignerSha256 = signers[entry.url].orEmpty(),
                updatesInstalled = true,
                isPossiblyIncompatible = false,
            )
        }
    }

    /** Signer certificates of the cached index by APK URL, read once (T11). zh-CN: 按 APK URL 取缓存索引中的签名证书, 只读取一次 (T11). */
    private suspend fun signersOf(context: Context, entries: List<PluginUpdatableSet.Entry>): Map<String, Set<String>> = withContext(Dispatchers.IO) {
        val wanted = entries.associate { it.url to PluginPackageKey.normalizeSha256(it.sha256) }
        val index = runCatching { PluginIndexRepository().getCachedIndex(context.applicationContext, PluginIndexSource.entries.toSet()) }.getOrNull()
            ?: return@withContext emptyMap()
        val found = HashMap<String, Set<String>>()
        for (entry in index) {
            for (release in entry.releases) {
                // The `apk*` members and every asset, so that a package of another ABI is found too (feedback-680 P31.1).
                // zh-CN: `apk*` 成员与全部资产, 使其他 ABI 的安装包也能找到 (feedback-680 P31.1).
                for (url in (listOfNotNull(release.apkUrl) + release.assets.map { it.url }).distinct()) {
                    if (url !in wanted) continue
                    val apk = release.packageAt(url) ?: continue
                    val sha256 = wanted[url]
                    if (sha256 != null && PluginPackageKey.normalizeSha256(apk.sha256).let { it != null && it != sha256 }) continue
                    found[url] = apk.signerSha256.filter { it.isNotBlank() }.toSet()
                }
            }
        }
        found
    }
}
