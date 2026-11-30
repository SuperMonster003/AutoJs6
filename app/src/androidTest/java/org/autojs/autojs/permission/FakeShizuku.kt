package org.autojs.autojs.permission

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Instrumentation
import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Stands in for Shizuku in the device tests of the places which ask for its access (docs/multi-column/ROADMAP.md P14.1):
 * it runs, and the test answers for the user.
 *
 * zh-CN: 在申请 Shizuku 授权之处的设备测试中代替 Shizuku (docs/multi-column/ROADMAP.md P14.1): 视为正在运行, 由测试代替用户答复.
 */
internal class FakeShizuku : ShizukuAccessRequest.Backend {

    override var isInstalled = true
    override var isRunning = true
    override var canAsk = true

    @Volatile
    override var isGranted = false

    @Volatile
    override var isRefusedForGood = false

    /** How often the user was asked. zh-CN: 询问用户的次数. */
    @Volatile
    var asked = 0
        private set

    /** How often the user was sent to Shizuku to allow the app. zh-CN: 让用户到 Shizuku 中授权的次数. */
    @Volatile
    var sentToShizuku = 0
        private set

    /** How often Shizuku was opened without a request. zh-CN: 不申请而打开 Shizuku 的次数. */
    @Volatile
    var opened = 0
        private set

    @Volatile
    private var onResult: ((Boolean) -> Unit)? = null

    override fun ask(onResult: (granted: Boolean) -> Unit) {
        this.onResult = onResult
        asked++
    }

    override fun stop() {
        onResult = null
    }

    override fun requestInShizuku(): Boolean {
        sentToShizuku++
        return true
    }

    override fun openShizuku() {
        opened++
    }

    fun answer(granted: Boolean) {
        val listener = checkNotNull(onResult) { "Shizuku was not asked" }
        if (granted) isGranted = true
        listener(granted)
    }

    fun install(): FakeShizuku {
        ShizukuAccessRequest.backendFactory = { this }
        return this
    }

    companion object {
        private val original = ShizukuAccessRequest.backendFactory

        fun uninstall() {
            ShizukuAccessRequest.backendFactory = original
        }
    }
}

/** The messages the app shows as toasts while it is open. zh-CN: 打开期间应用以 toast 显示的消息. */
internal class ToastLog(private val instrumentation: Instrumentation) : AutoCloseable {

    private val packageName = instrumentation.targetContext.packageName
    private val shown = CopyOnWriteArrayList<String>()
    private val previousFlags: Int

    init {
        val info = instrumentation.uiAutomation.serviceInfo
        previousFlags = info.flags
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
            AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        instrumentation.uiAutomation.serviceInfo = info
        instrumentation.uiAutomation.setOnAccessibilityEventListener { event ->
            if (
                event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED &&
                event.packageName?.toString() == packageName &&
                event.className?.toString().orEmpty().contains("Toast")
            ) {
                // The first text is the message; Android 12+ adds the app name after it. zh-CN: 第一段是消息, Android 12 起其后附有应用名.
                shown += event.text.firstOrNull()?.toString().orEmpty()
            }
        }
    }

    fun count(message: String) = shown.count { it == message }

    fun await(context: Context, message: Int, times: Int = 1) {
        val expected = ShizukuAccessRequest.messageText(context, message)
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (count(expected) >= times) return
            SystemClock.sleep(50)
        }
        throw AssertionError("The message '$expected' shows ($times), found $shown")
    }

    override fun toString() = shown.toString()

    override fun close() {
        instrumentation.uiAutomation.setOnAccessibilityEventListener(null)
        val info = instrumentation.uiAutomation.serviceInfo
        info.flags = previousFlags
        instrumentation.uiAutomation.serviceInfo = info
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}

/** The first node of the shown windows that [matches]. zh-CN: 已显示的窗口中第一个符合 [matches] 的节点. */
internal fun Instrumentation.findNode(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
    val pending = ArrayDeque<AccessibilityNodeInfo>()
    uiAutomation.windows.mapNotNullTo(pending) { it.root }
    while (pending.isNotEmpty()) {
        val node = pending.removeFirst()
        if (matches(node)) return node
        for (i in 0 until node.childCount) node.getChild(i)?.let(pending::add)
    }
    return null
}

/** Clicks the row or button whose text is [text], as soon as it shows. zh-CN: [text] 所在的行或按钮一出现即点按. */
internal fun Instrumentation.clickText(text: String) {
    val deadline = SystemClock.elapsedRealtime() + 20_000
    while (SystemClock.elapsedRealtime() < deadline) {
        var node = findNode { it.text?.toString().equals(text, ignoreCase = true) && it.isVisibleToUser }
        while (node != null && !node.isClickable) node = node.parent
        if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return
        SystemClock.sleep(100)
    }
    throw AssertionError("'$text' is not there to be clicked")
}
