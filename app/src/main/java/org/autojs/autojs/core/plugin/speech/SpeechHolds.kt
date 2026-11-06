package org.autojs.autojs.core.plugin.speech

import android.os.Bundle
import org.autojs.plugin.speech.api.ISpeechPlugin
import org.autojs.plugin.speech.api.ISpeechResidentObserver
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechResultKeys
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A prewarming lease of `speech.prepare` (contract version 3, 3-Macaw Speech roadmap D184, D185): the plugin keeps the
 * engines of [modelId] loaded while the lease is held, and the host keeps the dedicated binding the lease was issued on,
 * so the plugin process stays bound at the host's importance. [release] returns the lease and ends the binding; the
 * death of the host process returns it as well (the plugin watches the callback Binder of `prepare`).
 * zh-CN: `speech.prepare` 的预热租约 (契约版本 3, 3-Macaw Speech 路线图 D184, D185): 持有期间插件保持 [modelId] 的引擎已加载, 宿主保持发放租约
 * 所用的专用绑定, 使插件进程以宿主的重要性保持绑定. [release] 归还租约并结束绑定; 宿主进程死亡同样归还 (插件监视 `prepare` 的回调 Binder).
 */
class SpeechLease internal constructor(
    val leaseId: String,
    val modelId: String?,
    val loadMillis: Long,
    private val plugin: ISpeechPlugin,
    private val binding: Closeable,
) {

    private val released = AtomicBoolean(false)

    val isReleased: Boolean
        get() = released.get()

    /** `{ leaseId, modelId, loadMillis }` as `speech.prepare` answers it. zh-CN: `speech.prepare` 应答的 `{ leaseId, modelId, loadMillis }`. */
    fun result(): Map<String, Any?> = linkedMapOf(
        SpeechResultKeys.LEASE_ID to leaseId,
        SpeechResultKeys.MODEL_ID to modelId,
        SpeechResultKeys.LOAD_MILLIS to SpeechValues.number(loadMillis),
    )

    /**
     * Returns the lease to the plugin and ends the binding; answers false when it was released before or the plugin no
     * longer held it (`LEASE_NOT_FOUND`, a plugin process that died). Other errors leave as [SpeechPluginException],
     * with the binding ended all the same.
     * zh-CN: 把租约归还插件并结束绑定; 之前已归还, 或插件已不再持有 (`LEASE_NOT_FOUND`, 插件进程已死亡) 时返回 false. 其他错误以
     * [SpeechPluginException] 离开, 绑定照样结束.
     */
    fun release(): Boolean {
        if (!released.compareAndSet(false, true)) return false
        return try {
            SpeechBundles.answer(plugin.release(SpeechBundles.release(leaseId)), "release")
            true
        } catch (e: SpeechPluginException) {
            if (e.code == SpeechErrorCodes.LEASE_NOT_FOUND) false else throw e
        } catch (e: android.os.RemoteException) {
            false
        } finally {
            runCatching { binding.close() }
        }
    }
}

/**
 * The resident hits a script watches with `speech.resident.on('hit')` (contract version 3, roadmap D194): the observer
 * stays registered on a dedicated binding until [close], which unregisters it; a plugin process that dies drops the
 * registration with it.
 * zh-CN: 脚本以 `speech.resident.on('hit')` 关注的常驻命中 (契约版本 3, 路线图 D194): 观察者在专用绑定上保持注册直到 [close] 将其注销; 插件进程
 * 死亡时注册随之失效.
 */
class SpeechResidentWatch internal constructor(
    private val plugin: ISpeechPlugin,
    private val observer: SpeechResidentObserverBinder,
    private val binding: Closeable,
) : Closeable {

    private val closed = AtomicBoolean(false)

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        observer.detach()
        runCatching { plugin.unregisterResidentObserver(observer) }
        runCatching { binding.close() }
    }
}

/**
 * Receives the resident hits on a Binder thread and hands their script values to [onHit] until it is detached.
 * zh-CN: 在 Binder 线程上接收常驻命中, 在被摘除前把其脚本值交给 [onHit].
 */
internal class SpeechResidentObserverBinder(private val onHit: (Map<String, Any?>) -> Unit) : ISpeechResidentObserver.Stub() {

    private val attached = AtomicBoolean(true)

    fun detach() {
        attached.set(false)
    }

    override fun onHit(hit: Bundle?) {
        if (!attached.get()) return
        runCatching { onHit(SpeechBundles.residentHit(SpeechBundles.plain(hit))) }
    }
}
