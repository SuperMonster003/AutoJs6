package org.autojs.autojs.ui.accessibility

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.MaterialDialog
import io.reactivex.disposables.Disposable
import io.reactivex.disposables.Disposables
import org.autojs.autojs.core.accessibility.control.RestrictedSettings
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Channel
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.ChannelKind
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.CheckResult
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.OpMode
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.OpState
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Probe
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/** Exercises the actual dialog and touch dispatch without changing system permissions or service state. */
@RunWith(AndroidJUnit4::class)
class RestrictedSettingsManagerDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val levelKey = MiscStateKeys.A11Y_SERVICE_MANAGER_STATUS_LEVEL
    private var originalLevel: Int? = null
    private var started = false
    private var activity: RestrictedSettingsProbeActivity? = null
    private var manager: MaterialDialog? = null
    private val pending = ArrayDeque<(CheckResult) -> Unit>()
    private var requests = 0
    private val channel = Channel(ChannelKind.SHIZUKU, RestrictedSettings.Shell { error("UI checks never execute shell commands") })

    @Before fun start() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        originalLevel = levelKey.storedOrNull()
        started = true
        levelKey.set(0)
        activity = instrumentation.startActivitySync(Intent(context, RestrictedSettingsProbeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as RestrictedSettingsProbeActivity
        onMain {
            manager = A11yServiceManagerDialog.showWithRestrictionChecker(checkNotNull(activity), ::request)
        }
        await { pending.size == 1 }
    }

    @After fun finish() {
        if (!started) return
        onMain {
            manager?.dismiss()
            activity?.finish()
            if (originalLevel == null) levelKey.remove() else levelKey.set(originalLevel!!)
        }
        instrumentation.waitForIdleSync()
    }

    private fun request(ignored: Context, callback: (CheckResult) -> Unit): Disposable {
        requests++
        pending.addLast(callback)
        return Disposables.fromAction { pending.remove(callback) }
    }

    private fun answer(result: CheckResult) = onMain { pending.removeFirst().invoke(result) }
    private fun state(restricted: Boolean, unlocked: Boolean = false) = CheckResult(
        Probe(channel, OpState(if (restricted) OpMode.DENY else OpMode.ALLOW, true), restricted), unlocked)

    @Test fun confirmedRestrictionIsHighlightedEvenWhenCollapsedAndTouchRechecksBeforeHiding() {
        answer(state(true))
        await { restrictionRow()?.isShown == true }
        onMain {
            val row = checkNotNull(restrictionRow())
            val name = row.findViewById<TextView>(R.id.name)
            val value = row.findViewById<TextView>(R.id.value)
            assertEquals(name.currentTextColor, value.currentTextColor)
            assertNotEquals(activity!!.getColor(R.color.day_night), value.currentTextColor)
            assertTrue(value.typeface.isBold)
        }
        tapRestrictionText()
        await { requests == 2 && pending.size == 1 }
        answer(state(false, unlocked = true))
        await { restrictionRow()?.isShown != true }
        assertEquals(2, onMain { requests })
    }

    @Test fun unknownAndUnrestrictedStatusesStayHiddenAndRefreshChecksAgain() {
        answer(CheckResult(null))
        await { restrictionRow()?.isShown != true }
        onMain { manager!!.findViewById<View>(R.id.status_refresh).performClick() }
        await { requests == 2 }
        answer(state(false))
        await { restrictionRow()?.isShown != true }
    }

    @Test fun permissionLossAtClickShowsTheManualGuideAfterAFreshCheck() {
        answer(state(true))
        await { restrictionRow()?.isShown == true }
        tapRestrictionText()
        await { requests == 2 }
        answer(CheckResult(null))
        val title = context.getString(R.string.text_a11y_restricted_settings_guide_title)
        val info = context.getString(R.string.dialog_button_a11y_restricted_settings_app_info)
        val end = SystemClock.elapsedRealtime() + 5_000
        var found = false
        while (SystemClock.elapsedRealtime() < end && !found) {
            val root = instrumentation.uiAutomation.rootInActiveWindow
            found = root != null && root.findAccessibilityNodeInfosByText(title).isNotEmpty() &&
                (root.findAccessibilityNodeInfosByText(info).isNotEmpty() || root.findAccessibilityNodeInfosByText(info.uppercase()).isNotEmpty())
            if (!found) SystemClock.sleep(50)
        }
        assertTrue("Manual guidance and the app-info action must be visible", found)
    }

    @Test fun dismissingTheManagerCancelsItsPendingCheck() {
        onMain { manager!!.dismiss() }
        await { pending.isEmpty() }
    }

    private fun restrictionRow(): ViewGroup? {
        val label = context.getString(R.string.text_restricted_settings)
        fun find(view: View): ViewGroup? {
            if (view is TextView && view.id == R.id.name && view.text.toString() == label) return view.parent as ViewGroup
            if (view is ViewGroup) for (i in 0 until view.childCount) find(view.getChildAt(i))?.let { return it }
            return null
        }
        return manager?.view?.let(::find)
    }

    private fun tapRestrictionText() {
        await { manager!!.window!!.decorView.hasWindowFocus() }
        val point = onMain {
            val text = checkNotNull(restrictionRow()).findViewById<TextView>(R.id.value)
            val xy = IntArray(2).also(text::getLocationOnScreen)
            (xy[0] + text.width / 2f) to (xy[1] + text.height / 2f)
        }
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, point.first, point.second, 0).also {
                instrumentation.sendPointerSync(it)
                it.recycle()
            }
        }
    }

    private fun await(predicate: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 5_000
        while (SystemClock.elapsedRealtime() < end) {
            if (onMain(predicate)) return
            SystemClock.sleep(25)
        }
        assertTrue("Timed out waiting for the manager", onMain(predicate))
    }

    private fun <T> onMain(action: () -> T): T {
        val result = AtomicReference<T>()
        instrumentation.runOnMainSync { result.set(action()) }
        return result.get()
    }
}
