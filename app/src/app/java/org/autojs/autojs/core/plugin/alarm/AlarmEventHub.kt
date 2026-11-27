package org.autojs.autojs.core.plugin.alarm

import android.content.Context
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.runtime.api.modules.alarms.AlarmErrorMapper
import org.autojs.plugin.alarm.api.AlarmBundles
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmEvent
import org.autojs.plugin.alarm.api.IAlarmEventCallback
import org.autojs.plugin.alarm.api.IAlarmPlugin
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException

/**
 * The live listeners of the host process (3-Chime Alarm roadmap T13): each listener wants a set of event types; the
 * union decides what the host registers with the plugin. Sinks run on the thread that delivers the event (a Binder
 * thread), and one failing sink does not stop the others. Pure Kotlin.
 *
 * zh-CN: 宿主进程的实时监听者 (3-Chime Alarm 路线图 T13): 每个监听者需要一组事件类型; 其并集决定宿主向插件注册什么. 接收函数在投递事件的线程
 * (Binder 线程) 上运行, 一个接收函数失败不影响其他接收函数. 纯 Kotlin.
 */
class AlarmListenerRegistry {

    /**
     * What a change of the listeners asks of the plugin registration.
     *
     * zh-CN: 监听者的变化要求插件注册如何调整.
     */
    enum class Change { REGISTER, UPDATE, UNREGISTER, NONE }

    private class Entry(val events: Set<String>, val sink: (AlarmEvent) -> Unit)

    private val entries = LinkedHashMap<Long, Entry>()
    private var nextId = 1L

    @Synchronized
    fun add(events: Set<String>, sink: (AlarmEvent) -> Unit): Pair<Long, Change> {
        val before = union()
        val id = nextId++
        entries[id] = Entry(events, sink)
        val after = union()
        val change = when {
            before.isEmpty() -> Change.REGISTER
            before != after -> Change.UPDATE
            else -> Change.NONE
        }
        return id to change
    }

    @Synchronized
    fun remove(id: Long): Change {
        val before = union()
        entries.remove(id) ?: return Change.NONE
        val after = union()
        return when {
            after.isEmpty() -> Change.UNREGISTER
            before != after -> Change.UPDATE
            else -> Change.NONE
        }
    }

    /** The union of the listened event types in contract order. zh-CN: 被监听事件类型的并集, 按契约顺序. */
    @Synchronized
    fun events(): Set<String> = union()

    @get:Synchronized
    val size: Int
        get() = entries.size

    /**
     * Hands [event] to every listener of its type; returns how many received it.
     *
     * zh-CN: 把 [event] 交给监听其类型的每个监听者; 返回接收者数量.
     */
    fun dispatch(event: AlarmEvent): Int {
        val sinks = synchronized(this) { entries.values.filter { event.type in it.events }.map { it.sink } }
        sinks.forEach { sink -> runCatching { sink(event) } }
        return sinks.size
    }

    private fun union(): Set<String> = AlarmContract.EVENTS.filterTo(LinkedHashSet()) { event -> entries.values.any { event in it.events } }
}

/**
 * The Binder the plugin calls with live events. It holds its sink through an [AtomicReference] cleared when the host
 * unregisters, so the proxy the plugin process keeps does not pin the hub's listeners (AGENTS.md relay stubs).
 *
 * zh-CN: 插件以实时事件调用的 Binder. 它经 [AtomicReference] 持有接收函数, 宿主注销时清空, 因此插件进程保留的代理不会钉住中心的监听者
 * (AGENTS.md 中转存根).
 */
internal class AlarmEventRelay(sink: (Bundle?) -> Unit) : IAlarmEventCallback.Stub() {

    private val sink = AtomicReference<((Bundle?) -> Unit)?>(sink)

    override fun onEvent(event: Bundle?) {
        sink.get()?.invoke(event)
    }

    fun clear() {
        sink.set(null)
    }
}

/**
 * One `alarms.on` listener; closing it removes the listener and, for the last one, unregisters the callback (T13). The
 * script layer (P1.4) owns it in the script's `RuntimeResourceScope`, so a script that exits without `off` still leaves.
 *
 * zh-CN: 一个 `alarms.on` 监听者; 关闭时移除该监听者, 最后一个关闭时注销回调 (T13). 脚本层 (P1.4) 将其 `own` 到脚本的
 * `RuntimeResourceScope`, 因此未调用 `off` 就退出的脚本同样会离开.
 */
class AlarmListenerHandle internal constructor(private val id: Long) : Closeable {

    private val closed = AtomicBoolean(false)

    val isClosed: Boolean
        get() = closed.get()

    override fun close() {
        if (closed.compareAndSet(false, true)) AlarmEventHub.remove(id)
    }
}

/**
 * Live delivery of alarm events to the scripts of this process (roadmap T13, `docs/dev/alarm-plugin-protocol-v1.md`
 * "Live listeners"): the first listener registers one `IAlarmEventCallback` with the plugin on a dedicated binding for
 * the union of the listened events, further listeners only change that set (the plugin replaces a repeated
 * registration), and the last one to leave unregisters the callback and releases the binding. When the plugin process
 * dies while listeners remain, the hub registers again after 1, 5 and 30 seconds and after the next successful call of
 * [AlarmPluginHost].
 *
 * zh-CN: 把闹钟事件实时投递给本进程的脚本 (路线图 T13): 第一个监听者在专用绑定上向插件注册一个 `IAlarmEventCallback`, 事件集合为被监听事件的并集,
 * 之后的监听者只改变该集合 (插件替换重复的注册), 最后一个离开的监听者注销回调并释放绑定. 仍有监听者时插件进程死亡, 中心在 1, 5, 30 秒后以及
 * [AlarmPluginHost] 下一次成功调用后重新注册.
 */
object AlarmEventHub {

    private const val LOG_TAG = "AlarmEventHub"

    private val RECONNECT_DELAYS_MS = longArrayOf(1_000L, 5_000L, 30_000L)

    private class Connection(
        val leased: AidlPluginHost.LeasedCall<IAlarmPlugin>,
        val relay: AlarmEventRelay,
        val events: Set<String>,
    ) {
        @Volatile
        var death: IBinder.DeathRecipient? = null
    }

    private val registry = AlarmListenerRegistry()
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var connection: Connection? = null

    @Volatile
    private var appContext: Context? = null

    private val reconnecting = AtomicBoolean(false)

    /** Listeners of this process. zh-CN: 本进程的监听者数. */
    val listenerCount: Int
        get() = registry.size

    /** Whether the callback is registered with the plugin right now. zh-CN: 回调当前是否已向插件注册. */
    val isRegistered: Boolean
        get() = connection != null

    /**
     * Adds a listener of [events] (null or empty means every event type); [sink] runs on a Binder thread. The first
     * listener registers the callback before this returns, so the degraded codes reach the caller.
     *
     * zh-CN: 添加监听 [events] 的监听者 (null 或空表示全部事件类型); [sink] 在 Binder 线程上运行. 第一个监听者在本方法返回前完成回调注册,
     * 因此退化错误码会传给调用方.
     */
    suspend fun addListener(context: Context, events: Collection<String>?, sink: (AlarmEvent) -> Unit): AlarmListenerHandle {
        val wanted = if (events.isNullOrEmpty()) AlarmContract.EVENTS else events.toSet()
        wanted.firstOrNull { it !in AlarmContract.EVENTS }?.let {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.INVALID_OPTIONS, "unknown event \"$it\"")
        }
        appContext = context.applicationContext
        val (id, change) = registry.add(AlarmContract.EVENTS.filterTo(LinkedHashSet()) { it in wanted }, sink)
        if (change != AlarmListenerRegistry.Change.NONE) {
            try {
                reconcile(context.applicationContext)
            } catch (e: CancellationException) {
                registry.remove(id)
                reconcileLater()
                throw e
            } catch (t: Throwable) {
                registry.remove(id)
                reconcileLater()
                throw AlarmErrorMapper.wrap(t, AlarmErrorMapper.Phase.LISTEN)
            }
        }
        return AlarmListenerHandle(id)
    }

    internal fun remove(id: Long) {
        if (registry.remove(id) != AlarmListenerRegistry.Change.NONE) reconcileLater()
    }

    /**
     * Called after every successful plugin call: registers again when listeners remain without a registration.
     *
     * zh-CN: 每次插件调用成功后调用: 仍有监听者却没有注册时重新注册.
     */
    internal fun onPluginReachable(context: Context) {
        if (registry.size > 0 && connection == null) {
            appContext = context.applicationContext
            reconcileLater()
        }
    }

    private fun reconcileLater() {
        val context = appContext ?: return
        scope.launch {
            try {
                reconcile(context)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.w(LOG_TAG, "alarm listener registration failed: ${t.message}")
            }
        }
    }

    private suspend fun reconcile(context: Context) = mutex.withLock {
        val wanted = registry.events()
        val current = connection
        when {
            wanted.isEmpty() -> if (current != null) disconnect(current)
            current == null -> connection = connect(context, wanted)
            current.events != wanted -> connection = update(context, current, wanted)
        }
    }

    private suspend fun connect(context: Context, events: Set<String>): Connection {
        val relay = AlarmEventRelay(::deliver)
        val leased = AlarmPluginHost.leaseForEvents(context, relay, events)
        val created = Connection(leased, relay, events)
        val death = IBinder.DeathRecipient { onDied(created) }
        try {
            leased.value.asBinder().linkToDeath(death, 0)
            created.death = death
        } catch (_: Exception) {
            onDied(created)
        }
        return created
    }

    private suspend fun update(context: Context, current: Connection, events: Set<String>): Connection {
        AlarmPluginHost.registerEvents(context, current.leased.value, current.relay, events)
        return Connection(current.leased, current.relay, events).also { it.death = current.death }
    }

    private fun disconnect(current: Connection) {
        connection = null
        runCatching { current.leased.value.unregisterEventCallback(current.relay) }
        current.death?.let { death -> runCatching { current.leased.value.asBinder().unlinkToDeath(death, 0) } }
        current.relay.clear()
        runCatching { current.leased.bindingLease.close() }
    }

    private fun onDied(dead: Connection) {
        scope.launch {
            mutex.withLock {
                if (connection === dead || connection?.leased === dead.leased) {
                    connection = null
                    dead.relay.clear()
                    runCatching { dead.leased.bindingLease.close() }
                }
            }
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        if (!reconnecting.compareAndSet(false, true)) return
        scope.launch {
            try {
                for (delayMs in RECONNECT_DELAYS_MS) {
                    delay(delayMs)
                    if (registry.size == 0 || connection != null) return@launch
                    val context = appContext ?: return@launch
                    val ok = try {
                        reconcile(context)
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.w(LOG_TAG, "alarm listener re-registration failed: ${t.message}")
                        false
                    }
                    if (ok) return@launch
                }
            } finally {
                reconnecting.set(false)
            }
        }
    }

    private fun deliver(bundle: Bundle?) {
        val event = AlarmEvent.fromValuesOrNull(AlarmBundles.fromBundle(bundle)) ?: return
        registry.dispatch(event)
    }
}
