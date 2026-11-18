package org.autojs.autojs.core.plugin.pdf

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
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs6.R
import org.autojs.plugin.common.api.PluginInfo
import org.autojs.plugin.pdf.api.IPdfPlugin
import org.autojs.plugin.pdf.api.PdfActions
import org.autojs.plugin.pdf.api.PdfCapabilityKeys
import org.autojs.plugin.pdf.api.PdfContract
import org.autojs.plugin.pdf.api.PdfErrorCodes
import org.autojs.plugin.pdf.api.PdfIds
import org.autojs.plugin.pdf.api.PdfOps

/**
 * Host wrapper for the PDF Binder contract (3-Paper PDF roadmap P1.2, D29, `docs/dev/pdf-plugin-protocol-v1.md`): any
 * package answering the `org.autojs.plugin.PDF` query with the `pdf` category, declaring the plugin permission, may be
 * selected; the plugin info must carry engine `pdf`, variant `default`, a contract version the host speaks and a
 * `requiresHostVersion` not below the build that ships this module. The binding flags follow the EPUB host plus
 * `BIND_ALLOW_ACTIVITY_STARTS` (D29; effective on API 34+ while the host is visible). Documents, viewer sessions and
 * `run` operations hold a dedicated binding lease until they end; `open`, `run` and `openViewer` are not retried after
 * a `RemoteException`. A packaged app binds the separate packaged entry instead ([PdfEntry], roadmap Q145 (b), D43):
 * `PdfActions.PACKAGED_SERVICE_ACTION` protected by `PdfActions.PACKAGED_PERMISSION`, as the EPUB and XLSX hosts.
 * zh-CN: PDF Binder 契约的宿主封装 (3-Paper PDF 路线图 P1.2, D29, 协议文档): 任何响应 `org.autojs.plugin.PDF` 查询, 带 `pdf` 类别并声明插件权限的包都可
 * 被选中; 插件信息必须带 engine `pdf`, variant `default`, 宿主支持的契约版本, 以及不低于含本模块构建的 `requiresHostVersion`. 绑定 flags 同 EPUB 宿主, 另加
 * `BIND_ALLOW_ACTIVITY_STARTS` (D29; 在 API 34+ 且宿主可见时生效). 文档, 查看器会话与 `run` 操作持有专用绑定租约直到结束; `open`, `run` 与 `openViewer`
 * 遇 `RemoteException` 不重试. 打包应用改为绑定单独的打包入口 ([PdfEntry], 路线图 Q145 (b), D43): 由 `PdfActions.PACKAGED_PERMISSION`
 * 保护的 `PdfActions.PACKAGED_SERVICE_ACTION`, 同 EPUB 与 XLSX 宿主.
 */
object PdfPluginHost {

    const val ACTION_PDF = PdfActions.SERVICE_ACTION

    private const val LABEL = "PDF plugin"

    private val defaultEnabled = PluginDefaultEnabledPolicy.isEnabledByDefault(PdfIds.ENGINE)

    private val signedHost = createHost(PdfEntry.SIGNED)

    private val packagedHost = createHost(PdfEntry.PACKAGED)

    /** Whether [context] belongs to a packaged app (it binds the packaged entry). zh-CN: [context] 是否属于打包应用 (绑定打包入口). */
    internal fun isPackaged(context: Context): Boolean = PdfEntry.of(context) == PdfEntry.PACKAGED

    private fun hostFor(context: Context): AidlPluginHost<IPdfPlugin> = if (isPackaged(context)) packagedHost else signedHost

    private fun createHost(entry: PdfEntry) = AidlPluginHost(
        action = entry.serviceAction,
        category = PdfActions.SERVICE_CATEGORY,
        tag = "PdfPluginHost",
        moduleLabel = LABEL,
        guidePackageName = MissingPluginGuide.official("three.paper.pdf"),
        proxyFactory = { binder -> IPdfPlugin.Stub.asInterface(binder) },
        infoReader = { proxy -> validatePluginInfo(proxy.getInfo()) },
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

    /** The capabilities bundle of the selected plugin; failures carry the contract codes like every other call. zh-CN: 所选插件的能力 Bundle; 失败与其他调用一样带契约错误码. */
    suspend fun getCapabilities(context: Context): Bundle = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        try {
            hostFor(context).call(context, target) { proxy -> proxy.getCapabilities() ?: Bundle() }
        } catch (t: Throwable) {
            throw PdfPluginException(PdfErrorMapper.fromThrowable(t, PdfErrorMapper.Phase.OPEN), t)
        }
    }

    /** The negotiated peer of the selected plugin (for building requests before an open). zh-CN: 所选插件的协商对端 (用于在打开前构造请求). */
    suspend fun peer(context: Context): PdfPeer = withContext(Dispatchers.IO) { peerOf(selectForCall(context)) }

    /**
     * Opens the document of [source] (a seekable read-only descriptor the caller owns and closes after the call):
     * [options] adds `displayName` / `password` to the request. The client owns the dedicated binding lease; a document
     * opened after the caller was cancelled (the script stopped) is closed again. The caller reserves the slot of its
     * [PdfBinders] before and attaches the client after this call.
     * zh-CN: 打开 [source] 的文档 ([source] 为可定位的只读描述符, 归调用方所有, 调用后由调用方关闭): [options] 向请求追加 `displayName` / `password`.
     * 客户端持有专用绑定租约; 调用方被取消 (脚本停止) 后才打开的文档会被再次关闭. 调用方在本调用之前预留其 [PdfBinders] 的名额, 之后挂接客户端.
     */
    suspend fun openDocument(context: Context, source: ParcelFileDescriptor, options: Bundle.() -> Unit = {}): PdfDocumentClient = closingLate({ it.close() }) {
        val target = selectForCall(context)
        val peer = peerOf(target)
        val leased = lease(context, target) { proxy ->
            val document = proxy.open(source, PdfBundles.request(peer.contractVersion, options))
                ?: throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "open returned no document")
            PdfOpened(proxy, document)
        }
        PdfDocumentClient(leased, peer, upgradeHint(context))
    }

    /**
     * Starts the `run` operation [op] (one of `PdfOps.RUN_OPS`) with [inputs] and [output] (descriptors the caller owns
     * and closes after the call; it deletes [output] after `onError`); [request] adds the operation keys. The operation
     * holds a dedicated binding lease until it ends; an operation started after the caller was cancelled is cancelled
     * again. An operation of a contract version the plugin did not negotiate (a version-2 operation with 3-Paper PDF
     * 1.0.0) ends with `UNSUPPORTED` and the localized upgrade hint before the plugin is bound (roadmap D58).
     * zh-CN: 以 [inputs] 与 [output] 启动 `run` 操作 [op] (`PdfOps.RUN_OPS` 之一; 描述符归调用方所有, 调用后由调用方关闭, `onError` 后由调用方删除
     * [output]); [request] 追加操作的键. 操作持有专用绑定租约直到结束; 调用方被取消后才启动的操作会被再次取消. 插件未协商到该操作所属的契约版本时
     * (3-Paper PDF 1.0.0 遇到版本 2 的操作), 在绑定插件之前以 `UNSUPPORTED` 加本地化升级提示结束 (路线图 D58).
     */
    suspend fun startRun(
        context: Context,
        op: String,
        inputs: Array<ParcelFileDescriptor>,
        output: ParcelFileDescriptor,
        listener: PdfOperationListener,
        request: Bundle.() -> Unit = {},
    ): PdfOperation = closingLate({ it.cancel() }) {
        if (op !in PdfOps.RUN_OPS) throw PdfErrorMapper.failure(PdfErrorCodes.INVALID_ARGUMENT, "not a run operation: $op")
        val target = selectForCall(context)
        PdfRuns.launch(peerOf(target), op, upgradeHint(context), listener, request) { bundle, callback ->
            lease(context, target) { proxy -> PdfOpened(proxy, proxy.run(bundle, inputs, output, callback)) }
        }
    }

    /**
     * Starts a run operation of contract version 2 that takes the JSON payload (`PdfOps.PAYLOAD_OPS`: `fillForm`,
     * `stamp`, `addTextLayer`, `setInfo`, `setOutline`; roadmap D59): the inputs go in the order of appendix C.4,
     * `[source, payload, images..., font]`, and for `stamp` the host writes `imageCount` and `hasFont` from [images] and
     * [font]. [payload] is the UTF-8 JSON file the caller wrote (at most `MAX_PAYLOAD_BYTES`, else `LIMIT_EXCEEDED`);
     * descriptors and [request] as in [startRun], whose version check applies too.
     * zh-CN: 启动带 JSON payload 的契约版本 2 run 操作 (`PdfOps.PAYLOAD_OPS`: `fillForm`, `stamp`, `addTextLayer`, `setInfo`, `setOutline`;
     * 路线图 D59): 输入按附录 C.4 的顺序 `[源, payload, 图片..., 字体]` 排列, `stamp` 的 `imageCount` 与 `hasFont` 由宿主按 [images] 与 [font]
     * 写入. [payload] 是调用方写好的 UTF-8 JSON 文件 (至多 `MAX_PAYLOAD_BYTES`, 否则为 `LIMIT_EXCEEDED`); 描述符与 [request] 同 [startRun],
     * 其版本检查同样适用.
     */
    suspend fun startPayloadRun(
        context: Context,
        op: String,
        source: ParcelFileDescriptor,
        payload: ParcelFileDescriptor,
        output: ParcelFileDescriptor,
        listener: PdfOperationListener,
        images: List<ParcelFileDescriptor> = emptyList(),
        font: ParcelFileDescriptor? = null,
        request: Bundle.() -> Unit = {},
    ): PdfOperation {
        val layout = PdfRuns.arrange(op, source, payload, payloadSize(payload), images, font)
        return startRun(context, op, layout.inputs.toTypedArray(), output, listener) {
            request()
            layout.writeTo(this)
        }
    }

    /**
     * The localized upgrade hint for a contract version (roadmap D58): "Requires 3-Paper PDF 1.1.0 or later. Update it
     * in Plugin Center, then try again." in the host's language.
     * zh-CN: 某个契约版本的本地化升级提示 (路线图 D58): 宿主语言的 "需要 3-Paper PDF 1.1.0 或更高版本. 请在插件中心更新后重试.".
     */
    internal fun upgradeHint(context: Context): (Int) -> String {
        val appContext = context.applicationContext ?: context
        return { version ->
            PdfPeer.pluginVersionFor(version)?.let { appContext.getString(R.string.error_pdf_plugin_version_required, it) }
                ?: PdfPeer.defaultUpgradeHint(version)
        }
    }

    /** Size of [payload] in bytes, or -1 when the descriptor cannot tell (a pipe). zh-CN: [payload] 的字节数; 描述符无法给出时 (管道) 为 -1. */
    private fun payloadSize(payload: ParcelFileDescriptor): Long = runCatching { payload.statSize }.getOrDefault(-1L)

    /**
     * Opens a viewer session for [source] and starts the plugin's viewer Activity with the session token (two-step
     * launch, D21): `UI_REQUIRES_FOREGROUND` before calling the plugin when Android would block the start; events reach
     * [sink] through the token gate; [options] adds `displayName`, `password`, `page` and `keyword`. When the Activity
     * cannot be started the session is closed again with `finish`. A session opened after the caller was cancelled ends
     * and leaves the viewer open, as at script exit (D23).
     * zh-CN: 为 [source] 打开查看器会话并以会话令牌启动插件的查看器 Activity (两步启动, D21): Android 会阻止启动时, 在调用插件之前报
     * `UI_REQUIRES_FOREGROUND`; 事件经令牌闸门投递给 [sink]; [options] 追加 `displayName`, `password`, `page` 与 `keyword`. Activity 无法启动时以
     * `finish` 再次关闭会话. 调用方被取消后才打开的会话会结束, 查看器保持打开, 与脚本退出时相同 (D23).
     */
    suspend fun openViewer(context: Context, source: ParcelFileDescriptor, sink: PdfViewerSink, options: Bundle.() -> Unit = {}): PdfViewerClient = closingLate({ it.close() }) {
        PdfViewerLauncher.requireLaunchable(context)
        val target = selectForCall(context)
        val peer = peerOf(target)
        val gate = PdfViewerGate()
        val callback = PdfViewerCallbackBinder(gate, sink)
        val leased = lease(context, target) { proxy ->
            val session = proxy.openViewer(source, PdfBundles.request(peer.contractVersion, options), callback)
                ?: throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "openViewer returned no session")
            PdfOpened(proxy, session)
        }
        val token = try {
            PdfViewerClient.decodeState(PdfBundles.answer(leased.value.value.state, "getState")).token?.takeIf { it.isNotBlank() }
                ?: throw PdfErrorMapper.failure(PdfErrorCodes.INTERNAL, "the viewer session carries no token")
        } catch (t: Throwable) {
            runCatching { leased.value.value.close(true) }
            runCatching { leased.bindingLease.close() }
            throw t as? PdfPluginException ?: PdfPluginException(PdfErrorMapper.fromThrowable(t, PdfErrorMapper.Phase.CALL), t)
        }
        gate.bind(token)
        val client = PdfViewerClient(leased, gate, sink, token, peer)
        callback.attach(client)
        try {
            PdfViewerLauncher.launch(context, target.serviceInfo.packageName, token)
        } catch (t: Throwable) {
            client.close(finish = true)
            throw t
        }
        client
    }

    /** Runs an opener on IO; what it returns after the caller was cancelled is abandoned through [abandon]. zh-CN: 在 IO 上运行打开操作; 调用方被取消后才返回的对象经 [abandon] 丢弃. */
    private suspend fun <C> closingLate(abandon: (C) -> Unit, open: suspend CoroutineScope.() -> C): C =
        AidlPluginHost.withContextAbandoningLate(Dispatchers.IO, abandon, open)

    private suspend fun selectForCall(context: Context): AidlPluginHost.Discovered = try {
        selectOrThrow(context)
    } catch (e: PdfPluginException) {
        throw e
    } catch (t: Throwable) {
        throw PdfPluginException(discoveryError(context, t), t)
    }

    /** `PLUGIN_DISABLED` when a package answers the query but the user disabled every one of them, else the mapped failure. zh-CN: 有包响应查询但用户把它们全部关闭时为 `PLUGIN_DISABLED`, 否则为映射后的失败. */
    private suspend fun discoveryError(context: Context, cause: Throwable): PdfError {
        val mapped = PdfErrorMapper.fromThrowable(cause, PdfErrorMapper.Phase.DISCOVERY)
        if (mapped.code != PdfErrorCodes.PLUGIN_UNAVAILABLE) return mapped
        val packages = runCatching { hostFor(context).discover(context).map { it.serviceInfo.packageName }.distinct() }.getOrDefault(emptyList())
        if (packages.isEmpty() || packages.any { PluginEnableStore.isEnabled(context, it, defaultEnabled) }) return mapped
        return PdfErrorMapper.normalize(PdfErrorCodes.PLUGIN_DISABLED, "PDF plugin is disabled: " + packages.joinToString())
    }

    private suspend fun <T> lease(context: Context, target: AidlPluginHost.Discovered, block: (IPdfPlugin) -> T): AidlPluginHost.LeasedCall<T> = try {
        hostFor(context).callWithDedicatedBindingLease(context.applicationContext, target, retryOnRemoteException = false, block = block)
    } catch (e: PdfPluginException) {
        throw e
    } catch (t: Throwable) {
        throw PdfPluginException(PdfErrorMapper.fromThrowable(t, PdfErrorMapper.Phase.OPEN), t)
    }

    internal suspend fun selectOrThrow(context: Context): AidlPluginHost.Discovered = hostFor(context).selectOrThrow(
        context = context,
        engineId = null,
        engine = PdfIds.ENGINE,
        variant = PdfIds.VARIANT_DEFAULT,
        label = LABEL,
    )

    internal fun validatePluginInfo(info: PluginInfo): PluginInfo = info.also {
        require(it.engine == PdfIds.ENGINE) { "Unexpected PDF plugin engine: ${it.engine}" }
        require(it.variant == PdfIds.VARIANT_DEFAULT) { "Unexpected PDF plugin variant: ${it.variant}" }
        val capabilities = requireNotNull(it.capabilities) { "PDF plugin capabilities are missing" }
        val contractVersion = baseContractVersion(capabilities)
        require(PdfContract.supportsContractVersion(contractVersion)) { "Unsupported PDF contract version: $contractVersion" }
        val requiredHostVersion = PluginCapabilityResolver.resolveRequiresHostVersion(capabilities) ?: 0L
        require(requiredHostVersion >= PdfIds.REQUIRED_HOST_VERSION_CODE) { "PDF plugin required host version is missing or invalid" }
    }

    /**
     * The contract version and features agreed with the discovered plugin (protocol "Versioning"); a plugin whose info
     * could not be read is a version-1 peer without features.
     * zh-CN: 与已发现插件协商出的契约版本与特性 (协议 "Versioning" 一节); 读不到信息的插件视为不带特性的版本 1 对端.
     */
    internal fun peerOf(target: AidlPluginHost.Discovered): PdfPeer {
        val capabilities = target.pluginInfo?.capabilities ?: return PdfPeer.BASELINE
        val base = baseContractVersion(capabilities).takeIf(PdfContract::supportsContractVersion) ?: return PdfPeer.BASELINE
        val max = PluginCapabilityResolver.coerceLong(
            @Suppress("DEPRECATION") capabilities.get(PdfCapabilityKeys.MAX_CONTRACT_VERSION),
        )?.toInt()
        val features = capabilities.getStringArray(PdfCapabilityKeys.FEATURES)?.filterNotNull()?.toSet().orEmpty()
        return PdfPeer(PdfPeer.negotiate(base, max), features)
    }

    private fun baseContractVersion(capabilities: Bundle): Int = PluginCapabilityResolver.coerceLong(
        @Suppress("DEPRECATION") capabilities.get(PdfCapabilityKeys.CONTRACT_VERSION),
    )?.toInt() ?: 0

    private fun validateService(context: Context, serviceInfo: ServiceInfo, entry: PdfEntry) {
        require(serviceInfo.exported && serviceInfo.enabled) { "PDF plugin service is not exported and enabled" }
        require(serviceInfo.permission == entry.permission) { "PDF plugin service must require ${entry.permission}" }
        val component = ComponentName(serviceInfo.packageName, serviceInfo.name)
        require(component in queryContractServices(context, serviceInfo.packageName, entry.serviceAction)) {
            "PDF plugin service does not declare the required action and category"
        }
    }

    private fun queryContractServices(context: Context, packageName: String, action: String): Set<ComponentName> {
        val intent = Intent(action).apply {
            addCategory(PdfActions.SERVICE_CATEGORY)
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
