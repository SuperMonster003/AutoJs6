package org.autojs.autojs.ui.companion.apply

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.companion.CompanionPack
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPackPlanner
import org.autojs.autojs.core.companion.CompanionPlan
import org.autojs.autojs.core.companion.CompanionRetiredPackages
import org.autojs.autojs.core.companion.PluginStep
import org.autojs.autojs.core.plugin.center.PluginIndexEntry
import org.autojs.autojs.core.plugin.center.PluginIndexRelease
import org.autojs.autojs.core.plugin.center.PluginIndexRepository
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.installer.InstallerPluginHost
import org.autojs.autojs.permission.AllFilesAccessPermission
import org.autojs.autojs.ui.companion.export.CompanionExportSources
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.BuildConfig
import org.autojs.plugin.installer.api.InstallerContract
import java.io.File
import java.security.MessageDigest

/**
 * What the apply of a companion pack reads from this device to plan (docs/companion/ROADMAP.md P3.2 / P3.3, T23): the
 * device, the installed packages of the names of the pack's plugins with their signers, the install capability (3-Setup
 * Installer and its authorizers, T7 / D10), a snapshot of the official index (cached, online when the pack needs it or
 * "Use the latest versions" is on, D11), what the paths of the pack's files are now in the working directory, the
 * free cache, the permission rows and the accessibility service. [load] blocks; it runs on [Dispatchers.IO].
 *
 * zh-CN: 应用伴生包为生成计划从本机读取的内容 (ROADMAP P3.2 / P3.3, T23): 设备, 与包内插件同名的已安装包及其签名, 安装能力 (3-Setup Installer 及其授权方式,
 * T7 / D10), 官方索引快照 (缓存; 包需要或打开 "改用最新版" 时联网, D11), 包内文件路径在工作目录中的现状, 缓存可用空间, 权限各行与无障碍服务. [load] 会阻塞,
 * 在 [Dispatchers.IO] 上运行.
 */
internal data class CompanionApplyFacts(
    val device: CompanionPackPlanner.Device,
    val installed: Map<String, CompanionPackPlanner.Installed>,
    val installer: Installer,
    val index: IndexSnapshot,
    val existing: Map<String, CompanionPackPlanner.PathKind>,
    val workingDirectory: File,
    val cacheFreeBytes: Long,
    val storageGranted: Boolean,
    val grantedPermissions: Set<String>,
    val accessibilityOn: Boolean,
) {

    /**
     * 3-Setup Installer on this device: whether it is installed and usable ([available]) and the state of each of its
     * authorizers; [privileged] when one of Shizuku, Root or Dhizuku is usable, so installs need no confirmation (D10).
     * zh-CN: 本机的 3-Setup Installer: 是否已安装并可用 ([available]), 以及各授权方式的状态; Shizuku, Root 或 Dhizuku 之一可用时 [privileged] 为真, 安装无需确认 (D10).
     */
    data class Installer(val installed: Boolean, val available: Boolean, val authorizers: List<Authorizer>) {
        data class Authorizer(val name: String, val available: Boolean, val running: Boolean, val granted: Boolean) {
            val usable: Boolean
                get() = available && granted && (name != InstallerContract.AUTHORIZER_SHIZUKU || running)
        }

        val privileged: Boolean
            get() = available && authorizers.any { it.name != InstallerContract.AUTHORIZER_NONE && it.usable }

        /** The authorizers the user could grant now (available but not granted). zh-CN: 用户现在可以授权的方式 (可用但未授权). */
        val grantable: List<Authorizer>
            get() = if (!available) emptyList() else authorizers.filter { it.name != InstallerContract.AUTHORIZER_NONE && it.available && !it.usable }
    }

    /**
     * The official index for the planner ([index], null offline) and the releases behind it, by package name, to find the
     * download of a step; [online] when fetched now, [failure] when a fetch failed.
     * zh-CN: 供计划器使用的官方索引 ([index], 离线时为 null) 及其背后的发布 (按包名), 用于找到步骤的下载; [online] 表示本次联网取得, [failure] 为联网失败的原因.
     */
    data class IndexSnapshot(
        val index: CompanionPackPlanner.Index?,
        val entries: Map<String, PluginIndexEntry>,
        val online: Boolean,
        val failure: String?,
    ) {
        /** The release a download step installs. zh-CN: 下载步骤要安装的发布. */
        fun releaseOf(step: PluginStep): PluginIndexRelease? {
            val target = step.target ?: return null
            return entries[step.packageName]?.releases?.firstOrNull { it.versionCode == target.versionCode && !it.apkUrl.isNullOrBlank() }
        }
    }

    /** The plan of [manifest] for these facts and [choices] (T23). zh-CN: 由这些事实与 [choices] 生成 [manifest] 的计划 (T23). */
    fun plan(manifest: CompanionPackManifest, choices: CompanionApplyChoices): CompanionPlan = CompanionPackPlanner.plan(
        manifest = manifest,
        device = device,
        installed = installed,
        capability = CompanionPackPlanner.InstallCapability(installer.privileged),
        index = index.index,
        choices = choices.plannerChoices(),
        existing = existing,
        retired = CompanionRetiredPackages.REPLACEMENTS,
    )

    companion object {

        private val repository by lazy { PluginIndexRepository() }

        /**
         * Reads the facts for [manifest]. The index is the cached one unless [online] or the pack has a manifest-only
         * plugin the cache lacks; a failed fetch falls back to the cache (offline when there is none) and is kept in
         * [IndexSnapshot.failure].
         * zh-CN: 读取 [manifest] 所需的事实. 索引取缓存, 除非 [online] 或包内有缓存中没有的仅清单插件; 联网失败时退回缓存 (没有缓存即离线), 原因记在
         * [IndexSnapshot.failure].
         */
        suspend fun load(context: Context, manifest: CompanionPackManifest, online: Boolean): CompanionApplyFacts = withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val rows = CompanionExportSources.permissionRows(app)
            val device = CompanionPackPlanner.Device(
                sdk = Build.VERSION.SDK_INT,
                abis = Build.SUPPORTED_ABIS.orEmpty().filter(CompanionPack::isAbi).distinct(),
                hostPackageName = app.packageName,
                hostVersionCode = BuildConfig.VERSION_CODE.toLong(),
                permissionIds = rows.filter { it.visible }.map { it.id }.toSet(),
            )
            val names = manifest.plugins.map { it.packageName }.toSet() + CompanionPack.INSTALLER_PACKAGE
            val installed = names.mapNotNull { installedOf(app, it) }.associateBy { it.packageName }
            val workingDirectory = File(WorkingDirectoryUtils.path)
            CompanionApplyFacts(
                device = device,
                installed = installed.filterKeys { name -> manifest.plugins.any { it.packageName == name } },
                installer = installer(app, installed[CompanionPack.INSTALLER_PACKAGE] != null),
                index = index(app, manifest, online),
                existing = existing(workingDirectory, manifest.files?.entries.orEmpty()),
                workingDirectory = workingDirectory,
                cacheFreeBytes = runCatching { app.cacheDir.usableSpace }.getOrDefault(0L),
                storageGranted = runCatching { AllFilesAccessPermission(app).has() }.getOrDefault(false),
                grantedPermissions = rows.filter { it.granted }.map { it.id }.toSet(),
                accessibilityOn = CompanionExportSources.accessibilityEnabled(app),
            )
        }

        /** The installer again, after an authorizer was granted (P3.3). zh-CN: 授权之后重新探测安装器 (P3.3). */
        suspend fun installer(context: Context): Installer = withContext(Dispatchers.IO) {
            installer(context.applicationContext, installedOf(context.applicationContext, CompanionPack.INSTALLER_PACKAGE) != null)
        }

        private suspend fun installer(context: Context, installed: Boolean): Installer {
            if (!installed) return Installer(installed = false, available = false, authorizers = emptyList())
            val available = InstallerPluginHost.isAvailable(context)
            if (!available) return Installer(installed = true, available = false, authorizers = emptyList())
            val names = try {
                InstallerPluginHost.authorizers(context)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            val authorizers = names.mapNotNull { name ->
                try {
                    val state = InstallerPluginHost.getAuthorizerState(context, name)
                    Installer.Authorizer(name, state.available, state.running, state.granted)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            return Installer(installed = true, available = true, authorizers = authorizers)
        }

        private suspend fun index(context: Context, manifest: CompanionPackManifest, online: Boolean): IndexSnapshot {
            val sources = setOf(PluginIndexSource.OFFICIAL)
            val cached = runCatching { repository.getCachedIndex(context, sources) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(emptyList())
            val known = cached.mapTo(HashSet()) { it.packageName }
            val needsOnline = online || manifest.plugins.any { it.apk == null && it.packageName !in known }
            var entries = cached
            var failure: String? = null
            var fetched = false
            if (needsOnline && manifest.plugins.isNotEmpty()) {
                try {
                    val list = repository.fetchOnlineIndex(context, forceRefresh = online, enabledSources = sources)
                    if (list.isNotEmpty()) {
                        entries = list
                        fetched = true
                    } else {
                        failure = "The official index is empty"
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                }
            }
            val official = entries.filter { it.source == PluginIndexSource.OFFICIAL }.associateBy { it.packageName }
            val index = if (official.isEmpty()) null else CompanionPackPlanner.Index(
                official.mapValues { (_, entry) ->
                    val abis = entry.supportedAbis.orEmpty().filter(CompanionPack::isAbi)
                    entry.releases.filter { !it.apkUrl.isNullOrBlank() && it.versionCode > 0 }.map { release ->
                        CompanionPackPlanner.IndexRelease(
                            versionCode = release.versionCode,
                            versionName = release.versionName,
                            abis = abis,
                            requiresHostVersion = entry.requiresHostVersion,
                            sizeBytes = release.apkSizeBytes,
                        )
                    }
                },
            )
            return IndexSnapshot(index, official, fetched, failure)
        }

        /** What the paths of [entries] and their directories are now. */
        private fun existing(root: File, entries: List<CompanionPackManifest.FileEntry>): Map<String, CompanionPackPlanner.PathKind> {
            val result = HashMap<String, CompanionPackPlanner.PathKind>()
            entries.forEach { entry ->
                val segments = entry.path.split('/')
                for (i in 1..segments.size) {
                    val path = segments.take(i).joinToString("/")
                    if (path in result) continue
                    val file = File(root, path)
                    when {
                        file.isFile -> result[path] = CompanionPackPlanner.PathKind.FILE
                        file.isDirectory -> result[path] = CompanionPackPlanner.PathKind.DIRECTORY
                        else -> break
                    }
                }
            }
            return result
        }

        /** The installed package [packageName] (version and whether officially signed), or null. zh-CN: 已安装的 [packageName] (版本与是否官方签名), 未安装时为 null. */
        @Suppress("DEPRECATION")
        internal fun installedOf(context: Context, packageName: String): CompanionPackPlanner.Installed? {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val info: PackageInfo = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    pm.getPackageInfo(packageName, flags)
                }
            } catch (_: PackageManager.NameNotFoundException) {
                return null
            } catch (_: Exception) {
                return null
            }
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners else info.signatures
            val signers = signatures.orEmpty().mapNotNull { runCatching { sha256(it.toByteArray()) }.getOrNull() }
            return CompanionPackPlanner.Installed(packageName, versionCode, info.versionName.orEmpty(), official = signers.any { it in PluginTrustManager.OFFICIAL_SHA_256 })
        }

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }
}
