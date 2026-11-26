package org.autojs.autojs.core.plugin.center.wizard

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginAbiUtils
import org.autojs.autojs.core.plugin.center.PluginAuthorizedState
import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnabledState
import org.autojs.autojs.core.plugin.center.PluginHostRequirementPolicy
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.core.plugin.center.PluginCenterProcessLogger
import org.autojs.autojs.core.plugin.center.PluginIndexEntry
import org.autojs.autojs.core.plugin.center.PluginIndexFetchIssue
import org.autojs.autojs.core.plugin.center.PluginIndexFetchIssueText
import org.autojs.autojs.core.plugin.center.PluginIndexRepository
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginInProcessCatalog
import org.autojs.autojs.core.plugin.center.PluginInstalledIconResolver
import org.autojs.autojs.core.plugin.center.PluginNativeAlignmentPolicy
import org.autojs.autojs.core.plugin.nativealign.NativePageSize
import org.autojs.autojs.util.AndroidUtils
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import java.io.File

/**
 * Builds the wizard rows from the official plugin index. The cached index is
 * preferred; the network is only consulted when the cache is missing or does
 * not know every catalog package.
 *
 * zh-CN: 根据官方插件索引构建向导行. 优先使用缓存索引;
 * 仅当缓存缺失或缺少目录中的包时才访问网络.
 */
object PluginInstallWizardLoader {

    private const val TAG = "PluginInstallWizard"

    private val indexRepo = PluginIndexRepository()

    sealed interface Result {
        /** [warning] carries the online fetch failure when cached entries had to be used instead. */
        data class Success(val items: List<PluginInstallWizardItem>, val warning: String? = null) : Result
        /** [message] is the whole text to show, hosts tried included. zh-CN: [message] 是要显示的完整文字, 含已尝试的域名. */
        data class Failure(val message: String) : Result
    }

    suspend fun load(context: Context): Result = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val sources = setOf(PluginIndexSource.OFFICIAL)

        var entries = runCatching { indexRepo.getCachedIndex(appContext, sources) }
            .onFailure { if (it is CancellationException) throw it }
            .getOrElse { emptyList() }

        var failureMessage: String? = null
        val issues = mutableListOf<PluginIndexFetchIssue>()
        if (needsOnlineIndex(entries)) {
            PluginCenterProcessLogger.i("Plugin install wizard fetches the online index (cached entries: ${entries.size}).")
            runCatching {
                indexRepo.fetchOnlineIndex(appContext, forceRefresh = false, enabledSources = sources, onIssue = { issues += it })
            }
                .onSuccess { fetched -> if (fetched.isNotEmpty()) entries = fetched }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    failureMessage = error.message ?: error.toString()
                    Log.w(TAG, "fetchOnlineIndex failed: $failureMessage")
                }
            if (failureMessage == null && issues.isNotEmpty()) {
                failureMessage = issues.joinToString("; ") { it.message }
            }
        }

        if (entries.isEmpty()) {
            // Name every host tried with its exception type or HTTP status instead of a bare "unavailable" (feedback-680 P1.1).
            // zh-CN: 列出每个已尝试的域名及其异常类型或 HTTP 状态, 不再只显示 "不可用" (feedback-680 P1.1).
            val message = when {
                issues.any { it.attempts.isNotEmpty() } -> appContext.getString(
                    R.string.text_plugin_install_wizard_index_unavailable_hosts_tried,
                    PluginIndexFetchIssueText.hostLines(appContext, issues),
                )
                else -> appContext.getString(
                    R.string.text_plugin_install_wizard_index_unavailable,
                    failureMessage ?: appContext.getString(R.string.text_unavailable),
                )
            }
            return@withContext Result.Failure(message)
        }

        val packageManager = appContext.packageManager
        val items = buildItems(
            entries = entries,
            isInstalled = { packageName -> packageManager.isPackageInstalled(packageName) },
            deviceAbis = AndroidUtils.deviceFilteredAbiList,
            pageSize = NativePageSize.current(),
            hostVersionCode = BuildConfig.VERSION_CODE.toLong(),
            loadInstalledIcon = { packageName -> packageManager.loadInstalledIcon(appContext, packageName) },
        )
        PluginCenterProcessLogger.i("Plugin install wizard rows built: count=${items.size}.")
        Result.Success(items, warning = failureMessage)
    }

    /** True when the cache is empty or misses at least one catalog package. */
    fun needsOnlineIndex(cachedEntries: List<PluginIndexEntry>): Boolean {
        if (cachedEntries.isEmpty()) return true
        val known = cachedEntries.mapTo(HashSet()) { it.packageName }
        return PluginInstallWizardCatalog.entries.any { it.packageName !in known }
    }

    /**
     * Catalog entries first (catalog order), then any featured official entry the
     * catalog does not know, sorted by title under [PluginInstallWizardCategory.OTHERS].
     * [hostVersionCode] is the versionCode of this AutoJs6; null leaves the AutoJs6 version a plugin needs unchecked.
     * zh-CN: [hostVersionCode] 为当前 AutoJs6 的 versionCode; 为 null 时不检查插件所需的 AutoJs6 版本.
     */
    fun buildItems(
        entries: List<PluginIndexEntry>,
        isInstalled: (String) -> Boolean,
        deviceAbis: Collection<String>,
        pageSize: Long,
        hostVersionCode: Long? = null,
        loadInstalledIcon: (String) -> Drawable? = { null },
    ): List<PluginInstallWizardItem> {
        val entriesByPackage = entries
            .filter { it.source == PluginIndexSource.OFFICIAL }
            .associateBy { it.packageName }

        val catalogItems = PluginInstallWizardCatalog.entries.mapNotNull { catalogEntry ->
            val indexEntry = entriesByPackage[catalogEntry.packageName] ?: return@mapNotNull null
            toItem(
                indexEntry = indexEntry,
                fallbackTitle = catalogEntry.fallbackTitle,
                category = catalogEntry.category,
                inStandard = catalogEntry.inStandard,
                inMinimal = catalogEntry.inMinimal,
                isInstalled = isInstalled,
                deviceAbis = deviceAbis,
                pageSize = pageSize,
                hostVersionCode = hostVersionCode,
                loadInstalledIcon = loadInstalledIcon,
            )
        }

        val extraItems = entriesByPackage.values
            .filter { it.isFeatured && !PluginInstallWizardCatalog.contains(it.packageName) }
            .map { indexEntry ->
                toItem(
                    indexEntry = indexEntry,
                    fallbackTitle = indexEntry.packageName,
                    category = PluginInstallWizardCategory.OTHERS,
                    inStandard = false,
                    inMinimal = false,
                    isInstalled = isInstalled,
                    deviceAbis = deviceAbis,
                    pageSize = pageSize,
                    hostVersionCode = hostVersionCode,
                    loadInstalledIcon = loadInstalledIcon,
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })

        return catalogItems + extraItems
    }

    private fun toItem(
        indexEntry: PluginIndexEntry,
        fallbackTitle: String,
        category: PluginInstallWizardCategory,
        inStandard: Boolean,
        inMinimal: Boolean,
        isInstalled: (String) -> Boolean,
        deviceAbis: Collection<String>,
        pageSize: Long,
        hostVersionCode: Long?,
        loadInstalledIcon: (String) -> Drawable?,
    ): PluginInstallWizardItem {
        val latestRelease = indexEntry.releases.maxByOrNull { it.versionCode }
        val alignment = latestRelease?.nativePageAlignment ?: indexEntry.nativePageAlignment
        val installed = isInstalled(indexEntry.packageName)
        return PluginInstallWizardItem(
            packageName = indexEntry.packageName,
            title = indexEntry.title.takeIf { it.isNotBlank() } ?: fallbackTitle,
            category = category,
            inStandard = inStandard,
            inMinimal = inMinimal,
            isInstalled = installed,
            installedIcon = if (installed && !indexEntry.forceIgnoreLocalIcon) loadInstalledIcon(indexEntry.packageName) else null,
            apkUrl = latestRelease?.apkUrl?.takeIf { it.isNotBlank() },
            apkSha256 = latestRelease?.apkSha256,
            apkSizeBytes = latestRelease?.apkSizeBytes,
            iconUrl = indexEntry.iconUrl?.toString(),
            nightIconUrl = indexEntry.nightIconUrl?.toString(),
            iconBackgroundColor = indexEntry.iconBackgroundColor,
            nightIconBackgroundColor = indexEntry.nightIconBackgroundColor,
            indexEntry = indexEntry,
            isAbiMismatch = PluginAbiUtils.hasMismatchWithDevice(
                indexEntry.supportedAbis, deviceAbis, inProcess = PluginInProcessCatalog.isInProcess(indexEntry.packageName, indexEntry.source),
            ),
            isNativeAlignmentMismatch = PluginNativeAlignmentPolicy.needsWarning(alignment, pageSize),
            isHostVersionTooLow = hostVersionCode != null && PluginHostRequirementPolicy.asksBeforeInstall(
                installed, hostVersionCode, PluginHostRequirementPolicy.ofRelease(indexEntry.requiresHostVersion, latestRelease),
            ),
        )
    }

    /** Read package metadata without binding, waking or changing the state of a plugin. */
    suspend fun loadDetails(context: Context, item: PluginInstallWizardItem): PluginCenterItem = withContext(Dispatchers.IO) {
        val entry = item.indexEntry
        val latest = entry?.releases?.maxByOrNull { it.versionCode }
        val installed = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(item.packageName, 0)
        }.getOrNull()
        val trust = installed?.let { runCatching { PluginTrustManager.resolveTrustInfo(context, item.packageName) }.getOrNull() }
        val authorized = trust?.authorizedState ?: PluginAuthorizedState.REQUIRED
        val enabled = installed != null && authorized != PluginAuthorizedState.REQUIRED &&
            (PluginCenterKeys.PLUGIN_ENABLED.key(item.packageName).storedOrNull()
                ?: PluginDefaultEnabledPolicy.isEnabledByDefault(entry?.engine, authorized))
        val paths = installed?.applicationInfo?.let { listOfNotNull(it.sourceDir) + it.splitSourceDirs.orEmpty() }.orEmpty()
        val versionCode = installed?.let(PackageInfoCompat::getLongVersionCode)
        val installedRelease = entry?.releases?.firstOrNull { it.versionCode == versionCode }
        PluginCenterItem(
            title = item.title,
            packageName = item.packageName,
            versionName = if (installed != null) installed.versionName.orEmpty() else latest?.versionName.orEmpty(),
            versionCode = versionCode ?: latest?.versionCode,
            versionDate = if (installed != null) installedRelease?.versionDate else latest?.versionDate,
            author = entry?.author ?: trust?.developer,
            collaborators = entry?.collaborators.orEmpty(),
            description = item.description,
            instructionHardCoded = entry?.instructionHardCoded,
            instructionMarkdownUrl = entry?.instructionMarkdownUrl,
            packageSize = paths.sumOf { File(it).length() },
            installableApkUrl = item.apkUrl,
            installableApkSha256 = item.apkSha256,
            installableApkSizeBytes = item.apkSizeBytes,
            supportedAbis = entry?.supportedAbis,
            installedAbis = if (installed != null) PluginAbiUtils.parseInstalledApkSupportedAbis(paths) else null,
            icon = item.installedIcon,
            remoteIconUrl = item.iconUrl,
            remoteNightIconUrl = item.nightIconUrl,
            iconBackgroundColor = item.iconBackgroundColor,
            nightIconBackgroundColor = item.nightIconBackgroundColor,
            isInstalled = installed != null,
            isEnabled = installed == null || enabled,
            authorizedState = authorized,
            enabledState = if (enabled) PluginEnabledState.READY else PluginEnabledState.DISABLED,
            isOfficialVerified = trust?.isOfficial == true,
            firstInstallTime = installed?.firstInstallTime,
            lastUpdateTime = installed?.lastUpdateTime,
            source = entry?.source ?: PluginIndexSource.OFFICIAL,
            // So that installing from the details asks first when the plugin needs a higher AutoJs6 version.
            // zh-CN: 使得插件需要更高 AutoJs6 版本时, 从详情安装前会先询问.
            requiresHostVersion = if (installed != null) {
                PluginHostRequirementPolicy.ofInstalled(null, entry?.requiresHostVersion, entry?.releases.orEmpty(), versionCode)
            } else {
                PluginHostRequirementPolicy.ofRelease(entry?.requiresHostVersion, latest)
            },
            hostVersionCode = BuildConfig.VERSION_CODE.toLong(),
        )
    }

    private fun PackageManager.isPackageInstalled(packageName: String): Boolean = runCatching {
        @Suppress("DEPRECATION")
        getPackageInfo(packageName, 0)
        true
    }.getOrDefault(false)

    private fun PackageManager.loadInstalledIcon(context: Context, packageName: String): Drawable? = runCatching {
        @Suppress("DEPRECATION")
        val appInfo = getApplicationInfo(packageName, 0)
        PluginInstalledIconResolver.load(context, appInfo)
    }.getOrNull()

}
