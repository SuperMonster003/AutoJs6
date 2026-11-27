package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.util.AndroidUtils.Abi

/**
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 *
 * Which APK of a release the plugin center installs (docs/feedback-680/ROADMAP.md P31.2 / P31.3, Q175 / Q176 / Q178): the
 * automatic pick (the ABI of the AutoJs6 process first, then the universal package, then the largest package, P27 and
 * Q161) or the ABI the user chose in "Choose ABI to download and install". Pure functions over the ABIs passed in, so
 * the selector, the repository and the tests share them.
 *
 * zh-CN: 插件中心安装某个版本的哪一个 APK (docs/feedback-680/ROADMAP.md P31.2 / P31.3, Q175 / Q176 / Q178): 自动挑选 (AutoJs6 进程的 ABI
 * 优先, 其次通用包, 再次最大的包, P27 与 Q161), 或用户在 "选择 ABI 下载安装" 中选定的 ABI. 只依赖传入的 ABI 的纯函数, 供选择器, 仓库与单测共用.
 */
object PluginAbiChoicePolicy {

    /**
     * The choices listed after "Automatic", in this order; [PluginAbiUtils.ABI_UNIVERSAL] is the universal package.
     * zh-CN: 列在 "自动" 之后的选项, 按此顺序; [PluginAbiUtils.ABI_UNIVERSAL] 表示通用包.
     */
    val CHOICES: List<String> = listOf(Abi.ARM64_V8A, Abi.ARMEABI_V7A, Abi.X86_64, Abi.X86, PluginAbiUtils.ABI_UNIVERSAL)

    /** Why an item of the selector is greyed out, in the order they are checked. zh-CN: 选择器某项灰显的原因, 按检查顺序. */
    enum class DisabledReason {
        /** The release has no package for it. zh-CN: 该版本没有提供. */
        NOT_PROVIDED,

        /** The device does not support the ABI. zh-CN: 设备不支持. */
        UNSUPPORTED,

        /** The plugin is loaded in the AutoJs6 process and the ABI differs from the process ABI. zh-CN: 插件在 AutoJs6 进程内加载, 而该 ABI 与进程的 ABI 不一致. */
        IN_PROCESS_MISMATCH,
    }

    /**
     * The suffixes of an item (Q175): [RECOMMENDED] when the ABI of the AutoJs6 process and the preferred ABI of the device
     * are the same, otherwise [PROCESS] and [DEVICE] on their own items.
     * zh-CN: 选项的后缀 (Q175): AutoJs6 进程的 ABI 与设备首选 ABI 相同时为 [RECOMMENDED], 否则分别在对应选项上标 [PROCESS] 与 [DEVICE].
     */
    enum class Label { RECOMMENDED, PROCESS, DEVICE }

    /**
     * An item of the selector. [choice] is null for "Automatic", whose [asset] is the package the automatic pick takes.
     * zh-CN: 选择器的一项. "自动" 的 [choice] 为 null, 其 [asset] 是自动挑选会取的安装包.
     */
    data class Entry(
        val choice: String?,
        val asset: PluginIndexReleaseAsset?,
        val disabledReason: DisabledReason?,
        val labels: List<Label>,
    ) {
        val isAuto: Boolean get() = choice == null
        val isEnabled: Boolean get() = disabledReason == null
    }

    /**
     * The package a release installs for a choice; [missingChoice] is the remembered choice when the release has no
     * package for it and [asset] is the automatic one instead (Q176).
     * zh-CN: 某个选择下版本要安装的包; 版本没有所选 ABI 的包时 [missingChoice] 为记住的选择, [asset] 改为自动挑选的包 (Q176).
     */
    data class Resolved(val asset: PluginIndexReleaseAsset?, val missingChoice: String?)

    /**
     * The ABIs the automatic pick tries in order: those of the AutoJs6 process that the device supports, then the device
     * list ([org.autojs.autojs.util.AndroidUtils.processPreferredAbiList]).
     * zh-CN: 自动挑选依次尝试的 ABI: 设备支持的 AutoJs6 进程的 ABI, 然后是设备列表 ([org.autojs.autojs.util.AndroidUtils.processPreferredAbiList]).
     */
    fun preferredAbis(processAbis: List<String>, deviceAbis: List<String>): List<String> =
        (processAbis.filter(deviceAbis::contains) + deviceAbis).distinct()

    /**
     * The automatic pick among [assets] (P27, Q161): the first ABI of [preferredAbis] with a package, then the universal
     * package, then the largest package.
     * zh-CN: 在 [assets] 中自动挑选 (P27, Q161): [preferredAbis] 中第一个有安装包的 ABI, 其次通用包, 再次最大的包.
     */
    fun autoAsset(assets: List<PluginIndexReleaseAsset>, preferredAbis: List<String>): PluginIndexReleaseAsset? {
        if (assets.isEmpty()) return null
        preferredAbis.forEach { abi ->
            assets.firstOrNull { PluginAbiUtils.assetMatchesAbi(it.name, abi) }?.let { return it }
        }
        assets.firstOrNull { it.name.contains(PluginAbiUtils.ABI_UNIVERSAL, ignoreCase = true) }?.let { return it }
        return assets.maxByOrNull { it.sizeBytes ?: 0L }
    }

    /** The package of [choice] among [assets], or null. zh-CN: [assets] 中 [choice] 的安装包, 没有时为 null. */
    fun assetOf(assets: List<PluginIndexReleaseAsset>, choice: String): PluginIndexReleaseAsset? = when (choice) {
        PluginAbiUtils.ABI_UNIVERSAL -> assets.firstOrNull { it.isUniversal }
        else -> assets.firstOrNull { PluginAbiUtils.assetMatchesAbi(it.name, choice) }
    }

    /**
     * The packages of [release]: its assets, or, for an index without them, the single `apkUrl` as one package.
     * zh-CN: [release] 的安装包: 其资产; 索引没有资产时, 把唯一的 `apkUrl` 视为一个安装包.
     */
    fun assetsOf(release: PluginIndexRelease): List<PluginIndexReleaseAsset> = release.assets.ifEmpty {
        listOfNotNull(release.apkUrl?.let { url ->
            PluginIndexReleaseAsset(
                name = url.substringBefore('?').substringAfterLast('/'),
                url = url,
                sizeBytes = release.apkSizeBytes,
                sha256 = release.apkSha256,
                signerSha256 = release.apkSignerSha256,
            )
        })
    }

    /**
     * The choice that names [asset]: [PluginAbiUtils.ABI_UNIVERSAL] for the universal package, otherwise its first ABI.
     * zh-CN: 表示 [asset] 的选项: 通用包为 [PluginAbiUtils.ABI_UNIVERSAL], 否则为其第一个 ABI.
     */
    fun choiceOf(asset: PluginIndexReleaseAsset): String = if (asset.isUniversal) PluginAbiUtils.ABI_UNIVERSAL else asset.abis.first()

    /**
     * The release "Choose ABI to download and install" installs (P31.2): [update] when there is one (a matched lower
     * version that needs an uninstallation first is left to its own action), else the release of the installed version
     * (switching the package of the same version), else the latest release for a plugin that is not installed.
     * zh-CN: "选择 ABI 下载安装" 要安装的版本 (P31.2): 有 [update] 时为它 (需先卸载的较低配套版本留给其自身的操作), 否则为已安装版本对应的发行 (同一版本换安装包),
     * 未安装的插件为最新版本.
     */
    fun targetRelease(
        releases: List<PluginIndexRelease>,
        installedVersionCode: Long?,
        update: PluginIndexRelease?,
        requiresDowngradeReinstall: Boolean,
    ): PluginIndexRelease? = when {
        update != null && !requiresDowngradeReinstall -> update
        installedVersionCode != null -> releases.firstOrNull { it.versionCode == installedVersionCode }
        else -> releases.maxByOrNull { it.versionCode }
    }

    /**
     * [stored] when this device can use it: one of [CHOICES], and for an ABI one of [deviceAbis]; otherwise null
     * ("Automatic"). zh-CN: 本设备能用时返回 [stored]: 属于 [CHOICES], 且 ABI 在 [deviceAbis] 中; 否则为 null ("自动").
     */
    fun validChoice(stored: String?, deviceAbis: List<String>): String? = stored
        ?.trim()
        ?.takeIf { it in CHOICES }
        ?.takeIf { it == PluginAbiUtils.ABI_UNIVERSAL || it in deviceAbis }

    /**
     * [choice] when a plugin with these traits can install it ([validChoice], and for a plugin loaded in the AutoJs6
     * process an ABI of the process, Q178); otherwise null ("Automatic").
     * zh-CN: 该插件能安装 [choice] 时返回它 ([validChoice], 且在 AutoJs6 进程内加载的插件须是进程的 ABI, Q178); 否则为 null ("自动").
     */
    fun effectiveChoice(choice: String?, processAbis: List<String>, deviceAbis: List<String>, inProcess: Boolean): String? {
        val valid = validChoice(choice, deviceAbis) ?: return null
        if (inProcess && valid != PluginAbiUtils.ABI_UNIVERSAL && processAbis.isNotEmpty() && valid !in processAbis) return null
        return valid
    }

    /**
     * The items of the selector for [release] (P31.2): "Automatic", then [CHOICES]. Every item is listed; an item that
     * cannot be installed carries the first [DisabledReason] that applies. Labels follow Q175 and are kept on greyed
     * items, so the user sees why the preferred ABI of the device cannot be chosen for a plugin loaded in the process.
     *
     * zh-CN: [release] 在选择器中的各项 (P31.2): "自动", 然后是 [CHOICES]. 每一项都列出; 不能安装的项带上第一个适用的 [DisabledReason].
     * 标注按 Q175, 灰显项上照样显示, 让用户明白进程内加载的插件为什么不能选设备首选 ABI.
     */
    fun entries(
        release: PluginIndexRelease,
        processAbis: List<String>,
        deviceAbis: List<String>,
        inProcess: Boolean,
    ): List<Entry> {
        val assets = assetsOf(release)
        val processAbi = processAbis.firstOrNull { it in deviceAbis } ?: processAbis.firstOrNull()
        val devicePreferredAbi = deviceAbis.firstOrNull()
        val auto = autoAsset(assets, preferredAbis(processAbis, deviceAbis))
        return listOf(Entry(null, auto, if (auto == null) DisabledReason.NOT_PROVIDED else null, emptyList())) + CHOICES.map { choice ->
            val asset = assetOf(assets, choice)
            val isAbi = choice != PluginAbiUtils.ABI_UNIVERSAL
            val reason = when {
                asset == null -> DisabledReason.NOT_PROVIDED
                isAbi && choice !in deviceAbis -> DisabledReason.UNSUPPORTED
                isAbi && inProcess && processAbis.isNotEmpty() && choice !in processAbis -> DisabledReason.IN_PROCESS_MISMATCH
                else -> null
            }
            Entry(choice, asset, reason, if (isAbi) labelsOf(choice, processAbi, devicePreferredAbi) else emptyList())
        }
    }

    private fun labelsOf(abi: String, processAbi: String?, devicePreferredAbi: String?): List<Label> = when {
        processAbi != null && processAbi == devicePreferredAbi -> if (abi == processAbi) listOf(Label.RECOMMENDED) else emptyList()
        else -> buildList {
            if (abi == processAbi) add(Label.PROCESS)
            if (abi == devicePreferredAbi) add(Label.DEVICE)
        }
    }

    /**
     * The package [release] installs with [choice] (already checked with [effectiveChoice]); null means "Automatic".
     * zh-CN: 以 [choice] (已经过 [effectiveChoice]) 安装 [release] 时的安装包; null 表示 "自动".
     */
    fun resolve(release: PluginIndexRelease, choice: String?, processAbis: List<String>, deviceAbis: List<String>): Resolved {
        val assets = assetsOf(release)
        val auto = autoAsset(assets, preferredAbis(processAbis, deviceAbis))
        if (choice == null) return Resolved(auto, null)
        return assetOf(assets, choice)?.let { Resolved(it, null) } ?: Resolved(auto, choice)
    }

    /**
     * [release] with the package of [choice] in its `apk*` members, so that every caller that downloads, verifies or
     * prefetches `apkUrl` follows the remembered choice (Q176). Without a package for [choice] the automatic members stay
     * and [PluginIndexRelease.abiChoiceMissing] names the choice. "Automatic" returns [release] unchanged: the repository
     * keeps the automatic pick in its members already.
     *
     * zh-CN: 把 [choice] 的安装包写入 `apk*` 成员后的 [release], 使所有下载, 校验或预取 `apkUrl` 的调用方都沿用记住的选择 (Q176).
     * 没有 [choice] 的包时保留自动挑选的成员, 并由 [PluginIndexRelease.abiChoiceMissing] 记下该选择. "自动" 原样返回 [release]: 仓库的成员本来就是自动挑选的结果.
     */
    fun apply(release: PluginIndexRelease, choice: String?, processAbis: List<String>, deviceAbis: List<String>): PluginIndexRelease {
        if (choice == null) return release
        val resolved = resolve(release, choice, processAbis, deviceAbis)
        if (resolved.missingChoice != null) return release.copy(abiChoiceMissing = resolved.missingChoice)
        val asset = resolved.asset ?: return release
        return release.copy(
            apkUrl = asset.url,
            apkSha256 = asset.sha256,
            apkSizeBytes = asset.sizeBytes,
            apkSignerSha256 = asset.signerSha256.ifEmpty { release.apkSignerSha256 },
            abiChoiceMissing = null,
        )
    }

    /**
     * [entries] with the remembered choice of each plugin ([choiceOf] by package name and source) applied to its releases.
     * zh-CN: 把每个插件记住的选择 ([choiceOf] 按包名与来源) 套用到其各版本后的 [entries].
     */
    fun applyChoices(
        entries: List<PluginIndexEntry>,
        processAbis: List<String>,
        deviceAbis: List<String>,
        choiceOf: (packageName: String) -> String?,
    ): List<PluginIndexEntry> = entries.map { applyChoice(it, processAbis, deviceAbis, choiceOf) }

    /** See [applyChoices]. zh-CN: 见 [applyChoices]. */
    fun applyChoice(
        entry: PluginIndexEntry,
        processAbis: List<String>,
        deviceAbis: List<String>,
        choiceOf: (packageName: String) -> String?,
    ): PluginIndexEntry {
        val inProcess = PluginInProcessCatalog.isInProcess(entry.packageName, entry.source)
        val choice = effectiveChoice(choiceOf(entry.packageName), processAbis, deviceAbis, inProcess) ?: return entry
        return entry.copy(releases = entry.releases.map { apply(it, choice, processAbis, deviceAbis) })
    }

    /**
     * The release of the update of [item] when the remembered ABI fell back in it (Q176): [PluginCenterItem.abiChoiceRelease]
     * is that update (same version code and package) and has no package for the choice, so the automatic one is installed
     * this time; null otherwise. The update dialog and the rows and the summary of "Update all" (P31.7, Q179 = C) use it.
     *
     * zh-CN: 记住的 ABI 在 [item] 的更新中发生回落时 (Q176) 的该更新版本: [PluginCenterItem.abiChoiceRelease] 就是该更新 (版本号与安装包一致) 且没有
     * 所选 ABI 的安装包, 本次安装自动挑选的包; 否则为 null. 更新对话框以及 "全部更新" 的各行与顶部汇总 (P31.7, Q179 = C) 都用它判断.
     */
    fun updateFallbackOf(item: PluginCenterItem): PluginIndexRelease? = item.abiChoiceRelease?.takeIf { release ->
        release.abiChoiceMissing != null &&
            item.updatableVersionCode != null &&
            release.versionCode == item.updatableVersionCode &&
            release.apkUrl == item.updatableApkUrl
    }
}
