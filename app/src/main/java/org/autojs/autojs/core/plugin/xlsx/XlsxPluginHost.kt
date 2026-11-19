package org.autojs.autojs.core.plugin.xlsx

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.ServiceBindingLease
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.plugin.common.api.PluginInfo
import org.autojs.plugin.xlsx.api.IXlsxPlugin
import org.autojs.plugin.xlsx.api.XlsxActions
import org.autojs.plugin.xlsx.api.XlsxCapabilityKeys
import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.autojs.plugin.xlsx.api.XlsxIds
import java.io.Closeable
import kotlin.coroutines.cancellation.CancellationException

/**
 * Host wrapper of the XLSX Binder contract (3-Tally Sheet roadmap P1.2, D29 / D32, `docs/dev/plugin-xlsx-contract.md`): any
 * package answering the `org.autojs.plugin.XLSX` query with the `xlsx` category, engine and the plugin permission may be
 * selected when it declares a contract version the host understands and a `requiresHostVersion` not below
 * `XlsxIds.REQUIRED_HOST_VERSION_CODE`. The bind flags are those of the EPUB host plus `BIND_ALLOW_ACTIVITY_STARTS` (D32, D58),
 * so the plugin can show its storage permission screen while the host is in the background. A packaged app binds the separate
 * packaged entry instead ([XlsxEntry], roadmap Q20 (b), D60): `XlsxActions.PACKAGED_SERVICE_ACTION` protected by
 * `XlsxActions.PACKAGED_PERMISSION`, as the EPUB host.
 *
 * Every opener reserves a slot of the script's [XlsxHandleRegistry] first (`TOO_MANY_HANDLES` without binding above the limit),
 * opens the handle inside a dedicated binding lease, closes the descriptors it was given after the call (the plugin duplicates
 * what it keeps) and binds the client to the registry; a client opened after the caller was cancelled is closed again.
 * zh-CN: XLSX Binder 契约的宿主封装 (3-Tally Sheet 路线图 P1.2, D29 / D32, `docs/dev/plugin-xlsx-contract.md`): 响应 `org.autojs.plugin.XLSX` 查询且带
 * `xlsx` 类别, 引擎与插件权限的任意包, 只要声明宿主能理解的契约版本, 且 `requiresHostVersion` 不低于 `XlsxIds.REQUIRED_HOST_VERSION_CODE`, 都可被选中.
 * 绑定 flags 同 EPUB 宿主并加上 `BIND_ALLOW_ACTIVITY_STARTS` (D32, D58), 以便宿主在后台时插件能显示存储授权页. 打包应用改为绑定单独的
 * 打包入口 ([XlsxEntry], 路线图 Q20 (b), D60): 由 `XlsxActions.PACKAGED_PERMISSION` 保护的 `XlsxActions.PACKAGED_SERVICE_ACTION`, 同 EPUB 宿主.
 *
 * 每个打开方法先在脚本的 [XlsxHandleRegistry] 中预留名额 (超出上限时不经绑定即报 `TOO_MANY_HANDLES`), 在专用绑定租约内打开句柄, 调用后关闭传入的描述符
 * (插件复制自己要保留的描述符), 再把客户端绑定到注册表; 调用方被取消之后才打开的客户端会被再次关闭.
 */
object XlsxPluginHost {

    const val ACTION_XLSX = XlsxActions.SERVICE_ACTION

    private const val LABEL = "XLSX plugin"

    private val defaultEnabled = PluginDefaultEnabledPolicy.isEnabledByDefault(XlsxIds.ENGINE)

    private val signedHost = createHost(XlsxEntry.SIGNED)

    private val packagedHost = createHost(XlsxEntry.PACKAGED)

    /** Whether [context] belongs to a packaged app (it binds the packaged entry). zh-CN: [context] 是否属于打包应用 (绑定打包入口). */
    internal fun isPackaged(context: Context): Boolean = XlsxEntry.of(context) == XlsxEntry.PACKAGED

    private fun hostFor(context: Context): AidlPluginHost<IXlsxPlugin> = if (isPackaged(context)) packagedHost else signedHost

    private fun createHost(entry: XlsxEntry) = AidlPluginHost(
        action = entry.serviceAction,
        category = XlsxActions.SERVICE_CATEGORY,
        tag = "XlsxPluginHost",
        moduleLabel = LABEL,
        guidePackageName = MissingPluginGuide.official("three.tally.sheet"),
        proxyFactory = { binder -> IXlsxPlugin.Stub.asInterface(binder) },
        infoReader = { proxy -> validatePluginInfo(proxy.info) },
        defaultEnabled = defaultEnabled,
        allowActivityStarts = true,
        preBindValidator = { context, service -> validateService(context, service, entry) },
    )

    suspend fun discover(context: Context, packageName: String? = null) = withContext(Dispatchers.IO) {
        hostFor(context).discover(context, packageName)
    }

    suspend fun probe(context: Context, packageName: String): PluginInfo = withContext(Dispatchers.IO) {
        hostFor(context).probe(context, packageName)
    }

    fun queryServiceCount(context: Context): Int = hostFor(context).queryServiceCount(context)

    /** Whether a usable plugin is selected now (`xlsx.isAvailable`). zh-CN: 当前能否选中可用的插件 (`xlsx.isAvailable`). */
    suspend fun isAvailable(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching { selectOrThrow(context) }.isSuccess
    }

    /** The capabilities bundle of the selected plugin; failures carry the contract codes. zh-CN: 被选插件的能力 Bundle; 失败携带契约错误码. */
    suspend fun getCapabilities(context: Context): Bundle = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        try {
            hostFor(context).call(context, target) { proxy -> proxy.capabilities ?: Bundle() }
        } catch (t: Throwable) {
            throw XlsxPluginException(XlsxErrorMapper.fromThrowable(t, XlsxErrorMapper.Phase.OPEN), t)
        }
    }

    /**
     * Opens the workbook of [source] (read-only or read-write as the script layer opened it) with the `open` [options];
     * [needs] (an ods source, roadmap D234 / D243) are checked against the negotiated peer before the plugin is called.
     * zh-CN: 以 `open` 的 [options] 打开 [source] 中的工作簿 (只读或读写取决于脚本层如何打开); 调用插件之前先以协商得到的对端检查 [needs]
     * (ods 源, 路线图 D234 / D243).
     */
    suspend fun openWorkbook(
        context: Context,
        registry: XlsxHandleRegistry,
        source: ParcelFileDescriptor,
        options: Bundle = Bundle(),
        needs: XlsxNeeds = XlsxNeeds.NONE,
    ): XlsxWorkbookClient = openHandle(
        context, registry, XlsxHandleRegistry.Kind.WORKBOOK, "open", listOf(source), needs,
        call = { proxy, peer -> proxy.open(source, XlsxBundles.stamp(options, peer.contractVersion)) },
        wrap = { bound, lease, peer, packageName -> XlsxWorkbookClient(bound.plugin, bound.value, lease, peer, packageName, RowChunkCarrier.of(context)) },
    )

    /** A new empty workbook in plugin memory. zh-CN: 插件内存中的新空工作簿. */
    suspend fun createWorkbook(
        context: Context,
        registry: XlsxHandleRegistry,
        options: Bundle = Bundle(),
        needs: XlsxNeeds = XlsxNeeds.NONE,
    ): XlsxWorkbookClient = openHandle(
        context, registry, XlsxHandleRegistry.Kind.WORKBOOK, "create", emptyList(), needs,
        call = { proxy, peer -> proxy.create(XlsxBundles.stamp(options, peer.contractVersion)) },
        wrap = { bound, lease, peer, packageName -> XlsxWorkbookClient(bound.plugin, bound.value, lease, peer, packageName, RowChunkCarrier.of(context)) },
    )

    /** A streaming writer into [output]. zh-CN: 写入 [output] 的流式写入器. */
    suspend fun createWriter(
        context: Context,
        registry: XlsxHandleRegistry,
        output: ParcelFileDescriptor,
        options: Bundle = Bundle(),
        needs: XlsxNeeds = XlsxNeeds.NONE,
    ): XlsxWriterClient = openHandle(
        context, registry, XlsxHandleRegistry.Kind.WRITER, "createWriter", listOf(output), needs,
        call = { proxy, peer -> proxy.createWriter(output, XlsxBundles.stamp(options, peer.contractVersion)) },
        wrap = { bound, lease, peer, packageName -> XlsxWriterClient(bound.plugin, bound.value, lease, peer, packageName, RowChunkCarrier.of(context)) },
    )

    /**
     * Starts one `run` operation; [sink] receives its progress and exactly one of `result` and error. [inputs] and [outputs] are
     * closed after the call.
     * zh-CN: 启动一个 `run` 操作; [sink] 接收其进度, 以及 `result` 与错误二者之一 (恰好一次). 调用后关闭 [inputs] 与 [outputs].
     */
    suspend fun run(
        context: Context,
        registry: XlsxHandleRegistry,
        request: Bundle,
        inputs: Array<ParcelFileDescriptor>,
        outputs: Array<ParcelFileDescriptor>,
        sink: XlsxProgressSink,
        needs: XlsxNeeds = XlsxNeeds.NONE,
    ): XlsxOperationClient {
        val relay = XlsxProgressRelay(sink)
        return try {
            openHandle(
                context, registry, XlsxHandleRegistry.Kind.OPERATION, "run", inputs.toList() + outputs.toList(), needs,
                call = { proxy, peer -> XlsxBundles.operationId(proxy.run(XlsxBundles.stamp(request, peer.contractVersion), inputs, outputs, relay), "run") },
                wrap = { bound, lease, peer, packageName -> XlsxOperationClient(bound.plugin, lease, peer, packageName, bound.value, relay) },
            )
        } catch (t: Throwable) {
            relay.detach()
            throw t
        }
    }

    /**
     * Opens a viewer session (two-step launch, D32). When the previous viewer session of the script is visible and the plugin
     * reports `viewerReplace` (roadmap appendix D Q36 (b), D114), the new session takes over that viewer: no foreground check,
     * `openViewer` carries `replaceToken`, no Activity start, and the new session must answer `visible`; the plugin closes the
     * old session with `replaced`. A takeover the plugin refuses with `SESSION_CLOSED` opens the ordinary way when AutoJs6 is
     * in the foreground now, else fails with `UI_REQUIRES_FOREGROUND`. The ordinary way: the foreground check comes first,
     * then `openViewer` ([source] null for rows), the token of `getState`, [prepare] (the rows of a `rows` session go through
     * `update` here) and the launch. A failure after `openViewer` closes the session again with `finish`.
     * zh-CN: 打开查看器会话 (两步启动, D32). 脚本上一个查看器会话可见且插件声明 `viewerReplace` 时 (路线图附录 D Q36 (b), D114), 新会话接管该查看器:
     * 不检查前台, `openViewer` 带 `replaceToken`, 不启动 Activity, 新会话必须应答 `visible`; 旧会话由插件以 `replaced` 关闭. 插件以 `SESSION_CLOSED` 拒绝接管时,
     * AutoJs6 此刻在前台就改走普通路径, 否则报 `UI_REQUIRES_FOREGROUND`. 普通路径: 先检查前台, 然后 `openViewer` (行数据时 [source] 为 null), 取 `getState`
     * 的令牌, 执行 [prepare] (`rows` 会话的行在此经 `update` 发送), 最后启动. `openViewer` 之后的失败会以 `finish` 再次关闭会话.
     */
    suspend fun openViewer(
        context: Context,
        registry: XlsxHandleRegistry,
        source: ParcelFileDescriptor?,
        options: Bundle,
        sink: XlsxViewerSink,
        function: String = XlsxScriptCapabilities.VIEW,
        foreground: () -> Boolean = XlsxViewerLauncher::isHostInForeground,
        needs: XlsxNeeds = XlsxNeeds.NONE,
        prepare: suspend (XlsxViewerClient) -> Unit = {},
    ): XlsxViewerClient {
        val replaceToken = (registry.latest(XlsxHandleRegistry.Kind.VIEWER) as? XlsxViewerClient)?.replaceToken()
        if (replaceToken != null) {
            // A spare descriptor for the ordinary way after a refused takeover (openHandle closes the source in any case).
            // zh-CN: 接管被拒绝后普通路径所用的备用描述符 (openHandle 无论结果如何都会关闭源).
            val spare = try {
                source?.dup()
            } catch (t: Throwable) {
                runCatching { source?.close() }
                throw XlsxPluginException(XlsxErrorMapper.fromThrowable(t, XlsxErrorMapper.Phase.TRANSFER), t)
            }
            try {
                val taken = Bundle(options).apply { putString(XlsxContract.KEY_REPLACE_TOKEN, replaceToken) }
                return openSession(context, registry, source, taken, sink, function, takeover = true, needs, prepare).also { runCatching { spare?.close() } }
            } catch (refused: TakeoverRefused) {
                try {
                    XlsxViewerLauncher.checkTakeoverFallback(refused.failure, function, foreground())
                } catch (t: Throwable) {
                    runCatching { spare?.close() }
                    throw t
                }
                return openSession(context, registry, spare, options, sink, function, takeover = false, needs, prepare)
            } catch (t: Throwable) {
                runCatching { spare?.close() }
                throw t
            }
        }
        try {
            XlsxViewerLauncher.requireForeground(function, foreground())
        } catch (t: Throwable) {
            runCatching { source?.close() }
            throw t
        }
        return openSession(context, registry, source, options, sink, function, takeover = false, needs, prepare)
    }

    /** `openViewer` refused a takeover; only [openViewer] sees it. zh-CN: `openViewer` 拒绝了接管; 只在 [openViewer] 内可见. */
    private class TakeoverRefused(val failure: Throwable) : RuntimeException(failure)

    private suspend fun openSession(
        context: Context,
        registry: XlsxHandleRegistry,
        source: ParcelFileDescriptor?,
        options: Bundle,
        sink: XlsxViewerSink,
        function: String,
        takeover: Boolean,
        needs: XlsxNeeds,
        prepare: suspend (XlsxViewerClient) -> Unit,
    ): XlsxViewerClient {
        val relay = XlsxViewerRelay(sink)
        val client = try {
            openHandle(
                context, registry, XlsxHandleRegistry.Kind.VIEWER, "openViewer", listOfNotNull(source), needs,
                call = { proxy, peer -> proxy.openViewer(source, XlsxBundles.stamp(options, peer.contractVersion), relay) },
                wrap = { bound, lease, peer, packageName -> XlsxViewerClient(bound.plugin, bound.value, lease, peer, packageName, relay, RowChunkCarrier.of(context)) },
            )
        } catch (t: Throwable) {
            relay.detach()
            throw if (takeover && t !is CancellationException) TakeoverRefused(t) else t
        }
        try {
            val state = client.state()
            val token = state.getString(XlsxContract.KEY_TOKEN)?.takeIf { it.isNotBlank() }
                ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "the viewer session carries no token")
            relay.token = token
            client.token = token
            if (takeover) XlsxViewerLauncher.requireTakenOver(state.getBoolean(XlsxContract.KEY_VISIBLE, false), function)
            prepare(client)
            if (!takeover) XlsxViewerLauncher.launch(context, client.packageName, token, function)
        } catch (t: Throwable) {
            client.close(finish = true)
            throw t
        }
        return client
    }

    /**
     * Reserves the slot, opens one handle inside a dedicated lease and binds it to [registry]; [inputs] are closed in any case.
     * [needs] are checked against the peer of the selected plugin before binding (roadmap D243: a contract 1 plugin answers an
     * unknown transaction code with an empty reply, so the host never calls first), and the peer is remembered for the file
     * manager ([XlsxOdsSupport]).
     * zh-CN: 预留名额, 在专用租约内打开一个句柄并绑定到 [registry]; 无论结果如何都关闭 [inputs]. 绑定之前以被选插件的对端检查 [needs] (路线图 D243: 契约 1 的插件
     * 对未知事务码返回空回复, 所以宿主绝不先调用), 并为文件管理器记下该对端 ([XlsxOdsSupport]).
     */
    private suspend fun <V : Any, H : XlsxTrackedHandle> openHandle(
        context: Context,
        registry: XlsxHandleRegistry,
        kind: XlsxHandleRegistry.Kind,
        method: String,
        inputs: List<Closeable>,
        needs: XlsxNeeds,
        call: (IXlsxPlugin, XlsxPeer) -> V?,
        wrap: (XlsxBound<V>, ServiceBindingLease, XlsxPeer, String) -> H,
    ): H {
        try {
            val reservation = registry.reserve(kind)
            try {
                val handle = closingLate {
                    val target = selectForCall(context)
                    val peer = peerOf(target)
                    XlsxOdsSupport.remember(context, target.serviceInfo.packageName, peer)
                    XlsxPeerGate.check(peer, needs)
                    val leased = lease(context, target) { proxy ->
                        XlsxBound(proxy, call(proxy, peer) ?: throw XlsxErrorMapper.failure(XlsxErrorCodes.INTERNAL, "$method returned no ${kind.noun}"))
                    }
                    try {
                        wrap(leased.value, leased.bindingLease, peer, target.serviceInfo.packageName)
                    } catch (t: Throwable) {
                        runCatching { leased.bindingLease.close() }
                        throw t
                    }
                }
                return reservation.bind(handle)
            } catch (t: Throwable) {
                reservation.release()
                throw t
            }
        } finally {
            inputs.forEach { runCatching { it.close() } }
        }
    }

    /** Runs an opener on IO; a client it returns after the caller was cancelled is closed. zh-CN: 在 IO 上执行打开操作; 调用方取消后才返回的客户端会被关闭. */
    private suspend fun <C : Closeable> closingLate(open: suspend CoroutineScope.() -> C): C =
        AidlPluginHost.withContextAbandoningLate(Dispatchers.IO, { client -> client.close() }, open)

    private suspend fun selectForCall(context: Context): AidlPluginHost.Discovered = try {
        selectOrThrow(context)
    } catch (e: XlsxPluginException) {
        throw e
    } catch (t: Throwable) {
        throw XlsxPluginException(discoveryError(context, t), t)
    }

    /**
     * `PLUGIN_DISABLED` when packages answer the query but the user disabled every one of them, else the mapped failure.
     * zh-CN: 有包响应查询但用户全部禁用时为 `PLUGIN_DISABLED`, 否则为映射后的失败.
     */
    private suspend fun discoveryError(context: Context, cause: Throwable): XlsxError {
        val mapped = XlsxErrorMapper.fromThrowable(cause, XlsxErrorMapper.Phase.DISCOVERY)
        if (mapped.code != XlsxErrorCodes.PLUGIN_UNAVAILABLE) return mapped
        val packages = runCatching { hostFor(context).discover(context).map { it.serviceInfo.packageName }.distinct() }.getOrDefault(emptyList())
        if (packages.isEmpty() || packages.any { PluginEnableStore.isEnabled(context, it, defaultEnabled) }) return mapped
        return XlsxErrorMapper.normalize(XlsxErrorCodes.PLUGIN_DISABLED, "XLSX plugin is disabled: " + packages.joinToString())
    }

    private suspend fun <T> lease(context: Context, target: AidlPluginHost.Discovered, block: (IXlsxPlugin) -> T): AidlPluginHost.LeasedCall<T> = try {
        hostFor(context).callWithDedicatedBindingLease(context.applicationContext, target, retryOnRemoteException = false, block = block)
    } catch (e: XlsxPluginException) {
        throw e
    } catch (t: Throwable) {
        throw XlsxPluginException(XlsxErrorMapper.fromThrowable(t, XlsxErrorMapper.Phase.OPEN), t)
    }

    internal suspend fun selectOrThrow(context: Context): AidlPluginHost.Discovered = hostFor(context).selectOrThrow(
        context = context,
        engineId = null,
        engine = XlsxIds.ENGINE,
        variant = XlsxIds.VARIANT_DEFAULT,
        label = LABEL,
    )

    internal fun validatePluginInfo(info: PluginInfo): PluginInfo = info.also {
        require(it.engine == XlsxIds.ENGINE) { "Unexpected XLSX plugin engine: ${it.engine}" }
        require(it.variant == XlsxIds.VARIANT_DEFAULT) { "Unexpected XLSX plugin variant: ${it.variant}" }
        val capabilities = requireNotNull(it.capabilities) { "XLSX plugin capabilities are missing" }
        val contractVersion = baseContractVersion(capabilities)
        require(XlsxContract.supportsContractVersion(contractVersion)) { "Unsupported XLSX contract version: $contractVersion" }
        val requiredHostVersion = PluginCapabilityResolver.resolveRequiresHostVersion(capabilities) ?: 0L
        require(requiredHostVersion >= XlsxIds.REQUIRED_HOST_VERSION_CODE) { "XLSX plugin required host version is missing or invalid" }
    }

    /**
     * The contract version and capabilities agreed with the discovered plugin; a plugin whose info could not be read is the
     * baseline peer.
     * zh-CN: 与被发现插件商定的契约版本与能力; 无法读取信息的插件按基线对端处理.
     */
    internal fun peerOf(target: AidlPluginHost.Discovered): XlsxPeer = peerOf(target.pluginInfo?.capabilities)

    @Suppress("DEPRECATION")
    internal fun peerOf(capabilities: Bundle?): XlsxPeer {
        if (capabilities == null) return XlsxPeer.BASELINE
        val base = baseContractVersion(capabilities).takeIf(XlsxContract::supportsContractVersion) ?: return XlsxPeer.BASELINE
        val max = PluginCapabilityResolver.coerceLong(capabilities.get(XlsxCapabilityKeys.MAX_CONTRACT_VERSION))?.toInt()
        val maxCells = PluginCapabilityResolver.coerceLong(capabilities.get(XlsxCapabilityKeys.MAX_CELLS_FULL_LOAD))
            ?.takeIf { it > 0L }
            ?.coerceAtMost(XlsxContract.MAX_CELLS_FULL_LOAD)
            ?: XlsxContract.MAX_CELLS_FULL_LOAD
        return XlsxPeer(
            contractVersion = XlsxPeer.negotiate(base, max),
            features = capabilities.getStringArray(XlsxCapabilityKeys.FEATURES)?.filterNotNull()?.toSet().orEmpty(),
            sharedMemory = capabilities.get(XlsxCapabilityKeys.SHARED_MEMORY) == true,
            formatsRead = capabilities.getStringArray(XlsxCapabilityKeys.FORMATS_READ)?.filterNotNull()?.toSet().orEmpty(),
            formatsWrite = capabilities.getStringArray(XlsxCapabilityKeys.FORMATS_WRITE)?.filterNotNull()?.toSet().orEmpty(),
            maxCellsFullLoad = maxCells,
        )
    }

    @Suppress("DEPRECATION")
    private fun baseContractVersion(capabilities: Bundle): Int =
        PluginCapabilityResolver.coerceLong(capabilities.get(XlsxCapabilityKeys.CONTRACT_VERSION))?.toInt() ?: 0

    private fun validateService(context: Context, serviceInfo: ServiceInfo, entry: XlsxEntry) {
        require(serviceInfo.exported && serviceInfo.enabled) { "XLSX plugin service is not exported and enabled" }
        require(serviceInfo.permission == entry.permission) { "XLSX plugin service must require ${entry.permission}" }
        val component = ComponentName(serviceInfo.packageName, serviceInfo.name)
        require(component in queryContractServices(context, serviceInfo.packageName, entry.serviceAction)) {
            "XLSX plugin service does not declare the required action and category"
        }
    }

    private fun queryContractServices(context: Context, packageName: String, action: String): Set<ComponentName> {
        val intent = Intent(action).apply {
            addCategory(XlsxActions.SERVICE_CATEGORY)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            setPackage(packageName)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentServices(intent, 0)
        }
        return resolved.mapNotNull { item ->
            item.serviceInfo?.let { service -> ComponentName(service.packageName, service.name) }
        }.toSet()
    }
}
