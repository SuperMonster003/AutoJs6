package org.autojs.autojs.core.plugin.mediastudio

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import kotlinx.coroutines.CompletableDeferred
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
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioError
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioErrorMapper
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioPluginException
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import org.autojs.plugin.common.api.PluginInfo
import org.autojs.plugin.mediastudio.api.IMediaStudioCallback
import org.autojs.plugin.mediastudio.api.IMediaStudioPlugin
import org.autojs.plugin.mediastudio.api.MediaStudioCapabilityKeys
import org.autojs.plugin.mediastudio.api.MediaStudioContract
import org.autojs.plugin.mediastudio.api.MediaStudioErrorCodes
import org.autojs.plugin.mediastudio.api.MediaStudioOps
import org.autojs.plugin.mediastudio.api.MediaStudioPluginActions
import org.autojs.plugin.mediastudio.api.MediaStudioPluginIds
import org.autojs.plugin.mediastudio.api.MediaStudioProgressKeys
import org.autojs.plugin.mediastudio.api.MediaStudioRequestKeys
import org.autojs.plugin.mediastudio.api.MediaStudioResultKeys
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException

/**
 * The capabilities of the selected media studio plugin: the advertised keys merged with the live `getCapabilities`
 * answer (`docs/dev/media-studio-plugin-protocol.md`, "Capabilities").
 * zh-CN: 选中媒体加工插件的能力: 声明的键与实时 `getCapabilities` 应答的合并 (协议文档 "Capabilities" 一节).
 */
data class MediaStudioCapabilities(
    val contractVersion: Int,
    val ops: List<String>,
    val videoEncoders: List<String>,
    val audioEncoders: List<String>,
    val videoOutputFormats: List<String>,
    val audioOutputFormats: List<String>,
    val frameFormats: List<String>,
    val subtitleFormats: List<String>,
    val transitions: List<String>,
    val maxConcurrentEncodes: Int?,
    val maxTasksPerToken: Int?,
    /** Null when the plugin did not say. zh-CN: 插件未说明时为 null. */
    val storagePermission: Boolean?,
    val libraryState: String?,
    val libraryVersion: String?,
    val warnings: List<String>,
    val packageName: String,
    val pluginVersionName: String?,
    val pluginVersionCode: Long,
)

/** One progress event of a task (roadmap D8). zh-CN: 任务的一个进度事件 (路线图 D8). */
data class MediaStudioProgress(val taskId: Int, val percent: Double, val stage: String, val etaMillis: Long)

/** The completion of a task: the plain values of `onComplete`, `warnings` included. zh-CN: 任务的完成结果: `onComplete` 的普通值, 包括 `warnings`. */
data class MediaStudioResult(val taskId: Int, val values: Map<String, Any?>)

/**
 * Receives the events of one submitted task; called on Binder threads.
 * zh-CN: 接收一个已提交任务的事件; 在 Binder 线程上调用.
 */
interface MediaStudioTaskListener {
    /** The plugin accepted the request as task [taskId]. zh-CN: 插件已接受请求, 任务号为 [taskId]. */
    fun onSubmitted(taskId: Int) {}

    fun onProgress(progress: MediaStudioProgress) {}
}

/**
 * Host client of the media studio contract (3-Slate Studio roadmap D6 - D8, D27, `docs/dev/media-studio-plugin-protocol.md`):
 * any package answering the `org.autojs.plugin.MEDIA_STUDIO` query with the `media-studio` category and engine may be
 * selected, behind the signature permission `org.autojs.permission.PLUGIN`; the plugin must declare contract version 2
 * and a `requiresHostVersion` not below [MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE].
 *
 * Every binding carries the options of the camera and speech hosts (`BIND_INCLUDE_CAPABILITIES`, `BIND_IMPORTANT`, and
 * from API 34 `BIND_ALLOW_ACTIVITY_STARTS`, roadmap D27), so the plugin process keeps the host's priority while it
 * encodes and may open its storage permission screen while the host is visible. Each submitted task holds a dedicated
 * binding lease and its own callback relay until it ends ([execute]); a cancelled caller cancels the plugin task. Short
 * calls (capabilities, probe, cancel, listTasks) use the pooled binding. The host keeps no media implementation of its own.
 *
 * zh-CN: 媒体加工契约的宿主客户端 (3-Slate Studio 路线图 D6 - D8, D27, 协议文档): 任何以 `media-studio` 类别与引擎应答
 * `org.autojs.plugin.MEDIA_STUDIO` 查询, 并以签名权限 `org.autojs.permission.PLUGIN` 保护的包都可被选中; 插件须声明契约版本 2 以及不低于
 * [MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE] 的 `requiresHostVersion`. 每个绑定都带相机与语音宿主的选项 (`BIND_INCLUDE_CAPABILITIES`,
 * `BIND_IMPORTANT`, API 34 起另带 `BIND_ALLOW_ACTIVITY_STARTS`, 路线图 D27), 使插件进程在编码期间保持宿主的优先级, 并能在宿主可见时打开
 * 存储授权页. 每个已提交的任务在结束前持有专用绑定租约与自己的回调中转 ([execute]); 调用方被取消时取消插件任务. 短调用 (能力, probe, cancel,
 * listTasks) 使用连接池绑定. 宿主自身不保留任何媒体实现.
 */
object MediaStudioPluginHost {

    const val ACTION_MEDIA_STUDIO = MediaStudioPluginActions.MEDIA_STUDIO

    /** Module label of the selection errors (`error_missing_required_plugin_for_module_label`). zh-CN: 选择错误使用的模块标签. */
    const val LABEL = "3-Slate Studio"

    /** Package of the official plugin, the target of the missing-plugin guide. zh-CN: 官方插件包名, 缺插件引导的目标. */
    val GUIDE_PACKAGE_NAME: String = MissingPluginGuide.official("three.slate.studio")

    /**
     * Binding options of every media studio binding (roadmap D27); constants, so the JVM tests read them without this object.
     * zh-CN: 每个媒体加工绑定的选项 (路线图 D27); 使用常量, JVM 测试读取时无需初始化本对象.
     */
    internal const val ALLOW_ACTIVITY_STARTS = true
    internal const val INCLUDE_CAPABILITIES = true
    internal const val IMPORTANT = true

    private val defaultEnabled = PluginDefaultEnabledPolicy.isEnabledByDefault(MediaStudioPluginIds.ENGINE)

    private val host = AidlPluginHost(
        action = ACTION_MEDIA_STUDIO,
        category = MediaStudioPluginActions.SERVICE_CATEGORY,
        tag = "MediaStudioPluginHost",
        moduleLabel = LABEL,
        guidePackageName = GUIDE_PACKAGE_NAME,
        proxyFactory = { binder -> IMediaStudioPlugin.Stub.asInterface(binder) },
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

    /** Whether a compatible, enabled and authorized media studio plugin answers right now; never throws. zh-CN: 当前是否有兼容, 已启用且已授权的媒体加工插件应答; 从不抛出. */
    suspend fun isAvailable(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            MissingPluginGuide.quietly { selectOrThrow(context) }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /** The advertised capabilities merged with the live `getCapabilities` answer. zh-CN: 声明的能力与实时 `getCapabilities` 应答的合并. */
    suspend fun capabilities(context: Context): MediaStudioCapabilities = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        val info = target.pluginInfo
        val advertised = info?.capabilities ?: Bundle()
        val live = try {
            call(context, target, "getCapabilities", MediaStudioContract.CALL_TIMEOUT_MS) { proxy -> proxy.capabilities } ?: Bundle()
        } catch (e: CancellationException) {
            throw e
        } catch (_: MediaStudioPluginException) {
            Bundle()
        }
        fun source(key: String) = if (live.containsKey(key)) live else advertised
        fun strings(key: String) = MediaStudioBundles.stringsOf(source(key), key)?.filter { it.isNotBlank() }?.distinct().orEmpty()
        fun int(key: String) = MediaStudioBundles.intOf(source(key), key)
        fun text(key: String) = source(key).getString(key)?.takeIf { it.isNotBlank() }
        MediaStudioCapabilities(
            contractVersion = contractVersionOf(target),
            ops = strings(MediaStudioCapabilityKeys.OPS).filter { MediaStudioOps.isKnown(it) },
            videoEncoders = strings(MediaStudioCapabilityKeys.VIDEO_ENCODERS),
            audioEncoders = strings(MediaStudioCapabilityKeys.AUDIO_ENCODERS),
            videoOutputFormats = strings(MediaStudioCapabilityKeys.VIDEO_OUTPUT_FORMATS),
            audioOutputFormats = strings(MediaStudioCapabilityKeys.AUDIO_OUTPUT_FORMATS),
            frameFormats = strings(MediaStudioCapabilityKeys.FRAME_FORMATS),
            subtitleFormats = strings(MediaStudioCapabilityKeys.SUBTITLE_FORMATS),
            transitions = strings(MediaStudioCapabilityKeys.TRANSITIONS),
            maxConcurrentEncodes = int(MediaStudioCapabilityKeys.MAX_CONCURRENT_ENCODES),
            maxTasksPerToken = int(MediaStudioCapabilityKeys.MAX_TASKS_PER_TOKEN),
            storagePermission = source(MediaStudioCapabilityKeys.STORAGE_PERMISSION).takeIf { it.containsKey(MediaStudioCapabilityKeys.STORAGE_PERMISSION) }
                ?.getBoolean(MediaStudioCapabilityKeys.STORAGE_PERMISSION),
            libraryState = text(MediaStudioCapabilityKeys.LIBRARY_STATE)?.takeIf { it in MediaStudioCapabilityKeys.LIBRARY_STATES },
            libraryVersion = text(MediaStudioCapabilityKeys.LIBRARY_VERSION),
            warnings = strings(MediaStudioCapabilityKeys.WARNINGS),
            packageName = target.serviceInfo.packageName,
            pluginVersionName = info?.versionName,
            pluginVersionCode = info?.versionCode ?: 0L,
        )
    }

    /**
     * The plain answer of `probe` for [path] ([op] is `probe` or `audioProbe`), bounded by
     * [MediaStudioContract.PROBE_TIMEOUT_MS].
     * zh-CN: [path] 的 `probe` 普通应答 ([op] 为 `probe` 或 `audioProbe`), 受 [MediaStudioContract.PROBE_TIMEOUT_MS] 限制.
     */
    suspend fun probeMedia(context: Context, path: String, op: String = MediaStudioOps.PROBE): Map<String, Any?> = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        val request = MediaStudioBundles.request {
            putString(MediaStudioRequestKeys.OP, op)
            putString(MediaStudioRequestKeys.PATH, path)
        }
        val answer = call(context, target, op, MediaStudioContract.PROBE_TIMEOUT_MS) { proxy -> proxy.probe(request) }
        MediaStudioBundles.plain(MediaStudioBundles.answer(answer, op))
    }

    /**
     * Submits [request] and waits for its end: [listener] gets the task id and the progress events, the completion
     * returns its plain values, an error throws [MediaStudioPluginException] with the task id. The task holds a dedicated
     * binding lease and its own relay until it ends; a caller cancelled before the end (script stopped, `cancel`) cancels
     * the plugin task, and a plugin process that dies ends the task with `INTERNAL_ERROR`. The encoders [request] needs
     * are checked against the advertised ones first (check 14). The cues of `subtitlesParse` arrive as a descriptor
     * (contract version 2) and are read here, off the Binder thread ([MediaStudioCueFiles]); the descriptor is closed in
     * every case.
     * zh-CN: 提交 [request] 并等待其结束: [listener] 收到任务号与进度事件, 完成时返回其普通值, 出错时抛出带任务号的 [MediaStudioPluginException].
     * 任务在结束前持有专用绑定租约与自己的中转; 调用方在结束前被取消 (脚本停止, `cancel`) 时取消插件任务, 插件进程死亡时任务以 `INTERNAL_ERROR`
     * 结束. 提交前先按声明的编码器检查 [request] 所需的编码器 (第 14 项). `subtitlesParse` 的 cue 以描述符送达 (契约版本 2), 在这里离开
     * Binder 线程读取 ([MediaStudioCueFiles]); 描述符在任何情况下都会关闭.
     */
    suspend fun execute(context: Context, request: MediaStudioRequest, listener: MediaStudioTaskListener? = null): MediaStudioResult {
        val outcome = CompletableDeferred<Completion>()
        val delivered = AtomicReference<Completion?>(null)
        val relay = MediaStudioCallbackRelay(TaskSink(request.op, outcome, delivered, listener))
        val death = IBinder.DeathRecipient {
            outcome.completeExceptionally(MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INTERNAL_ERROR, "the $LABEL plugin process died"))
        }
        val leased = AtomicReference<AidlPluginHost.LeasedCall<Submitted>?>(null)
        try {
            return withContext(Dispatchers.IO) {
                val target = selectForCall(context)
                MediaStudioRequests.checkEncoders(request, advertisedEncoders(target), oggMuxer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                val bundle = MediaStudioBundles.submit(request)
                val call = lease(context, target, MediaStudioContract.CALL_TIMEOUT_MS, "submit", { late: Submitted -> runCatching { late.proxy.cancel(late.taskId) } }) { proxy ->
                    Submitted(proxy, proxy.submit(bundle, relay))
                }
                leased.set(call)
                val taskId = call.value.taskId
                try {
                    call.value.proxy.asBinder().linkToDeath(death, 0)
                } catch (_: RemoteException) {
                    death.binderDied()
                }
                listener?.onSubmitted(taskId)
                try {
                    val completion = outcome.await()
                    MediaStudioResult(completion.taskId, MediaStudioCueFiles.resolve(request.op, completion.values, completion.takeCuesFile(), completion.taskId))
                } catch (e: CancellationException) {
                    if (!outcome.isCompleted) runCatching { call.value.proxy.cancel(taskId) }
                    throw e
                } catch (e: MediaStudioPluginException) {
                    throw if (e.taskId == null) MediaStudioPluginException(e.error.copy(taskId = taskId), e) else e
                }
            }
        } finally {
            relay.clear()
            // A completion nobody consumed (the caller was cancelled meanwhile) still holds its descriptor.
            // zh-CN: 无人取走的完成结果 (调用方在此期间被取消) 仍持有描述符.
            MediaStudioCueFiles.closeQuietly(delivered.get()?.takeCuesFile())
            leased.get()?.let { call ->
                runCatching { call.value.proxy.asBinder().unlinkToDeath(death, 0) }
                runCatching { call.bindingLease.close() }
            }
        }
    }

    /** `cancel(taskId)`: true when the plugin cancelled a running or queued task. zh-CN: `cancel(taskId)`: 插件取消了运行中或排队的任务时为 true. */
    suspend fun cancel(context: Context, taskId: Int): Boolean = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        call(context, target, "cancel", MediaStudioContract.CALL_TIMEOUT_MS) { proxy -> proxy.cancel(taskId) }
    }

    /**
     * The tasks of [hostToken] in submit order as plain maps (`taskId`, `op`, `state`, `percent`, `stage`, `output`,
     * `origin`, `submittedAt`); the plugin keeps the last 16 finished tasks of each token.
     * zh-CN: [hostToken] 的任务, 按提交顺序以普通 map 表示 (`taskId`, `op`, `state`, `percent`, `stage`, `output`, `origin`, `submittedAt`);
     * 插件为每个 token 保留最近 16 个已结束的任务.
     */
    suspend fun listTasks(context: Context, hostToken: String): List<Map<String, Any?>> = withContext(Dispatchers.IO) {
        val target = selectForCall(context)
        val query = MediaStudioBundles.request { putString(MediaStudioRequestKeys.HOST_TOKEN, hostToken) }
        val answer = MediaStudioBundles.answer(call(context, target, "listTasks", MediaStudioContract.CALL_TIMEOUT_MS) { proxy -> proxy.listTasks(query) }, "listTasks")
        val tasks = MediaStudioBundles.plain(answer)[MediaStudioResultKeys.TASKS] as? List<*> ?: emptyList<Any?>()
        tasks.filterIsInstance<Map<*, *>>().map { task -> task.entries.associate { (key, value) -> key.toString() to value } }
    }

    /**
     * `PLUGIN_UNAVAILABLE` with the localized missing-plugin message, tagged for the install guide.
     * zh-CN: 带本地化缺插件文案的 `PLUGIN_UNAVAILABLE`, 已为安装引导打上标记.
     */
    fun missingPlugin(context: Context): MediaStudioPluginException = MissingPluginGuide.missing(
        MediaStudioErrorMapper.failure(MediaStudioErrorCodes.PLUGIN_UNAVAILABLE, context.getString(R.string.error_missing_required_plugin_for_module_label, LABEL)),
        MissingPluginGuide.plugin(GUIDE_PACKAGE_NAME, LABEL),
    )

    // ------------------------------------------------------------------ task events

    private class Submitted(val proxy: IMediaStudioPlugin, val taskId: Int)

    /**
     * The `onComplete` of a task: its plain values and the descriptor of `cuesFile`, which whoever takes it closes.
     * zh-CN: 任务的 `onComplete`: 普通值与 `cuesFile` 的描述符, 由取走它的一方关闭.
     */
    private class Completion(val taskId: Int, val values: Map<String, Any?>, cuesFile: ParcelFileDescriptor?) {
        private val cuesFile = AtomicReference(cuesFile)
        fun takeCuesFile(): ParcelFileDescriptor? = cuesFile.getAndSet(null)
    }

    /** Turns the callback Bundles of one task into [listener] calls and the [outcome]. zh-CN: 把一个任务的回调 Bundle 转为 [listener] 调用与 [outcome]. */
    private class TaskSink(
        private val op: String,
        private val outcome: CompletableDeferred<Completion>,
        private val delivered: AtomicReference<Completion?>,
        private val listener: MediaStudioTaskListener?,
    ) : MediaStudioCallbackRelay.Sink {

        override fun progress(taskId: Int, bundle: Bundle) {
            if (outcome.isCompleted) return
            val progress = MediaStudioProgress(
                taskId = MediaStudioBundles.intOf(bundle, MediaStudioProgressKeys.TASK_ID) ?: taskId,
                percent = (MediaStudioBundles.doubleOf(bundle, MediaStudioProgressKeys.PERCENT) ?: 0.0).coerceIn(0.0, 100.0),
                stage = bundle.getString(MediaStudioProgressKeys.STAGE)?.takeIf { it in MediaStudioContract.STAGES } ?: MediaStudioContract.STAGE_ENCODING,
                etaMillis = MediaStudioBundles.longOf(bundle, MediaStudioProgressKeys.ETA_MILLIS)?.takeIf { it >= 0 } ?: -1L,
            )
            runCatching { listener?.onProgress(progress) }
        }

        override fun complete(taskId: Int, bundle: Bundle) {
            val cuesFile = runCatching { MediaStudioCueFiles.descriptorOf(bundle) }.getOrNull()
            val completion = try {
                Completion(taskId, MediaStudioBundles.plain(MediaStudioBundles.answer(bundle, op, taskId)), cuesFile)
            } catch (e: MediaStudioPluginException) {
                MediaStudioCueFiles.closeQuietly(cuesFile)
                outcome.completeExceptionally(e)
                return
            }
            // Recorded before it is delivered, so execute() closes a descriptor nobody took; a second onComplete (or one
            // after an error) is dropped with its descriptor.
            // zh-CN: 先登记再交付, 使 execute() 能关闭无人取走的描述符; 第二个 onComplete (或出错后的) 连同描述符被丢弃.
            if (!delivered.compareAndSet(null, completion) || !outcome.complete(completion)) MediaStudioCueFiles.closeQuietly(completion.takeCuesFile())
        }

        override fun error(taskId: Int, bundle: Bundle) {
            val error = MediaStudioBundles.errorOf(bundle, taskId)
                ?: MediaStudioErrorMapper.normalize(MediaStudioErrorCodes.INTERNAL_ERROR, "$op failed without an error code", taskId)
            outcome.completeExceptionally(MediaStudioPluginException(error))
        }
    }

    // ------------------------------------------------------------------ selection

    private suspend fun selectForCall(context: Context): AidlPluginHost.Discovered = try {
        selectOrThrow(context)
    } catch (e: CancellationException) {
        throw e
    } catch (e: MediaStudioPluginException) {
        throw e
    } catch (t: Throwable) {
        // The cause keeps the missing-plugin tag of AidlPluginHost (MissingPluginGuide walks the cause chain).
        // zh-CN: cause 保留 AidlPluginHost 打上的缺插件标记 (MissingPluginGuide 会沿 cause 链查找).
        throw MediaStudioPluginException(discoveryError(context, t), t)
    }

    /**
     * Why no plugin was selected: none installed (`PLUGIN_UNAVAILABLE`), none enabled and authorized (`PLUGIN_DISABLED`),
     * one that needs a newer host or none that speaks this contract (`PLUGIN_INCOMPATIBLE`).
     * zh-CN: 未选中插件的原因: 未安装 (`PLUGIN_UNAVAILABLE`), 没有已启用且已授权的 (`PLUGIN_DISABLED`), 需要更新的宿主或没有支持本契约的
     * (`PLUGIN_INCOMPATIBLE`).
     */
    private suspend fun discoveryError(context: Context, cause: Throwable): MediaStudioError {
        val mapped = MediaStudioErrorMapper.fromThrowable(cause, MediaStudioErrorMapper.Phase.DISCOVERY)
        if (mapped.code != MediaStudioErrorCodes.PLUGIN_UNAVAILABLE) return mapped
        val discovered = try {
            host.discover(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val message = cause.message?.takeIf { it.isNotBlank() } ?: mapped.message
        if (discovered.isEmpty()) return MediaStudioErrorMapper.normalize(MediaStudioErrorCodes.PLUGIN_UNAVAILABLE, message)
        val packages = discovered.map { it.serviceInfo.packageName }.distinct()
        val usable = discovered.filter { item ->
            val packageName = item.serviceInfo.packageName
            PluginTrustManager.isAuthorized(context, packageName) && PluginEnableStore.isEnabled(context, packageName, defaultEnabled)
        }
        if (usable.isEmpty()) {
            return MediaStudioErrorMapper.normalize(MediaStudioErrorCodes.PLUGIN_DISABLED, "$message (${packages.joinToString()})")
        }
        val hostVersion = BuildConfig.VERSION_CODE.toLong()
        usable.forEach { item ->
            val requires = PluginCapabilityResolver.resolveRequiresHostVersion(item.pluginInfo?.capabilities ?: return@forEach)
            if (!PluginCapabilityResolver.isHostVersionCompatible(hostVersion, requires)) {
                return MediaStudioErrorMapper.normalize(
                    MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE,
                    "${item.serviceInfo.packageName} requires host version $requires, this host is $hostVersion",
                )
            }
        }
        if (usable.all { it.pluginInfo == null }) {
            val unreadable = usable.first()
            val detail = unreadable.error?.message?.takeIf { it.isNotBlank() } ?: "no plugin information"
            return MediaStudioErrorMapper.normalize(
                MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE,
                "${unreadable.serviceInfo.packageName} does not answer media studio contract version ${MediaStudioContract.CONTRACT_VERSION}: $detail",
            )
        }
        return MediaStudioErrorMapper.normalize(MediaStudioErrorCodes.PLUGIN_INCOMPATIBLE, message)
    }

    internal suspend fun selectOrThrow(context: Context): AidlPluginHost.Discovered = host.selectOrThrow(
        context = context,
        engineId = null,
        engine = MediaStudioPluginIds.ENGINE,
        variant = MediaStudioPluginIds.VARIANT_DEFAULT,
        label = LABEL,
    )

    internal fun validatePluginInfo(info: PluginInfo): PluginInfo = info.also {
        require(it.engine == MediaStudioPluginIds.ENGINE) { "Unexpected media studio plugin engine: ${it.engine}" }
        require(it.variant == MediaStudioPluginIds.VARIANT_DEFAULT) { "Unexpected media studio plugin variant: ${it.variant}" }
        val capabilities = requireNotNull(it.capabilities) { "media studio plugin capabilities are missing" }
        val contractVersion = MediaStudioBundles.intOf(capabilities, MediaStudioCapabilityKeys.CONTRACT_VERSION) ?: 0
        require(MediaStudioContract.supportsContractVersion(contractVersion)) { "Unsupported media studio contract version: $contractVersion" }
        val requiredHostVersion = PluginCapabilityResolver.resolveRequiresHostVersion(capabilities) ?: 0L
        require(requiredHostVersion >= MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE) {
            "media studio plugin required host version $requiredHostVersion is below ${MediaStudioPluginIds.REQUIRED_HOST_VERSION_CODE}"
        }
    }

    private fun contractVersionOf(target: AidlPluginHost.Discovered): Int {
        val capabilities = target.pluginInfo?.capabilities ?: Bundle()
        return MediaStudioBundles.intOf(capabilities, MediaStudioCapabilityKeys.CONTRACT_VERSION)?.takeIf { MediaStudioContract.supportsContractVersion(it) }
            ?: MediaStudioContract.CONTRACT_VERSION
    }

    /** The advertised encoder ids, or null when the plugin advertised neither list. zh-CN: 声明的编码器 id; 插件两个列表都未声明时为 null. */
    private fun advertisedEncoders(target: AidlPluginHost.Discovered): Set<String>? {
        val capabilities = target.pluginInfo?.capabilities ?: return null
        val video = MediaStudioBundles.stringsOf(capabilities, MediaStudioCapabilityKeys.VIDEO_ENCODERS)
        val audio = MediaStudioBundles.stringsOf(capabilities, MediaStudioCapabilityKeys.AUDIO_ENCODERS)
        if (video == null && audio == null) return null
        return (video.orEmpty() + audio.orEmpty()).toSet()
    }

    private fun validateService(context: Context, serviceInfo: ServiceInfo) {
        require(serviceInfo.exported && serviceInfo.enabled) { "media studio plugin service is not exported and enabled" }
        require(serviceInfo.permission == MediaStudioPluginActions.PLUGIN_PERMISSION) {
            "media studio plugin service must require ${MediaStudioPluginActions.PLUGIN_PERMISSION}"
        }
        val component = ComponentName(serviceInfo.packageName, serviceInfo.name)
        require(component in queryContractServices(context, serviceInfo.packageName)) {
            "media studio plugin service does not declare the required action and category"
        }
    }

    private fun queryContractServices(context: Context, packageName: String): Set<ComponentName> {
        val intent = Intent(ACTION_MEDIA_STUDIO).apply {
            addCategory(MediaStudioPluginActions.SERVICE_CATEGORY)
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

    /** A short call on the pooled binding, bounded by [timeoutMs]. zh-CN: 连接池绑定上的短调用, 受 [timeoutMs] 限制. */
    private suspend fun <T> call(context: Context, target: AidlPluginHost.Discovered, label: String, timeoutMs: Long, block: (IMediaStudioPlugin) -> T): T = try {
        withTimeout(timeoutMs) { host.call(context.applicationContext, target, retryOnRemoteException = false, block = block) }
    } catch (e: TimeoutCancellationException) {
        throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INTERNAL_ERROR, "$label did not answer within $timeoutMs ms", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: MediaStudioPluginException) {
        throw e
    } catch (t: Throwable) {
        throw MediaStudioErrorMapper.wrap(t, MediaStudioErrorMapper.Phase.CALL)
    }

    /**
     * A call whose result keeps a dedicated binding lease (a submitted task). A result the plugin answers after the
     * timeout or after the caller is cancelled goes to [abandon] and its binding is released
     * ([AidlPluginHost.withTimeoutAbandoningLate]).
     * zh-CN: 其结果持有专用绑定租约的调用 (已提交的任务). 插件在超时或调用方被取消之后才应答的结果交给 [abandon] 并释放其绑定.
     */
    private suspend fun <T> lease(
        context: Context,
        target: AidlPluginHost.Discovered,
        timeoutMs: Long,
        label: String,
        abandon: (T) -> Unit,
        block: (IMediaStudioPlugin) -> T,
    ): AidlPluginHost.LeasedCall<T> = try {
        AidlPluginHost.withTimeoutAbandoningLate(timeoutMs, abandon) {
            host.callWithDedicatedBindingLease(context.applicationContext, target, retryOnRemoteException = false, block = block)
        }
    } catch (e: TimeoutCancellationException) {
        throw MediaStudioErrorMapper.failure(MediaStudioErrorCodes.INTERNAL_ERROR, "$label did not answer within $timeoutMs ms", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: MediaStudioPluginException) {
        throw e
    } catch (t: Throwable) {
        throw MediaStudioErrorMapper.wrap(t, MediaStudioErrorMapper.Phase.CALL)
    }
}

/**
 * The callback stub handed to the plugin for one submitted task: it holds its sink only through an [AtomicReference]
 * that [clear] empties when the task ends, so a plugin process that keeps the proxy does not pin the script (C30); later
 * events are dropped.
 * zh-CN: 为一个已提交任务交给插件的回调存根: 只经 [AtomicReference] 持有接收方, 任务结束时由 [clear] 清空, 插件进程持有的代理不会钉住脚本 (C30);
 * 之后的事件被丢弃.
 */
internal class MediaStudioCallbackRelay(sink: Sink) : IMediaStudioCallback.Stub() {

    interface Sink {
        fun progress(taskId: Int, bundle: Bundle)
        fun complete(taskId: Int, bundle: Bundle)
        fun error(taskId: Int, bundle: Bundle)
    }

    private val target = AtomicReference<Sink?>(sink)

    override fun onProgress(taskId: Int, progress: Bundle?) {
        target.get()?.progress(taskId, progress ?: Bundle())
    }

    override fun onComplete(taskId: Int, result: Bundle?) {
        val sink = target.get()
        if (sink == null) {
            // A late result still owns its descriptor (contract version 2). zh-CN: 迟到的结果仍持有描述符 (契约版本 2).
            MediaStudioCueFiles.closeQuietly(runCatching { MediaStudioCueFiles.descriptorOf(result) }.getOrNull())
            return
        }
        sink.complete(taskId, result ?: Bundle())
    }

    override fun onError(taskId: Int, error: Bundle?) {
        target.get()?.error(taskId, error ?: Bundle())
    }

    fun clear() {
        target.set(null)
    }
}
