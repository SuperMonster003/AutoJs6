package org.autojs.autojs.core.companion

/**
 * What applying a companion pack on this device would do (ROADMAP T5): one [PluginStep] per plugin of the pack with
 * 3-Setup Installer first (T7), the settings, the permissions, one [FileStep] per file, and notes on the AutoJs6 of
 * the pack. Built by [CompanionPackPlanner.plan] from facts only, so the selection page (P3.2) plans again whenever a
 * choice changes, and an apply after a cancel or a partial failure continues where it stopped (T9).
 *
 * zh-CN: 在本机应用伴生包将做的事 (ROADMAP T5): 每个插件一个 [PluginStep] (3-Setup Installer 在首位, T7), 设置, 权限, 每个文件一个
 * [FileStep], 以及包内 AutoJs6 的说明. 由 [CompanionPackPlanner.plan] 只依据事实生成, 因此选择页 (P3.2) 在选项变化时重新计划, 取消或
 * 部分失败后再次应用即续做 (T9).
 */
data class CompanionPlan(
    val plugins: List<PluginStep>,
    val settings: SettingsStep,
    val permissions: PermissionsStep,
    val files: List<FileStep>,
    val host: HostNote,
    val warnings: Set<CompanionPackManifest.Warning>,
    val capability: CompanionPackPlanner.InstallCapability,
) {

    /** The steps that install a package, in the order of installation. zh-CN: 要安装安装包的步骤, 按安装顺序. */
    val installs: List<PluginStep>
        get() = plugins.filter { it.action.installs }

    /**
     * How many times the system asks to confirm an installation (D10): none when installs are silent, else one per
     * install.
     * zh-CN: 系统要求确认安装的次数 (D10): 静默安装时为 0, 否则每次安装一次.
     */
    val systemConfirmations: Int
        get() = if (capability.silent) 0 else installs.size

    /**
     * The cache an apply needs at most: a package is extracted or downloaded while the one before it installs, so the
     * two largest packages (T3, R5).
     * zh-CN: 应用时最多需要的缓存: 一个安装包安装时下一个已在流出或下载, 因此为最大的两个安装包之和 (T3, R5).
     */
    val cacheBytes: Long
        get() = installs.mapNotNull { it.target?.sizeBytes }.sortedDescending().take(2).sum()

    /** The plugins with a newer version in the index than the device will have (D11). zh-CN: 索引中有更新版本的插件 (D11). */
    val updates: List<PluginStep>
        get() = plugins.filter { it.latest != null }
}

/** What happens to a plugin (T5). zh-CN: 对一个插件的处理 (T5). */
enum class PluginAction(val installs: Boolean) {
    /** Install the package of the pack. zh-CN: 安装包内的安装包. */
    INSTALL(true),

    /** Download a package from the official index and install it. zh-CN: 从官方索引下载并安装. */
    DOWNLOAD(true),

    /** The device has the same or a newer version: nothing to do (no downgrade, R7). zh-CN: 已有相同或更高版本, 跳过. */
    SKIP(false),

    /** No package of it fits this device (ABI, API level, AutoJs6 version). zh-CN: 不适用于本机. */
    NOT_APPLICABLE(false),

    /** No package can be had: manifest-only while offline, or not in the index. zh-CN: 取不到安装包. */
    UNAVAILABLE(false),

    /** Refused: an unofficial signer (D4). zh-CN: 拒绝: 非官方签名 (D4). */
    REJECTED(false),

    /** Left out by the user. zh-CN: 用户取消勾选. */
    EXCLUDED(false),
}

/** Why a plugin gets its [PluginAction]; each reason belongs to one action. zh-CN: 插件得到该处理的原因; 每个原因只属于一种处理. */
enum class PluginReason(val action: PluginAction) {
    /** The package of the pack, the version the pack records (D11). zh-CN: 包内安装包, 即包记录的版本. */
    PACK_VERSION(PluginAction.INSTALL),

    /** A manifest-only plugin (D3): the version the pack records, or the newest that fits when the index lacks it. */
    MANIFEST_ONLY(PluginAction.DOWNLOAD),

    /** The package of the pack is for other ABIs; the index has one for this device. zh-CN: 包内安装包 ABI 不符, 索引有适用的. */
    ABI_MISMATCH(PluginAction.DOWNLOAD),

    /** "Use the latest versions" is on and the index has a newer version (D11). zh-CN: 开了 "改用最新版" 且索引有更新的版本. */
    LATEST(PluginAction.DOWNLOAD),

    INSTALLED_SAME(PluginAction.SKIP),
    INSTALLED_NEWER(PluginAction.SKIP),

    /** No package for the ABIs of this device. zh-CN: 没有适用于本机 ABI 的安装包. */
    ABI(PluginAction.NOT_APPLICABLE),

    /** The plugin needs a higher API level. zh-CN: 插件要求更高的 API 级别. */
    MIN_SDK(PluginAction.NOT_APPLICABLE),

    /** The plugin needs a newer AutoJs6. zh-CN: 插件要求更新的 AutoJs6. */
    HOST_VERSION(PluginAction.NOT_APPLICABLE),

    /** Manifest-only, and the index cannot be had. zh-CN: 仅清单且取不到索引 (离线). */
    OFFLINE(PluginAction.UNAVAILABLE),

    /** Manifest-only, and the index has no such plugin (a retired one, for example). zh-CN: 仅清单且索引中没有该插件. */
    NOT_IN_INDEX(PluginAction.UNAVAILABLE),

    /** A package of that name is installed with another signer (D4); it is neither replaced nor removed (R7). */
    INSTALLED_UNOFFICIAL(PluginAction.REJECTED),

    /** The pack lists signers of the plugin and none is official (D4, T6). zh-CN: 清单列出的签名都不是官方签名. */
    UNOFFICIAL_SIGNER(PluginAction.REJECTED),

    DESELECTED(PluginAction.EXCLUDED),
}

/**
 * The package a plugin step installs: [entry] is the zip entry of the pack for [PluginAction.INSTALL], null for a
 * download; [abi] is the ABI chosen for a download (null for a package without native code or of the pack).
 * zh-CN: 插件步骤要安装的安装包: [PluginAction.INSTALL] 时 [entry] 为包内 zip 条目, 下载时为 null; [abi] 为下载所选的 ABI (没有原生代码
 * 或包内安装包时为 null).
 */
data class PluginTarget(
    val versionCode: Long,
    val versionName: String,
    val entry: String?,
    val sha256: String?,
    val sizeBytes: Long?,
    val abi: String?,
)

/**
 * The plan of one plugin: [action] for [reason], the package to install ([target], for installing actions), the
 * official version installed now, the newest version of the index when it is newer than what the device will have
 * ([latest], D11), and for a retired package name the package that replaces it ([replacement]).
 * zh-CN: 一个插件的计划: 因 [reason] 而 [action], 要安装的安装包 ([target], 仅安装类处理), 当前已安装的官方版本, 索引最新版比设备上
 * 将有的版本更新时为该版本 ([latest], D11), 已退役包名时为替代它的包名 ([replacement]).
 */
data class PluginStep(
    val packageName: String,
    val title: String,
    val action: PluginAction,
    val reason: PluginReason,
    val packVersionCode: Long,
    val packVersionName: String,
    val installedVersionCode: Long?,
    val target: PluginTarget?,
    val latest: CompanionPackPlanner.IndexRelease?,
    val replacement: String?,
) {
    /** True when the step replaces an older installed version. zh-CN: 替换已安装的旧版本时为 true. */
    val isUpdate: Boolean
        get() = action.installs && installedVersionCode != null
}

/**
 * The settings: imported through the existing import (T4, T8) unless the pack has none or the user left them out;
 * the categories are chosen there.
 * zh-CN: 设置: 经现有导入流程导入 (T4, T8), 包内没有或用户取消时不导入; 分类在导入流程中勾选.
 */
data class SettingsStep(val action: Action, val settings: CompanionPackManifest.Settings?) {
    enum class Action { IMPORT, NOT_IN_PACK, EXCLUDED }
}

/**
 * The permissions (D14): [preselect] are the ids of the pack this device's permission wizard offers, in the order of
 * the pack; [unsupported] the others (another ROM, a newer version); [accessibilityService] tells whether to turn the
 * accessibility service on. [included] is false when the pack has none or the user left them out.
 * zh-CN: 权限 (D14): [preselect] 为包内且本机权限向导提供的条目 id (按包内顺序); [unsupported] 为其他条目 (其他 ROM, 更新的版本);
 * [accessibilityService] 表示是否开启无障碍服务. 包内没有或用户取消时 [included] 为 false.
 */
data class PermissionsStep(val included: Boolean, val preselect: List<String>, val unsupported: List<String>, val accessibilityService: Boolean)

/** What happens to a file (D13, R6). zh-CN: 对一个文件的处理 (D13, R6). */
enum class FileAction {
    /** No such file: write it. zh-CN: 不存在, 写入. */
    WRITE,

    /** A file of that path exists and the policy is overwrite: it goes to the trash first. zh-CN: 已存在且策略为覆盖, 旧文件先进回收站. */
    OVERWRITE,

    /** A file of that path exists and the policy is skip. zh-CN: 已存在且策略为跳过. */
    SKIP_EXISTING,

    /** A directory of that path exists, or a file where a directory of the path should be: not written. zh-CN: 路径被目录或文件占用, 不写. */
    CONFLICT,

    /** The user left the files out. zh-CN: 用户取消了文件部分. */
    EXCLUDED,
}

data class FileStep(val path: String, val sizeBytes: Long, val action: FileAction)

/**
 * The AutoJs6 of the pack compared with the running one: an apply on the device does not install it (T18 belongs to
 * the command line tool); the overview only tells.
 * zh-CN: 包内 AutoJs6 与当前运行的比较: 设备内应用不安装它 (T18 属于命令行工具), 概览页只作说明.
 */
data class HostNote(
    val packVersionCode: Long,
    val packVersionName: String,
    val runningVersionCode: Long,
    val embedded: Boolean,
    val otherPackage: Boolean,
) {
    val packIsNewer: Boolean
        get() = packVersionCode > runningVersionCode
}
