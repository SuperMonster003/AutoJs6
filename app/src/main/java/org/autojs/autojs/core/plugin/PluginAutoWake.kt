package org.autojs.autojs.core.plugin

import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Looper
import android.util.Log
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.center.PluginWakeManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Wakes plugins whose service binding the system refused, so that users never need the Plugin Center "Activate"
 * action. ColorOS refuses to bind a plugin whenever its process is not running (not only before the first run);
 * starting the plugin's wake activity (no display, it finishes at once) lets the next binding succeed, usually after
 * about 300 ms. Bind sites throw [PluginBindRefusedException] when `bindService` returns false and wrap the binding in
 * [retryRefusedBind] (coroutines) or [retryRefusedBindBlocking] (worker threads).
 *
 * Bind sites throw [PluginBindDeniedException] when `bindService` throws a SecurityException (an IntentFirewall rule,
 * or a system that blocks one app from starting another). For a plugin signed with the official certificate the same
 * calls wake it and bind exactly once more, under the same conditions and backoff (docs/issues/ROADMAP.md D26); a
 * third-party plugin is not woken, since its SecurityException usually means a permission it does not declare.
 *
 * A plugin is woken when it is enabled in the Plugin Center (or only suspended because it could not be reached) and
 * authorized; [UserRequest] lifts that condition for a call the user asked for, such as switching a plugin on,
 * [Rebind] keeps it but ignores the backoff for bounded rebinds of a session the user keeps open, and [Off] keeps a
 * call from waking at all (the Plugin Center list, which would otherwise start every plugin at once).
 * Starting the wake activity needs AutoJs6 in the foreground or the "display over other apps" permission; otherwise
 * the system ignores it and the call fails as before. [PluginWakePolicy] backs off after wakes that did not help.
 *
 * zh-CN: 唤醒系统拒绝绑定其服务的插件, 使用户不再需要插件中心的 "激活" 操作. ColorOS 在插件进程未运行时一律拒绝绑定 (不只是首次运行前);
 * 启动插件的唤醒 Activity (无界面, 立即结束) 后, 下一次绑定通常在约 300 ms 后即可成功. 各绑定点在 `bindService` 返回 false 时抛出
 * [PluginBindRefusedException], 并用 [retryRefusedBind] (协程) 或 [retryRefusedBindBlocking] (工作线程) 包裹绑定.
 * 各绑定点在 `bindService` 抛出 SecurityException (IntentFirewall 规则, 或拦截一个应用启动另一个应用的系统) 时抛出
 * [PluginBindDeniedException]. 对使用官方证书签名的插件, 同样的调用在相同的条件与退避下唤醒它并恰好再绑定一次 (docs/issues/ROADMAP.md D26);
 * 第三方插件不唤醒, 因为它的 SecurityException 通常意味着没有声明所需的权限.
 * 插件在插件中心已启用 (或只是因无法连接而被挂起) 且已授权时才会被唤醒; [UserRequest] 为用户主动发起的调用 (例如打开插件开关) 取消该条件,
 * [Rebind] 保留该条件但在重绑用户保持开启的会话时忽略退避 (次数有限), [Off] 让调用完全不唤醒 (插件中心列表, 否则会一次启动全部插件).
 * 启动唤醒 Activity 需要 AutoJs6 位于前台或拥有 "显示在其他应用上层" 权限, 否则系统会忽略, 调用照旧失败. [PluginWakePolicy] 在唤醒无效后退避.
 */
object PluginAutoWake {

    private const val TAG = "PluginAutoWake"

    private val policy = PluginWakePolicy()

    /** [PluginWakePolicy.REPEAT_WINDOW_MS]; tests shorten it. zh-CN: 测试会缩短它. */
    @VisibleForTesting
    @Volatile
    internal var repeatWindowMs = PluginWakePolicy.REPEAT_WINDOW_MS
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val blockingLocks = ConcurrentHashMap<String, ReentrantLock>()

    private val wakeCounts = ConcurrentHashMap<String, AtomicInteger>()

    /** Wake activities started for [packageName] so far; device tests read it. zh-CN: 已为该包启动的唤醒次数; 供设备测试读取. */
    @VisibleForTesting
    internal fun wakesStartedFor(packageName: String): Int = wakeCounts[packageName]?.get() ?: 0

    enum class Mode {
        ON_DEMAND, USER_REQUEST, REBIND, OFF;

        /**
         * Whether the plugin must be enabled in the Plugin Center (or only suspended) and authorized to be woken.
         * zh-CN: 唤醒前插件是否须在插件中心已启用 (或只是被挂起) 且已授权.
         */
        val needsEligibility: Boolean
            get() = this == ON_DEMAND || this == REBIND

        /**
         * Whether a recent wake that did not help ([PluginWakePolicy]) keeps this call from waking.
         * zh-CN: 最近一次无效的唤醒 ([PluginWakePolicy]) 是否阻止本次调用唤醒.
         */
        val honorsBackoff: Boolean
            get() = this == ON_DEMAND
    }

    /** How the calls in a coroutine may wake plugins. zh-CN: 协程中的调用可以如何唤醒插件. */
    class Scope(val mode: Mode) : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<Scope>
    }

    /**
     * The user asked for the call: wake even a plugin that is not enabled yet, and despite the backoff, but not again
     * within [PluginWakePolicy.REPEAT_WINDOW_MS] of a wake that did not help (D32).
     * zh-CN: 用户主动发起: 未启用的插件也唤醒, 也不受退避限制, 但无效唤醒后的 [PluginWakePolicy.REPEAT_WINDOW_MS] 内不再唤醒 (D32).
     */
    val UserRequest: CoroutineContext = Scope(Mode.USER_REQUEST)

    /**
     * Rebinding a session the user keeps open: wake an enabled and authorized plugin on every refusal, even while an
     * earlier wake that did not help backs it off; the caller bounds its attempts. On ColorOS a wake does not help when
     * the process it started ends again before the binding (the package stopped or its process killed right after the
     * wake), and the backoff would then keep the remaining rebind attempts from waking at all.
     * zh-CN: 重绑用户保持开启的会话: 每次被拒都唤醒已启用且已授权的插件, 即使先前无效的唤醒使其处于退避期; 尝试次数由调用方限定.
     * ColorOS 上唤醒启动的进程若在绑定前又结束 (唤醒后包随即被停止或进程被结束), 唤醒无效, 退避会让余下的重绑都不再唤醒.
     */
    val Rebind: CoroutineContext = Scope(Mode.REBIND)

    /** Never wake. zh-CN: 从不唤醒. */
    val Off: CoroutineContext = Scope(Mode.OFF)

    /**
     * How the system answered a binding that did not hold: [REFUSED] (`bindService` returned false) is retried after
     * each pause of [PluginWakePolicy.RETRY_DELAYS_MS]; [DENIED] (`bindService` threw a SecurityException) is retried
     * once, after [PluginWakePolicy.DENIED_RETRY_DELAY_MS], and only for an official plugin (D26).
     * zh-CN: 系统如何回应未成功的绑定: [REFUSED] (`bindService` 返回 false) 在 [PluginWakePolicy.RETRY_DELAYS_MS] 的每次等待后重试;
     * [DENIED] (`bindService` 抛出 SecurityException) 只在 [PluginWakePolicy.DENIED_RETRY_DELAY_MS] 之后重试一次, 且只对官方插件 (D26).
     */
    @VisibleForTesting
    internal enum class Refusal(val retryDelaysMs: LongArray) {
        REFUSED(PluginWakePolicy.RETRY_DELAYS_MS),
        DENIED(longArrayOf(PluginWakePolicy.DENIED_RETRY_DELAY_MS)),
    }

    /**
     * What the wake retries need from the system: [AndroidWaker] in the app, fakes in JVM tests.
     * zh-CN: 唤醒重试需要系统提供的能力: 应用中为 [AndroidWaker], JVM 测试中为替身.
     */
    @VisibleForTesting
    internal interface Waker {
        /** See [PluginAutoWake.isEligible]. zh-CN: 见 [PluginAutoWake.isEligible]. */
        fun isEligible(packageName: String, defaultEnabled: Boolean): Boolean

        /** Whether [packageName] is signed with the official certificate. zh-CN: [packageName] 是否使用官方证书签名. */
        fun isOfficial(packageName: String): Boolean

        /** Starts the wake activity of [packageName]; false when it could not be started. zh-CN: 启动唤醒 Activity; 无法启动时为 false. */
        fun startWake(packageName: String): Boolean

        /** Whether the caller runs on the main thread, where blocking retries never wake. zh-CN: 调用方是否在主线程上 (阻塞式重试在主线程上从不唤醒). */
        fun isMainThread(): Boolean

        fun log(message: String, warning: Boolean)
    }

    private class AndroidWaker(context: Context) : Waker {
        private val appContext = context.applicationContext ?: context

        override fun isEligible(packageName: String, defaultEnabled: Boolean) = PluginAutoWake.isEligible(appContext, packageName, defaultEnabled)

        override fun isOfficial(packageName: String) = runCatching {
            PluginTrustManager.resolveTrustInfo(appContext, packageName).isOfficial
        }.getOrDefault(false)

        override fun startWake(packageName: String) = PluginWakeManager.tryAutoWakeIfNeeded(appContext, packageName)

        override fun isMainThread() = Looper.myLooper() == Looper.getMainLooper()

        override fun log(message: String, warning: Boolean) {
            if (warning) Log.w(TAG, message) else Log.i(TAG, message)
        }
    }

    /**
     * Whether [packageName] is enabled in the Plugin Center (or only suspended because it was unreachable) and
     * authorized, the condition for waking it on demand.
     * zh-CN: [packageName] 是否在插件中心已启用 (或只是因无法连接而被挂起) 且已授权, 即按需唤醒的条件.
     */
    fun isEligible(context: Context, packageName: String, defaultEnabled: Boolean = true): Boolean = runCatching {
        (PluginEnableStore.isEnabled(context, packageName, defaultEnabled) || PluginEnableStore.isSuspended(context, packageName)) &&
                PluginTrustManager.isAuthorized(context, packageName)
    }.getOrDefault(false)

    /**
     * Runs [bind]; when the system refuses the binding (a [PluginBindRefusedException], also as a cause) and the
     * plugin may be woken, wakes it and runs [bind] again after each pause of [PluginWakePolicy.RETRY_DELAYS_MS] until
     * it succeeds. When the binding threw a SecurityException (a [PluginBindDeniedException]) and the plugin is an
     * official one that may be woken, wakes it and runs [bind] once more (D26). Within [PluginWakePolicy.REPEAT_WINDOW_MS]
     * of a wake that did not help, a denied binding is not woken again in any scope and a refused one not in the
     * [UserRequest] scope (D32; [Mode.ON_DEMAND] already backs off), so that one user action wakes the plugin once.
     * Concurrent calls for one package share one wake.
     * zh-CN: 执行 [bind]; 系统拒绝绑定 ([PluginBindRefusedException], 也可作为原因) 且插件可以唤醒时, 唤醒插件并在
     * [PluginWakePolicy.RETRY_DELAYS_MS] 的每次等待后再次执行 [bind], 直至成功. 绑定抛出 SecurityException ([PluginBindDeniedException])
     * 且插件是可以唤醒的官方插件时, 唤醒插件并再执行一次 [bind] (D26). 唤醒无效后的 [PluginWakePolicy.REPEAT_WINDOW_MS] 内,
     * 被拒 (SecurityException) 的绑定在任何模式下都不再唤醒, 被拒绝的绑定在 [UserRequest] 模式下不再唤醒 (D32; [Mode.ON_DEMAND] 本来就会退避),
     * 使一次用户操作只唤醒一次. 同一包的并发调用共用一次唤醒.
     */
    suspend fun <T> retryRefusedBind(
        context: Context,
        packageName: String,
        defaultEnabled: Boolean = true,
        bind: suspend () -> T,
    ): T = retryRefusedBind(AndroidWaker(context), packageName, defaultEnabled, { delay(it) }, bind)

    @VisibleForTesting
    internal suspend fun <T> retryRefusedBind(
        waker: Waker,
        packageName: String,
        defaultEnabled: Boolean,
        pause: suspend (Long) -> Unit,
        bind: suspend () -> T,
    ): T {
        try {
            return bind()
        } catch (first: Throwable) {
            val refusal = first.refusal() ?: throw first
            val mode = currentCoroutineContext()[Scope]?.mode ?: Mode.ON_DEMAND
            if (!mayWake(waker, packageName, defaultEnabled, mode, refusal)) throw first
            val lock = locks.getOrPut(packageName) { Mutex() }
            val waited = !lock.tryLock()
            if (waited) lock.lock()
            try {
                // A call that waited here may find the plugin already awake. A denied binding that did not wait goes
                // straight to the wake, so that it binds only once more (D26).
                // zh-CN: 在此等待的调用可能发现插件已被唤醒. 未等待的被拒 (SecurityException) 绑定直接唤醒, 从而只再绑定一次 (D26).
                if (waited || refusal == Refusal.REFUSED) {
                    try {
                        return bind()
                    } catch (again: Throwable) {
                        if (again.refusal() == null) throw again
                    }
                }
                if ((mode.honorsBackoff && !policy.mayWake(packageName)) || repeatsIneffectiveWake(packageName, refusal, mode)) throw first
                if (!wake(waker, packageName, refusal)) throw first
                var last = first
                for (delayMs in refusal.retryDelaysMs) {
                    pause(delayMs)
                    try {
                        return bind().also { policy.onWakeHelped(packageName) }
                    } catch (again: Throwable) {
                        if (again.refusal() == null) throw again
                        last = again
                    }
                }
                gaveUp(waker, packageName)
                throw last
            } finally {
                lock.unlock()
            }
        }
    }

    /**
     * [retryRefusedBind] for code that binds on a worker thread and waits by blocking it; on the main thread it never
     * wakes.
     * zh-CN: 供在工作线程上绑定并以阻塞方式等待的代码使用的 [retryRefusedBind]; 在主线程上从不唤醒.
     */
    fun <T> retryRefusedBindBlocking(
        context: Context,
        packageName: String,
        defaultEnabled: Boolean = true,
        bind: () -> T,
    ): T = retryRefusedBindBlocking(AndroidWaker(context), packageName, defaultEnabled, Thread::sleep, bind)

    @VisibleForTesting
    internal fun <T> retryRefusedBindBlocking(
        waker: Waker,
        packageName: String,
        defaultEnabled: Boolean,
        sleep: (Long) -> Unit,
        bind: () -> T,
    ): T {
        try {
            return bind()
        } catch (first: Throwable) {
            val refusal = first.refusal() ?: throw first
            if (waker.isMainThread()) throw first
            if (!mayWake(waker, packageName, defaultEnabled, Mode.ON_DEMAND, refusal)) throw first
            val lock = blockingLocks.getOrPut(packageName) { ReentrantLock() }
            val waited = !lock.tryLock()
            if (waited) lock.lock()
            try {
                if (waited || refusal == Refusal.REFUSED) {
                    try {
                        return bind()
                    } catch (again: Throwable) {
                        if (again.refusal() == null) throw again
                    }
                }
                if (!policy.mayWake(packageName) || !wake(waker, packageName, refusal)) throw first
                var last = first
                for (delayMs in refusal.retryDelaysMs) {
                    sleep(delayMs)
                    try {
                        return bind().also { policy.onWakeHelped(packageName) }
                    } catch (again: Throwable) {
                        if (again.refusal() == null) throw again
                        last = again
                    }
                }
                gaveUp(waker, packageName)
                throw last
            } finally {
                lock.unlock()
            }
        }
    }

    /**
     * `bindService` for code that waits on a worker thread: when the system refuses to bind [intent] (an explicit
     * component of a plugin), wakes the plugin and binds again (see [retryRefusedBindBlocking]); on the main thread it
     * only binds once. Returns true when the binding holds [connection], which the caller then unbinds. Unlike
     * `bindService`, a binding the system refused or that threw (an interrupted wake retry included) has already been
     * unbound: `bindService` registers [connection] before the system answers (docs/memory-phase2/ROADMAP.md C43).
     * A SecurityException that the binding still throws after the wake of an official plugin (D26) reaches the caller
     * as `bindService` threw it.
     * zh-CN: 供在工作线程上等待的代码使用的 `bindService`: 系统拒绝绑定 [intent] (插件的显式组件) 时唤醒插件并重新绑定 (见
     * [retryRefusedBindBlocking]); 在主线程上只绑定一次. 绑定持有 [connection] 时返回 true, 之后由调用方解绑. 与 `bindService` 不同,
     * 被系统拒绝或抛出异常 (包括唤醒重试被中断) 的绑定已经解绑: `bindService` 在系统应答之前就登记了 [connection]
     * (docs/memory-phase2/ROADMAP.md C43). 官方插件唤醒后 (D26) 绑定仍抛出的 SecurityException 按 `bindService` 抛出时的原样交给调用方.
     */
    fun bindServiceWaking(context: Context, intent: Intent, connection: ServiceConnection, flags: Int): Boolean =
        unbindUnlessBound({ context.unbindService(connection) }) {
            val packageName = intent.component?.packageName ?: intent.`package`
            if (packageName == null) {
                context.bindService(intent, connection, flags)
            } else try {
                retryRefusedBindBlocking(context, packageName) {
                    val bound = try {
                        context.bindService(intent, connection, flags)
                    } catch (denied: SecurityException) {
                        throw PluginBindDeniedException(packageName, "bindService SecurityException: ${intent.component ?: packageName}", denied)
                    }
                    if (!bound) {
                        throw PluginBindRefusedException(packageName, "bindService failed: ${intent.component ?: packageName}")
                    }
                    true
                }
            } catch (_: PluginBindRefusedException) {
                false
            } catch (denied: PluginBindDeniedException) {
                throw denied.cause ?: denied
            }
        }

    /**
     * Runs [bind] and, unless it returned true, also when it threw, [unbind]. Unbinding a connection that `bindService`
     * never registered throws IllegalArgumentException, which is ignored like any other failure to unbind.
     * zh-CN: 执行 [bind], 除非它返回 true, 否则 (包括抛出异常时) 执行 [unbind]. 解绑 `bindService` 从未登记的连接会抛出
     * IllegalArgumentException, 与其他解绑失败一样被忽略.
     */
    @VisibleForTesting
    internal fun unbindUnlessBound(unbind: () -> Unit, bind: () -> Boolean): Boolean {
        var bound = false
        try {
            bound = bind()
        } finally {
            if (!bound) runCatching { unbind() }
        }
        return bound
    }

    /**
     * The kind of refused binding this error, or one of its causes, is; null for any other error.
     * zh-CN: 该错误或其原因链中被拒绑定的类型; 其他错误为 null.
     */
    @VisibleForTesting
    internal fun Throwable.refusal(): Refusal? = generateSequence(this) { it.cause }.take(8).firstNotNullOfOrNull {
        when (it) {
            is PluginBindRefusedException -> Refusal.REFUSED
            is PluginBindDeniedException -> Refusal.DENIED
            else -> null
        }
    }

    private fun mayWake(waker: Waker, packageName: String, defaultEnabled: Boolean, mode: Mode, refusal: Refusal): Boolean = when (mode) {
        Mode.OFF -> false
        else -> (!mode.honorsBackoff || policy.mayWake(packageName)) &&
                (!mode.needsEligibility || waker.isEligible(packageName, defaultEnabled)) &&
                (refusal == Refusal.REFUSED || waker.isOfficial(packageName)) &&
                !repeatsIneffectiveWake(packageName, refusal, mode)
    }

    /**
     * A binding right after a wake that did not help, within the same user action: a denied one in any mode (D26), a
     * refused one in [Mode.USER_REQUEST] (D32), the mode that ignores the backoff. [Mode.REBIND] still wakes on every
     * refusal, since its caller bounds the attempts of a session the user keeps open.
     * zh-CN: 紧接在无效唤醒之后 (同一次用户操作内) 的绑定: 被拒 (SecurityException) 的在任何模式下 (D26), 被拒绝的在不受退避限制的
     * [Mode.USER_REQUEST] 模式下 (D32). [Mode.REBIND] 仍在每次被拒时唤醒, 因为调用方限定了用户保持开启的会话的重绑次数.
     */
    private fun repeatsIneffectiveWake(packageName: String, refusal: Refusal, mode: Mode): Boolean =
        (refusal == Refusal.DENIED || mode == Mode.USER_REQUEST) && policy.failedWithin(packageName, repeatWindowMs)

    private fun wake(waker: Waker, packageName: String, refusal: Refusal): Boolean {
        val started = waker.startWake(packageName)
        val reason = if (refusal == Refusal.DENIED) " (SecurityException)" else ""
        if (started) {
            wakeCounts.getOrPut(packageName) { AtomicInteger() }.incrementAndGet()
            waker.log("woke $packageName after a refused binding$reason", warning = false)
        } else {
            policy.onWakeFailed(packageName)
            waker.log("could not wake $packageName after a refused binding$reason", warning = true)
        }
        return started
    }

    private fun gaveUp(waker: Waker, packageName: String) {
        policy.onWakeFailed(packageName)
        waker.log("binding $packageName was still refused after the wake", warning = true)
    }
}
