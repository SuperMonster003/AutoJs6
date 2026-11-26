package org.autojs.autojs.core.plugin.center

/**
 * Which AutoJs6 version a plugin version needs according to the index, and what Plugin Center does when this AutoJs6 is
 * older (maintainer 2026-11-18: plugins were published before the AutoJs6 version they need).
 *
 * The index states `requiresHostVersion` once per entry, and the value describes the releases the entry lists (the official
 * index lists the latest release only). It therefore says nothing about an installed version the entry does not list, nor
 * about a release the APK Builder compatibility matrix matched to this AutoJs6.
 *
 * - An update that needs a higher AutoJs6 version is not offered: [isSupported] filters the update targets of
 *   [PluginReleaseTargetPolicy], so the row, the "Updatable" badge, "Update all" and the prefetch of update packages all
 *   leave it out until AutoJs6 is new enough.
 * - An installed plugin is held to what it declares itself, or to the index only for the very version the index lists
 *   ([ofInstalled]); the requirement of a newer release does not switch off the installed one.
 * - A plugin that is not installed stays in the list, and installing it asks first ([asksBeforeInstall]); the plugin
 *   install wizard does not tick it.
 *
 * zh-CN: 索引所述的插件版本需要哪个 AutoJs6 版本, 以及当前 AutoJs6 较旧时插件中心如何处理 (维护者 2026-11-18: 插件先于其所需的 AutoJs6 版本发布).
 * 索引的 `requiresHostVersion` 每个条目只有一个, 描述的是条目列出的发行 (官方索引只列最新发行), 因此既不说明条目未列出的已安装版本,
 * 也不说明 APK Builder 兼容矩阵为当前 AutoJs6 选中的配套发行.
 * 需要更高 AutoJs6 版本的更新不提供: [isSupported] 过滤 [PluginReleaseTargetPolicy] 的更新目标, 列表行, "可更新" 徽标, "全部更新" 与更新包预下载在
 * AutoJs6 版本满足要求之前都不包含它. 已安装的插件按其自身声明判断, 索引只用于它所列出的那个版本 ([ofInstalled]), 更新发行的要求不会关闭已安装的版本.
 * 未安装的插件保留在列表中, 安装前先询问 ([asksBeforeInstall]); 插件安装向导不勾选它.
 *
 * Created by Claude (Fable 5.2) on Nov 18, 2026.
 */
object PluginHostRequirementPolicy {

    /**
     * The AutoJs6 versionCode that [release] of an entry needs, null when the index does not tell: no release, no positive
     * [entryRequiresHostVersion], or a release matched to this AutoJs6 by the compatibility matrix.
     * zh-CN: 条目的发行 [release] 所需的 AutoJs6 versionCode, 索引未说明时为 null: 没有发行, [entryRequiresHostVersion] 不是正数,
     * 或发行由兼容矩阵为当前 AutoJs6 选中.
     */
    fun ofRelease(entryRequiresHostVersion: Long?, release: PluginIndexRelease?): Long? = when {
        release == null || release.compatibilityMatrixMatched -> null
        else -> entryRequiresHostVersion?.takeIf { it > 0L }
    }

    /** Whether AutoJs6 [hostVersionCode] can use [release]. zh-CN: versionCode 为 [hostVersionCode] 的 AutoJs6 能否使用 [release]. */
    fun isSupported(hostVersionCode: Long, entryRequiresHostVersion: Long?, release: PluginIndexRelease): Boolean =
        PluginCapabilityResolver.isHostVersionCompatible(hostVersionCode, ofRelease(entryRequiresHostVersion, release))

    /**
     * The AutoJs6 versionCode an installed plugin needs: what the plugin declares ([declared]), otherwise what the index
     * says about the release of the installed versionCode, null when the index does not list that version.
     * zh-CN: 已安装插件所需的 AutoJs6 versionCode: 取插件自身的声明 ([declared]), 否则取索引对已安装 versionCode 对应发行的说明,
     * 索引未列出该版本时为 null.
     */
    fun ofInstalled(
        declared: Long?,
        entryRequiresHostVersion: Long?,
        releases: List<PluginIndexRelease>,
        installedVersionCode: Long?,
    ): Long? {
        declared?.takeIf { it > 0L }?.let { return it }
        if (installedVersionCode == null) return null
        return ofRelease(entryRequiresHostVersion, releases.firstOrNull { it.versionCode == installedVersionCode })
    }

    /**
     * Whether installing asks first: the plugin is not installed and its release needs a higher AutoJs6 version, so it
     * could not be enabled after the installation.
     * zh-CN: 安装前是否先询问: 插件未安装, 且其发行需要更高的 AutoJs6 版本, 安装后无法启用.
     */
    fun asksBeforeInstall(isInstalled: Boolean, hostVersionCode: Long, requiresHostVersion: Long?): Boolean =
        !isInstalled && !PluginCapabilityResolver.isHostVersionCompatible(hostVersionCode, requiresHostVersion)
}
