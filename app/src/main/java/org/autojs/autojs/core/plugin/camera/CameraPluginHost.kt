package org.autojs.autojs.core.plugin.camera

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.RemoteException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.center.PluginCapabilityResolver
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import org.autojs.plugin.camera.api.CameraCapabilityKeys
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraLimits
import org.autojs.plugin.camera.api.CameraPluginActions
import org.autojs.plugin.camera.api.CameraPluginIds
import org.autojs.plugin.camera.api.CameraResultKeys
import org.autojs.plugin.camera.api.ICameraPlugin
import org.autojs.plugin.camera.api.ICameraSession
import org.autojs.plugin.common.api.PluginInfo
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException

/**
 * The capabilities of the selected camera plugin: the advertised keys merged with the live `getCapabilities` answer.
 * zh-CN: 选中相机插件的能力: 声明的键与实时 `getCapabilities` 应答的合并.
 */
data class CameraCapabilities(
    val contractVersion: Int,
    val features: List<String>,
    val engineVersion: String?,
    /** Null when the plugin did not say. zh-CN: 插件未说明时为 null. */
    val permissionGranted: Boolean?,
    val sharedMemory: Boolean?,
    val cameraCount: Int?,
    val packageName: String,
    val pluginVersionName: String?,
    val pluginVersionCode: Long,
)

/** The contract version and features of the selected plugin. zh-CN: 选中插件的契约版本与功能. */
internal data class CameraPeer(val contractVersion: Int, val features: Set<String>)

/**
 * Host client of the camera contract (3-Prism Camera roadmap D23 - D31, `docs/dev/camera-plugin-protocol-v1.md`): any
 * package answering the `org.autojs.plugin.CAMERA` query with the `camera` category and engine may be selected, behind
 * the signature permission `org.autojs.permission.PLUGIN`; the plugin must declare contract version 1 and a
 * `requiresHostVersion` not below [CameraPluginIds.REQUIRED_HOST_VERSION_CODE].
 *
 * Every binding carries the options of the speech host (`BIND_INCLUDE_CAPABILITIES`, `BIND_IMPORTANT`, and from API 34
 * `BIND_ALLOW_ACTIVITY_STARTS`), so the plugin process inherits the host's while-in-use camera capability and may open
 * its viewfinder and permission screens while the host is visible. A session holds a dedicated binding lease for its
 * whole life ([CameraSessionClient]); the viewfinder holds one until its picture arrives; short calls use the pooled
 * binding. Files stay with the host: the plugin answers pictures as read-only descriptors and the host writes the
 * script's `path` ([CameraCaptureReceiver]). The host keeps no camera implementation of its own.
 *
 * zh-CN: 相机契约的宿主客户端 (3-Prism Camera 路线图 D23 - D31, 协议文档): 任何以 `camera` 类别与引擎应答 `org.autojs.plugin.CAMERA` 查询,
 * 并以签名权限 `org.autojs.permission.PLUGIN` 保护的包都可被选中; 插件须声明契约版本 1 以及不低于 [CameraPluginIds.REQUIRED_HOST_VERSION_CODE]
 * 的 `requiresHostVersion`. 每个绑定都带语音宿主的选项 (`BIND_INCLUDE_CAPABILITIES`, `BIND_IMPORTANT`, API 34 起另带
 * `BIND_ALLOW_ACTIVITY_STARTS`), 使插件进程继承宿主的 while-in-use 相机能力, 并能在宿主可见时打开取景页与授权页. 会话在整个生命周期内持有专用
 * 绑定租约 ([CameraSessionClient]); 取景页持有一个租约直到照片到达; 短调用使用连接池绑定. 文件由宿主掌握: 插件以只读描述符应答照片, 由宿主写入
 * 脚本的 `path` ([CameraCaptureReceiver]). 宿主自身不保留任何相机实现.
 */
object CameraPluginHost {

    const val ACTION_CAMERA = CameraPluginActions.CAMERA

    /** Module label of the selection errors (`error_missing_required_plugin_for_module_label`). zh-CN: 选择错误使用的模块标签. */
    const val LABEL = "3-Prism Camera"

    /** Package of the official plugin, the target of the missing-plugin guide. zh-CN: 官方插件包名, 缺插件引导的目标. */
    val GUIDE_PACKAGE_NAME: String = MissingPluginGuide.official("three.prism.camera")

    /**
     * Binding options of every camera binding, those of the speech host (roadmap D24); constants, so the JVM tests read
     * them without this object.
     * zh-CN: 每个相机绑定的选项, 与语音宿主相同 (路线图 D24); 使用常量, JVM 测试读取时无需初始化本对象.
     */
    internal const val ALLOW_ACTIVITY_STARTS = true
    internal const val INCLUDE_CAPABILITIES = true
    internal const val IMPORTANT = true

    private val defaultEnabled = PluginDefaultEnabledPolicy.isEnabledByDefault(CameraPluginIds.ENGINE)

    private val host = AidlPluginHost(
        action = ACTION_CAMERA,
        category = CameraPluginActions.SERVICE_CATEGORY,
        tag = "CameraPluginHost",
        moduleLabel = LABEL,
        guidePackageName = GUIDE_PACKAGE_NAME,
        proxyFactory = { binder -> ICameraPlugin.Stub.asInterface(binder) },
        infoReader = { proxy -> validatePluginInfo(proxy.info) },
        defaultEnabled = defaultEnabled,
        allowActivityStarts = ALLOW_ACTIVITY_STARTS,
        preBindValidator = { context, service -> validateService(context, service) },
        includeCapabilities = INCLUDE_CAPABILITIES,
        important = IMPORTANT,
    )

    suspend fun discover(context: Context, packageName: String? = null) = withContext(Dispatchers.IO) {
        host.discover(context, packageName)
    }

    suspend fun probe(context: Context, packageName: String): PluginInfo = withContext(Dispatchers.IO) {
        host.probe(context, packageName)
    }

    fun queryServiceCount(context: Context): Int = host.queryServiceCount(context)

    /** Whether a compatible, enabled and authorized camera plugin answers right now; never throws. zh-CN: 当前是否有兼容, 已启用且已授权的相机插件应答; 从不抛出. */
    suspend fun isAvailable(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            selectOrThrow(context)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /** The advertised capabilities merged with the live `getCapabilities` answer. zh-CN: 声明的能力与实时 `getCapabilities` 应答的合并. */
    suspend fun capabilities(context: Context): CameraCapabilities = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        val info = target.pluginInfo
        val advertised = info?.capabilities ?: Bundle()
        val live = try {
            call(context, target, "getCapabilities") { proxy -> proxy.capabilities } ?: Bundle()
        } catch (e: CancellationException) {
            throw e
        } catch (_: CameraPluginException) {
            Bundle()
        }
        fun has(key: String) = live.containsKey(key) || advertised.containsKey(key)
        fun bundleOf(key: String) = if (live.containsKey(key)) live else advertised
        val peer = peerOf(target)
        val features = (live.getStringArray(CameraCapabilityKeys.FEATURES) ?: advertised.getStringArray(CameraCapabilityKeys.FEATURES))
            ?.filterNotNull()?.filter { it in CameraContract.FEATURES }?.distinct().orEmpty()
        CameraCapabilities(
            contractVersion = peer.contractVersion,
            features = features,
            engineVersion = (live.getString(CameraCapabilityKeys.ENGINE_VERSION) ?: advertised.getString(CameraCapabilityKeys.ENGINE_VERSION))?.takeIf { it.isNotBlank() },
            permissionGranted = if (has(CameraCapabilityKeys.PERMISSION_GRANTED)) bundleOf(CameraCapabilityKeys.PERMISSION_GRANTED).getBoolean(CameraCapabilityKeys.PERMISSION_GRANTED) else null,
            sharedMemory = if (has(CameraCapabilityKeys.SHARED_MEMORY)) bundleOf(CameraCapabilityKeys.SHARED_MEMORY).getBoolean(CameraCapabilityKeys.SHARED_MEMORY) else null,
            cameraCount = CameraBundles.intOf(bundleOf(CameraCapabilityKeys.CAMERA_COUNT), CameraCapabilityKeys.CAMERA_COUNT),
            packageName = target.serviceInfo.packageName,
            pluginVersionName = info?.versionName,
            pluginVersionCode = info?.versionCode ?: 0L,
        )
    }

    /**
     * The cameras of the device as plain maps (`id`, `facing`, `hasFlash`, `sensorRotation`, zoom and exposure ranges,
     * resolution lists), at most [CameraLimits.MAX_CAMERAS] with [CameraLimits.MAX_RESOLUTIONS] resolutions per list.
     * zh-CN: 设备的相机列表, 以普通 map 表示 (`id`, `facing`, `hasFlash`, `sensorRotation`, 变焦与曝光范围, 分辨率列表), 至多
     * [CameraLimits.MAX_CAMERAS] 个, 每个列表至多 [CameraLimits.MAX_RESOLUTIONS] 个分辨率.
     */
    suspend fun listCameras(context: Context): List<Map<String, Any?>> = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        val answer = CameraBundles.answer(call(context, target, "listCameras") { proxy -> proxy.listCameras() }, "listCameras")
        val cameras = CameraBundles.plain(answer)[CameraResultKeys.CAMERAS] as? List<*> ?: emptyList<Any?>()
        cameras.asSequence().filterIsInstance<Map<*, *>>().take(CameraLimits.MAX_CAMERAS).map { camera ->
            camera.entries.associate { (key, value) ->
                key.toString() to if (value is List<*> && isResolutionList(key)) value.take(CameraLimits.MAX_RESOLUTIONS) else value
            }
        }.toList()
    }

    /**
     * Opens the permission screen of the plugin (the host has to be visible); false when the plugin holds the camera
     * permission already.
     * zh-CN: 打开插件的授权页 (宿主须可见); 插件已持有相机权限时为 false.
     */
    suspend fun requestPermission(context: Context): Boolean = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        val peer = peerOf(target)
        val request = CameraBundles.request(peer.contractVersion)
        val answer = CameraBundles.answer(call(context, target, "requestPermission") { proxy -> proxy.requestPermission(request) }, "requestPermission")
        answer.getBoolean(CameraResultKeys.LAUNCHED, false)
    }

    /**
     * Opens a session whose events reach [listener] through [CameraSessionEvents]; the returned client holds the
     * dedicated binding until the session ends. `holderLabel` of [request] names the script (roadmap appendix D Q7).
     * A failed open, including one the caller cancels after the plugin answered, closes the plugin session, releases the
     * binding and drops [listener] without an `onClosed`: the caller gets the failure as an exception.
     * zh-CN: 打开会话, 其事件经 [CameraSessionEvents] 到达 [listener]; 返回的客户端在会话结束前持有专用绑定. [request] 的 `holderLabel` 指明脚本
     * (路线图附录 D Q7). 打开失败 (包括插件应答之后调用方取消) 时关闭插件会话, 释放绑定并丢弃 [listener], 不发送 `onClosed`: 调用方以异常得到失败.
     */
    suspend fun openSession(context: Context, request: CameraOpenRequest, listener: CameraSessionListener): CameraSessionClient {
        val checked = request.validated()
        val events = CameraSessionEvents(listener)
        val callback = CameraSessionCallbackRelay(events)
        val opened = AtomicReference<CameraSessionClient?>(null)
        try {
            return withContext(Dispatchers.IO) {
                val target = selectForCall(context)
                val peer = peerOf(target)
                val leased = lease(context, target, CameraLimits.OPEN_TIMEOUT_MILLIS, "openSession", { late: OpenedSession -> runCatching { late.session.close() } }) { proxy ->
                    openedSession(proxy.openSession(checked.toBundle(peer.contractVersion), callback))
                }
                val client = CameraSessionClient(
                    leased = AidlPluginHost.LeasedCall(leased.value.session, leased.bindingLease),
                    events = events,
                    callback = callback,
                    contractVersion = peer.contractVersion,
                    features = peer.features,
                    holderLabel = checked.holderLabel,
                )
                opened.set(client)
                events.state(leased.value.state)
                client
            }
        } catch (t: Throwable) {
            opened.get()?.abandon()
            callback.clear()
            events.discard()
            throw t
        }
    }

    /**
     * Opens the viewfinder of the plugin (roadmap D15, D31; the host has to be visible) and waits without a limit for
     * the user: the picture is written to `path` when given and decoded upright when [decode] is true; null when the
     * user closed the viewfinder (`CANCELLED`, never raised to scripts).
     * zh-CN: 打开插件的取景页 (路线图 D15, D31; 宿主须可见), 不限时等待用户: 给出 `path` 时把照片写入该文件, [decode] 为 true 时解码旋正; 用户关闭
     * 取景页时为 null (`CANCELLED`, 从不抛给脚本).
     */
    suspend fun openCaptureUi(context: Context, request: CameraCaptureRequest, decode: Boolean = true): CameraCapture? {
        val checked = request.validated()
        val waiter = CameraCaptureWaiter()
        val relay = CameraCaptureCallbackRelay(waiter)
        val leased = AtomicReference<AidlPluginHost.LeasedCall<IBinder>?>(null)
        val death = IBinder.DeathRecipient { waiter.fail(CameraErrorMapper.normalize(CameraErrorCodes.SESSION_CLOSED, "camera plugin process died")) }
        var received: CameraCaptureWaiter.Received? = null
        try {
            return withContext(Dispatchers.IO) {
                val target = selectForCall(context)
                val peer = peerOf(target)
                requireFeature(peer, CameraContract.FEATURE_CAPTURE_UI)
                val call = lease(context, target, CameraLimits.CALL_TIMEOUT_MILLIS, "openCaptureUi", { _: IBinder -> }) { proxy ->
                    CameraBundles.answer(proxy.openCaptureUi(checked.toBundle(peer.contractVersion, viewfinder = true), relay), "openCaptureUi")
                    proxy.asBinder()
                }
                leased.set(call)
                try {
                    call.value.linkToDeath(death, 0)
                } catch (_: RemoteException) {
                    death.binderDied()
                }
                val picture = waiter.await(null, "openCaptureUi").also { received = it }
                CameraCaptureReceiver.receive(picture.jpeg, picture.meta, checked.path, decode)
            }
        } catch (e: CameraPluginException) {
            waiter.abandon()
            received?.jpeg?.let { runCatching { it.close() } }
            if (e.code == CameraErrorCodes.CANCELLED) return null
            throw e
        } catch (t: Throwable) {
            waiter.abandon()
            received?.jpeg?.let { runCatching { it.close() } }
            throw t
        } finally {
            relay.clear()
            leased.get()?.let { call ->
                runCatching { call.value.unlinkToDeath(death, 0) }
                runCatching { call.bindingLease.close() }
            }
        }
    }

    /**
     * `PLUGIN_NOT_INSTALLED` with the localized missing-plugin message, tagged for the install guide.
     * zh-CN: 带本地化缺插件文案的 `PLUGIN_NOT_INSTALLED`, 已为安装引导打上标记.
     */
    fun missingPlugin(context: Context): CameraPluginException = MissingPluginGuide.missing(
        CameraErrorMapper.failure(CameraErrorCodes.PLUGIN_NOT_INSTALLED, context.getString(R.string.error_missing_required_plugin_for_module_label, LABEL)),
        MissingPluginGuide.plugin(GUIDE_PACKAGE_NAME, LABEL),
    )

    // ------------------------------------------------------------------ selection

    private fun isResolutionList(key: Any?) = key == CameraResultKeys.ANALYSIS_RESOLUTIONS || key == CameraResultKeys.CAPTURE_RESOLUTIONS

    private class OpenedSession(val session: ICameraSession, val state: Map<String, Any?>)

    private fun openedSession(answer: Bundle?): OpenedSession {
        val checked = CameraBundles.answer(answer, "openSession")
        val binder = checked.getBinder(CameraResultKeys.SESSION)
            ?: throw CameraErrorMapper.failure(CameraErrorCodes.INTERNAL, "malformed openSession answer: no session")
        return OpenedSession(ICameraSession.Stub.asInterface(binder), CameraBundles.plain(checked))
    }

    private suspend fun selectForCall(context: Context): AidlPluginHost.Discovered = try {
        selectOrThrow(context)
    } catch (e: CancellationException) {
        throw e
    } catch (e: CameraPluginException) {
        throw e
    } catch (t: Throwable) {
        // The cause keeps the missing-plugin tag of AidlPluginHost (MissingPluginGuide walks the cause chain).
        // zh-CN: cause 保留 AidlPluginHost 打上的缺插件标记 (MissingPluginGuide 会沿 cause 链查找).
        throw CameraPluginException(discoveryError(context, t), t)
    }

    /**
     * Why no plugin was selected: none installed (`PLUGIN_NOT_INSTALLED`), none enabled and authorized
     * (`PLUGIN_DISABLED`), one that needs a newer host (`HOST_VERSION_TOO_LOW`), or none that speaks this contract
     * (`UNSUPPORTED`).
     * zh-CN: 未选中插件的原因: 未安装 (`PLUGIN_NOT_INSTALLED`), 没有已启用且已授权的 (`PLUGIN_DISABLED`), 需要更新的宿主 (`HOST_VERSION_TOO_LOW`),
     * 或没有支持本契约的 (`UNSUPPORTED`).
     */
    private suspend fun discoveryError(context: Context, cause: Throwable): CameraError {
        val mapped = CameraErrorMapper.fromThrowable(cause, CameraErrorMapper.Phase.DISCOVERY)
        if (mapped.code != CameraErrorCodes.PLUGIN_NOT_INSTALLED) return mapped
        val discovered = try {
            host.discover(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val message = cause.message?.takeIf { it.isNotBlank() } ?: mapped.message
        if (discovered.isEmpty()) return CameraErrorMapper.normalize(CameraErrorCodes.PLUGIN_NOT_INSTALLED, message)
        val packages = discovered.map { it.serviceInfo.packageName }.distinct()
        val usable = discovered.filter { item ->
            val packageName = item.serviceInfo.packageName
            PluginTrustManager.isAuthorized(context, packageName) && PluginEnableStore.isEnabled(context, packageName, defaultEnabled)
        }
        if (usable.isEmpty()) {
            return CameraErrorMapper.normalize(CameraErrorCodes.PLUGIN_DISABLED, "$message (${packages.joinToString()})")
        }
        val hostVersion = BuildConfig.VERSION_CODE.toLong()
        usable.forEach { item ->
            val requires = PluginCapabilityResolver.resolveRequiresHostVersion(item.pluginInfo?.capabilities ?: return@forEach)
            if (!PluginCapabilityResolver.isHostVersionCompatible(hostVersion, requires)) {
                return CameraErrorMapper.normalize(
                    CameraErrorCodes.HOST_VERSION_TOO_LOW,
                    "${item.serviceInfo.packageName} requires host version $requires, this host is $hostVersion",
                )
            }
        }
        if (usable.all { it.pluginInfo == null }) {
            val unreadable = usable.first()
            val detail = unreadable.error?.message?.takeIf { it.isNotBlank() } ?: "no plugin information"
            return CameraErrorMapper.normalize(
                CameraErrorCodes.UNSUPPORTED,
                "${unreadable.serviceInfo.packageName} does not answer camera contract version ${CameraContract.CONTRACT_VERSION}: $detail",
            )
        }
        return CameraErrorMapper.normalize(CameraErrorCodes.UNSUPPORTED, message)
    }

    internal suspend fun selectOrThrow(context: Context): AidlPluginHost.Discovered = host.selectOrThrow(
        context = context,
        engineId = null,
        engine = CameraPluginIds.ENGINE,
        variant = CameraPluginIds.VARIANT_DEFAULT,
        label = LABEL,
    )

    internal fun validatePluginInfo(info: PluginInfo): PluginInfo = info.also {
        require(it.engine == CameraPluginIds.ENGINE) { "Unexpected camera plugin engine: ${it.engine}" }
        require(it.variant == CameraPluginIds.VARIANT_DEFAULT) { "Unexpected camera plugin variant: ${it.variant}" }
        val capabilities = requireNotNull(it.capabilities) { "camera plugin capabilities are missing" }
        val contractVersion = CameraBundles.intOf(capabilities, CameraCapabilityKeys.CONTRACT_VERSION) ?: 0
        require(CameraContract.supportsContractVersion(contractVersion)) { "Unsupported camera contract version: $contractVersion" }
        val requiredHostVersion = PluginCapabilityResolver.resolveRequiresHostVersion(capabilities) ?: 0L
        require(requiredHostVersion >= CameraPluginIds.REQUIRED_HOST_VERSION_CODE) {
            "camera plugin required host version $requiredHostVersion is below ${CameraPluginIds.REQUIRED_HOST_VERSION_CODE}"
        }
    }

    internal fun peerOf(target: AidlPluginHost.Discovered): CameraPeer {
        val capabilities = target.pluginInfo?.capabilities ?: Bundle()
        val version = CameraBundles.intOf(capabilities, CameraCapabilityKeys.CONTRACT_VERSION)?.takeIf { CameraContract.supportsContractVersion(it) }
            ?: CameraContract.CONTRACT_VERSION
        val features = capabilities.getStringArray(CameraCapabilityKeys.FEATURES)?.filterNotNull()?.filter { it in CameraContract.FEATURES }?.toSet().orEmpty()
        return CameraPeer(version, features)
    }

    private fun requireFeature(peer: CameraPeer, feature: String) {
        if (feature !in peer.features) {
            throw CameraErrorMapper.failure(
                CameraErrorCodes.UNSUPPORTED,
                "the camera plugin does not offer \"$feature\" (it offers: ${peer.features.sorted().joinToString().ifEmpty { "nothing" }})",
            )
        }
    }

    private fun validateService(context: Context, serviceInfo: ServiceInfo) {
        require(serviceInfo.exported && serviceInfo.enabled) { "camera plugin service is not exported and enabled" }
        require(serviceInfo.permission == CameraPluginActions.PLUGIN_PERMISSION) {
            "camera plugin service must require ${CameraPluginActions.PLUGIN_PERMISSION}"
        }
        val component = ComponentName(serviceInfo.packageName, serviceInfo.name)
        require(component in queryContractServices(context, serviceInfo.packageName)) {
            "camera plugin service does not declare the required action and category"
        }
    }

    private fun queryContractServices(context: Context, packageName: String): Set<ComponentName> {
        val intent = Intent(ACTION_CAMERA).apply {
            addCategory(CameraPluginActions.SERVICE_CATEGORY)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            setPackage(packageName)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentServices(intent, 0)
        }
        return resolved.mapNotNull { item -> item.serviceInfo?.let { ComponentName(it.packageName, it.name) } }.toSet()
    }

    // ------------------------------------------------------------------ Binder plumbing

    /** A short call on the pooled binding, bounded by [CameraLimits.CALL_TIMEOUT_MILLIS]. zh-CN: 连接池绑定上的短调用, 受 [CameraLimits.CALL_TIMEOUT_MILLIS] 限制. */
    private suspend fun <T> call(context: Context, target: AidlPluginHost.Discovered, label: String, block: (ICameraPlugin) -> T): T = try {
        withTimeout(CameraLimits.CALL_TIMEOUT_MILLIS) { host.call(context.applicationContext, target, retryOnRemoteException = false, block = block) }
    } catch (e: TimeoutCancellationException) {
        throw CameraErrorMapper.failure(CameraErrorCodes.TIMEOUT, "$label did not answer within ${CameraLimits.CALL_TIMEOUT_MILLIS} ms", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: CameraPluginException) {
        throw e
    } catch (t: Throwable) {
        throw CameraErrorMapper.wrap(t, CameraErrorMapper.Phase.CALL)
    }

    /**
     * A call whose result keeps a dedicated binding lease (sessions, the viewfinder). A result the plugin answers after
     * the timeout or after the caller is cancelled goes to [abandon] and its binding is released
     * ([AidlPluginHost.withTimeoutAbandoningLate]).
     * zh-CN: 其结果持有专用绑定租约的调用 (会话, 取景页). 插件在超时或调用方被取消之后才应答的结果交给 [abandon] 并释放其绑定.
     */
    private suspend fun <T> lease(
        context: Context,
        target: AidlPluginHost.Discovered,
        timeoutMs: Long,
        label: String,
        abandon: (T) -> Unit,
        block: (ICameraPlugin) -> T,
    ): AidlPluginHost.LeasedCall<T> = try {
        AidlPluginHost.withTimeoutAbandoningLate(timeoutMs, abandon) {
            host.callWithDedicatedBindingLease(context.applicationContext, target, retryOnRemoteException = false, block = block)
        }
    } catch (e: TimeoutCancellationException) {
        throw CameraErrorMapper.failure(CameraErrorCodes.TIMEOUT, "$label did not answer within $timeoutMs ms", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: CameraPluginException) {
        throw e
    } catch (t: Throwable) {
        throw CameraErrorMapper.wrap(t, CameraErrorMapper.Phase.OPEN)
    }
}
