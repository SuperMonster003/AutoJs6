package org.autojs.autojs.runtime.api.speech

import android.content.Context
import org.autojs.autojs.core.plugin.speech.SpeechErrorMapper
import org.autojs.autojs.core.plugin.speech.SpeechLease
import org.autojs.autojs.core.plugin.speech.SpeechPluginHost
import org.autojs.autojs.core.plugin.speech.SpeechResidentWatch
import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.plugin.speech.api.SpeechErrorCodes
import java.io.Closeable
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking

/**
 * Per-script owner of the `speech` script API (3-Macaw Speech roadmap P1.4): the dictation and wake sessions a script
 * opened through the speech plugin and the path rules of the script's working directory. [close] runs on script exit
 * and cancels every session that is still open (the plugin releases the microphone and the binding ends), so nothing of
 * the plugin outlives its script. Recognized text is never written to the host log (roadmap appendix D Q8 (a)).
 * Contract version 3 adds the leases the script holds (`speech.prepare`, `keepLoaded`, roadmap D185) and the resident
 * hit watch (`speech.resident.on`, D194): [close] returns every lease and ends the watch on a background thread.
 * zh-CN: `speech` 脚本 API 的每脚本属主 (3-Macaw Speech 路线图 P1.4): 脚本经语音插件打开的听写与唤醒会话, 以及脚本工作目录的路径规则. [close]
 * 在脚本退出时运行, 取消仍打开的每个会话 (插件释放麦克风, 绑定结束), 因此插件里的任何东西都不会比脚本活得更久. 识别文本从不写入宿主日志
 * (路线图附录 D Q8 (a)). 契约版本 3 加入脚本持有的租约 (`speech.prepare`, `keepLoaded`, 路线图 D185) 与常驻命中观察 (`speech.resident.on`, D194):
 * [close] 在后台线程上归还全部租约并结束观察.
 */
class SpeechService(context: Context, private val scriptRuntime: ScriptRuntime) : Closeable {

    /** A session the service ends on script exit. zh-CN: 脚本退出时由服务结束的会话. */
    internal fun interface Task {
        fun cancelSilently()
    }

    /** The application context the plugin is bound with. zh-CN: 绑定插件所用的应用上下文. */
    val appContext: Context = context.applicationContext

    private val tasks = ConcurrentHashMap.newKeySet<Task>()
    private val closed = AtomicBoolean(false)

    /** Leases of `speech.prepare`, which hold their own binding. zh-CN: `speech.prepare` 的租约, 各自持有绑定. */
    private val preparedLeases = ConcurrentHashMap<String, SpeechLease>()

    /** Lease ids of sessions opened with `keepLoaded` (their ready event named them). zh-CN: 以 `keepLoaded` 打开的会话的租约 id (由其 ready 事件给出). */
    private val sessionLeases = ConcurrentHashMap.newKeySet<String>()

    private val residentWatch = AtomicReference<SpeechResidentWatch?>()

    val isClosed: Boolean
        get() = closed.get()

    /** How many sessions are open right now. zh-CN: 当前打开的会话数. */
    val openSessionCount: Int
        get() = tasks.size

    /** A script path resolved against the script's working directory; absolute paths pass through. zh-CN: 相对脚本工作目录解析的脚本路径; 绝对路径原样通过. */
    fun resolvePath(path: String): String = scriptRuntime.files.path(path) ?: path

    fun resolveFile(path: String): File = File(resolvePath(path))

    /** Whether a compatible, enabled speech plugin answers right now; never throws. zh-CN: 当前是否有兼容且启用的语音插件应答; 从不抛出. */
    suspend fun isAvailable(): Boolean = SpeechPluginHost.isAvailable(appContext)

    /** Runs a host-client call unless the script is exiting. zh-CN: 除非脚本正在退出, 否则运行宿主客户端调用. */
    internal suspend fun <T> host(block: suspend (Context) -> T): T {
        ensureOpen()
        return block(appContext)
    }

    internal fun track(task: Task) {
        ensureOpen()
        tasks.add(task)
        if (closed.get() && tasks.remove(task)) {
            // The script exited while the session was registering. zh-CN: 会话注册期间脚本已退出.
            runCatching { task.cancelSilently() }
            ensureOpen()
        }
    }

    internal fun untrack(task: Task) {
        tasks.remove(task)
    }

    // ------------------------------------------------------------------ leases and the resident watch (contract version 3)

    /** How many leases the script holds right now. zh-CN: 脚本当前持有的租约数. */
    val leaseCount: Int
        get() = preparedLeases.size + sessionLeases.size

    /** Takes the lease of `speech.prepare`; a script that exited meanwhile returns it at once. zh-CN: 接管 `speech.prepare` 的租约; 期间已退出的脚本立即归还. */
    internal fun adoptLease(lease: SpeechLease) {
        preparedLeases[lease.leaseId] = lease
        if (closed.get() && preparedLeases.remove(lease.leaseId) != null) {
            releaseInBackground(listOf(lease), emptyList())
            ensureOpen()
        }
    }

    /** Takes the lease id the ready event of a `keepLoaded` session named. zh-CN: 接管 `keepLoaded` 会话 ready 事件给出的租约 id. */
    internal fun adoptSessionLease(leaseId: String) {
        sessionLeases.add(leaseId)
        if (closed.get() && sessionLeases.remove(leaseId)) releaseInBackground(emptyList(), listOf(leaseId))
    }

    /**
     * Returns the lease [leaseId] of this script (roadmap D185, D197); false when the script does not hold it (another
     * script's lease is never touched) or the plugin no longer did.
     * zh-CN: 归还本脚本的租约 [leaseId] (路线图 D185, D197); 脚本未持有 (从不触碰其他脚本的租约) 或插件已不再持有时为 false.
     */
    internal suspend fun releaseLease(leaseId: String): Boolean {
        preparedLeases.remove(leaseId)?.let { return it.release() }
        if (sessionLeases.remove(leaseId)) return host { context -> SpeechPluginHost.release(context, leaseId) }
        return false
    }

    /** Returns every lease of this script; answers how many the plugin still held. zh-CN: 归还本脚本的全部租约; 应答插件仍持有的个数. */
    internal suspend fun releaseAllLeases(): Int {
        var released = 0
        preparedLeases.keys.toList().forEach { if (releaseLease(it)) released++ }
        sessionLeases.toList().forEach { if (releaseLease(it)) released++ }
        return released
    }

    /** Starts the resident hit watch unless one runs. zh-CN: 除非已有观察在运行, 否则开始常驻命中观察. */
    internal suspend fun watchResident(start: suspend (Context) -> SpeechResidentWatch) {
        if (residentWatch.get() != null) return
        val watch = host(start)
        if (!residentWatch.compareAndSet(null, watch)) {
            // Another call started a watch meanwhile. zh-CN: 期间另一调用已开始观察.
            runCatching { watch.close() }
            return
        }
        if (closed.get() && residentWatch.compareAndSet(watch, null)) {
            // The script exited while the watch was registering. zh-CN: 观察注册期间脚本已退出.
            runCatching { watch.close() }
            ensureOpen()
        }
    }

    internal val isWatchingResident: Boolean
        get() = residentWatch.get() != null

    /** Ends the resident hit watch; its Binder calls leave the script thread. zh-CN: 结束常驻命中观察; 其 Binder 调用离开脚本线程. */
    internal fun stopResidentWatch() {
        residentWatch.getAndSet(null)?.let { releaseInBackground(emptyList(), emptyList(), it) }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        val active = tasks.toList()
        tasks.clear()
        active.forEach { task -> runCatching { task.cancelSilently() } }
        val prepared = preparedLeases.values.toList().also { list -> list.forEach { preparedLeases.remove(it.leaseId) } }
        val ids = sessionLeases.toList().also { list -> list.forEach { sessionLeases.remove(it) } }
        val watch = residentWatch.getAndSet(null)
        if (prepared.isNotEmpty() || ids.isNotEmpty() || watch != null) releaseInBackground(prepared, ids, watch)
    }

    /**
     * Binder calls leave the exiting script's thread (roadmap D185): leases go back and the watch ends on a short-lived
     * thread; a plugin that does not answer only delays that thread, never the script exit.
     * zh-CN: Binder 调用离开正在退出的脚本线程 (路线图 D185): 租约在短命线程上归还, 观察在其上结束; 插件不应答只拖延该线程, 不拖延脚本退出.
     */
    private fun releaseInBackground(prepared: List<SpeechLease>, ids: List<String>, watch: SpeechResidentWatch? = null) {
        thread(name = "speech-lease-release", isDaemon = true) {
            watch?.let { runCatching { it.close() } }
            prepared.forEach { lease -> runCatching { lease.release() } }
            ids.forEach { id -> runCatching { runBlocking { SpeechPluginHost.release(appContext, id) } } }
        }
    }

    internal fun ensureOpen() {
        if (closed.get()) {
            throw SpeechErrorMapper.failure(SpeechErrorCodes.SESSION_CLOSED, "the script is exiting")
        }
    }
}
