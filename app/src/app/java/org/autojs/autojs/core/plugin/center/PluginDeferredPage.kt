package org.autojs.autojs.core.plugin.center

import android.content.Context
import org.autojs.autojs6.R

/**
 * The "Deferred plugins" page (plugin-center P23.2, maintainer 2026-11-18): the deferred entries of the official index
 * ([PluginIndexList.DEFERRED]), plugins whose latest release needs a newer AutoJs6 than the published one. The page looks
 * like the "Official plugin library" page, but nothing on it installs: every row is built from its index entry alone,
 * with the main action greyed out, and an installed plugin is only mentioned on its row (its switch and the other
 * actions stay in Plugin Center), so the page never reads or writes the enabled state of a plugin.
 *
 * zh-CN: "暂缓的插件" 页面 (plugin-center P23.2, 维护者 2026-11-18): 官方索引的暂缓条目 ([PluginIndexList.DEFERRED]), 即最新发行需要比已发布的
 * AutoJs6 更新的版本的插件. 页面与 "官方插件库" 页面相似, 但页面上的任何操作都不会安装: 每一行只由其索引条目构建, 主操作置灰; 已安装的插件只在行上注明
 * (开关与其他操作仍在插件中心), 因此本页面从不读写插件的启用状态.
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
object PluginDeferredPage {

    /**
     * What a row of the page says beyond its index entry: the AutoJs6 versionCode the release needs, the version installed on
     * this device, if any.
     * zh-CN: 行在索引条目之外说明的内容: 发行所需的 AutoJs6 versionCode, 本机已安装的版本 (若有).
     */
    data class Row(
        val requiresHostVersion: Long?,
        val installedVersion: String? = null,
    )

    /**
     * The page: the `publishedHost` of the official index and the [Row] of each package.
     * zh-CN: 页面: 官方索引的 `publishedHost` 与每个包的 [Row].
     */
    data class State(
        val publishedHost: PluginIndexPublishedHost? = null,
        val rows: Map<String, Row> = emptyMap(),
    )

    /**
     * The rows of [entries]; [installedVersionOf] gives the version summary of an installed package, null when it is not
     * installed.
     * zh-CN: [entries] 的各行; [installedVersionOf] 给出已安装包的版本摘要, 未安装时为 null.
     */
    fun rowsOf(entries: List<PluginIndexEntry>, installedVersionOf: (String) -> String?): Map<String, Row> =
        entries.associate { entry ->
            val latest = entry.releases.maxByOrNull { it.versionCode }
            entry.packageName to Row(
                requiresHostVersion = PluginHostRequirementPolicy.ofRelease(entry.requiresHostVersion, latest),
                installedVersion = installedVersionOf(entry.packageName),
            )
        }

    /**
     * How many deferred plugins the menu item counts: the entries of the official index that are not hidden, null while the
     * cache does not know them (the item then shows no number and stays enabled).
     * zh-CN: 菜单项统计的暂缓插件数: 官方索引中未被隐藏的条目数; 缓存尚不知道时为 null (此时菜单项不显示数字, 保持可用).
     */
    fun countOf(cached: PluginIndexRepository.CachedDeferred?, isHidden: (String) -> Boolean): Int? =
        cached?.entries?.distinctBy { it.packageName }?.count { !isHidden(it.packageName) }

    /**
     * The menu item: "Deferred plugins (N)", disabled when there are none (like "Update all (N)" in the same menu, Q205);
     * without a known number the title has none and the item stays enabled.
     * zh-CN: 菜单项: "暂缓的插件 (N)", 没有时禁用 (与同一菜单中的 "全部更新 (N)" 一致, Q205); 数量未知时标题不带数字, 菜单项保持可用.
     */
    fun menuTitle(context: Context, count: Int?): String = when (count) {
        null -> context.getString(R.string.text_plugin_deferred_plugins)
        else -> context.getString(R.string.text_plugin_deferred_plugins_with_count, count)
    }

    fun isMenuEnabled(count: Int?): Boolean = count == null || count > 0

    /**
     * The line under the description of a row: the installed version, if any, and the AutoJs6 versionCode the release
     * needs; null when there is nothing to say.
     * zh-CN: 行描述下方的一行: 已安装的版本 (若有) 与发行所需的 AutoJs6 versionCode; 无可说明时为 null.
     */
    fun noteOf(context: Context, row: Row?): String? {
        row ?: return null
        val parts = listOfNotNull(
            row.installedVersion?.let { context.getString(R.string.text_plugin_deferred_installed_version, it) },
            row.requiresHostVersion?.let { context.getString(R.string.text_plugin_deferred_requires_host_version, it) },
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ${context.getString(R.string.symbol_pipe)} ")
    }

    /**
     * The notice above the list: why the plugins cannot be installed, with the published AutoJs6 when the index names it.
     * zh-CN: 列表上方的说明: 插件为何不能安装, 索引给出已发布的 AutoJs6 时一并显示.
     */
    fun noticeOf(context: Context, publishedHost: PluginIndexPublishedHost?): String = when {
        publishedHost == null -> context.getString(R.string.text_plugin_deferred_notice)
        else -> context.getString(
            R.string.text_plugin_deferred_notice_with_published_host,
            publishedHost.versionName ?: publishedHost.versionCode.toString(),
            publishedHost.versionCode,
        )
    }
}
