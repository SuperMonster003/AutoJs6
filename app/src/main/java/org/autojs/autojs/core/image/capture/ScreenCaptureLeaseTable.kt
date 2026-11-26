package org.autojs.autojs.core.image.capture

import java.lang.ref.WeakReference

/**
 * The sessions, pending consent requests and leases of the process (docs/screen-capture/ROADMAP.md T2 / T3 / T5), without Android:
 * [ScreenCaptureSessions] runs one instance with the platform [Backend], the JVM tests run others with fakes.
 *
 * [acquire] (T3): (1) an active session compatible with the request ([ScreenCaptureCompatibility]) gives a lease at once, with no
 * consent dialog and no first-frame delay; (2) a pending consent request compatible with it is joined, so that requesters arriving
 * together share one dialog (the merging of `Images` moved up here); (3) otherwise a new consent request is made, and a session that
 * is active meanwhile stops when the new one opens, which the requester is told through [Callback.onNotice] (D2 / T6): AOSP stops
 * the older projection itself (one projection at a time), HyperOS keeps both, so the table ends the replaced sessions the system has
 * not stopped (P5.2, appendix B Q14). With sharing off (T9) every request takes (3). [ScreenCaptureLease.close] leaves a session and
 * the last lease releases it (D3); when a session ends otherwise (the system stops its projection, a newer session replaces it, or
 * its display gets no frame any more, P5.0) every lease is told whether a new request replaced it (T5 / T6); its participants
 * acquire again on their next capture.
 *
 * Only weak references to the participants are kept (callbacks of waiters and leases); the participants close their leases and
 * cancel their [Ticket]s when they end (AGENTS.md "script resources and static references").
 *
 * zh-CN: 进程内的会话, 进行中的授权请求与租约 (docs/screen-capture/ROADMAP.md T2 / T3 / T5), 不依赖 Android: [ScreenCaptureSessions] 以平台 [Backend]
 * 运行一个实例, JVM 测试以替身运行其他实例.
 *
 * [acquire] (T3): (1) 与申请兼容 ([ScreenCaptureCompatibility]) 的活动会话立即给出租约, 不弹授权框, 也不等首帧延迟; (2) 与申请兼容的进行中授权请求则加入,
 * 同时到达的申请者共用一次授权框 (`Images` 的合并提升到这里); (3) 否则发起新的授权请求, 此时仍活动的会话在新会话打开时停止, 经 [Callback.onNotice]
 * 告知申请者 (D2 / T6): AOSP 由系统停掉较早的投影 (同时只能有一个投影), HyperOS 两者都保留, 因此表会结束系统没有停掉的被替换会话 (P5.2, 附录 B Q14).
 * 共享关闭时 (T9) 每个申请都走 (3). [ScreenCaptureLease.close] 退出会话, 最后一个租约释放会话 (D3); 会话以其他方式结束时 (系统停止投影, 被更新的会话替换,
 * 或其显示不再出帧, P5.0), 每个租约得知是否被新申请替换 (T5 / T6), 其参与者在下一次截图时重新申请.
 *
 * 只对参与者持弱引用 (等待者与租约的回调); 参与者结束时关闭自己的租约并取消自己的 [Ticket] (AGENTS.md "脚本资源与静态引用").
 */
class ScreenCaptureLeaseTable(private val backend: Backend) {

    /**
     * What the table needs from the platform.
     * zh-CN: 表需要平台提供的能力.
     */
    interface Backend {
        /** Whether "screen capture session sharing" is on; read for each request (T9). zh-CN: "屏幕捕获会话共享" 是否开启; 每次申请时读取 (T9). */
        val isSharingEnabled: Boolean

        /**
         * Asks consent for [spec] and opens the engine of session [id]. [done] runs at most once, on any thread, maybe before this
         * returns. [isWanted] is asked once consent is given: when it answers false no engine is opened ([Opening.Denied]). The
         * answer, when not null, dismisses the consent dialog (see [Ticket.cancel]); [done] need not run after it.
         * zh-CN: 为 [spec] 请求授权并打开会话 [id] 的引擎. [done] 至多执行一次, 可在任意线程, 也可能在本方法返回之前. 授权后会询问 [isWanted]:
         * 回答 false 时不打开引擎 ([Opening.Denied]). 返回值不为 null 时用于关闭授权框 (见 [Ticket.cancel]); 关闭之后 [done] 可以不再执行.
         */
        fun open(id: Int, spec: ScreenCaptureCompatibility.Spec, context: Any?, isWanted: () -> Boolean, done: (Opening) -> Unit): Runnable?

        /** One line for logcat. zh-CN: 一行 logcat 日志. */
        fun log(message: String)

        /**
         * The names of who captures now changed ([capturers], docs/issues/ROADMAP.md P23, D23): the screen capture notification names
         * them. Called outside the lock of the table, one call at a time and only when the list differs from the last one.
         * zh-CN: 当前捕获者的名称有变化 ([capturers], docs/issues/ROADMAP.md P23, D23): 屏幕捕获通知写明它们. 在表的锁之外调用, 每次只有一个调用,
         * 且只在列表与上次不同时调用.
         */
        fun onCapturersChanged(capturers: List<String>) {}
    }

    /**
     * The outcome of [Backend.open].
     * zh-CN: [Backend.open] 的结果.
     */
    sealed class Opening {
        class Opened(val engine: ScreenCaptureSession.Engine) : Opening()
        object Denied : Opening()
        class Failed(val error: Throwable) : Opening()
    }

    /**
     * One request: what it asks for, who asks (for the logs), the context that shows the consent dialog, and the name of the
     * requester that the screen capture notification shows ([capturers], D23: a script name, an MCP client or a plugin name).
     * zh-CN: 一次申请: 要求的参数, 申请者 (用于日志), 显示授权框的 context, 以及屏幕捕获通知显示的申请者名称 ([capturers], D23: 脚本名, MCP 客户端名或插件名).
     */
    class Request @JvmOverloads constructor(
        val spec: ScreenCaptureCompatibility.Spec,
        val ownerName: String,
        val context: Any?,
        val displayName: String = ownerName,
    )

    /**
     * Answers to a request; held weakly, so the requester keeps it while it waits or holds the lease.
     * zh-CN: 对一次申请的应答; 以弱引用持有, 因此申请者在等待或持有租约期间要自己保留它.
     */
    interface Callback {
        fun onGranted(lease: ScreenCaptureLease)

        fun onDenied()

        fun onFailed(error: Throwable)

        /** Another session is created while one is active (D2); [notice] says why (T6). zh-CN: 已有活动会话时另建会话 (D2); [notice] 说明原因 (T6). */
        fun onNotice(notice: ScreenCaptureCompatibility.Notice) {}

        /** The system stopped the session of [lease]; [replaced] when a newer request caused it (T6). zh-CN: 系统停止了 [lease] 的会话; 由更新的申请引起时 [replaced] 为 true (T6). */
        fun onSessionStopped(lease: ScreenCaptureLease, replaced: Boolean) {}
    }

    /**
     * A request waiting for consent; [cancel] withdraws it.
     * zh-CN: 等待授权的申请; [cancel] 撤回它.
     */
    inner class Ticket internal constructor(private val waiter: Waiter?, private val pending: Pending?) {
        /**
         * Withdraws the request; the dialog stays (Rhino scripts, as before) and no session is opened for nobody.
         * zh-CN: 撤回申请; 授权框保留 (Rhino 脚本, 与以前相同), 没有等待者时不会打开会话.
         */
        fun cancel() = cancel(false)

        /**
         * Withdraws the request; with [dismissConsent] the consent dialog is also closed when no other requester waits for it (Node /
         * Bun executions and web pages, which always closed their dialog on stop or timeout).
         * zh-CN: 撤回申请; [dismissConsent] 为 true 且没有其他申请者在等待时, 同时关闭授权框 (Node / Bun 执行与网页, 它们在停止或超时时一向关闭自己的授权框).
         */
        fun cancel(dismissConsent: Boolean) {
            if (waiter == null || pending == null) return
            var dismiss: Runnable? = null
            synchronized(lock) {
                waiter.cancelled = true
                pending.waiters.remove(waiter)
                if (dismissConsent && pending in pendings && pending.waiters.none { it.callback.get() != null }) {
                    pendings.remove(pending)
                    dismiss = pending.dismiss
                }
            }
            dismiss?.let {
                backend.log("${waiter.request.ownerName} withdrew session request ${pending.id}, its consent dialog is dismissed")
                it.run()
            }
        }
    }

    internal class Waiter(val request: Request, callback: Callback) {
        val callback = WeakReference(callback)

        @Volatile
        var cancelled = false
    }

    internal class Pending(val id: Int, val spec: ScreenCaptureCompatibility.Spec, val shareable: Boolean, val replaces: List<ScreenCaptureSession>) {
        val waiters = ArrayList<Waiter>()

        // Guarded by the lock of the table. zh-CN: 由表的锁保护.
        var dismiss: Runnable? = null
    }

    private val lock = Any()

    // Guarded by lock: the sessions not ended yet (oldest first) with their open leases, the pending consent requests, and the sessions
    // a newer session has replaced.
    // zh-CN: 由 lock 保护: 尚未结束的会话 (按建立先后) 及其未关闭的租约, 进行中的授权请求, 以及已被更新会话替换的会话.
    private val sessions = LinkedHashMap<ScreenCaptureSession, ArrayList<ScreenCaptureLease>>()
    private val pendings = ArrayList<Pending>()
    private val replaced = HashSet<ScreenCaptureSession>()
    private var lastId = 0

    // Publishing of [capturers]: one at a time, in the order of the changes. zh-CN: [capturers] 的发布: 每次一个, 按变化的顺序.
    private val publishLock = Any()

    // Guarded by publishLock. zh-CN: 由 publishLock 保护.
    private var publishedCapturers: List<String> = emptyList()

    /**
     * Gives [callback] a lease for [request], at once or after consent (see the class description).
     * zh-CN: 为 [request] 给 [callback] 一个租约, 立即或在授权之后 (见类说明).
     */
    fun acquire(request: Request, callback: Callback): Ticket {
        val sharing = backend.isSharingEnabled
        val waiter = Waiter(request, callback)
        var granted: ScreenCaptureLease? = null
        var joined: Pending? = null
        var created: Pending? = null
        var notice: ScreenCaptureCompatibility.Notice? = null
        synchronized(lock) {
            val session = if (sharing) sessions.keys.lastOrNull { !it.isEnded && joinable(request.spec, it.spec, it.isShareable) } else null
            if (session != null) {
                granted = ScreenCaptureLease(this, session, request.ownerName, callback, request.displayName).also { sessions.getValue(session) += it }
                return@synchronized
            }
            joined = if (sharing) pendings.lastOrNull { joinable(request.spec, it.spec, it.shareable) } else null
            joined?.let {
                it.waiters += waiter
                return@synchronized
            }
            sessions.keys.lastOrNull { !it.isEnded }?.let { current ->
                val reason = ScreenCaptureCompatibility.check(request.spec, current.spec, current.isShareable)
                    ?.takeIf { sharing } ?: ScreenCaptureCompatibility.Reason.SHARING_DISABLED
                notice = ScreenCaptureCompatibility.Notice(reason, request.spec, current.spec)
            }
            created = Pending(++lastId, request.spec, sharing && !request.spec.isAsync, sessions.keys.toList()).also {
                it.waiters += waiter
                pendings += it
            }
        }
        granted?.let { lease ->
            backend.log("${request.ownerName} joined ${lease.session} (${lease.participants} participants)")
            publishCapturers()
            callback.onGranted(lease)
            return Ticket(null, null)
        }
        joined?.let {
            backend.log("${request.ownerName} waits for the consent of session request ${it.id}")
            return Ticket(waiter, it)
        }
        val pending = checkNotNull(created)
        notice?.let {
            backend.log("${request.ownerName}: ${it.message}")
            callback.onNotice(it)
        }
        backend.log("${request.ownerName} requests session ${pending.id} (${pending.spec})")
        val ticket = Ticket(waiter, pending)
        val dismiss = backend.open(pending.id, pending.spec, request.context, { synchronized(lock) { pending.waiters.any { it.callback.get() != null } } }) {
            onOpened(pending, it)
        }
        synchronized(lock) { pending.dismiss = dismiss }
        return ticket
    }

    /**
     * A lease of an active session compatible with [request] (step (1) of [acquire] only), or null: never asks consent and never waits
     * for one. For requesters that must not show a dialog (`requireExistingPermission` of the Node bridge, the fallback of the
     * accessibility screenshot, T10). With sharing off nothing is joined.
     * zh-CN: 与 [request] 兼容的活动会话的租约 (只做 [acquire] 的第 (1) 步), 没有时为 null: 从不请求授权, 也不等待授权. 供不得弹出授权框的申请者使用
     * (Node 桥接的 `requireExistingPermission`, 无障碍截图的回退路径, T10). 共享关闭时不加入任何会话.
     */
    fun join(request: Request, callback: Callback): ScreenCaptureLease? {
        if (!backend.isSharingEnabled) return null
        val lease = synchronized(lock) {
            val session = sessions.keys.lastOrNull { !it.isEnded && joinable(request.spec, it.spec, it.isShareable) } ?: return null
            ScreenCaptureLease(this, session, request.ownerName, callback, request.displayName).also { sessions.getValue(session) += it }
        }
        backend.log("${request.ownerName} joined ${lease.session} without a request (${lease.participants} participants)")
        publishCapturers()
        return lease
    }

    private fun joinable(request: ScreenCaptureCompatibility.Spec, session: ScreenCaptureCompatibility.Spec, shareable: Boolean) =
        ScreenCaptureCompatibility.check(request, session, shareable) == null

    private fun onOpened(pending: Pending, opening: Opening) {
        val grants = ArrayList<Pair<Callback, ScreenCaptureLease>>()
        val others = ArrayList<Callback>()
        var session: ScreenCaptureSession? = null
        var orphan: ScreenCaptureSession.Engine? = null
        var superseded: List<ScreenCaptureSession> = emptyList()
        synchronized(lock) {
            pendings.remove(pending)
            val live = pending.waiters.mapNotNull { waiter -> waiter.callback.get()?.let { waiter to it } }
            pending.waiters.clear()
            if (opening is Opening.Opened && live.isNotEmpty()) {
                val opened = ScreenCaptureSession(pending.id, pending.spec, pending.shareable, opening.engine)
                val leases = ArrayList<ScreenCaptureLease>()
                live.forEach { (waiter, callback) -> ScreenCaptureLease(this, opened, waiter.request.ownerName, callback, waiter.request.displayName).also { leases += it; grants += callback to it } }
                sessions[opened] = leases
                superseded = pending.replaces.filter { it in sessions }
                replaced += superseded
                session = opened
            } else {
                if (opening is Opening.Opened) orphan = opening.engine
                live.forEach { (_, callback) -> others += callback }
            }
        }
        orphan?.let {
            backend.log("session ${pending.id} is not needed any more, released")
            it.release()
            return
        }
        session?.let { opened ->
            backend.log("opened $opened for ${grants.joinToString { it.second.ownerName }}")
            opened.setOnStoppedListener { onStopped(opened) }
            publishCapturers()
            grants.forEach { (callback, lease) -> callback.onGranted(lease) }
            // D2: the sessions this one replaces end now. AOSP has stopped their projections already (their stop is handled once);
            // HyperOS keeps them running, and their participants would wait for frames that may never come (P5.2, appendix B Q14).
            // zh-CN: D2: 被本会话替换的会话现在结束. AOSP 已停掉它们的投影 (停止只处理一次); HyperOS 让它们继续运行,
            // zh-CN: 其参与者会一直等待可能不再到来的画面 (P5.2, 附录 B Q14).
            superseded.forEach { onStopped(it, replacedBy = opened) }
            return
        }
        when (opening) {
            is Opening.Failed -> {
                backend.log("session ${pending.id} failed: ${opening.error}")
                others.forEach { it.onFailed(opening.error) }
            }
            else -> {
                backend.log("session ${pending.id} was not granted")
                others.forEach { it.onDenied() }
            }
        }
    }

    /**
     * Ends [session]: the system stopped its projection, its capturer stopped it for getting no frame any more (P5.0), or
     * [replacedBy] opened for a request it did not suit (D2). Its participants are told a replacement whenever a newer request is
     * the cause, even when the display stopped giving frames first (HyperOS, P5.2 / Q14). [byUser]: the "stop" of the screen capture
     * notification (P5.5, Q15), never told as a replacement. True when this call ended the session.
     * zh-CN: 结束 [session]: 系统停止了它的投影, 其采集器因不再获得画面而停止它 (P5.0), 或为它不适合的申请打开了 [replacedBy] (D2).
     * 只要起因是更新的申请, 就告知其参与者被替换, 即使显示先停止出帧 (HyperOS, P5.2 / Q14). [byUser]: 截图服务通知的 "停止" (P5.5, Q15),
     * 从不告知为被替换. 本次调用结束了会话时返回 true.
     */
    private fun onStopped(session: ScreenCaptureSession, replacedBy: ScreenCaptureSession? = null, byUser: Boolean = false): Boolean {
        val leases: List<ScreenCaptureLease>
        val byNewRequest: Boolean
        synchronized(lock) {
            if (!session.markEnded()) return false
            leases = sessions.remove(session).orEmpty()
            val wasReplaced = replaced.remove(session)
            byNewRequest = !byUser && (replacedBy != null || wasReplaced || pendings.any { session in it.replaces })
            if (byUser) session.isStoppedByUser = true
        }
        val noFrames = session.isStoppedForNoFrames
        session.release()
        val left = "${leases.size} participants to request again"
        when {
            byUser -> backend.log("$session was stopped with the notification, $left")
            replacedBy != null -> backend.log("$session was replaced by $replacedBy and stopped, $left")
            noFrames -> backend.log("$session got no frame any more and was stopped${if (byNewRequest) " (a new request replaces it)" else ""}, $left")
            else -> backend.log("$session was stopped by the system${if (byNewRequest) " for a new request" else ""}, $left")
        }
        publishCapturers()
        leases.forEach { it.notifyStopped(byNewRequest) }
        return true
    }

    /**
     * Ends every session as if the system had stopped its projection (T5): the "stop" of the screen capture notification (P5.5,
     * appendix B Q15). The participants are told ([Callback.onSessionStopped], [ScreenCaptureSession.isStoppedByUser]) and request
     * screen capture again on their next capture; consent requests in progress are left alone. The projections are released on the
     * calling thread, which may wait for a capture that is reading its frame: not on the main thread. Returns how many sessions it ended.
     * zh-CN: 像系统停止投影一样结束全部会话 (T5): 截图服务通知的 "停止" (P5.5, 附录 B Q15). 告知参与者 ([Callback.onSessionStopped],
     * [ScreenCaptureSession.isStoppedByUser]), 其下一次截图重新申请; 进行中的授权请求不受影响. 投影在调用线程上释放, 可能要等待正在读取帧的截图: 不要在主线程调用.
     * 返回结束的会话数.
     */
    fun stopAll(): Int {
        val current = synchronized(lock) { sessions.keys.toList() }
        return current.count { onStopped(it, byUser = true) }
    }

    internal fun close(lease: ScreenCaptureLease) {
        // A participant that leaves a session whose projection has stopped before the stop was handled here (its capture saw the
        // released capturer and requests again within the same call, P5.0) is told about the stop first, like the others; the
        // stop would otherwise find the session ended by this close and tell nobody (P5.2).
        // zh-CN: 参与者离开的会话若投影已停止而此处尚未处理该停止 (其截图看到采集器已释放, 在同一次调用中重新申请, P5.0), 先与其他参与者一样得知停止;
        // zh-CN: 否则停止处理时会发现会话已因这次关闭而结束, 不再告知任何人 (P5.2).
        if (lease.session.isProjectionStopped && !lease.isClosed) onStopped(lease.session)
        if (!lease.markClosed()) return
        val session = lease.session
        var last = false
        var left = 0
        synchronized(lock) {
            val leases = sessions[session] ?: return
            leases.remove(lease)
            left = leases.size
            if (leases.isEmpty()) {
                sessions.remove(session)
                replaced.remove(session)
                session.markEnded()
                last = true
            }
        }
        if (last) {
            session.release()
            backend.log("${lease.ownerName} left $session, the last participant: released")
        } else {
            backend.log("${lease.ownerName} left $session ($left participants)")
        }
        publishCapturers()
    }

    /**
     * Who captures now (D23): the display names of the open leases, sessions oldest first and leases in the order they joined; the
     * screen capture notification shows the first one and how many there are. A lease with an empty display name (one held for a
     * single capture) is left out.
     * zh-CN: 当前的捕获者 (D23): 未关闭租约的显示名称, 会话按建立先后, 租约按加入先后; 屏幕捕获通知显示第一个以及总数. 显示名称为空的租约 (只为一次截图持有) 不列出.
     */
    fun capturers(): List<String> = synchronized(lock) {
        sessions.values.flatMap { leases -> leases.mapNotNull { lease -> lease.displayName.takeIf { it.isNotEmpty() } } }
    }

    /**
     * Tells the backend the capturers when they differ from the ones told last; the list is read under [publishLock], so two
     * changes racing each other are told in order and the last call tells the final list.
     * zh-CN: 捕获者与上次告知的不同时告知后端; 列表在 [publishLock] 内读取, 因此相互竞争的两次变化按顺序告知, 最后一次调用告知最终列表.
     */
    private fun publishCapturers() {
        synchronized(publishLock) {
            val current = capturers()
            if (current == publishedCapturers) return
            publishedCapturers = current
            backend.onCapturersChanged(current)
        }
    }

    /** Open leases of [session]. zh-CN: [session] 中未关闭的租约数. */
    fun participants(session: ScreenCaptureSession): Int = synchronized(lock) { sessions[session]?.size ?: 0 }

    /** Sessions not ended yet (for the memory gate and diagnostics). zh-CN: 尚未结束的会话数 (供内存门禁与诊断). */
    fun sessionCount(): Int = synchronized(lock) { sessions.size }

    /** Open leases of all sessions. zh-CN: 全部会话中未关闭的租约数. */
    fun leaseCount(): Int = synchronized(lock) { sessions.values.sumOf { it.size } }

    /** Consent requests in progress. zh-CN: 进行中的授权请求数. */
    fun pendingCount(): Int = synchronized(lock) { pendings.size }
}
