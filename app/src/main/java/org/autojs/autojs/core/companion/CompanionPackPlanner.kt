package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy

/**
 * Plans the apply of a companion pack (ROADMAP T5, D4, D11, D13): a pure function of the manifest and of facts the
 * caller gathers (the device, the installed packages, the install capability, a snapshot of the official index, the
 * existing files) and of the user's choices. It uses plain values only (R9); the app maps `PackageManager`, the
 * plugin center index and the file system into these inputs.
 *
 * Per plugin, in this order (docs/companion/pack-format-v1.md section 7):
 *
 * 1. Left out by the user: [PluginAction.EXCLUDED].
 * 2. Installed with an unofficial signer, or listed with signers none of which is official: [PluginAction.REJECTED]
 *    (D4; the package itself is checked again before it is installed, T6).
 * 3. The wanted version: with "use the latest versions" on (D11) the newest release of the index that fits the device
 *    when it is newer than the pack's, else the pack's version.
 * 4. An official package of at least the wanted version installed: [PluginAction.SKIP] (no downgrade, R7).
 * 5. Where the wanted version comes from: the package of the pack when it fits the device (ABI, API level, AutoJs6
 *    version); for other ABIs the same version from the index, else the newest that fits ([PluginReason.ABI_MISMATCH]);
 *    a manifest-only plugin from the index ([PluginReason.MANIFEST_ONLY]), [PluginAction.UNAVAILABLE] without index or
 *    when the index lacks the plugin; otherwise [PluginAction.NOT_APPLICABLE] with the first unmet requirement.
 *
 * A retired package name (the index's `retired-packages.json`) is planned like any other and carries its replacement
 * as a hint (appendix C Q18). 3-Setup Installer comes first (T7), the other plugins keep the order of the pack.
 *
 * zh-CN: 计划伴生包的应用 (ROADMAP T5, D4, D11, D13): 输入为清单, 调用方收集的事实 (设备, 已安装的包, 安装能力, 官方索引快照, 已存在的
 * 文件) 与用户选择, 输出只由输入决定 (纯函数). 只用普通值 (R9); 由应用把 `PackageManager`, 插件中心索引与文件系统映射为这些输入. 每个
 * 插件按以下顺序判定 (pack-format-v1.md 第 7 节): 1. 用户取消勾选: EXCLUDED. 2. 已装同名包的签名不是官方签名, 或清单列出的签名都不是
 * 官方签名: REJECTED (D4; 安装前仍按安装包本身再校验, T6). 3. 目标版本: 开了 "改用最新版" (D11) 且索引中适用于本机的最新版比包内版本新
 * 时取该版本, 否则取包内版本. 4. 已装官方签名且版本不低于目标版本: SKIP (不降级, R7). 5. 目标版本的来源: 包内安装包适用于本机 (ABI, API
 * 级别, AutoJs6 版本) 时用它; ABI 不符时取索引中的同版本, 否则取适用的最新版 (ABI_MISMATCH); 仅清单的插件从索引下载 (MANIFEST_ONLY),
 * 没有索引或索引中没有该插件时为 UNAVAILABLE; 其余为 NOT_APPLICABLE, 原因为第一个不满足的条件. 已退役的包名 (索引的
 * `retired-packages.json`) 照常计划, 并附上替代包名作为提示 (附录 C Q18). 3-Setup Installer 排在首位 (T7), 其他插件保持包内顺序.
 */
object CompanionPackPlanner {

    /** Official signer certificates (SHA-256, lower case) of the plugins, `PluginTrustManager.OFFICIAL_SHA_256` in the app. */
    @JvmField
    val OFFICIAL_SIGNERS: Set<String> = setOf("31a681fcfffb3e428420cae280ded89292b12a3b0f59e19b7a73e32a8ae4c213")

    /**
     * The device: its API level, its ABIs in order of preference (`Build.SUPPORTED_ABIS`), the running AutoJs6 and the
     * ids its permission wizard offers.
     * zh-CN: 设备: API 级别, 按优先顺序的 ABI (`Build.SUPPORTED_ABIS`), 当前运行的 AutoJs6, 以及本机权限向导提供的条目 id.
     */
    data class Device(
        val sdk: Int,
        val abis: List<String>,
        val hostPackageName: String,
        val hostVersionCode: Long,
        val permissionIds: Set<String>,
    )

    /** An installed package of the name of a plugin of the pack; [official] when its signer is official. */
    data class Installed(val packageName: String, val versionCode: Long, val versionName: String, val official: Boolean)

    /**
     * How packages get installed: [silent] when 3-Setup Installer has a privileged authorizer (Shizuku, Root, Dhizuku),
     * so that no system confirmation is needed (D10).
     * zh-CN: 安装方式: 3-Setup Installer 有特权授权方式 (Shizuku, Root, Dhizuku) 时 [silent] 为 true, 不需要系统确认 (D10).
     */
    data class InstallCapability(val silent: Boolean)

    /**
     * A release of the official index: [abis] that have a package of their own (empty: one package for all), the API
     * level and AutoJs6 version it needs when known, and the size of the package for the chosen ABI when known.
     * zh-CN: 官方索引中的一个版本: 有独立安装包的 [abis] (空: 所有 ABI 共用一个安装包), 已知时的 API 级别与 AutoJs6 版本要求, 以及所选 ABI
     * 安装包的大小.
     */
    data class IndexRelease @JvmOverloads constructor(
        val versionCode: Long,
        val versionName: String,
        val abis: List<String> = emptyList(),
        val minSdk: Int? = null,
        val requiresHostVersion: Long? = null,
        val sizeBytes: Long? = null,
    )

    /** The releases of the index by package name; null for the whole snapshot means offline. zh-CN: 按包名的索引版本. */
    data class Index(val releases: Map<String, List<IndexRelease>>)

    /** The choices of the selection page (P3.2). zh-CN: 选择页的选项 (P3.2). */
    data class Choices @JvmOverloads constructor(
        val useLatest: Boolean = false,
        val filePolicy: FilePolicy = FilePolicy.SKIP,
        val excludedPlugins: Set<String> = emptySet(),
        val settings: Boolean = true,
        val permissions: Boolean = true,
        val files: Boolean = true,
    )

    /** What a path relative to the working directory is now. zh-CN: 相对工作目录的路径当前是什么. */
    enum class PathKind { FILE, DIRECTORY }

    /**
     * The plan. [existing] tells what the paths of the pack's files and their parent directories are now (missing:
     * nothing there); [retired] maps retired package names to their replacements.
     * zh-CN: 生成计划. [existing] 给出包内文件的路径及其上级目录当前是什么 (缺省: 不存在); [retired] 为已退役包名到替代包名的映射.
     */
    @JvmStatic
    @JvmOverloads
    fun plan(
        manifest: CompanionPackManifest,
        device: Device,
        installed: Map<String, Installed>,
        capability: InstallCapability,
        index: Index?,
        choices: Choices,
        existing: Map<String, PathKind> = emptyMap(),
        retired: Map<String, String> = emptyMap(),
    ): CompanionPlan {
        val steps = manifest.plugins.map { plugin(it, device, installed[it.packageName], index, choices, retired[it.packageName]) }
        val ordered = steps.filter { it.packageName == CompanionPack.INSTALLER_PACKAGE } + steps.filter { it.packageName != CompanionPack.INSTALLER_PACKAGE }
        return CompanionPlan(
            plugins = ordered,
            settings = when {
                manifest.settings == null -> SettingsStep(SettingsStep.Action.NOT_IN_PACK, null)
                !choices.settings -> SettingsStep(SettingsStep.Action.EXCLUDED, manifest.settings)
                else -> SettingsStep(SettingsStep.Action.IMPORT, manifest.settings)
            },
            permissions = manifest.permissions.let { p ->
                val ids = p?.entries ?: emptyList()
                PermissionsStep(
                    included = p != null && choices.permissions,
                    preselect = ids.filter { it in device.permissionIds },
                    unsupported = ids.filter { it !in device.permissionIds },
                    accessibilityService = p?.accessibilityService ?: false,
                )
            },
            files = manifest.files?.entries?.map { file(it, choices, existing) } ?: emptyList(),
            host = HostNote(
                packVersionCode = manifest.host.versionCode,
                packVersionName = manifest.host.versionName,
                runningVersionCode = device.hostVersionCode,
                embedded = manifest.host.apk != null,
                otherPackage = manifest.host.packageName != device.hostPackageName,
            ),
            warnings = manifest.warnings(device.hostPackageName),
            capability = capability,
        )
    }

    private fun plugin(
        plugin: CompanionPackManifest.Plugin,
        device: Device,
        installed: Installed?,
        index: Index?,
        choices: Choices,
        replacement: String?,
    ): PluginStep {
        fun step(reason: PluginReason, target: PluginTarget? = null, latest: IndexRelease? = null) = PluginStep(
            packageName = plugin.packageName,
            title = plugin.title,
            action = reason.action,
            reason = reason,
            packVersionCode = plugin.versionCode,
            packVersionName = plugin.versionName,
            installedVersionCode = installed?.takeIf { it.official }?.versionCode,
            target = target,
            latest = latest,
            replacement = replacement,
        )

        if (plugin.packageName in choices.excludedPlugins) return step(PluginReason.DESELECTED)
        if (installed != null && !installed.official) return step(PluginReason.INSTALLED_UNOFFICIAL)
        if (plugin.signerSha256.isNotEmpty() && plugin.signerSha256.none { it in OFFICIAL_SIGNERS }) return step(PluginReason.UNOFFICIAL_SIGNER)

        val releases = index?.releases?.get(plugin.packageName)
        val newest = releases?.filter { fits(it, device) == null }?.maxByOrNull { it.versionCode }
        val useLatest = choices.useLatest && newest != null && newest.versionCode > plugin.versionCode

        /** The newest release when it is newer than the version the device has after this step. */
        fun latestAfter(versionCode: Long) = newest?.takeIf { it.versionCode > versionCode }

        val wanted = if (useLatest) newest.versionCode else plugin.versionCode
        if (installed != null && installed.versionCode >= wanted) {
            val reason = if (installed.versionCode == wanted) PluginReason.INSTALLED_SAME else PluginReason.INSTALLED_NEWER
            return step(reason, latest = latestAfter(installed.versionCode))
        }

        fun download(release: IndexRelease, reason: PluginReason): PluginStep {
            // A fallback release may be older than the pack's version (a stale index); never below what is installed (R7).
            if (installed != null && installed.versionCode >= release.versionCode) {
                val skip = if (installed.versionCode == release.versionCode) PluginReason.INSTALLED_SAME else PluginReason.INSTALLED_NEWER
                return step(skip, latest = latestAfter(installed.versionCode))
            }
            return step(
                reason,
                PluginTarget(release.versionCode, release.versionName, null, null, release.sizeBytes, chooseAbi(release.abis, device.abis)),
                latestAfter(release.versionCode),
            )
        }

        if (useLatest) return download(newest, PluginReason.LATEST)
        val apk = plugin.apk
        if (apk != null) {
            val unmet = fits(plugin.abis, plugin.minSdk, plugin.requiresHostVersion, device)
                ?: return step(
                    PluginReason.PACK_VERSION,
                    PluginTarget(plugin.versionCode, plugin.versionName, apk.file, apk.sha256, apk.sizeBytes, null),
                    latestAfter(plugin.versionCode),
                )
            if (unmet != PluginReason.ABI) return step(unmet)
            val alternative = releases?.firstOrNull { it.versionCode == plugin.versionCode && fits(it, device) == null } ?: newest
            return alternative?.let { download(it, PluginReason.ABI_MISMATCH) } ?: step(PluginReason.ABI)
        }
        if (index == null) return step(PluginReason.OFFLINE)
        if (releases.isNullOrEmpty()) return step(PluginReason.NOT_IN_INDEX)
        val pinned = releases.firstOrNull { it.versionCode == plugin.versionCode && fits(it, device) == null } ?: newest
        if (pinned != null) return download(pinned, PluginReason.MANIFEST_ONLY)
        val best = releases.firstOrNull { it.versionCode == plugin.versionCode } ?: releases.maxBy { it.versionCode }
        return step(fits(best, device)!!)
    }

    private fun file(entry: CompanionPackManifest.FileEntry, choices: Choices, existing: Map<String, PathKind>): FileStep {
        val action = when {
            !choices.files -> FileAction.EXCLUDED
            parents(entry.path).any { existing[it] == PathKind.FILE } -> FileAction.CONFLICT
            existing[entry.path] == PathKind.DIRECTORY -> FileAction.CONFLICT
            existing[entry.path] == PathKind.FILE -> if (choices.filePolicy == FilePolicy.OVERWRITE) FileAction.OVERWRITE else FileAction.SKIP_EXISTING
            else -> FileAction.WRITE
        }
        return FileStep(entry.path, entry.sizeBytes, action)
    }

    /** `a`, `a/b` for `a/b/c`. */
    private fun parents(path: String): List<String> {
        val result = ArrayList<String>()
        var slash = path.indexOf('/')
        while (slash > 0) {
            result += path.substring(0, slash)
            slash = path.indexOf('/', slash + 1)
        }
        return result
    }

    private fun fits(release: IndexRelease, device: Device): PluginReason? = fits(release.abis, release.minSdk, release.requiresHostVersion, device)

    /** The first requirement the device does not meet ([PluginReason.ABI], [PluginReason.MIN_SDK], [PluginReason.HOST_VERSION]), or null. */
    private fun fits(abis: List<String>, minSdk: Int?, requiresHostVersion: Long?, device: Device): PluginReason? = when {
        abis.isNotEmpty() && abis.none { it in device.abis } -> PluginReason.ABI
        minSdk != null && minSdk > device.sdk -> PluginReason.MIN_SDK
        requiresHostVersion != null && requiresHostVersion > device.hostVersionCode -> PluginReason.HOST_VERSION
        else -> null
    }

    /** The first ABI of the device that the release has a package for; null for a package for all ABIs. */
    private fun chooseAbi(releaseAbis: List<String>, deviceAbis: List<String>): String? =
        if (releaseAbis.isEmpty()) null else deviceAbis.first { it in releaseAbis }
}
