package org.autojs.autojs.core.plugin.explorer

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.autojs.core.plugin.PluginAutoWake
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginResourceResolver
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ACTION_OUTDATED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.ACTION_UNAVAILABLE
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.PLUGIN_DISABLED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.PLUGIN_NOT_AUTHORIZED
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason.TARGET_UNREADABLE
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveSessionConnection
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveOpenInteractionException
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveOpenRequestOptions
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveOpenRemoteFailure
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveVolumeSource
import org.autojs.autojs.core.plugin.explorer.archive.archiveOpenInteractionForServiceError
import org.autojs.autojs.core.plugin.autojs4.AutoJs4Comparison
import org.autojs.autojs.core.plugin.xlsx.XlsxOdsSupport
import org.autojs.autojs.model.script.Scripts
import org.autojs.autojs.runtime.api.Mime
import org.autojs.autojs.ui.autojs4.AutoJs4RuntimePluginUi
import org.autojs.autojs.ui.explorer.ExplorerPdfSearchableUi
import org.autojs.autojs.ui.explorer.ExplorerPluginActionProvider
import org.autojs.plugin.common.api.PluginInfo
import org.autojs.plugin.explorer.api.ExplorerActionCapabilityKeys
import org.autojs.plugin.explorer.api.ExplorerActionCatalogKeys
import org.autojs.plugin.explorer.api.ExplorerActionHostEngineIds
import org.autojs.plugin.explorer.api.ExplorerActionPluginIds
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.explorer.api.ExplorerArchiveRequestKeys
import org.autojs.plugin.xlsx.api.XlsxIds
import java.io.File
import java.util.concurrent.atomic.AtomicReference

internal object ExplorerActionRegistry : ExplorerPluginActionProvider {

    private val snapshot = AtomicReference<List<ResolvedExplorerAction>>(emptyList())

    // PackageManager-only fingerprint of the last clean refresh, with the language its titles were resolved in
    // (Q328 (a)). While unchanged, plugin services are not re-bound: binding may spawn plugin processes and starve
    // the UI for hundreds of milliseconds right after the host returns to the foreground.
    // zh-CN: 上次完整刷新的轻量 PackageManager 指纹, 含解析标题所用的语言 (Q328 (a)). 指纹未变化时跳过插件服务重新绑定,
    // 因为绑定可能拉起插件进程, 在宿主回到前台后造成数百毫秒的界面卡顿.
    private val refreshKey = AtomicReference<ExplorerActionRefreshKey?>(null)

    // Packages of the snapshot that serve ods files (the official sheet plugin from 1.1.0 on, plugin roadmap P12.3).
    // zh-CN: 快照中支持 ods 文件的包 (官方表格插件 1.1.0 起, 插件路线图 P12.3).
    private val odsPackages = AtomicReference<Set<String>>(emptySet())

    /**
     * Rebuilds the action snapshot and reports whether consumers must rebind their action
     * references. Discovery and catalog IPC run only when the installed/enabled/authorized
     * plugin set or the host language changed since the last clean refresh; otherwise the
     * existing snapshot stays valid because launches re-validate components and re-bind
     * services on demand.
     *
     * A completed refresh always replaces the backing action objects and may change their
     * titles (a language change). Consumers must therefore rebind after every completed
     * refresh so rows show the current titles; an action held from an older snapshot still
     * launches as long as the current snapshot has the same action
     * ([ExplorerActionSnapshotPolicy.isSameAction], Q328 (a)).
     * zh-CN: 重建动作快照, 并返回消费者是否需要重新绑定动作引用. 只有已安装 / 已启用 / 已授权的插件集合或宿主语言自上次完整刷新后
     * 发生变化时才重新发现并读取 catalog; 否则现有快照仍然有效, 因为启动时会重新校验组件并按需重新绑定服务. 完成的刷新总会替换动作对象,
     * 并可能改变其标题 (语言变化), 因此每次完成刷新后消费者都要重新绑定, 让各行显示当前的标题; 按较早快照持有的动作只要当前快照中有
     * 相同的动作就仍能启动 ([ExplorerActionSnapshotPolicy.isSameAction], Q328 (a)).
     */
    suspend fun refresh(context: Context): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val key = collectRefreshKey(appContext)
        if (!ExplorerActionSnapshotPolicy.needsRefresh(refreshKey.get(), key)) {
            return@withContext false
        }
        var discoveryClean = true
        val resolved = LinkedHashMap<String, ResolvedExplorerAction>()
        // The package that may declare host engine actions (P8.2, Q52 (b)): the one providing the AutoJs4 engine.
        // zh-CN: 可以声明宿主引擎动作的包 (P8.2, Q52 (b)): 提供 AutoJs4 引擎的包.
        val engineProviderPackage = runCatching { AutoJs4RuntimePluginUi.installedPackage(appContext) }.getOrNull()
        ExplorerActionPluginHost.discover(appContext)
            .sortedWith(compareBy({ it.serviceInfo.packageName }, { it.serviceInfo.name }))
            .forEach candidateLoop@{ candidate ->
                val packageName = candidate.serviceInfo.packageName
                // Bindings are woken on demand (PluginAutoWake); a failure of a disabled or unauthorized plugin cannot
                // offer actions anyway, and enabling it changes the refresh stamps.
                // zh-CN: 绑定按需唤醒 (PluginAutoWake); 已停用或未授权插件的失败本就不会提供动作, 而启用它会改变刷新戳.
                if (candidate.error != null && PluginAutoWake.isEligible(appContext, packageName)) discoveryClean = false
                val pluginInfo = candidate.pluginInfo ?: return@candidateLoop
                val advertisedProtocolVersion = resolveProtocolVersion(pluginInfo)
                if (!isAvailablePlugin(appContext, packageName, pluginInfo, advertisedProtocolVersion)) {
                    return@candidateLoop
                }

                runCatching {
                    val catalog = ExplorerActionPluginHost.getActionCatalog(appContext, candidate)
                    val descriptors = ExplorerActionCatalogParser.parse(
                        packageName,
                        catalog,
                        requireNotNull(advertisedProtocolVersion),
                    )
                    // The first-level menu of the plugin (D21 / T24): declared by the catalog, else the plugin's name.
                    // zh-CN: 插件的一级菜单 (D21 / T24): catalog 声明的名称, 否则为插件名.
                    val groupLabel = ExplorerActionCatalogParser.parseMenuGroupLabel(catalog)
                    val catalogVersion = catalog.getInt(ExplorerActionCatalogKeys.PROTOCOL_VERSION, 0)
                    if (ExplorerActionMenuGroupPolicy.isLabelMissing(catalogVersion, descriptors, groupLabel)) {
                        Log.w(TAG, "Explorer Action catalog of $packageName (v$catalogVersion) declares no menuGroupLabel")
                    }
                    val pluginTitle = resolvePluginTitle(appContext, packageName, pluginInfo)
                    val menuGroupTitle = ExplorerActionMenuGroupPolicy.title(
                        resolveMenuGroupLabel(appContext, packageName, groupLabel),
                        pluginTitle,
                        packageName,
                    )
                    descriptors.forEach actionLoop@{ descriptor ->
                        val component = if (ExplorerHostEngineActionPolicy.isHostEngine(descriptor)) {
                            // A host engine action has no Activity; each command is accepted only from its own package
                            // (AutoJs4: the engine's package; 3-Paper PDF D67: the official PDF package).
                            // zh-CN: 宿主引擎动作没有 Activity; 每个命令只接受其所属包的声明 (AutoJs4: 引擎所在包; 3-Paper PDF D67: 官方 PDF 包).
                            if (!ExplorerHostEngineActionPolicy.acceptsPackage(descriptor.id, packageName, engineProviderPackage)) {
                                Log.w(TAG, "Explorer Action ${descriptor.id} of $packageName: host engine actions are not accepted from this package")
                                return@actionLoop
                            }
                            ComponentName(packageName, candidate.serviceInfo.name)
                        } else {
                            ExplorerActionLauncher.resolveAndValidateActivity(
                                context = appContext,
                                packageName = packageName,
                                activityClassName = descriptor.activityClassName,
                            ) ?: return@actionLoop
                        }
                        val label = resolveActionLabel(appContext, packageName, descriptor) ?: return@actionLoop
                        val menuTitle = ExplorerActionCatalogPolicy.sanitizeDisplayText(
                            label,
                            ExplorerActionProtocol.MAX_LABEL_LENGTH,
                        ) ?: return@actionLoop
                        val key = "$packageName:${descriptor.id}"
                        resolved.putIfAbsent(
                            key,
                            ResolvedExplorerAction(
                                packageName = packageName,
                                component = component,
                                actionLabel = label,
                                menuTitle = menuTitle,
                                descriptor = descriptor,
                                pluginTarget = candidate,
                                pluginTitle = pluginTitle,
                                menuGroupTitle = menuGroupTitle,
                            ),
                        )
                    }
                }.onFailure { error ->
                    discoveryClean = false
                    Log.w(TAG, "Failed to load Explorer Action catalog from $packageName", error)
                }
            }
        val next = resolved.values.sortedWith(
            compareByDescending<ResolvedExplorerAction> { it.descriptor.priority }
                .thenBy { it.packageName }
                .thenBy { ExplorerHostEngineActionPolicy.commandOrder(it.descriptor) }
                .thenBy { it.descriptor.id }
        )
        // A refresh with failed candidates keeps the fingerprint unset so the next call retries.
        // zh-CN: 存在失败候选的刷新不记录指纹, 下一次调用会重试.
        val odsDeclared = next.mapTo(linkedSetOf(), ResolvedExplorerAction::packageName)
            .filter { it == XlsxIds.DEFAULT_PACKAGE_NAME }
            .filterTo(linkedSetOf()) { packageName ->
                XlsxOdsSupport.refresh(appContext, packageName)
                XlsxOdsSupport.declared(appContext, packageName)
            }
        refreshKey.set(key.takeIf { discoveryClean })
        odsPackages.set(odsDeclared)
        snapshot.set(next)
        true
    }

    /**
     * The fingerprint of the snapshot: the language plugin titles resolve in now and the stamps of the services.
     * zh-CN: 快照的指纹: 当前解析插件标题所用的语言与各服务的指纹.
     */
    private fun collectRefreshKey(context: Context): ExplorerActionRefreshKey? = runCatching {
        val language = PluginResourceResolver.currentLocale().toLanguageTag()
        val packageManager = context.packageManager
        val intent = Intent(ExplorerActionPluginHost.ACTION_EXPLORER_ACTION).apply {
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        }
        val services = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentServices(intent, 0)
        }
        services.mapNotNull { it.serviceInfo }
            .map { serviceInfo ->
                val packageName = serviceInfo.packageName
                val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(packageName, 0)
                }
                ExplorerActionRefreshStamp(
                    packageName = packageName,
                    serviceName = serviceInfo.name,
                    versionCode = PackageInfoCompat.getLongVersionCode(packageInfo),
                    lastUpdateTime = packageInfo.lastUpdateTime,
                    enabled = PluginEnableStore.isEnabled(context, packageName, true),
                    authorized = PluginTrustManager.isAuthorized(context, packageName),
                )
            }
            .sortedWith(compareBy({ it.packageName }, { it.serviceName }))
            .let { stamps -> ExplorerActionRefreshKey(language, stamps) }
    }.getOrNull()

    override fun actionsFor(
        surface: ExplorerSurface,
        entryPoint: ExplorerActionEntryPoint,
        items: List<ExplorerItem>,
    ): List<ResolvedExplorerAction> {
        return matchingActionsFor(items).filter { action ->
            ExplorerActionPolicy.allows(surface, entryPoint, action.descriptor)
        }
    }

    /**
     * Every action of the file and directory menus, whatever the target (D21): for the menu layout, which does not
     * depend on the row ([ExplorerActionMenuGroupPolicy.isFileMenuAction]).
     * zh-CN: 文件菜单与目录菜单的全部动作, 不论目标 (D21): 供不依赖具体行的菜单布局使用.
     */
    override fun fileMenuActions(): List<ResolvedExplorerAction> =
        snapshot.get().filter { ExplorerActionMenuGroupPolicy.isFileMenuAction(it.descriptor) }

    private fun matchingActionsFor(items: List<ExplorerItem>): List<ResolvedExplorerAction> {
        if (items.isEmpty() || items.size > ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST) return emptyList()
        if (!targetsShareCanonicalParent(items)) return emptyList()
        val targets = items.map { item -> targetFor(item) ?: return emptyList() }
        return matchingActionsForTargets(targets)
    }

    internal fun matchingActionsForFile(file: File): List<ResolvedExplorerAction> {
        val source = runCatching { file.canonicalFile }.getOrNull() ?: return emptyList()
        if (!source.isFile || !source.canRead() || source.parentFile == null) return emptyList()
        return matchingActionsForTargets(
            listOf(
                ExplorerActionTarget(
                    mimeType = Mime.fromFileOrWildcard(source.path),
                    extension = source.extension,
                    kind = ExplorerActionValues.TARGET_FILE,
                    fileName = source.name,
                ),
            ),
        )
    }

    private fun matchingActionsForTargets(
        targets: List<ExplorerActionTarget>,
    ): List<ResolvedExplorerAction> {
        val actions = snapshot.get()
        val odsDeclared = odsPackages.get()
        val matchingIdsByPackage = actions.groupBy(ResolvedExplorerAction::packageName).mapValues {
            (packageName, packageActions) ->
            ExplorerActionMatchingPolicy.matchingActionIds(
                odsDeclared = packageName in odsDeclared,
                packageName = packageName,
                descriptors = packageActions.map(ResolvedExplorerAction::descriptor),
                targets = targets.map { target ->
                    if (target.kind != ExplorerActionValues.TARGET_FILE) target else target.copy(
                        mimeType = ExplorerM3uPlaylistPolicy.resolveMimeType(
                            packageName, target.extension, target.mimeType,
                        ),
                    )
                },
            )
        }
        return actions.filter { action ->
            action.descriptor.id in matchingIdsByPackage[action.packageName].orEmpty()
        }
    }

    private fun targetsShareCanonicalParent(items: List<ExplorerItem>): Boolean {
        var commonParent: File? = null
        items.forEach { item ->
            val parent = runCatching {
                File(item.path).canonicalFile.parentFile?.canonicalFile
            }.getOrNull() ?: return false
            if (commonParent == null) {
                commonParent = parent
            } else if (parent != commonParent) {
                return false
            }
        }
        return commonParent != null
    }

    private fun targetFor(item: ExplorerItem): ExplorerActionTarget? {
        val file = File(item.path)
        if (!file.canRead()) return null
        return when {
            file.isFile -> {
                val targetType = ExplorerActionTargetTypePolicy.resolve(
                    type = item.type,
                    fallbackMimeType = Mime.fromFileOrWildcard(file.path),
                    rawExtension = file.extension,
                )
                ExplorerActionTarget(
                    mimeType = targetType.mimeType,
                    extension = targetType.extension,
                    kind = org.autojs.plugin.explorer.api.ExplorerActionValues.TARGET_FILE,
                    fileName = file.name,
                )
            }
            file.isDirectory -> ExplorerActionTarget(
                mimeType = DIRECTORY_MIME_TYPE,
                extension = "",
                kind = org.autojs.plugin.explorer.api.ExplorerActionValues.TARGET_DIRECTORY,
            )
            else -> null
        }
    }

    override fun launch(
        context: Context,
        surface: ExplorerSurface,
        entryPoint: ExplorerActionEntryPoint,
        items: List<ExplorerItem>,
        action: ResolvedExplorerAction,
    ): Result<Unit> {
        if (action.descriptor.presentation == ExplorerActionValues.PRESENTATION_HOST_EXPLORER) {
            return Result.failure(
                ExplorerActionArgumentException(ACTION_UNAVAILABLE, "Explorer Action requires host presentation: ${action.descriptor.id}"),
            )
        }
        if (!ExplorerActionPolicy.allows(surface, entryPoint, action.descriptor)) {
            return Result.failure(
                ExplorerActionArgumentException(ACTION_UNAVAILABLE, "Explorer Action is not allowed on $surface from $entryPoint"),
            )
        }
        // An action of a menu built before the last refresh (new titles after a language change, a new discovery
        // handle) still launches; the current snapshot's object is launched in its place (Q328 (a)).
        // zh-CN: 上次刷新之前建立的菜单中的动作 (语言变化后标题不同, 发现句柄是新的) 仍可启动, 启动的是当前快照中的对应对象 (Q328 (a)).
        val current = ExplorerActionSnapshotPolicy.currentOf(action, matchingActionsFor(items))
            ?: return Result.failure(
                ExplorerActionStateException(ACTION_OUTDATED, "Explorer Action no longer matches the target: ${action.descriptor.id}"),
            )
        if (!PluginEnableStore.isEnabled(context, current.packageName, true)) {
            return Result.failure(
                ExplorerActionStateException(PLUGIN_DISABLED, "Explorer Action plugin is disabled: ${current.packageName}"),
            )
        }
        if (!PluginTrustManager.isAuthorized(context, current.packageName)) {
            return Result.failure(
                ExplorerActionStateException(PLUGIN_NOT_AUTHORIZED, "Explorer Action plugin is not authorized: ${current.packageName}"),
            )
        }
        if (ExplorerHostEngineActionPolicy.isHostEngine(current.descriptor)) {
            return runHostEngineAction(context, items, current)
        }
        return ExplorerActionLauncher.launch(context, surface, items, current)
    }

    /**
     * Runs a host engine action (P8.2, Q52 (b)): the action id names the host command, the same code the host's own
     * AutoJs4 items run, or the dialog of "Make searchable PDF" (3-Paper PDF D67); no plugin Activity starts.
     * zh-CN: 运行宿主引擎动作 (P8.2, Q52 (b)): 动作 id 即宿主命令, 与宿主自己的 AutoJs4 项运行同一段代码, 或 "生成可搜索 PDF" 的对话框 (3-Paper PDF D67);
     * 不启动插件 Activity.
     */
    private fun runHostEngineAction(context: Context, items: List<ExplorerItem>, action: ResolvedExplorerAction): Result<Unit> = runCatching {
        val file = File(items.single().path)
        when (action.descriptor.id) {
            ExplorerActionHostEngineIds.AUTOJS4_RUN -> {
                Scripts.runWithAutoJs4(context, file)
            }
            ExplorerActionHostEngineIds.AUTOJS4_COMPARE -> AutoJs4Comparison.start(context, file)
            ExplorerActionHostEngineIds.PDF_MAKE_SEARCHABLE -> ExplorerPdfSearchableUi.show(context, file)
            else -> throw ExplorerActionArgumentException(ACTION_UNAVAILABLE, "Unknown host engine action: ${action.descriptor.id}")
        }
        Unit
    }

    override suspend fun openArchive(
        context: Context,
        surface: ExplorerSurface,
        entryPoint: ExplorerActionEntryPoint,
        item: ExplorerItem,
        action: ResolvedExplorerAction,
        options: ExplorerArchiveOpenRequestOptions,
    ): ExplorerArchiveSessionConnection = openingExplorerArchiveSession {
        requireExplorerAction(action.descriptor.presentation == ExplorerActionValues.PRESENTATION_HOST_EXPLORER, ACTION_UNAVAILABLE) {
            "Explorer Action does not provide a host archive session"
        }
        requireExplorerAction(ExplorerActionPolicy.allows(surface, entryPoint, action.descriptor), ACTION_UNAVAILABLE) {
            "Explorer Action is not allowed on $surface from $entryPoint"
        }
        // As in launch: the current snapshot's object stands in for an action held from an older one (Q328 (a)).
        // zh-CN: 与 launch 相同: 用当前快照中的对应对象代替按较早快照持有的动作 (Q328 (a)).
        val current = ExplorerActionSnapshotPolicy.currentOf(action, matchingActionsFor(listOf(item)))
            ?: throw ExplorerActionArgumentException(ACTION_OUTDATED, "Explorer Action no longer matches the target: ${action.descriptor.id}")
        checkExplorerAction(PluginEnableStore.isEnabled(context, current.packageName, true), PLUGIN_DISABLED) {
            "Explorer Action plugin is disabled: ${current.packageName}"
        }
        checkExplorerAction(PluginTrustManager.isAuthorized(context, current.packageName), PLUGIN_NOT_AUTHORIZED) {
            "Explorer Action plugin is not authorized: ${current.packageName}"
        }

        val source = File(item.path).canonicalFile
        requireExplorerAction(source.isFile && source.canRead(), TARGET_UNREADABLE) { "Archive source is not a readable file: ${item.name}" }
        val request = Bundle().apply {
            putString(
                ExplorerArchiveRequestKeys.DISPLAY_NAME,
                item.name.take(ExplorerActionProtocol.MAX_ARCHIVE_DISPLAY_NAME_LENGTH),
            )
            putLong(ExplorerArchiveRequestKeys.SIZE, source.length())
            putLong(ExplorerArchiveRequestKeys.LAST_MODIFIED, item.lastModified())
        }
        val requestPassword = options.passwordChars()
        var volumeSource: ExplorerArchiveVolumeSource? = null
        try {
            if (current.descriptor.protocolVersion >= ARCHIVE_VOLUME_PROTOCOL_VERSION) {
                volumeSource = ExplorerArchiveVolumeSource.create(
                    source = source,
                    expectedUid = current.pluginTarget.serviceInfo.applicationInfo.uid,
                )
                volumeSource?.let { sourceProvider ->
                    request.putBinder(
                        ExplorerArchiveRequestKeys.VOLUME_SOURCE_BINDER,
                        sourceProvider.asBinder(),
                    )
                }
            }
            requestPassword?.let { password ->
                request.putCharArray(ExplorerArchiveRequestKeys.PASSWORD, password)
            }
            ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                val leased = try {
                    ExplorerActionPluginHost.openArchive(
                        context = context.applicationContext,
                        target = current.pluginTarget,
                        source = descriptor,
                        request = request,
                        protocolVersion = current.descriptor.protocolVersion,
                    )
                } catch (error: ExplorerArchiveOpenRemoteFailure) {
                    val interaction = archiveOpenInteractionForServiceError(
                        current.descriptor.protocolVersion,
                        error.errorCode,
                    ) ?: throw error
                    throw ExplorerArchiveOpenInteractionException(
                        interactionKind = interaction,
                        message = error.message
                            ?.replace(Regex("[\\p{Cc}\\p{Cf}]+"), " ")
                            ?.trim()
                            ?.take(ExplorerActionProtocol.MAX_ARCHIVE_OPERATION_MESSAGE_LENGTH)
                            ?.takeIf(String::isNotEmpty)
                            ?: "Archive password is required",
                        cause = error,
                    )
                }
                ExplorerArchiveSessionConnection.create(
                    context = context,
                    pluginPackageName = current.packageName,
                    pluginUid = current.pluginTarget.serviceInfo.applicationInfo.uid,
                    protocolVersion = current.descriptor.protocolVersion,
                    remote = leased.value,
                    bindingLease = leased.bindingLease,
                    sourcePath = source.path,
                    volumeSource = volumeSource,
                ).also { volumeSource = null }
            }
        } finally {
            request.getCharArray(ExplorerArchiveRequestKeys.PASSWORD)?.fill('\u0000')
            request.remove(ExplorerArchiveRequestKeys.PASSWORD)
            request.remove(ExplorerArchiveRequestKeys.VOLUME_SOURCE_BINDER)
            requestPassword?.fill('\u0000')
            volumeSource?.close()
        }
    }

    private fun isAvailablePlugin(
        context: Context,
        packageName: String,
        pluginInfo: PluginInfo,
        advertisedProtocolVersion: Long?,
    ): Boolean {
        if (pluginInfo.engine != ExplorerActionPluginIds.ENGINE) return false
        if (!PluginEnableStore.isEnabled(context, packageName, true)) return false
        if (!PluginTrustManager.isAuthorized(context, packageName)) return false
        val requiresHostVersion = PluginCapabilityResolver.resolveRequiresHostVersion(pluginInfo.capabilities)
        if (!ExplorerActionAvailabilityPolicy.isHostVersionCompatible(
                org.autojs.autojs6.BuildConfig.VERSION_CODE.toLong(),
                requiresHostVersion,
            )
        ) {
            return false
        }
        if (!ExplorerActionAvailabilityPolicy.isProtocolSupported(advertisedProtocolVersion)) {
            return false
        }
        return ExplorerActionAvailabilityPolicy.isAbiCompatible(
            pluginInfo.supportedAbis?.asList(),
            Build.SUPPORTED_ABIS.asList(),
        )
    }

    @Suppress("DEPRECATION")
    private fun resolveProtocolVersion(pluginInfo: PluginInfo): Long? = pluginInfo.capabilities
        ?.get(ExplorerActionCapabilityKeys.PROTOCOL_VERSION)
        ?.let(PluginCapabilityResolver::coerceLong)

    /**
     * The display name of a plugin: its `plugin_name` string where it declares one (AutoJs4 Runtime, whose `app_name`
     * the bundled AutoJs4 libraries set to "Auto.js"), else `app_name`, else the name in its [PluginInfo].
     * zh-CN: 插件的显示名: 声明了 `plugin_name` 字符串时用它 (AutoJs4 Runtime, 其 `app_name` 被内置的 AutoJs4 库设为 "Auto.js"),
     * 否则用 `app_name`, 再否则用其 [PluginInfo] 中的名称.
     */
    private fun resolvePluginTitle(context: Context, packageName: String, pluginInfo: PluginInfo): String {
        val fallback = PluginResourceResolver.resolveStringValue(context, packageName, pluginInfo.name)
        return sequenceOf("plugin_name", "app_name").firstNotNullOfOrNull { name ->
            PluginResourceResolver.resolve(context, packageName, name to PluginResourceResolver.ResType.STRING)
                ?.let { ExplorerActionCatalogPolicy.sanitizeDisplayText(it) }
        } ?: fallback?.let { ExplorerActionCatalogPolicy.sanitizeDisplayText(it) } ?: packageName
    }

    private fun resolveMenuGroupLabel(
        context: Context,
        packageName: String,
        label: ExplorerActionMenuGroupPolicy.Label?,
    ): String? {
        label ?: return null
        return label.resourceName?.let { resourceName ->
            PluginResourceResolver.resolve(
                context = context,
                packageName = packageName,
                identifier = resourceName to PluginResourceResolver.ResType.STRING,
                fallback = label.fallback,
            )
        } ?: label.fallback
    }

    private fun resolveActionLabel(
        context: Context,
        packageName: String,
        descriptor: ExplorerActionDescriptor,
    ): String? {
        return descriptor.labelResourceName?.let { resourceName ->
            PluginResourceResolver.resolve(
                context = context,
                packageName = packageName,
                identifier = resourceName to PluginResourceResolver.ResType.STRING,
                fallback = descriptor.labelFallback,
            )
        }?.let { ExplorerActionCatalogPolicy.sanitizeDisplayText(it) }
            ?: ExplorerActionCatalogPolicy.sanitizeDisplayText(descriptor.labelFallback)
    }

    private const val TAG = "ExplorerActionRegistry"
    private const val DIRECTORY_MIME_TYPE = "inode/directory"
    private const val ARCHIVE_VOLUME_PROTOCOL_VERSION = 12
}
