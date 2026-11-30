package org.autojs.autojs.ui.explorer

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.model.explorer.Explorer
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFileProvider
import org.autojs.autojs.model.explorer.PrivilegedAccessMode
import org.autojs.autojs.permission.ShizukuAccessRequest
import org.autojs.autojs.permission.ShizukuPermission
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

/**
 * The refusal of Shizuku, chosen from the access options of the file manager, is explained, the access stays standard, and
 * the next choice asks again (docs/multi-column/ROADMAP.md P10.2). The first tests answer the request themselves; the one
 * that starts with `realDialog` answers the dialog of a running Shizuku on an emulator and is skipped without the argument
 * `shizuku.realDialog=true`; it needs a Shizuku that has no answer for AutoJs6 yet
 * (`tools/multi-column/shizuku_refusal_check.py`). A refusal for good cannot be reached there: the dialog of Shizuku 13 has
 * no such choice (the one of Sui has). Screenshots of the messages go to the cache directory with the argument
 * `shizuku.screenshots=true`.
 *
 * zh-CN: 从文件管理器的访问方式中选择 Shizuku 后被拒绝时给出说明, 访问方式保持普通访问, 再次选择会重新申请 (docs/multi-column/ROADMAP.md P10.2). 前几项测试自行
 * 答复申请; 以 `realDialog` 开头的测试在模拟器上答复正在运行的 Shizuku 的弹窗, 没有参数 `shizuku.realDialog=true` 时跳过; 它需要尚未对 AutoJs6 作出答复的
 * Shizuku (`tools/multi-column/shizuku_refusal_check.py`). 拒绝且不再询问在那里无法出现: Shizuku 13 的弹窗没有该选项 (Sui 的有). 参数
 * `shizuku.screenshots=true` 时把提示的截图写入缓存目录.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerShizukuAccessDeviceTest {

    private class FakeBackend : ShizukuAccessRequest.Backend {
        override var isInstalled = true
        override var isRunning = true
        override var canAsk = true

        @Volatile
        override var isGranted = false

        @Volatile
        override var isRefusedForGood = false
        var asked = 0
        var sentToShizuku = 0
        private var onResult: ((Boolean) -> Unit)? = null

        override fun ask(onResult: (granted: Boolean) -> Unit) {
            asked++
            this.onResult = onResult
        }

        override fun stop() {
            onResult = null
        }

        override fun requestInShizuku(): Boolean {
            sentToShizuku++
            return true
        }

        override fun openShizuku() = Unit

        fun answer(granted: Boolean) = checkNotNull(onResult) { "Shizuku was not asked" }(granted)
    }

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val targetContext = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val toasts = CopyOnWriteArrayList<String>()
    private lateinit var activity: ExplorerPathMenuProbeActivity
    private lateinit var explorer: ExplorerView
    private lateinit var localized: Context
    private lateinit var directory: File
    private var owner: ProbeLifecycleOwner? = null
    private var previousAccessibilityFlags = 0

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        directory = File(targetContext.cacheDir, "shizuku-access-${UUID.randomUUID()}").apply { check(mkdirs()) }
        File(directory, FILE).writeText("text")
        instrumentation.uiAutomation.serviceInfo.let { info ->
            previousAccessibilityFlags = info.flags
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            instrumentation.uiAutomation.serviceInfo = info
        }
        instrumentation.uiAutomation.setOnAccessibilityEventListener { event ->
            if (
                event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED &&
                event.packageName?.toString() == targetContext.packageName &&
                event.className?.toString().orEmpty().contains("Toast")
            ) {
                // The first text is the message; Android 12+ adds the app name after it. zh-CN: 第一段是消息, Android 12 起其后附有应用名.
                toasts += event.text.firstOrNull()?.toString().orEmpty()
            }
        }
        activity = instrumentation.startActivitySync(
            Intent(targetContext, ExplorerPathMenuProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as ExplorerPathMenuProbeActivity
    }

    @After
    fun tearDown() {
        if (!::directory.isInitialized) return
        instrumentation.uiAutomation.setOnAccessibilityEventListener(null)
        runCatching {
            onMain {
                if (::explorer.isInitialized) {
                    explorer.releasePluginResources()
                    (explorer.parent as? ViewGroup)?.removeView(explorer)
                }
                owner?.registry?.currentState = Lifecycle.State.DESTROYED
                if (::activity.isInitialized) activity.finish()
            }
        }
        instrumentation.uiAutomation.serviceInfo.let { info ->
            info.flags = previousAccessibilityFlags
            instrumentation.uiAutomation.serviceInfo = info
        }
        directory.deleteRecursively()
    }

    @Test
    fun aRefusalIsExplainedAndTheNextChoiceAsksAgain() {
        val backend = installWithFake(Locale.ENGLISH)
        chooseShizuku()
        assertEquals("Shizuku is asked once", 1, onMain { backend.asked })
        assertTrue("No message before the answer: $toasts", toasts.isEmpty())
        onMain { backend.answer(false) }
        awaitToast(R.string.text_shizuku_access_denied)
        screenshot("denied")
        assertNull("The access stays standard", onMain { explorer.privilegedAccessMode })
        chooseShizuku()
        assertEquals("The next choice asks again", 2, onMain { backend.asked })
        assertNull("The access stays standard until the answer", onMain { explorer.privilegedAccessMode })
        onMain { backend.isGranted = true; backend.answer(true) }
        awaitMain("Shizuku is the access method once it is allowed") { explorer.privilegedAccessMode == PrivilegedAccessMode.SHIZUKU }
        assertEquals("No other message: $toasts", 1, toasts.size)
    }

    @Test
    fun aRefusalForGoodSendsTheUserToShizuku() {
        val backend = installWithFake(Locale.SIMPLIFIED_CHINESE)
        chooseShizuku()
        onMain { backend.isRefusedForGood = true; backend.answer(false) }
        awaitToast(R.string.text_shizuku_access_denied_for_good)
        screenshot("denied-for-good")
        assertNull("The access stays standard", onMain { explorer.privilegedAccessMode })
        chooseShizuku()
        assertEquals("Shizuku, which would refuse at once, is not asked", 1, onMain { backend.asked })
        assertEquals("The next choice opens Shizuku", 1, onMain { backend.sentToShizuku })
        assertNull("The access stays standard", onMain { explorer.privilegedAccessMode })
        // Allowed in the Shizuku app: the choice takes effect when the page has the focus again.
        // zh-CN: 在 Shizuku 应用中授权后, 页面重新获得焦点时该选择生效.
        onMain { backend.isGranted = true; explorer.onWindowFocusChanged(true) }
        awaitMain("Shizuku is the access method once it is allowed in its app") { explorer.privilegedAccessMode == PrivilegedAccessMode.SHIZUKU }
    }

    @Test
    fun eachLanguageHasTheWholeMessage() {
        assumeTrue("Before Android 12 a toast takes as many lines as its text needs", Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        val tooLong = ArrayList<String>()
        listOf("en", "zh", "zh-HK", "zh-TW", "ja", "ko", "fr", "es", "ru", "ar").forEach { tag ->
            val context = targetContext.createConfigurationContext(
                Configuration(targetContext.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) },
            )
            listOf(R.string.text_shizuku_access_denied, R.string.text_shizuku_access_denied_for_good).forEach { message ->
                val text = ShizukuAccessRequest.messageText(context, message)
                // Android 12 and later cut the text of a toast after two lines of about 230dp (296dp less the paddings and the
                // icon); some room is left for the fonts of other devices.
                // zh-CN: Android 12 起 toast 的文字最多两行, 每行约 230dp (296dp 减去边距与图标); 为其他设备的字体留出余量.
                val view = TextView(context).apply {
                    textSize = 14f
                    this.text = text
                }
                val density = context.resources.displayMetrics.density
                view.measure(
                    View.MeasureSpec.makeMeasureSpec((TOAST_TEXT_WIDTH_DP * density).toInt(), View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.UNSPECIFIED,
                )
                Log.i(TAG, "$tag: ${view.lineCount} lines: $text")
                if (view.lineCount > 2) tooLong += "$tag, ${view.lineCount} lines: $text"
            }
        }
        assertTrue("Cut: $tooLong", tooLong.isEmpty())
    }

    @Test
    fun realDialogAllowedAfterTwoRefusals() {
        assumeRealDialog()
        install(Locale.ENGLISH)
        repeat(2) { time ->
            chooseShizuku()
            clickInShizuku { it.startsWith("Deny", ignoreCase = true) }
            awaitToast(R.string.text_shizuku_access_denied)
            if (time == 0) screenshot("real-denied")
            assertNull("The access stays standard", onMain { explorer.privilegedAccessMode })
            toasts.clear()
        }
        chooseShizuku()
        clickInShizuku { it.startsWith("Allow", ignoreCase = true) }
        awaitMain("Shizuku is the access method once it is allowed") { explorer.privilegedAccessMode == PrivilegedAccessMode.SHIZUKU }
        assertTrue("No message: $toasts", toasts.isEmpty())
    }

    private fun assumeRealDialog() {
        assumeTrue("Only with shizuku.realDialog=true, on an emulator", arguments.getString("shizuku.realDialog") == "true" && Build.HARDWARE == "ranchu")
        assertTrue("Shizuku runs", WrappedShizuku.isInstalled(targetContext) && waitUntil { WrappedShizuku.isRunning() })
        assertTrue("Shizuku has no answer for AutoJs6 yet", !ShizukuPermission(targetContext).has())
    }

    private fun installWithFake(locale: Locale): FakeBackend {
        install(locale)
        val backend = FakeBackend()
        onMain { explorer.directoryAccessUiForTest.shizuku = ShizukuAccessRequest(localized, backend) }
        return backend
    }

    private fun install(locale: Locale) {
        val configuration = Configuration(targetContext.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        onMain {
            val probeOwner = ProbeLifecycleOwner().also { owner = it }
            probeOwner.registry.currentState = Lifecycle.State.RESUMED
            localized = ContextThemeWrapper(activity, R.style.AppTheme).apply { applyOverrideConfiguration(configuration) }
            explorer = ExplorerView(localized).apply {
                setViewTreeLifecycleOwner(probeOwner)
                setExplorer(Explorer(ExplorerFileProvider(), 0), ExplorerDirPage.createRoot(directory))
            }
            activity.showExplorer(explorer)
        }
        awaitMain("The Explorer should attach and list the directory") {
            explorer.isAttachedToWindow && explorer.width > 0 && !explorer.isRefreshing && explorer.explorerItemManager.itemCount() > 0
        }
    }

    /** Opens the access options and clicks Shizuku in them, like the user does. zh-CN: 与用户一样打开访问方式并点按其中的 Shizuku. */
    private fun chooseShizuku() {
        awaitCondition("The page has the focus") { instrumentation.uiAutomation.rootInActiveWindow?.packageName == targetContext.packageName }
        val options = localized.getString(R.string.text_explorer_access_options)
        onMain { explorer.showDirectoryAccessOptions() }
        awaitCondition("The access options show") { find { it.text?.toString() == options } != null }
        val row = checkNotNull(find { it.contentDescription?.toString().orEmpty().startsWith("Shizuku, ") }) { "No row of Shizuku" }
        assertTrue("The row of Shizuku is clicked", row.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        awaitCondition("The access options go") { find { it.text?.toString() == options } == null }
        instrumentation.waitForIdleSync()
    }

    private fun clickInShizuku(matches: (String) -> Boolean) {
        val target = AtomicReference<AccessibilityNodeInfo?>()
        awaitCondition("The dialog of Shizuku shows its button") {
            val found = find { it.packageName == SHIZUKU && it.isClickable && it.text?.toString()?.let(matches) == true }
            target.set(found)
            found != null
        }
        // The dialog ignores clicks while it appears. zh-CN: 弹窗出现的过程中会忽略点按.
        SystemClock.sleep(700)
        val button = checkNotNull(target.get())
        Log.i(TAG, "Clicks '${button.text}' of Shizuku")
        assertTrue(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
    }

    private fun find(matches: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val pending = ArrayDeque<AccessibilityNodeInfo>()
        instrumentation.uiAutomation.windows.mapNotNullTo(pending) { it.root }
        while (pending.isNotEmpty()) {
            val node = pending.removeFirst()
            if (matches(node)) return node
            for (i in 0 until node.childCount) node.getChild(i)?.let(pending::add)
        }
        return null
    }

    private fun awaitToast(message: Int) {
        val expected = ShizukuAccessRequest.messageText(localized, message)
        awaitCondition("The message '$expected' shows, found $toasts") { expected in toasts }
    }

    private fun screenshot(name: String) {
        if (arguments.getString("shizuku.screenshots") != "true") return
        SystemClock.sleep(1_200)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "Could not capture $name" }
        val screenshots = File(targetContext.cacheDir, "shizuku-access-screenshots").apply { mkdirs() }
        File(screenshots, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        // A long toast goes before the next message. zh-CN: 等长 toast 消失后再进行下一步.
        SystemClock.sleep(4_000)
    }

    private fun awaitMain(message: String, condition: () -> Boolean) = awaitCondition(message) { onMain(condition) }

    private fun awaitCondition(message: String, condition: () -> Boolean) = assertTrue(message, waitUntil(condition))

    private fun waitUntil(condition: () -> Boolean): Boolean {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return true
            SystemClock.sleep(100)
        }
        return false
    }

    private fun <T> onMain(block: () -> T): T {
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    private class ProbeLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private companion object {
        const val TAG = "ExplorerShizukuAccess"
        const val SHIZUKU = "moe.shizuku.privileged.api"
        const val FILE = "shizuku-access.txt"
        const val TOAST_TEXT_WIDTH_DP = 218
        const val TIMEOUT_MS = 20_000L
    }
}
