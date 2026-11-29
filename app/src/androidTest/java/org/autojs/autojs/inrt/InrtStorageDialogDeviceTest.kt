package org.autojs.autojs.inrt

import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.internal.ActionColorContrast
import com.afollestad.materialdialogs.util.DialogUtils
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs6.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The shared storage request of a packaged app (InrtLaunchGate.StorageDialog) shows on the theme of its splash page
 * (AppTheme.Splash, derived from a platform theme): before docs/inrt-slim/ROADMAP.md D32 the AppCompat dialog found no
 * alertDialogTheme there and crashed with Resources$NotFoundException: Resource ID #0x0 (Q64).
 * zh-CN: 打包应用的共享存储申请 (InrtLaunchGate.StorageDialog) 在启动页的主题 (AppTheme.Splash, 继承平台主题) 上显示:
 * zh-CN: docs/inrt-slim/ROADMAP.md D32 之前, AppCompat 对话框在该主题上找不到 alertDialogTheme, 以 Resources$NotFoundException:
 * zh-CN: Resource ID #0x0 崩溃 (Q64).
 *
 * Its buttons follow the theme color of the app like the other dialogs (docs/multi-column/ROADMAP.md P12, Q31, Q32).
 * zh-CN: 它的按钮与其他对话框一样跟随应用的主题色 (docs/multi-column/ROADMAP.md P12, Q31, Q32).
 */
@RunWith(AndroidJUnit4::class)
class InrtStorageDialogDeviceTest {

    @Test
    fun theStorageRequestShowsOnTheSplashTheme() = check(requestable = true)

    @Test
    fun theUnavailableNoticeShowsOnTheSplashTheme() = check(requestable = false)

    private fun check(requestable: Boolean) {
        ActivityScenario.launch(InrtSplashThemeProbeActivity::class.java).use { scenario ->
            var message = ""
            scenario.onActivity { activity ->
                // The condition of the packaged splash page: the activity theme has no AppCompat dialog theme.
                // zh-CN: 与打包应用启动页相同的条件: Activity 主题里没有 AppCompat 的对话框主题.
                assertFalse(activity.theme.resolveAttribute(androidx.appcompat.R.attr.alertDialogTheme, TypedValue(), true))
                message = InrtStorageAccess.explanation(activity)
                InrtLaunchGate.StorageDialog().apply {
                    arguments = bundleOf("message" to message, "requestable" to requestable)
                }.show(activity.supportFragmentManager, TAG)
                activity.supportFragmentManager.executePendingTransactions()
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                val fragment = activity.supportFragmentManager.findFragmentByTag(TAG) as DialogFragment
                val dialog = fragment.requireDialog() as AlertDialog
                assertTrue(dialog.isShowing)
                assertEquals(
                    activity.getString(R.string.text_launch_requires_shared_storage),
                    dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.text?.toString(),
                )
                assertEquals(message, dialog.findViewById<TextView>(android.R.id.message)?.text?.toString())
                assertEquals(activity.getString(R.string.text_cancel), dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())
                val positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                // Cancel keeps the blue accent color next to another button, the other buttons follow the theme color
                // (docs/multi-column/ROADMAP.md P12, Q31, Q32).
                // zh-CN: 与其他按钮并存的 "取消" 保持蓝色强调色, 其他按钮跟随主题色 (docs/multi-column/ROADMAP.md P12, Q31, Q32).
                val background = DialogUtils.resolveColor(dialog.context, android.R.attr.colorBackgroundFloating)
                val theme = ActionColorContrast.readable(ThemeColorManager.colorPrimary, background)
                val cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE).currentTextColor
                if (requestable) {
                    assertEquals(View.VISIBLE, positive.visibility)
                    assertEquals(activity.getString(R.string.text_settings), positive.text.toString())
                    assertEquals(theme, positive.currentTextColor)
                    assertEquals(DialogUtils.resolveColor(dialog.context, android.R.attr.colorAccent), cancel)
                } else {
                    assertNotEquals(View.VISIBLE, positive.visibility)
                    assertEquals(theme, cancel)
                }
                fragment.dismissNow()
            }
        }
    }

    private companion object {
        const val TAG = "inrt.launch.storage.test"
    }
}
