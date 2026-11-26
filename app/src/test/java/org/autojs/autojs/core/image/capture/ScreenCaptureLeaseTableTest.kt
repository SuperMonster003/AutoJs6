package org.autojs.autojs.core.image.capture

import org.autojs.autojs.core.image.capture.ScreenCaptureCompatibility.Spec
import org.autojs.autojs.core.image.capture.ScreenCaptureLeaseTable.Opening
import org.autojs.autojs.runtime.resource.RuntimeResourceScope
import org.autojs.autojs.runtime.resource.RuntimeResourceScope.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.function.Supplier

/**
 * JVM tests of the session table of docs/screen-capture/ROADMAP.md T2 / T3 / T5 / T13 with a fake platform: joining an active session
 * without consent, one consent for requests arriving together, release with the last lease, invalidation when the system stops a
 * session (and whether a newer request replaced it), exclusive asynchronous sessions, sharing off, withdrawn requests, leases
 * owned by a runtime's resource scope, and the additions of P3: joining without a request (requireExistingPermission and the
 * accessibility fallback of the Node bridge), withdrawing with the consent dialog dismissed, and the recording slot (T7).
 * zh-CN: docs/screen-capture/ROADMAP.md T2 / T3 / T5 / T13 会话表的 JVM 测试, 使用平台替身: 不经授权加入活动会话, 同时到达的申请共用一次授权, 随最后一个租约释放,
 * 系统停止会话时的失效 (以及是否被更新的申请替换), 独占的异步会话, 共享关闭, 撤回的申请, 归运行时资源作用域所有的租约, 以及 P3 新增的部分: 不发起申请的加入
 * (Node 桥接的 requireExistingPermission 与无障碍回退), 撤回并关闭授权框, 录制槽位 (T7).
 */
class ScreenCaptureLeaseTableTest {

    private class FakeEngine : ScreenCaptureSession.Engine {
        var released = 0
        private var stopped = false
        private var listener: Runnable? = null

        override val capturer: ScreenCapturer? = null
        override val readyUptimeMillis = 0L
        override val isStopped get() = stopped
        override val frameLock = Any()

        override fun setOnStoppedListener(listener: Runnable) {
            this.listener = listener
            if (stopped) listener.run()
        }

        override fun release() {
            released++
        }

        override var isStoppedForNoFrames = false
            private set

        /** What a projection stop does: the notification's stop button, or a newer projection. zh-CN: 投影停止时的行为: 通知栏停止按钮, 或更新的投影. */
        fun stopBySystem(notify: Boolean = true) {
            stopped = true
            if (notify) listener?.run()
        }

        /** The capturer stops the projection itself: its display got no frame any more (P5.0, Q13). zh-CN: 采集器因显示不再出帧而自行停止投影 (P5.0, Q13). */
        fun stopForNoFrames() {
            isStoppedForNoFrames = true
            stopBySystem()
        }
    }

    private class Open(val spec: Spec, val isWanted: () -> Boolean, val done: (Opening) -> Unit)

    private class FakeBackend : ScreenCaptureLeaseTable.Backend {
        override var isSharingEnabled = true
        val opens = ArrayList<Open>()
        val logs = ArrayList<String>()

        /** Consent dialogs closed through the dismiss handle. zh-CN: 经关闭句柄关掉的授权框数. */
        var dismissed = 0

        override fun open(id: Int, spec: Spec, context: Any?, isWanted: () -> Boolean, done: (Opening) -> Unit): Runnable {
            opens += Open(spec, isWanted, done)
            return Runnable { dismissed++ }
        }

        override fun log(message: String) {
            logs += message
        }

        /** The capturer lists told to the notification (D23). zh-CN: 告知通知的捕获者列表 (D23). */
        val capturerChanges = ArrayList<List<String>>()

        override fun onCapturersChanged(capturers: List<String>) {
            capturerChanges += capturers
        }

        /** Consent given for the oldest request: like the platform, no engine when nobody waits any more. zh-CN: 最早的请求获得授权: 与平台一致, 无人等待时不建引擎. */
        fun grant(): FakeEngine? {
            val open = opens.removeAt(0)
            if (!open.isWanted()) {
                open.done(Opening.Denied)
                return null
            }
            return FakeEngine().also { open.done(Opening.Opened(it)) }
        }

        fun deny() = opens.removeAt(0).done(Opening.Denied)

        fun fail(error: Throwable) = opens.removeAt(0).done(Opening.Failed(error))
    }

    private class Recorder : ScreenCaptureLeaseTable.Callback {
        val granted = ArrayList<ScreenCaptureLease>()
        var denied = 0
        val failures = ArrayList<Throwable>()
        val notices = ArrayList<String>()
        val stops = ArrayList<Boolean>()

        val lease get() = granted.single()

        override fun onGranted(lease: ScreenCaptureLease) {
            granted += lease
        }

        override fun onDenied() {
            denied++
        }

        override fun onFailed(error: Throwable) {
            failures += error
        }

        override fun onNotice(notice: ScreenCaptureCompatibility.Notice) {
            notices += notice.message
        }

        override fun onSessionStopped(lease: ScreenCaptureLease, replaced: Boolean) {
            stops += replaced
        }
    }

    private val backend = FakeBackend()
    private val table = ScreenCaptureLeaseTable(backend)

    private fun spec(orientation: Int = ScreenCapturer.ORIENTATION_AUTO, isAsync: Boolean = false) = Spec(orientation, -1, -1, "entire_screen", isAsync)

    private fun acquire(recorder: Recorder, spec: Spec = spec(), owner: String = "runtime@a") =
        table.acquire(ScreenCaptureLeaseTable.Request(spec, owner, null), recorder)

    @Test
    fun aCompatibleRequestJoinsTheActiveSessionWithoutConsent() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        assertEquals(1, backend.opens.size)
        backend.grant()

        acquire(b, owner = "runtime@b")

        assertEquals("no second consent", 0, backend.opens.size)
        assertSame(a.lease.session, b.lease.session)
        assertEquals(2, a.lease.participants)
        assertTrue(a.lease.isShared && b.lease.isShared)
        assertEquals(1, table.sessionCount())
        assertEquals(2, table.leaseCount())
        assertTrue(b.notices.isEmpty())
    }

    @Test
    fun requestsArrivingTogetherShareOneConsent() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        acquire(b, owner = "runtime@b")
        assertEquals(1, backend.opens.size)
        assertEquals(1, table.pendingCount())

        backend.grant()

        assertSame(a.lease.session, b.lease.session)
        assertEquals(0, table.pendingCount())
        assertEquals(2, table.leaseCount())
    }

    @Test
    fun theLastLeaseReleasesTheSession() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        val engine = backend.grant()!!
        acquire(b, owner = "runtime@b")

        a.lease.close()
        assertEquals("the session goes on for b", 0, engine.released)
        assertFalse(a.lease.isValid)
        assertTrue(b.lease.isValid)
        assertEquals(1, b.lease.participants)

        b.lease.close()
        b.lease.close()
        assertEquals(1, engine.released)
        assertTrue(b.lease.session.isEnded)
        assertEquals(0, table.sessionCount())
        assertEquals(0, table.leaseCount())
    }

    @Test
    fun aSystemStopInvalidatesEveryLeaseAndTheNextRequestAsksConsentAgain() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        val engine = backend.grant()!!
        acquire(b, owner = "runtime@b")

        engine.stopBySystem()

        assertEquals(listOf(false), a.stops)
        assertEquals(listOf(false), b.stops)
        assertFalse(a.lease.isValid || b.lease.isValid)
        assertEquals(1, engine.released)
        assertEquals(0, table.sessionCount())
        a.lease.close()
        assertEquals("closing a lease of a stopped session releases nothing more", 1, engine.released)

        val again = Recorder()
        acquire(again)
        assertEquals(1, backend.opens.size)
    }

    @Test
    fun aSessionStoppedForGettingNoFramesIsEndedLikeASystemStopAndIsNotAReplacement() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        val engine = backend.grant()!!
        acquire(b, owner = "runtime@b")

        engine.stopForNoFrames()

        assertEquals("not replaced by a request", listOf(false), a.stops)
        assertEquals(listOf(false), b.stops)
        assertTrue(a.lease.session.isStoppedForNoFrames)
        assertFalse(a.lease.isValid || b.lease.isValid)
        assertEquals(1, engine.released)
        assertEquals(0, table.sessionCount())
        assertTrue(backend.logs.toString(), backend.logs.any { "got no frame any more and was stopped, 2 participants" in it })

        val again = Recorder()
        acquire(again)
        assertEquals("the next request asks consent again", 1, backend.opens.size)
        assertFalse(backend.grant()!!.isStoppedForNoFrames)
    }

    @Test
    fun theStopOfTheNotificationEndsEverySessionLikeASystemStop() {
        val a = Recorder()
        val b = Recorder()
        val c = Recorder()
        acquire(a)
        val first = backend.grant()!!
        acquire(b, owner = "runtime@b")
        // A request waiting for consent that would replace the session: the stop is still not told as a replacement (P5.5, Q15).
        // zh-CN: 一个等待授权且会替换该会话的申请: 停止仍不告知为被替换 (P5.5, Q15).
        acquire(c, spec(isAsync = true), owner = "runtime@c")
        assertEquals(1, backend.opens.size)

        assertEquals(1, table.stopAll())

        assertEquals("not a replacement", listOf(false), a.stops)
        assertEquals(listOf(false), b.stops)
        assertTrue(a.lease.session.isStoppedByUser)
        assertFalse(a.lease.session.isStoppedForNoFrames)
        assertFalse(a.lease.isValid || b.lease.isValid)
        assertEquals(1, first.released)
        assertEquals(0, table.sessionCount())
        assertEquals("the consent request in progress is left alone", 1, table.pendingCount())
        assertTrue(backend.logs.toString(), backend.logs.any { "was stopped with the notification, 2 participants" in it })
        first.stopBySystem()
        assertEquals("the onStop that follows the release is handled once", listOf(false), a.stops)
        assertEquals("nothing left to stop", 0, table.stopAll())

        val second = backend.grant()!!
        assertTrue(c.lease.isValid)
        assertFalse(c.lease.session.isStoppedByUser)
        assertEquals(1, table.stopAll())
        assertEquals(listOf(false), c.stops)
        assertEquals(1, second.released)
    }

    @Test
    fun anIncompatibleRequestCreatesAnotherSessionAndTheReplacedParticipantsAreTold() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        val engineA = backend.grant()!!

        acquire(b, spec(ScreenCapturer.ORIENTATION_LANDSCAPE), "runtime@b")

        assertEquals(1, backend.opens.size)
        assertEquals(
            listOf("Another screen capture session is created and the current one will stop: orientation landscape differs from auto of the current session"),
            b.notices,
        )
        // The new projection stops the old one, before or after the new session is registered. zh-CN: 新投影停掉旧投影, 可能早于或晚于新会话登记.
        engineA.stopBySystem()
        backend.grant()
        assertEquals(listOf(true), a.stops)
        assertNotSame(a.lease.session, b.lease.session)
        assertEquals(1, table.sessionCount())

        // The old participant requests again and, unspecified, joins the new session. zh-CN: 旧参与者再次申请, 未指定参数时加入新会话.
        val aAgain = Recorder()
        acquire(aAgain)
        assertSame(b.lease.session, aAgain.lease.session)
        assertEquals(0, backend.opens.size)
    }

    @Test
    fun aStopAfterTheNewSessionIsRegisteredIsAlsoAReplacement() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        val engineA = backend.grant()!!
        acquire(b, spec(ScreenCapturer.ORIENTATION_PORTRAIT), "runtime@b")

        backend.grant()
        engineA.stopBySystem()

        assertEquals(listOf(true), a.stops)
        assertTrue(b.lease.isValid)
    }

    @Test
    fun aReplacedSessionTheSystemKeepsIsEndedWhenTheNewSessionOpens() {
        // HyperOS keeps the older projection running when a newer one starts (P5.2, appendix B Q14).
        // zh-CN: 较新的投影启动时, HyperOS 让较早的投影继续运行 (P5.2, 附录 B Q14).
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        val engineA = backend.grant()!!
        acquire(b, spec(ScreenCapturer.ORIENTATION_LANDSCAPE), "runtime@b")

        val engineB = backend.grant()!!

        assertEquals("told as a replacement at once", listOf(true), a.stops)
        assertFalse(a.lease.isValid)
        assertEquals(1, engineA.released)
        assertTrue(b.lease.isValid)
        assertEquals(0, engineB.released)
        assertEquals(1, table.sessionCount())
        assertTrue(backend.logs.toString(), backend.logs.any { "was replaced by session" in it && "1 participants to request again" in it })

        // A system stop arriving later is handled once. zh-CN: 之后到达的系统停止只处理一次.
        engineA.stopBySystem()
        assertEquals(listOf(true), a.stops)
        assertEquals(1, engineA.released)
    }

    @Test
    fun aParticipantLeavingBeforeTheStopIsHandledIsToldFirst() {
        // Its capture saw the released capturer and requests again before the stop callback ran (P5.0 / P5.2).
        // zh-CN: 其截图看到采集器已释放, 在停止回调运行之前就重新申请 (P5.0 / P5.2).
        val a = Recorder()
        val b = Recorder()
        val c = Recorder()
        acquire(a)
        val engine = backend.grant()!!
        acquire(b, owner = "runtime@b")
        acquire(c, spec(ScreenCapturer.ORIENTATION_LANDSCAPE), "runtime@c")
        engine.stopBySystem(notify = false)

        a.lease.close()

        assertEquals("a replacement, told before leaving", listOf(true), a.stops)
        assertEquals(listOf(true), b.stops)
        assertEquals(1, engine.released)
        assertEquals(0, table.leaseCount())
        assertTrue(backend.logs.toString(), backend.logs.any { "was stopped by the system for a new request, 2 participants" in it })

        // The stop callback arriving afterwards changes nothing. zh-CN: 之后到达的停止回调不再改变任何东西.
        engine.stopBySystem()
        assertEquals(listOf(true), a.stops)
        assertEquals(1, engine.released)
        backend.grant()
        assertTrue(c.lease.isValid)
    }

    @Test
    fun aSessionStoppedForGettingNoFramesWhileANewerRequestWaitsIsAReplacement() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        val engineA = backend.grant()!!
        acquire(b, spec(ScreenCapturer.ORIENTATION_LANDSCAPE), "runtime@b")

        // The display of the older session starves before the newer one is registered. zh-CN: 较早会话的显示在较新会话登记之前停止出帧.
        engineA.stopForNoFrames()

        assertEquals("the newer request is the cause", listOf(true), a.stops)
        assertTrue(backend.logs.toString(), backend.logs.any { "got no frame any more and was stopped (a new request replaces it)" in it })
        backend.grant()
        assertTrue(b.lease.isValid)
        assertEquals(1, table.sessionCount())
    }

    @Test
    fun asynchronousSessionsAreExclusive() {
        val async = Recorder()
        val sync = Recorder()
        acquire(async, spec(isAsync = true))
        backend.grant()

        acquire(sync, owner = "runtime@b")

        assertEquals(1, backend.opens.size)
        assertTrue(sync.notices.single().endsWith("the current session is asynchronous (isAsync) and is not shared"))
        backend.grant()
        val secondAsync = Recorder()
        acquire(secondAsync, spec(isAsync = true), "runtime@c")
        assertEquals("an asynchronous request never joins", 1, backend.opens.size)
        assertTrue(secondAsync.notices.single().endsWith("an asynchronous request (isAsync) does not share a session"))
    }

    @Test
    fun withSharingOffEveryRequestCreatesItsOwnSession() {
        backend.isSharingEnabled = false
        val a = Recorder()
        val b = Recorder()
        val c = Recorder()
        acquire(a)
        acquire(b, owner = "runtime@b")
        assertEquals("no merging across requesters", 2, backend.opens.size)
        backend.grant()
        backend.grant()
        assertNotSame(a.lease.session, b.lease.session)

        // Turned on again, sessions created while it was off stay private. zh-CN: 再次开启后, 关闭期间建立的会话仍然私有.
        backend.isSharingEnabled = true
        acquire(c, owner = "runtime@c")
        assertEquals(1, backend.opens.size)
        assertTrue(c.notices.single().endsWith("the current session was created while screen capture session sharing was off"))
    }

    @Test
    fun aWithdrawnRequestGetsNoAnswerAndNoSessionIsOpenedForNobody() {
        val a = Recorder()
        val b = Recorder()
        val ticketA = acquire(a)
        val ticketB = acquire(b, owner = "runtime@b")

        ticketA.cancel()
        backend.grant()
        assertTrue(a.granted.isEmpty())
        assertEquals(1, b.granted.size)

        b.lease.close()
        val c = Recorder()
        acquire(c).cancel()
        assertEquals(null, backend.grant())
        assertTrue(c.granted.isEmpty() && c.denied == 0)
        assertEquals(0, table.sessionCount())
        ticketB.cancel()
    }

    @Test
    fun aDeniedOrFailedConsentAnswersEveryWaiter() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        acquire(b, owner = "runtime@b")
        backend.deny()
        assertEquals(1, a.denied)
        assertEquals(1, b.denied)

        val c = Recorder()
        val error = IllegalStateException("consent activity did not start")
        acquire(c)
        backend.fail(error)
        assertSame(error, c.failures.single())
        assertEquals(0, table.sessionCount())
        assertEquals(0, table.pendingCount())
    }

    @Test
    fun anEndedSessionIsNotJoinedBeforeItsStopIsHandled() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        val engine = backend.grant()!!
        engine.stopBySystem(notify = false)

        acquire(b, owner = "runtime@b")

        assertTrue(b.granted.isEmpty())
        assertEquals(1, backend.opens.size)
    }

    @Test
    fun aLeaseOwnedByAResourceScopeIsClosedWithItsStage() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        val engine = backend.grant()!!
        acquire(b, owner = "runtime@b")
        val scopeA = RuntimeResourceScope("runtime@a") { _, _ -> }
        val scopeB = RuntimeResourceScope("runtime@b") { _, _ -> }
        scopeA.own(Stage.SCREEN_CAPTURER, "images.screenCaptureLease", a.lease::close)
        scopeB.own(Stage.SCREEN_CAPTURER, "images.screenCaptureLease", b.lease::close)

        scopeA.close()
        assertTrue(a.lease.isClosed)
        assertTrue(b.lease.isValid)
        assertEquals(0, engine.released)

        scopeB.close()
        assertEquals(1, engine.released)
        assertEquals(0, table.leaseCount())

        // A grant that arrives after the stage has passed (the runtime is exiting) is closed at once.
        // zh-CN: 在阶段之后才到达的授权 (运行时正在退出) 会被立即关闭.
        val late = Recorder()
        acquire(late, owner = "runtime@late")
        val lateEngine = backend.grant()!!
        scopeA.own(Stage.SCREEN_CAPTURER, "images.screenCaptureLease", late.lease::close)
        assertTrue(late.lease.isClosed)
        assertEquals(1, lateEngine.released)
    }

    private fun join(owner: String, spec: Spec = spec(), callback: Recorder = Recorder()) =
        table.join(ScreenCaptureLeaseTable.Request(spec, owner, null), callback)

    @Test
    fun joiningWithoutARequestTakesOnlyACompatibleActiveSession() {
        assertEquals("nothing to join", null, join("nodejs:x"))

        val a = Recorder()
        acquire(a)
        assertEquals("a pending consent is not joined", null, join("nodejs:x"))
        backend.grant()

        val probe = Recorder()
        val joined = join("nodejs:x", callback = probe)!!
        assertSame(a.lease.session, joined.session)
        assertEquals("no consent", 0, backend.opens.size)
        assertEquals(2, joined.participants)
        assertEquals(null, join("nodejs:y", spec(ScreenCapturer.ORIENTATION_LANDSCAPE)))
        assertEquals(null, join("nodejs:z", spec(isAsync = true)))

        // A one-capture join that leaves at once keeps the session of the others. zh-CN: 加入一次即退出, 不影响其他参与者的会话.
        joined.close()
        assertTrue(a.lease.isValid)
        assertEquals(1, a.lease.participants)

        backend.isSharingEnabled = false
        assertEquals("sharing off joins nothing", null, join("nodejs:x"))
    }

    @Test
    fun anAsynchronousSessionIsNeverJoinedWithoutARequest() {
        val async = Recorder()
        acquire(async, spec(isAsync = true))
        backend.grant()

        assertEquals(null, join("web:page"))
        assertEquals(1, async.lease.participants)
    }

    @Test
    fun withdrawingWithDismissClosesTheDialogOnlyWhenNobodyElseWaits() {
        val a = Recorder()
        val b = Recorder()
        val ticketA = acquire(a, owner = "nodejs:a")
        val ticketB = acquire(b, owner = "runtime@b")

        ticketA.cancel(true)
        assertEquals("another requester still waits", 0, backend.dismissed)
        assertEquals(1, table.pendingCount())

        ticketB.cancel(true)
        assertEquals(1, backend.dismissed)
        assertEquals(0, table.pendingCount())
        // A grant that still arrives opens nothing. zh-CN: 仍然到达的授权不会打开会话.
        assertEquals(null, backend.grant())
        assertEquals(0, table.sessionCount())

        // A later request asks again instead of waiting for the dismissed dialog. zh-CN: 之后的申请重新请求, 而不是等待已关闭的授权框.
        val c = Recorder()
        acquire(c, owner = "nodejs:c")
        assertEquals(1, backend.opens.size)
        backend.grant()
        assertTrue(c.lease.isValid)

        // Without dismiss the dialog stays, as for Rhino scripts. zh-CN: 不关闭时授权框保留, 与 Rhino 脚本相同.
        val d = Recorder()
        c.lease.close()
        acquire(d, owner = "runtime@d").cancel()
        assertEquals(1, backend.dismissed)
    }

    @Test
    fun theRecordingSlotHasOneHolderAndEveryParticipantReadsItsFrame() {
        val a = Recorder()
        val b = Recorder()
        acquire(a)
        backend.grant()
        acquire(b, owner = "runtime@b")
        val session = a.lease.session
        assertEquals(null, session.recordingFrame())

        val slot = session.beginRecording("runtime@a")
        assertTrue(session.isRecording)
        assertEquals("runtime@a", session.recordingOwner)
        assertEquals("no frame source yet", null, session.recordingFrame())
        val busy = try {
            session.beginRecording("nodejs:x")
            null
        } catch (e: ScreenCaptureRecordingBusyException) {
            e
        }
        assertEquals("runtime@a", busy!!.ownerName)
        assertTrue(busy.message!!.startsWith("The shared screen capture session is already being recorded by runtime@a"))

        var reads = 0
        slot.frames = Supplier { reads++; throw IllegalStateException("frame of runtime@a") }
        val thrown = try {
            b.lease.session.recordingFrame()
            null
        } catch (e: IllegalStateException) {
            e
        }
        assertEquals("a failure of the running recording reaches the reader", "frame of runtime@a", thrown!!.message)
        assertEquals(1, reads)

        slot.close()
        assertFalse(session.isRecording)
        assertEquals("a closed slot is not read", null, session.recordingFrame())
        assertEquals(1, reads)
        slot.close()
        session.beginRecording("nodejs:x").close()

        a.lease.close()
        b.lease.close()
        val refused = try {
            session.beginRecording("runtime@a")
            null
        } catch (e: IllegalStateException) {
            e
        }
        assertTrue("an ended session refuses", refused != null && refused !is ScreenCaptureRecordingBusyException)
    }

    private fun acquireNamed(recorder: Recorder, owner: String, displayName: String, spec: Spec = spec()) =
        table.acquire(ScreenCaptureLeaseTable.Request(spec, owner, null, displayName), recorder)

    private fun joinNamed(owner: String, displayName: String, callback: Recorder = Recorder()) =
        table.join(ScreenCaptureLeaseTable.Request(spec(), owner, null, displayName), callback)

    @Test
    fun capturersNameTheLeasesInTheOrderTheyJoinedAndEveryChangeIsToldOnce() {
        // docs/issues/ROADMAP.md P23, D23: the notification names who captures; a change is told once, an unchanged list not at all.
        // zh-CN: docs/issues/ROADMAP.md P23, D23: 通知写明当前的捕获者; 每次变化只告知一次, 列表不变时不告知.
        val a = Recorder()
        acquireNamed(a, "runtime@a", "main.js")
        assertEquals("a pending consent captures nothing", emptyList<String>(), table.capturers())
        assertEquals(emptyList<List<String>>(), backend.capturerChanges)
        backend.grant()
        assertEquals(listOf("main.js"), table.capturers())

        val b = Recorder()
        acquireNamed(b, "mcp:1", "Claude Desktop (MCP Server)")
        val c = joinNamed("nodejs:c", "tool.mjs")!!
        assertEquals(listOf("main.js", "Claude Desktop (MCP Server)", "tool.mjs"), table.capturers())

        b.lease.close()
        b.lease.close()
        assertEquals(listOf("main.js", "tool.mjs"), table.capturers())
        a.lease.close()
        c.close()
        assertEquals(emptyList<String>(), table.capturers())
        assertEquals(
            listOf(
                listOf("main.js"),
                listOf("main.js", "Claude Desktop (MCP Server)"),
                listOf("main.js", "Claude Desktop (MCP Server)", "tool.mjs"),
                listOf("main.js", "tool.mjs"),
                listOf("tool.mjs"),
                emptyList(),
            ),
            backend.capturerChanges,
        )
    }

    @Test
    fun capturersDefaultToTheOwnerAndLeaveOutLeasesForOneCapture() {
        val a = Recorder()
        acquire(a, owner = "runtime@a")
        backend.grant()
        assertEquals("the owner name without a display name", listOf("runtime@a"), table.capturers())

        // The accessibility fallback of the Node bridge joins for one capture with an empty display name.
        // zh-CN: Node 桥接的无障碍回退以空显示名称加入, 只用于一次截图.
        val once = joinNamed("nodejs:x (fallback)", "")!!
        assertEquals(2, once.participants)
        assertEquals(listOf("runtime@a"), table.capturers())
        once.close()
        assertEquals("joining and leaving for one capture tells nothing", listOf(listOf("runtime@a")), backend.capturerChanges)
    }

    @Test
    fun capturersAreToldEmptyWhenTheSystemOrTheNotificationStopsTheSessions() {
        val a = Recorder()
        acquireNamed(a, "runtime@a", "a.js")
        val engineA = backend.grant()!!
        joinNamed("nodejs:b", "b.mjs")!!
        assertEquals(listOf("a.js", "b.mjs"), table.capturers())
        engineA.stopBySystem()
        assertEquals(emptyList<String>(), table.capturers())

        val c = Recorder()
        acquireNamed(c, "runtime@c", "c.js")
        backend.grant()
        assertEquals(listOf("c.js"), table.capturers())
        table.stopAll()
        assertEquals(emptyList<String>(), table.capturers())
        assertEquals(listOf(listOf("a.js"), listOf("a.js", "b.mjs"), emptyList(), listOf("c.js"), emptyList()), backend.capturerChanges)
    }

    @Test
    fun capturersOfAReplacedSessionLeaveWhenTheNewSessionOpens() {
        val a = Recorder()
        acquireNamed(a, "runtime@a", "a.js")
        backend.grant()
        val b = Recorder()
        acquireNamed(b, "runtime@b", "b.js", spec(isAsync = true))
        assertEquals("the current session stays until the new one opens", listOf("a.js"), table.capturers())
        backend.grant()
        assertEquals(listOf("b.js"), table.capturers())
        assertEquals("sessions oldest first, then the replaced one leaves", listOf(listOf("a.js"), listOf("a.js", "b.js"), listOf("b.js")), backend.capturerChanges)
    }
}
