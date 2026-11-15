package org.autojs.autojs.ui.companion.export

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.accessibility.AccessibilityTool
import org.autojs.autojs.core.companion.CompanionFileSelection
import org.autojs.autojs.core.companion.CompanionPack
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPermissionCollector
import org.autojs.autojs.core.companion.CompanionPluginCollector
import org.autojs.autojs.core.plugin.center.InstalledPluginMetadataStore
import org.autojs.autojs.core.plugin.center.InstalledPluginRepository
import org.autojs.autojs.core.plugin.center.PluginAbiUtils
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.autojs.autojs.ui.wizard.permission.PermissionWizardStates
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.BuildConfig
import java.io.File
import java.security.MessageDigest

/**
 * What the export reads from this device (ROADMAP P2.1 - P2.3, T18): the installed packages as
 * [CompanionPluginCollector.Installed] facts, the rows of the permission wizard and the accessibility service (D14),
 * the AutoJs6 package, the device and the working directory. Every call may block (package manager, files, a shell
 * for Root); call them off the main thread. Device scripts call them as well (`tools/companion/device/`).
 *
 * zh-CN: 导出从本机读取的内容 (ROADMAP P2.1 - P2.3, T18): 已安装的包 ([CompanionPluginCollector.Installed] 事实), 权限向导的各行与无障碍服务
 * (D14), AutoJs6 安装包, 设备与工作目录. 每个调用都可能阻塞 (包管理器, 文件, Root 检查的 shell), 须在主线程之外调用. 设备脚本同样调用它们
 * (`tools/companion/device/`).
 */
object CompanionExportSources {

    /**
     * The AutoJs6 package (T18): its base APK, whether it is installed with split APKs (then it cannot be carried), the
     * ABIs it packages and its signers.
     * zh-CN: AutoJs6 安装包 (T18): 基础 APK, 是否以分包安装 (此时不能携带), 所含 ABI 与签名摘要.
     */
    data class HostApk(
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val path: String?,
        val sizeBytes: Long,
        val split: Boolean,
        val abis: List<String>,
        val signerSha256: List<String>,
    ) {
        val carriable: Boolean get() = !split && path != null && sizeBytes > 0
    }

    /**
     * The installed official plugins the export offers (P2.1): every installed package that is a plugin
     * ([CompanionPluginCollector.isPlugin]: a plugin service, the catalog of the install wizard, or the official prefix),
     * with its signers, version, base APK, splits, ABIs, minSdk and the minimum AutoJs6 version known to Plugin Center.
     * zh-CN: 导出提供的已安装官方插件 (P2.1): 每个属于插件的已安装包 (插件服务, 插件安装向导的目录, 或官方前缀), 以及其签名, 版本, 基础 APK,
     * 分包, ABI, minSdk 与插件中心已知的最低 AutoJs6 版本.
     */
    @JvmStatic
    fun installedPlugins(context: Context): CompanionPluginCollector.Result {
        val app = context.applicationContext
        val discovered = runCatching {
            runBlocking(Dispatchers.IO) { InstalledPluginRepository().discoverInstalledSnapshot(app) }
        }.getOrDefault(emptyList()).associateBy { it.packageName }
        val metadata = runCatching { InstalledPluginMetadataStore.readAll(app) }.getOrDefault(emptyMap())
        val pm = app.packageManager
        val candidates = installedPackages(pm).mapNotNull { info ->
            val packageName = info.packageName
            val isPlugin = CompanionPluginCollector.isPlugin(packageName, packageName in discovered, PluginInstallWizardCatalog.contains(packageName))
            if (!isPlugin && packageName != app.packageName) return@mapNotNull null
            val appInfo = info.applicationInfo ?: return@mapNotNull null
            val discovery = discovered[packageName]
            val versionCode = versionCodeOf(info)
            val apk = appInfo.sourceDir?.let(::File)
            val splits = appInfo.splitSourceDirs?.size ?: 0
            val cached = metadata[packageName]?.takeIf { it.versionCode == versionCode && it.lastUpdateTime == info.lastUpdateTime }
            CompanionPluginCollector.Installed(
                packageName = packageName,
                title = discovery?.title?.takeIf { it.isNotBlank() } ?: runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(packageName),
                versionCode = versionCode,
                versionName = info.versionName.orEmpty(),
                signerSha256 = signersOf(info),
                isPlugin = isPlugin,
                apkPath = apk?.path,
                apkSizeBytes = apk?.takeIf { it.canRead() }?.length() ?: 0L,
                splitCount = splits,
                abis = discovery?.installedAbis ?: PluginAbiUtils.parseInstalledApkSupportedAbis(listOfNotNull(appInfo.sourceDir) + appInfo.splitSourceDirs.orEmpty()),
                minSdk = appInfo.minSdkVersion.takeIf { it >= 1 },
                requiresHostVersion = discovery?.requiresHostVersion ?: cached?.requiresHostVersion,
            )
        }
        return CompanionPluginCollector.collect(candidates, app.packageName, PluginTrustManager.OFFICIAL_SHA_256)
    }

    @Suppress("DEPRECATION")
    private fun installedPackages(pm: PackageManager): List<PackageInfo> {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getInstalledPackages(flags)
        }
    }

    @Suppress("DEPRECATION")
    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signersOf(info: PackageInfo): List<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures.orEmpty().mapNotNull { runCatching { sha256(it.toByteArray()) }.getOrNull() }.distinct()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    /** The AutoJs6 package of this device (T18). zh-CN: 本机的 AutoJs6 安装包 (T18). */
    @JvmStatic
    @Suppress("DEPRECATION")
    fun hostApk(context: Context): HostApk {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
        val appInfo = context.applicationInfo
        val apk = appInfo.sourceDir?.let(::File)
        return HostApk(
            packageName = context.packageName,
            versionCode = BuildConfig.VERSION_CODE.toLong(),
            versionName = BuildConfig.VERSION_NAME,
            path = apk?.path,
            sizeBytes = apk?.takeIf { it.canRead() }?.length() ?: 0L,
            split = !appInfo.splitSourceDirs.isNullOrEmpty(),
            abis = apk?.let { PluginAbiUtils.parseApkSupportedAbis(it) }.orEmpty().filter(CompanionPack::isAbi),
            signerSha256 = info?.let(::signersOf).orEmpty(),
        )
    }

    /**
     * The rows of the permission wizard on this device, in wizard order (P2.2): visible and granted as the drawer shows
     * them ([PermissionWizardStates]).
     * zh-CN: 本机权限向导的各行, 按向导顺序 (P2.2): 是否显示与是否已授予, 与抽屉一致 ([PermissionWizardStates]).
     */
    @JvmStatic
    fun permissionRows(context: Context): List<CompanionPermissionCollector.Row> {
        val app = context.applicationContext
        return PermissionWizardEntry.entries.map { entry ->
            CompanionPermissionCollector.Row(entry.id, PermissionWizardStates.isVisible(app, entry), PermissionWizardStates.isGranted(app, entry))
        }
    }

    /**
     * Whether the accessibility service of AutoJs6 is enabled in the system settings (the switch of the drawer shows it
     * running, which is the same unless the service is enabled but not bound).
     * zh-CN: 系统设置中是否已启用 AutoJs6 的无障碍服务 (抽屉开关显示运行状态, 除服务已启用但未绑定的情况外两者相同).
     */
    @JvmStatic
    fun accessibilityEnabled(context: Context): Boolean = runCatching { AccessibilityTool(context.applicationContext).hasService() }.getOrDefault(false)

    /** The device of the export. zh-CN: 导出所在的设备. */
    @JvmStatic
    fun device(): CompanionPackManifest.Device = CompanionPackManifest.Device(
        Build.MODEL.orEmpty().ifBlank { "unknown" },
        Build.VERSION.SDK_INT,
        Build.SUPPORTED_ABIS.orEmpty().filter(CompanionPack::isAbi).distinct(),
    )

    /** The working directory as a [CompanionFileSelection.Node]. zh-CN: 工作目录对应的 [CompanionFileSelection.Node]. */
    @JvmStatic
    fun workingDirectory(): CompanionFileSelection.FileNode = CompanionFileSelection.FileNode(File(WorkingDirectoryUtils.path))
}
