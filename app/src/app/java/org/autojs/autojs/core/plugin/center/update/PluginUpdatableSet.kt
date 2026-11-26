package org.autojs.autojs.core.plugin.center.update

import org.autojs.autojs.core.plugin.center.PluginAbiUtils
import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginInProcessCatalog
import org.autojs.autojs.core.plugin.center.PluginNativeAlignmentPolicy
import org.autojs.autojs.util.AndroidUtils

/**
 * The plugins that "Update all" offers (plugin-center T15, D8, D15): a pure function of the Plugin Center list items and
 * the per-plugin "Check for updates" switch, shared by the banner and the menu item (their count and size), the checklist
 * dialog and the prefetch of update packages (P6).
 *
 * - An entry is an installed plugin whose list item carries an update with a package URL ([PluginCenterItem.isUpdatable]).
 * - Left out: a matched version that needs the installed one uninstalled first ([PluginCenterItem.requiresDowngradeReinstall],
 *   it goes through its own reinstall, plugin-center P3.5), and a plugin whose "Check for updates" switch is off. The list
 *   items already leave out updates of such plugins (and everything when the global switch is off); the switch is read
 *   again here so a caller with other items (P6) gets the same set.
 * - A plugin whose update may not fit the device ([Incompatibility]: no ABI of the device, or native libraries aligned below
 *   its page size) is listed but not ticked by default.
 * - A plugin that is switched off is listed and ticked by default and marked as such ([Entry.isDisabled], D15); the update
 *   leaves it off.
 * - Hidden plugins are the caller's to leave out, as the list does.
 *
 * zh-CN: "全部更新" 提供的插件 (plugin-center T15, D8, D15): 插件中心列表条目与每个插件的 "检查更新" 开关的纯函数, 供横幅与菜单项 (数量与大小),
 * 清单对话框以及更新包预下载 (P6) 共用. 条目为已安装且列表条目带有更新 (含安装包 URL) 的插件. 排除: 需要先卸载已安装版本的配套版本
 * ([PluginCenterItem.requiresDowngradeReinstall], 走自己的重新安装流程, plugin-center P3.5), 以及 "检查更新" 开关关闭的插件. 列表条目本身已不含这类插件的更新
 * (全局开关关闭时什么都不含), 这里再读一次开关, 使传入其他条目的调用方 (P6) 得到同样的集合. 更新可能不适用本机的插件 ([Incompatibility]: 不含本机的 ABI,
 * 或原生库的对齐小于本机页大小) 列出但默认不勾选. 已关闭的插件列出并默认勾选, 并标出 ([Entry.isDisabled], D15); 更新后保持关闭. 隐藏的插件由调用方排除,
 * 与列表一致.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object PluginUpdatableSet {

    /** Why an update may not fit the device. zh-CN: 更新可能不适用本机的原因. */
    enum class Incompatibility {
        /** The update supports none of the device ABIs. zh-CN: 更新不支持本机的任何 ABI. */
        ABI,

        /** The native libraries of the update are aligned below the page size of the device (16 KB). zh-CN: 更新的原生库对齐小于本机页大小 (16 KB). */
        NATIVE_PAGE_SIZE,
    }

    /**
     * One plugin with an update. [incompatibilities] is empty when the update fits the device.
     * zh-CN: 一个有更新的插件. 更新适用本机时 [incompatibilities] 为空.
     */
    data class Entry(val item: PluginCenterItem, val incompatibilities: Set<Incompatibility>) {
        val packageName: String get() = item.packageName
        val title: String get() = item.title
        val url: String get() = item.updatableApkUrl.orEmpty()
        val sha256: String? get() = item.updatableApkSha256
        val versionCode: Long get() = item.updatableVersionCode ?: 0L

        /** Null when the index does not tell. zh-CN: 索引未给出时为 null. */
        val sizeBytes: Long? get() = item.updatableApkSizeBytes?.takeIf { it > 0 }

        /** Switched off: listed and ticked, marked, and still off after the update (D15). zh-CN: 已关闭: 列出并勾选, 标出, 更新后仍为关闭 (D15). */
        val isDisabled: Boolean get() = !item.isEnabled

        val isIncompatible: Boolean get() = incompatibilities.isNotEmpty()

        /** Ticked when the checklist opens. zh-CN: 清单打开时是否勾选. */
        val isSelectedByDefault: Boolean get() = !isIncompatible
    }

    /**
     * The count and the size of some entries; sizes the index does not give count in [unknownSizes], not in [bytes].
     * zh-CN: 一组条目的数量与大小; 索引未给出大小的条目计入 [unknownSizes], 不计入 [bytes].
     */
    data class Summary(val count: Int, val bytes: Long, val unknownSizes: Int) {
        val isEmpty: Boolean get() = count == 0

        companion object {
            val EMPTY = Summary(0, 0L, 0)

            fun of(entries: Collection<Entry>): Summary =
                Summary(entries.size, entries.sumOf { it.sizeBytes ?: 0L }, entries.count { it.sizeBytes == null })
        }
    }

    /**
     * The entries of [items] in title order (case-insensitive, then package name), one per package. [isUpdateCheckEnabled]
     * is the "Check for updates" switch of a package; [deviceAbis] and [pageSize] describe the device (see
     * `AndroidUtils.deviceFilteredAbiList` and `NativePageSize.current`), [processAbis] the AutoJs6 process
     * ([AndroidUtils.processAbiList]).
     *
     * zh-CN: [items] 中的条目, 按标题 (不区分大小写, 其次按包名) 排序, 每个包一个. [isUpdateCheckEnabled] 为包的 "检查更新" 开关; [deviceAbis] 与 [pageSize]
     * 描述本机 (见 `AndroidUtils.deviceFilteredAbiList` 与 `NativePageSize.current`), [processAbis] 描述 AutoJs6 进程 ([AndroidUtils.processAbiList]).
     */
    fun of(
        items: Collection<PluginCenterItem>,
        isUpdateCheckEnabled: (packageName: String) -> Boolean,
        deviceAbis: Collection<String>,
        pageSize: Long,
        processAbis: Collection<String> = AndroidUtils.processAbiList,
    ): List<Entry> {
        val seen = HashSet<String>()
        return items.asSequence()
            .filter { isOffered(it, isUpdateCheckEnabled) }
            .filter { seen.add(it.packageName) }
            .map { Entry(it, incompatibilitiesOf(it, deviceAbis, pageSize, processAbis)) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, Entry::title).thenBy(Entry::packageName))
            .toList()
    }

    /** Whether "Update all" offers [item] at all (T15). zh-CN: "全部更新" 是否提供 [item] (T15). */
    fun isOffered(item: PluginCenterItem, isUpdateCheckEnabled: (packageName: String) -> Boolean): Boolean {
        if (!item.isInstalled || !item.isUpdatable || item.requiresDowngradeReinstall) return false
        if (item.updatableApkUrl.isNullOrBlank()) return false
        val target = item.updatableVersionCode ?: return false
        // Only a newer version is an update; a lower matched version is a reinstall (P3.5). zh-CN: 只有更高的版本才是更新; 更低的配套版本属于重新安装 (P3.5).
        val installed = item.versionCode
        if (installed != null && target <= installed) return false
        return isUpdateCheckEnabled(item.packageName)
    }

    /**
     * Why the update of [item] may not fit the device, as the prompts before a single update ask (PluginAbiCompatibilityPrompt,
     * PluginNativeAlignmentPrompt): the ABIs of the item (or, unknown, those in the package URL) and the alignment of the update.
     * zh-CN: [item] 的更新为何可能不适用本机, 与单个更新之前的提示 (PluginAbiCompatibilityPrompt, PluginNativeAlignmentPrompt) 的判断一致: 条目的 ABI
     * (未知时取安装包 URL 中的 ABI) 与更新的对齐.
     */
    fun incompatibilitiesOf(
        item: PluginCenterItem,
        deviceAbis: Collection<String>,
        pageSize: Long,
        processAbis: Collection<String> = AndroidUtils.processAbiList,
    ): Set<Incompatibility> {
        val found = LinkedHashSet<Incompatibility>(2)
        // A plugin loaded into the AutoJs6 process has to match the process ABI (P31.4, Q177). zh-CN: 加载进 AutoJs6 进程的插件须与进程的 ABI 一致 (P31.4, Q177).
        val inProcess = PluginInProcessCatalog.isInProcess(item.packageName, item.source)
        if (PluginAbiUtils.hasMismatchWithDevice(supportedAbisOf(item), deviceAbis, processAbis, inProcess)) found += Incompatibility.ABI
        if (PluginNativeAlignmentPolicy.needsWarning(item.updatableNativePageAlignment, pageSize)) found += Incompatibility.NATIVE_PAGE_SIZE
        return found
    }

    private fun supportedAbisOf(item: PluginCenterItem): List<String>? {
        item.supportedAbis?.let { return it }
        val parsed = PluginAbiUtils.parseSupportedAbisFromText(item.updatableApkUrl).filterNot { it == PluginAbiUtils.ABI_UNIVERSAL }
        return parsed.takeIf { it.isNotEmpty() }?.let { PluginAbiUtils.normalizeAbiList(it) }
    }
}
