package org.autojs.autojs.theme.widget

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.LayoutInflater
import androidx.core.view.TintableBackgroundView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.afollestad.materialdialogs.MaterialDialog
import com.google.android.material.textfield.TextInputLayout
import org.autojs.autojs.model.script.ScriptFile
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.common.ScriptLoopDialog
import org.autojs.autojs.ui.keystore.NewKeyStoreDialog
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.DialogNewKeyStoreBinding
import org.autojs.autojs6.databinding.DialogSettingsPasswordBinding
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import com.afollestad.materialdialogs.util.DialogUtils as MaterialDialogUtils

/**
 * Host forms with [ThemeColorTextInputLayout] fields with and without an error (3-Paper PDF Q360 (a)), in the default
 * theme color: the new key store dialog (the real dialog: "Confirm" with empty fields shows its errors, a file name then
 * clears the first one), the password of the settings export (its real layout in a dialog built as the export wizard
 * builds it, with the mismatch error the wizard sets) and the "Run repeatedly" dialog, which never shows an error (the
 * real dialog, also used by packaged apps). A field with an error has the error color in its tint list in every state,
 * a field without one the theme color when focused and the control color when not. Light or dark follows the system
 * (`cmd uimode night no|yes` before the run). With the instrumentation argument `inputError.shots=true` each state is
 * saved as `<external files>/input-error/<form>-<state>-<light|dark>.png`. All problems are collected and reported
 * together, after every picture is taken.
 *
 * zh-CN: 带有 [ThemeColorTextInputLayout] 输入框的宿主表单在有错误与没有错误时的颜色 (3-Paper PDF Q360 (a)), 使用默认主题色: 新建密钥库对话框
 * (真实对话框: 字段为空时点 "确认" 显示它自己的错误, 再填入文件名清除第一个错误), 设置导出的密码 (真实布局, 按导出向导的方式建对话框, 设置向导
 * 使用的不一致错误) 与 "重复运行" 对话框 (从不显示错误, 真实对话框, 打包应用也用它). 有错误的输入框在所有状态下着色列表都是错误色, 没有错误的
 * 输入框聚焦时为主题色, 未聚焦时为控件颜色. 明暗跟随系统 (运行前 `cmd uimode night no|yes`). 传入 instrumentation 参数
 * `inputError.shots=true` 时, 每种状态保存为 `<外部文件目录>/input-error/<表单>-<状态>-<light|dark>.png`. 所有问题收集后一并报告, 截图全部
 * 完成后才判定失败.
 */
@RunWith(AndroidJUnit4::class)
class ThemeColorTextInputLayoutFormShotsDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val shots = InstrumentationRegistry.getArguments().getString("inputError.shots") == "true"
    private val problems = mutableListOf<String>()
    private var resumedActivity: MainActivity? = null
    private val activity: MainActivity
        get() = checkNotNull(resumedActivity) { "MainActivity is not resumed" }
    private lateinit var saved: ThemeColor
    private lateinit var mode: String

    @Before
    fun setUp() {
        instrumentation.setInTouchMode(true)
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        awaitMain {
            resumedActivity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().firstOrNull()
            resumedActivity != null
        }
        instrumentation.runOnMainSync {
            val current = ThemeColorManager.currentThemeColor
            saved = ThemeColor(current.colorPrimary, current.colorPrimaryDark, current.colorAccent)
            ThemeColorManager.setThemeColor(ThemeColorManager.defaultThemeColor.colorPrimary)
            mode = if (ViewUtils.isNightModeYes(activity)) "dark" else "light"
        }
    }

    @After
    fun tearDown() {
        instrumentation.runOnMainSync {
            ThemeColorManager.setThemeColor(saved)
            resumedActivity?.finish()
        }
    }

    @Test
    fun newKeyStoreDialog() {
        val dialog = NewKeyStoreDialog(object : NewKeyStoreDialog.Callback {
            override fun onConfirmButtonClicked(configs: NewKeyStoreDialog.NewKeyStoreConfigs) = Unit
        })
        instrumentation.runOnMainSync { dialog.show(activity.supportFragmentManager, "input-error-shots") }
        lateinit var binding: DialogNewKeyStoreBinding
        awaitMain { dialog.isResumed && dialog.view != null }
        instrumentation.runOnMainSync {
            binding = NewKeyStoreDialog::class.java.getDeclaredField("binding").apply { isAccessible = true }.get(dialog) as DialogNewKeyStoreBinding
        }
        try {
            instrumentation.runOnMainSync {
                binding.confirm.performClick()
                binding.password.requestFocus()
            }
            settle()
            instrumentation.runOnMainSync {
                expectError("key store error, file name", binding.filenameTextInputLayout)
                expectError("key store error, password", binding.passwordTextInputLayout)
            }
            shoot("keystore-error")

            instrumentation.runOnMainSync {
                binding.filename.setText("input-error-shots")
                binding.confirm.performClick()
                binding.filename.requestFocus()
            }
            settle()
            instrumentation.runOnMainSync {
                expectTheme("key store cleared, file name", binding.filenameTextInputLayout)
                expectError("key store cleared, password", binding.passwordTextInputLayout)
            }
            shoot("keystore-cleared")
        } finally {
            instrumentation.runOnMainSync { dialog.dismissAllowingStateLoss() }
            settle()
        }
        report()
    }

    @Test
    fun settingsPasswordDialog() {
        lateinit var binding: DialogSettingsPasswordBinding
        lateinit var dialog: MaterialDialog
        instrumentation.runOnMainSync {
            binding = DialogSettingsPasswordBinding.inflate(LayoutInflater.from(activity))
            binding.settingsPasswordHint.setText(R.string.settings_transfer_password_export_hint)
            // As SettingsWizardStep.dialog and SettingsExportWizard.PasswordStep build it. zh-CN: 与 SettingsWizardStep.dialog 及 SettingsExportWizard.PasswordStep 的构建方式相同.
            dialog = MaterialDialog.Builder(activity)
                .title(R.string.settings_transfer_password_set_title)
                .widgetThemeColor()
                .canceledOnTouchOutside(false)
                .positiveText(R.string.dialog_button_next_step)
                .positiveColorRes(R.color.dialog_button_attraction)
                .negativeText(R.string.dialog_button_cancel)
                .negativeColorRes(R.color.dialog_button_default)
                .customView(binding.root, true)
                .show()
        }
        try {
            // PasswordStep.update: a confirmation that differs shows the mismatch error. zh-CN: PasswordStep.update: 确认口令不同时显示不一致错误.
            instrumentation.runOnMainSync {
                binding.settingsPassword.setText(SAMPLE)
                binding.settingsPasswordConfirm.setText("$SAMPLE-2")
                binding.settingsPasswordConfirmLayout.error = activity.getString(R.string.settings_transfer_password_mismatch)
                binding.settingsPasswordConfirm.requestFocus()
            }
            settle()
            instrumentation.runOnMainSync {
                expectError("settings password error", binding.settingsPasswordConfirmLayout)
                expectTheme("settings password error, first field", binding.settingsPasswordLayout)
            }
            shoot("settings-password-error")

            instrumentation.runOnMainSync {
                binding.settingsPasswordConfirm.setText(SAMPLE)
                binding.settingsPasswordConfirmLayout.error = null
            }
            settle()
            instrumentation.runOnMainSync { expectTheme("settings password cleared", binding.settingsPasswordConfirmLayout) }
            shoot("settings-password-cleared")
        } finally {
            instrumentation.runOnMainSync { dialog.dismiss() }
            settle()
        }
        report()
    }

    @Test
    fun scriptLoopDialogWithoutErrors() {
        lateinit var dialog: MaterialDialog
        instrumentation.runOnMainSync {
            val loop = ScriptLoopDialog(activity, ScriptFile(File(context.cacheDir, "input-error-shots.js")))
            loop.show()
            dialog = ScriptLoopDialog::class.java.getDeclaredField("mDialog").apply { isAccessible = true }.get(loop) as MaterialDialog
        }
        try {
            settle()
            lateinit var layouts: List<TextInputLayout>
            instrumentation.runOnMainSync {
                val root = checkNotNull(dialog.customView)
                layouts = listOf(R.id.loop_times, R.id.loop_interval, R.id.loop_delay).map { id ->
                    generateSequence(root.findViewById<android.view.View>(id).parent) { it.parent }.filterIsInstance<TextInputLayout>().first()
                }
                checkNotNull(layouts[1].editText).requestFocus()
            }
            settle()
            instrumentation.runOnMainSync { layouts.forEachIndexed { index, layout -> expectTheme("run repeatedly field $index", layout) } }
            shoot("script-loop-focused")
        } finally {
            instrumentation.runOnMainSync { dialog.dismiss() }
            settle()
        }
        report()
    }

    private fun expectError(where: String, layout: TextInputLayout) {
        if (layout !is ThemeColorTextInputLayout) problems += "$where: ${layout.javaClass.name} instead of ThemeColorTextInputLayout"
        if (layout.error.isNullOrEmpty()) problems += "$where: no error shown"
        val error = layout.errorCurrentTextColors
        val tint = (layout.editText as? TintableBackgroundView)?.supportBackgroundTintList
        STATES.forEach { (state, states) ->
            val underline = tint?.getColorForState(states, 0)
            if (underline != error) problems += "$where: $state underline ${hex(underline)} instead of the error color ${hex(error)}"
        }
    }

    private fun expectTheme(where: String, layout: TextInputLayout) {
        if (layout !is ThemeColorTextInputLayout) problems += "$where: ${layout.javaClass.name} instead of ThemeColorTextInputLayout"
        if (!layout.error.isNullOrEmpty()) problems += "$where: an error is shown"
        val tint = (layout.editText as? TintableBackgroundView)?.supportBackgroundTintList
        // These forms are dialogs, whose controls stand out from the background of the dialog (docs/multi-column/ROADMAP.md P14.2).
        // zh-CN: 这些表单都是对话框, 其控件按对话框的背景取色 (docs/multi-column/ROADMAP.md P14.2).
        val theme = ColorUtils.adjustColorForContrast(MaterialDialog.getDefaultBackgroundColor(layout.context), ThemeColorManager.colorPrimary, UNDERLINE_CONTRAST)
        val normal = MaterialDialogUtils.resolveColor(layout.context, android.R.attr.colorControlNormal)
        STATES.forEach { (state, states) ->
            val expected = if (state == "focused") theme else normal
            val underline = tint?.getColorForState(states, 0)
            if (underline != expected) problems += "$where: $state underline ${hex(underline)} instead of ${hex(expected)}"
        }
    }

    private fun shoot(name: String) {
        if (!shots) return
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return run { problems += "$name: no screenshot" }
        try {
            val output = File(context.getExternalFilesDir(null), "input-error").apply { mkdirs() }
            File(output, "$name-$mode.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun report() = assertTrue(problems.joinToString("\n"), problems.isEmpty())

    private fun settle() {
        instrumentation.waitForIdleSync()
        SystemClock.sleep(SETTLE_MS)
        instrumentation.waitForIdleSync()
    }

    private fun awaitMain(condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 30_000
        while (SystemClock.elapsedRealtime() < deadline) {
            var ready = false
            instrumentation.runOnMainSync { ready = condition() }
            if (ready) return
            SystemClock.sleep(50)
        }
        throw AssertionError("Condition was not met in time")
    }

    private fun hex(color: Int?) = color?.let { String.format("#%08X", it) } ?: "none"

    private companion object {
        const val SAMPLE = "sample-password"
        const val UNDERLINE_CONTRAST = 3.0
        const val SETTLE_MS = 700L
        val STATES = listOf(
            "focused" to intArrayOf(android.R.attr.state_enabled, android.R.attr.state_focused),
            "unfocused" to intArrayOf(android.R.attr.state_enabled),
        )
    }
}
