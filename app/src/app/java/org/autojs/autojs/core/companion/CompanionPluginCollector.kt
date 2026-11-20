package org.autojs.autojs.core.companion

import java.util.Locale

/**
 * The installed official plugins a companion pack can carry (ROADMAP P2.1, D3 / D4 / T7): out of the facts the package
 * manager gives for every candidate package ([Installed]), only the plugins signed by the official certificate are
 * kept (D4), never AutoJs6 itself; each one can be embedded only when it is installed as one APK whose file is
 * readable ([Plugin.embeddable]), a plugin installed with split APKs can only be listed manifest-only ([Block.SPLIT]).
 * 3-Setup Installer comes first (T7), the others by title. Pure (R9); the facts come from
 * `CompanionExportSources.installedPlugins` on the device.
 *
 * zh-CN: 伴生包可以携带的已安装官方插件 (ROADMAP P2.1, D3 / D4 / T7): 从包管理器给出的每个候选包的事实 ([Installed]) 中只保留官方证书签名的
 * 插件 (D4), 从不包括 AutoJs6 自身; 只有以单个 APK 安装且文件可读的插件可以内嵌 ([Plugin.embeddable]), 以分包安装的插件只能记为仅清单
 * ([Block.SPLIT]). 3-Setup Installer 排在首位 (T7), 其余按标题排序. 纯 JVM (R9); 设备上的事实来自 `CompanionExportSources.installedPlugins`.
 */
object CompanionPluginCollector {

    /** Package name prefix of the official plugins. zh-CN: 官方插件的包名前缀. */
    const val OFFICIAL_PREFIX = "io.github.supermonster003.autojs6.plugin."

    /**
     * What the package manager says about one installed package. [isPlugin] is true when the package declares a plugin
     * service, is in the catalog of the plugin install wizard or has the [OFFICIAL_PREFIX]; [apkPath] is the base APK
     * and [apkSizeBytes] its size (0 when it cannot be read), [splitCount] the number of split APKs; [abis] are the ABIs
     * of the native libraries packaged in the installed APKs (empty: none, null: unknown).
     * zh-CN: 包管理器对一个已安装包给出的事实. 声明了插件服务, 在插件安装向导的目录中或带 [OFFICIAL_PREFIX] 前缀时 [isPlugin] 为 true;
     * [apkPath] 为基础 APK, [apkSizeBytes] 为其大小 (不可读时为 0), [splitCount] 为分包数; [abis] 为已安装 APK 中原生库的 ABI (空表示没有,
     * null 表示未知).
     */
    data class Installed @JvmOverloads constructor(
        val packageName: String,
        val title: String,
        val versionCode: Long,
        val versionName: String,
        val signerSha256: List<String>,
        val isPlugin: Boolean,
        val apkPath: String? = null,
        val apkSizeBytes: Long = 0,
        val splitCount: Int = 0,
        val abis: List<String>? = emptyList(),
        val minSdk: Int? = null,
        val requiresHostVersion: Long? = null,
    )

    /** Why an official plugin cannot be embedded. zh-CN: 官方插件不能内嵌的原因. */
    enum class Block {
        /** Installed with split APKs: the pack takes one APK per plugin. zh-CN: 以分包安装, 伴生包每个插件只带一个 APK. */
        SPLIT,

        /** The base APK cannot be read. zh-CN: 基础 APK 不可读. */
        UNREADABLE,
    }

    /** Why a candidate package is not offered. zh-CN: 候选包不提供的原因. */
    enum class Exclusion {
        /** Not a plugin (no plugin service, not in the catalog, no official prefix). zh-CN: 不是插件. */
        NOT_A_PLUGIN,

        /** AutoJs6 itself (the pack carries it apart, T18). zh-CN: AutoJs6 自身 (另行携带, T18). */
        HOST,

        /** Not signed by the official certificate (D4). zh-CN: 不是官方证书签名 (D4). */
        UNOFFICIAL,

        /** The facts do not fit the pack format (package name, version). zh-CN: 事实不符合包格式 (包名, 版本). */
        INVALID,
    }

    /** An official plugin the export offers. zh-CN: 导出提供的官方插件. */
    data class Plugin(val installed: Installed, val block: Block?) {
        val packageName: String get() = installed.packageName
        val embeddable: Boolean get() = block == null
        val isInstaller: Boolean get() = installed.packageName == CompanionPack.INSTALLER_PACKAGE
    }

    /** [plugins] offered (installer first), and the candidates left out by package name. zh-CN: 提供的插件与略去的候选包. */
    data class Result(val plugins: List<Plugin>, val excluded: Map<String, Exclusion>) {
        /** Whether 3-Setup Installer is installed (officially signed). zh-CN: 是否已安装 (官方签名的) 3-Setup Installer. */
        val hasInstaller: Boolean get() = plugins.any { it.isInstaller }
    }

    /**
     * The plugins of [candidates] the export offers: officially signed ([officialSigners]) plugins other than
     * [hostPackageName], 3-Setup Installer first and the others by title (case-insensitive, then package name). A
     * package listed twice keeps its first facts.
     * zh-CN: [candidates] 中导出提供的插件: [officialSigners] 签名的, 不是 [hostPackageName] 的插件; 3-Setup Installer 在首位, 其余按标题
     * (不区分大小写, 再按包名) 排序. 重复列出的包保留第一份事实.
     */
    @JvmStatic
    fun collect(candidates: List<Installed>, hostPackageName: String, officialSigners: Set<String>): Result {
        val official = officialSigners.map { it.lowercase(Locale.ROOT) }.toSet()
        val excluded = linkedMapOf<String, Exclusion>()
        val plugins = ArrayList<Plugin>()
        val seen = HashSet<String>()
        for (candidate in candidates) {
            if (!seen.add(candidate.packageName)) continue
            val exclusion = when {
                candidate.packageName == hostPackageName -> Exclusion.HOST
                !candidate.isPlugin -> Exclusion.NOT_A_PLUGIN
                candidate.signerSha256.none { it.lowercase(Locale.ROOT) in official } -> Exclusion.UNOFFICIAL
                !CompanionPack.isPackageName(candidate.packageName) || candidate.versionCode < 1 -> Exclusion.INVALID
                else -> null
            }
            if (exclusion != null) {
                excluded[candidate.packageName] = exclusion
                continue
            }
            val block = when {
                candidate.splitCount > 0 -> Block.SPLIT
                candidate.apkPath.isNullOrEmpty() || candidate.apkSizeBytes <= 0 -> Block.UNREADABLE
                else -> null
            }
            plugins += Plugin(candidate, block)
        }
        val sorted = plugins.sortedWith(
            compareBy<Plugin> { !it.isInstaller }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.installed.title }
                .thenBy { it.packageName },
        )
        return Result(sorted, excluded)
    }

    /**
     * The `plugins[]` item of the manifest for [plugin] (the writer fills in `apk` when it is embedded): the ABIs that
     * fit the format (an unknown set is written as none), the signers in lower case, and `minSdk` /
     * `requiresHostVersion` only when known and valid.
     * zh-CN: [plugin] 对应的清单 `plugins[]` 项 (内嵌时由写入器填写 `apk`): 只保留符合格式的 ABI (未知时写为空), 签名摘要转为小写,
     * `minSdk` / `requiresHostVersion` 仅在已知且有效时写出.
     */
    @JvmStatic
    fun manifestPlugin(plugin: Plugin): CompanionPackManifest.Plugin {
        val installed = plugin.installed
        return CompanionPackManifest.Plugin(
            packageName = installed.packageName,
            title = installed.title.ifBlank { installed.packageName },
            versionCode = installed.versionCode,
            versionName = installed.versionName,
            abis = installed.abis.orEmpty().filter(CompanionPack::isAbi).distinct(),
            minSdk = installed.minSdk?.takeIf { it >= 1 },
            requiresHostVersion = installed.requiresHostVersion?.takeIf { it >= 0 },
            signerSha256 = installed.signerSha256.map { it.lowercase(Locale.ROOT) }.filter(CompanionPack::isSha256).distinct(),
        )
    }

    /**
     * Whether a package is a plugin candidate: [declaresPluginService], [inCatalog] or the [OFFICIAL_PREFIX].
     * zh-CN: 包是否为插件候选: 声明了插件服务, 在目录中, 或带 [OFFICIAL_PREFIX] 前缀.
     */
    @JvmStatic
    fun isPlugin(packageName: String, declaresPluginService: Boolean, inCatalog: Boolean): Boolean =
        declaresPluginService || inCatalog || packageName.startsWith(OFFICIAL_PREFIX)
}
