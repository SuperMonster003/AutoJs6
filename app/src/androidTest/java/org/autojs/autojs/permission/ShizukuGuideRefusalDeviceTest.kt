package org.autojs.autojs.permission

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.ui.accessibility.A11yRestrictedSettingsGuide
import org.autojs.autojs.ui.accessibility.RestrictedSettingsProbeActivity
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/**
 * "Alternatives > Shizuku" of the guide of the restricted settings explains a refused access, in AutoJs6 and in packaged
 * apps, where the messages name the packaged app (docs/multi-column/ROADMAP.md P14.1, Q48). The app flavor checks the
 * other entries in ShizukuEntriesDeviceTest.
 *
 * zh-CN: 受限设置引导的 "其他方式 > Shizuku" 在授权被拒绝后给出说明, AutoJs6 与打包应用相同, 打包应用中的消息写的是打包应用的名称
 * (docs/multi-column/ROADMAP.md P14.1, Q48). 其他入口由 app 风味的 ShizukuEntriesDeviceTest 核对.
 */
@RunWith(AndroidJUnit4::class)
class ShizukuGuideRefusalDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private lateinit var shizuku: FakeShizuku
    private lateinit var toasts: ToastLog
    private lateinit var activity: RestrictedSettingsProbeActivity

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        shizuku = FakeShizuku().install()
        toasts = ToastLog(instrumentation)
        activity = instrumentation.startActivitySync(
            Intent(context, RestrictedSettingsProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as RestrictedSettingsProbeActivity
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync { activity.finish() }
        toasts.close()
        FakeShizuku.uninstall()
    }

    @Test
    fun aRefusalIsExplainedAndTheNextChoiceAsksAgain() {
        chooseShizuku()
        await("Shizuku is asked") { shizuku.asked == 1 }
        shizuku.answer(false)
        toasts.await(activity, R.string.text_shizuku_access_denied)
        chooseShizuku()
        await("The next choice asks again") { shizuku.asked == 2 }
        shizuku.answer(true)
        SystemClock.sleep(500)
        assertEquals("One message only: $toasts", 1, toasts.count(text(R.string.text_shizuku_access_denied)))
        // Allowed: the same choice opens Shizuku as before. zh-CN: 已授权: 与此前一样打开 Shizuku.
        chooseShizuku()
        await("Shizuku opens") { shizuku.opened == 1 }
        assertEquals(2, shizuku.asked)
    }

    @Test
    fun aRefusalForGoodNamesTheAppAndTheNextChoiceOpensShizuku() {
        chooseShizuku()
        await("Shizuku is asked") { shizuku.asked == 1 }
        shizuku.isRefusedForGood = true
        shizuku.answer(false)
        toasts.await(activity, R.string.text_shizuku_access_denied_for_good)
        val label = context.applicationInfo.loadLabel(context.packageManager).toString()
        assertTrue("The message names $label", text(R.string.text_shizuku_access_denied_for_good).contains(label))
        chooseShizuku()
        await("The next choice opens Shizuku") { shizuku.sentToShizuku == 1 }
        assertEquals("Shizuku, which would refuse at once, is not asked", 1, shizuku.asked)
    }

    @Test
    fun thePageMayBeGoneWhenTheUserAnswers() {
        chooseShizuku()
        await("Shizuku is asked") { shizuku.asked == 1 }
        val expected = text(R.string.text_shizuku_access_denied)
        instrumentation.runOnMainSync { activity.finish() }
        await("The page is gone") { activity.isDestroyed }
        shizuku.answer(false)
        toasts.await(context, R.string.text_shizuku_access_denied)
        assertEquals("In the language of the page: $toasts", 1, toasts.count(expected))
    }

    @Test
    fun theMessagesOfTheOpenedShizukuNameTheApp() {
        val label = ShizukuAccessRequest.appName(context)
        for (message in listOf(R.string.text_grant_autojs6_access_in_shizuku_app, R.string.text_revoke_autojs6_access_in_shizuku_app)) {
            val text = text(message)
            assertTrue("'$text' names $label", text.contains(label))
            if (label != "AutoJs6") assertFalse("'$text' does not name AutoJs6", text.replace(label, "").contains("AutoJs6"))
        }
    }

    /** Opens the guide and goes through its buttons, like the user does. zh-CN: 与用户一样打开引导并依次点按. */
    private fun chooseShizuku() {
        await("The page has the focus") { activity.hasWindowFocus() }
        instrumentation.runOnMainSync { A11yRestrictedSettingsGuide.show(activity) }
        instrumentation.clickText(activity.getString(R.string.dialog_button_a11y_restricted_settings_alternatives))
        instrumentation.clickText(activity.getString(R.string.text_a11y_restricted_settings_item_shizuku))
        await("The dialogs go") { activity.hasWindowFocus() }
    }

    private fun text(message: Int) = ShizukuAccessRequest.messageText(activity, message)

    private fun await(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 20_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val outcome = AtomicReference(false)
            instrumentation.runOnMainSync { outcome.set(condition()) }
            if (outcome.get()) return
            SystemClock.sleep(50)
        }
        throw AssertionError(message)
    }
}
