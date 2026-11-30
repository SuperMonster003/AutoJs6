package org.autojs.autojs.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.MaterialDialog
import io.reactivex.disposables.Disposables
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.ui.accessibility.A11yServiceManagerDialog
import org.autojs.autojs.ui.accessibility.RestrictedSettingsProbeActivity
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.main.ResumedMainActivity
import org.autojs.autojs.ui.widget.PrefSwitch
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * A refused access of Shizuku is explained by the switch of the drawer and by the row of the accessibility service manager
 * as it is by the file manager (docs/multi-column/ROADMAP.md P14.1; ExplorerShizukuAccessDeviceTest, and
 * ShizukuGuideRefusalDeviceTest for the guide of the restricted settings). The tests answer the request themselves; the one
 * that starts with `realDialog` answers the dialog of a running Shizuku on an emulator and is skipped without the argument
 * `shizuku.realDialog=true` (`tools/multi-column/shizuku_refusal_check.py`).
 *
 * zh-CN: 抽屉的开关与无障碍服务管理的 Shizuku 行在授权被拒绝后给出说明, 与文件管理器一致 (docs/multi-column/ROADMAP.md P14.1; 文件管理器见
 * ExplorerShizukuAccessDeviceTest, 受限设置引导见 ShizukuGuideRefusalDeviceTest). 各项测试自行答复申请; 以 `realDialog` 开头的测试在模拟器上答复
 * 正在运行的 Shizuku 的弹窗, 没有参数 `shizuku.realDialog=true` 时跳过 (`tools/multi-column/shizuku_refusal_check.py`).
 */
@RunWith(AndroidJUnit4::class)
class ShizukuEntriesDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val levelKey = MiscStateKeys.A11Y_SERVICE_MANAGER_STATUS_LEVEL
    private var storedLevel: Int? = null
    private lateinit var toasts: ToastLog
    private var main: MainActivity? = null
    private var probe: RestrictedSettingsProbeActivity? = null
    private var manager: MaterialDialog? = null

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        storedLevel = levelKey.storedOrNull()
        toasts = ToastLog(instrumentation)
    }

    @After
    fun tearDown() {
        onMain {
            manager?.dismiss()
            main?.finish()
            probe?.finish()
        }
        toasts.close()
        FakeShizuku.uninstall()
        storedLevel.let { if (it == null) levelKey.remove() else levelKey.set(it) }
    }

    @Test
    fun theSwitchOfTheDrawerExplainsARefusalAndAsksAgain() {
        val shizuku = FakeShizuku().install()
        openDrawer()
        assertFalse("The switch is off", isSwitchOn())
        toggle()
        await("Shizuku is asked") { shizuku.asked == 1 }
        assertEquals("No message before the answer: $toasts", 0, toasts.count(text(R.string.text_shizuku_access_denied)))
        shizuku.answer(false)
        toasts.await(main!!, R.string.text_shizuku_access_denied)
        await("The switch goes back") { !isSwitchOn() }
        settle()
        assertFalse("The switch stays off", isSwitchOn())
        toggle()
        await("The next time asks again") { shizuku.asked == 2 }
        settle()
        shizuku.answer(true)
        await("The switch is on once Shizuku is allowed") { isSwitchOn() }
        assertEquals("No other message: $toasts", 1, toasts.count(text(R.string.text_shizuku_access_denied)))
        assertEquals("Shizuku is not opened", 0, shizuku.sentToShizuku)
    }

    @Test
    fun theSwitchOfTheDrawerOpensShizukuAfterARefusalForGood() {
        val shizuku = FakeShizuku().install()
        openDrawer()
        toggle()
        await("Shizuku is asked") { shizuku.asked == 1 }
        shizuku.isRefusedForGood = true
        shizuku.answer(false)
        toasts.await(main!!, R.string.text_shizuku_access_denied_for_good)
        await("The switch goes back") { !isSwitchOn() }
        settle()
        toggle()
        await("The next time opens Shizuku") { shizuku.sentToShizuku == 1 }
        assertEquals("Shizuku, which would refuse at once, is not asked", 1, shizuku.asked)
        settle()
        assertFalse("The switch stays off", isSwitchOn())
        // Allowed in the Shizuku app: the switch follows once the page is back. zh-CN: 在 Shizuku 应用中授权: 回到页面后开关随之打开.
        shizuku.isGranted = true
        val over = startProbe()
        onMain { over.finish() }
        await("The switch is on once Shizuku is allowed in its app") { isSwitchOn() }
    }

    @Test
    fun theSwitchOfTheDrawerStillOpensShizukuWhichDoesNotRun() {
        val shizuku = FakeShizuku().install().apply { isRunning = false; canAsk = false }
        openDrawer()
        toggle()
        await("Shizuku opens with its message") { shizuku.sentToShizuku == 1 }
        assertEquals(0, shizuku.asked)
        settle()
        assertFalse("The switch stays off", isSwitchOn())
    }

    @Test
    fun theRowOfTheManagerExplainsARefusalAndAsksAgain() {
        val shizuku = FakeShizuku().install()
        openManager()
        clickRow()
        await("Shizuku is asked") { shizuku.asked == 1 }
        shizuku.answer(false)
        toasts.await(probe!!, R.string.text_shizuku_access_denied)
        clickRow()
        await("The next time asks again") { shizuku.asked == 2 }
        shizuku.answer(true)
        SystemClock.sleep(500)
        assertEquals("No other message: $toasts", 1, toasts.count(text(R.string.text_shizuku_access_denied)))
        clickRow()
        await("Shizuku, which has allowed it, opens") { shizuku.opened == 1 }
        assertEquals(2, shizuku.asked)
    }

    @Test
    fun theRowOfTheManagerOpensShizukuAfterARefusalForGood() {
        val shizuku = FakeShizuku().install()
        openManager()
        clickRow()
        await("Shizuku is asked") { shizuku.asked == 1 }
        shizuku.isRefusedForGood = true
        shizuku.answer(false)
        toasts.await(probe!!, R.string.text_shizuku_access_denied_for_good)
        clickRow()
        await("The next time opens Shizuku") { shizuku.sentToShizuku == 1 }
        assertEquals(1, shizuku.asked)
    }

    @Test
    fun theRowOfTheManagerStillOpensShizukuWhichDoesNotRun() {
        val shizuku = FakeShizuku().install().apply { isRunning = false; canAsk = false }
        openManager()
        clickRow()
        await("Shizuku opens") { shizuku.opened == 1 }
        assertEquals(0, shizuku.asked + shizuku.sentToShizuku)
    }

    @Test
    fun realDialogOfTheDrawerAllowedAfterTwoRefusals() {
        assumeTrue(
            "Only with shizuku.realDialog=true, on an emulator",
            arguments.getString("shizuku.realDialog") == "true" && Build.HARDWARE == "ranchu",
        )
        await("Shizuku runs") { WrappedShizuku.isInstalled(context) && WrappedShizuku.isRunning() }
        openDrawer()
        assertFalse("Shizuku has no answer for AutoJs6 yet", ShizukuPermission(context).has())
        assertFalse("The switch is off", isSwitchOn())
        repeat(2) { time ->
            toggle()
            clickInShizuku("Deny")
            toasts.await(main!!, R.string.text_shizuku_access_denied, time + 1)
            if (time == 0) screenshot("real-drawer-denied")
            await("The page is back") { main!!.hasWindowFocus() }
            await("The switch goes back") { !isSwitchOn() }
            settle()
            assertFalse("The switch stays off", isSwitchOn())
        }
        toggle()
        clickInShizuku("Allow")
        await("The switch is on once Shizuku is allowed") { isSwitchOn() && ShizukuPermission(context).has() }
        settle()
        assertTrue("The switch stays on", isSwitchOn())
        assertEquals("No other message: $toasts", 2, toasts.count(text(R.string.text_shizuku_access_denied)))
        screenshot("real-drawer-allowed")
    }

    private fun openDrawer() {
        main = ResumedMainActivity.launch(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        await("The drawer opens") {
            main!!.findViewById<DrawerLayout>(R.id.drawer_layout).run {
                openDrawer(Gravity.START, false)
                isDrawerOpen(Gravity.START)
            }
        }
        val label = main!!.getString(R.string.text_shizuku_access)
        val menu = onMain { main!!.findViewById<RecyclerView>(R.id.drawer_menu) }
        val count = onMain { checkNotNull(menu.adapter).itemCount }
        for (position in 0 until count) {
            onMain { menu.scrollToPosition(position) }
            instrumentation.waitForIdleSync()
            if (onMain { menu.findViewHolderForAdapterPosition(position)?.itemView?.findViewById<TextView>(R.id.title)?.text?.toString() } == label) {
                rowPosition = position
                return
            }
        }
        throw AssertionError("No row '$label' in the drawer")
    }

    private var rowPosition = -1

    private fun row(): View = checkNotNull(main!!.findViewById<RecyclerView>(R.id.drawer_menu).findViewHolderForAdapterPosition(rowPosition)).itemView

    private fun isSwitchOn(): Boolean = onMain { row().findViewById<PrefSwitch>(R.id.sw).isChecked }

    /** A click on the row, which the drawer ignores shortly after another one. zh-CN: 点按该行; 两次点按间隔过短时抽屉会忽略. */
    private fun toggle() {
        await("The row can be clicked") { row().isEnabled && row().findViewById<View>(R.id.sw).isEnabled }
        onMain { assertTrue(row().performClick()) }
    }

    /** Longer than the delay after which a toggled switch takes the state of its item. zh-CN: 比开关与条目状态同步的延迟更长. */
    private fun settle() = SystemClock.sleep(1_500)

    private fun openManager() {
        levelKey.set(LEVEL_OF_ALL_ROWS)
        probe = startProbe()
        manager = onMain { A11yServiceManagerDialog.showWithRestrictionChecker(probe!!) { _: Context, _ -> Disposables.empty() } }
        await("The row of Shizuku shows") { managerRow()?.isShown == true }
    }

    private fun startProbe() = instrumentation.startActivitySync(
        Intent(context, RestrictedSettingsProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    ) as RestrictedSettingsProbeActivity

    private fun managerRow(): ViewGroup? {
        val label = probe!!.getString(R.string.text_shizuku_access)
        fun find(view: View): ViewGroup? {
            if (view is TextView && view.id == R.id.name && view.text.toString() == label) return view.parent as ViewGroup
            if (view is ViewGroup) for (i in 0 until view.childCount) find(view.getChildAt(i))?.let { return it }
            return null
        }
        return manager?.view?.let(::find)
    }

    private fun clickRow() = onMain { assertTrue(checkNotNull(managerRow()).performClick()) }

    private fun clickInShizuku(prefix: String) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            val button = instrumentation.findNode { it.packageName == SHIZUKU && it.isClickable && it.text?.startsWith(prefix, ignoreCase = true) == true }
            if (button != null) {
                // The dialog ignores clicks while it appears. zh-CN: 弹窗出现的过程中会忽略点按.
                SystemClock.sleep(700)
                Log.i(TAG, "Clicks '${button.text}' of Shizuku")
                assertTrue(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                return
            }
            SystemClock.sleep(100)
        }
        throw AssertionError("The dialog of Shizuku shows its button '$prefix'")
    }

    private fun screenshot(name: String) {
        if (arguments.getString("shizuku.screenshots") != "true") return
        SystemClock.sleep(1_200)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "Could not capture $name" }
        val screenshots = File(context.cacheDir, "shizuku-access-screenshots").apply { mkdirs() }
        File(screenshots, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun text(message: Int) = ShizukuAccessRequest.messageText(checkNotNull(main ?: probe), message)

    private fun await(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (onMain(condition)) return
            SystemClock.sleep(50)
        }
        throw AssertionError("$message (messages: $toasts)")
    }

    private fun <T> onMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val outcome = AtomicReference<Result<T>>()
        instrumentation.runOnMainSync { outcome.set(runCatching(block)) }
        return requireNotNull(outcome.get()).getOrThrow()
    }

    private companion object {
        const val TAG = "ShizukuEntries"
        const val SHIZUKU = "moe.shizuku.privileged.api"
        const val TIMEOUT_MS = 20_000L

        // BASIC, IMPORTANT, ALL. zh-CN: 依次为基本, 重要, 全部.
        const val LEVEL_OF_ALL_ROWS = 2
    }
}
