package org.autojs.autojs.core.debug.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.core.debug.DebugCore
import org.autojs.autojs.core.debug.DebugError
import org.autojs.autojs.core.debug.DebugException
import org.autojs.autojs.core.debug.DebugProgram
import org.autojs.autojs.core.debug.DebugWaitHandle
import org.autojs.autojs.core.debug.DebugWaitListener
import org.autojs.autojs.core.debug.DebugWaitState
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.util.Locale

/**
 * The in-app "debug run" of the file list and the editor (3-Probe Debugger ROADMAP P1.7): the script waits for a debugger
 * ([DebugCore.runWaitingForDebugger]) behind a dialog with the time left, "Cancel" and "Run directly".
 * zh-CN: 文件列表与编辑器的应用内 "调试运行" (3-Probe Debugger ROADMAP P1.7): 脚本等待调试器 ([DebugCore.runWaitingForDebugger]), 对话框显示剩余时间, "取消" 与 "直接运行".
 */
object DebugRun {

    private const val TICK_MS = 1000L

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /**
     * Whether a file of [name] may be debug run: `.js` (not `.node.js`), `.ts` and `.tsx` (not declarations). The engine is
     * checked when it starts (a file marked for another engine gets a toast).
     * zh-CN: 名为 [name] 的文件能否调试运行: `.js` (不含 `.node.js`), `.ts` 与 `.tsx` (不含声明文件). 引擎在启动时检查 (标记为其他引擎的文件弹出提示).
     */
    @JvmStatic
    fun isCandidateName(name: String?): Boolean {
        val lower = name?.lowercase(Locale.ROOT) ?: return false
        return when {
            lower.endsWith(".node.js") || lower.endsWith(".d.ts") -> false
            else -> lower.endsWith(".js") || lower.endsWith(".ts") || lower.endsWith(".tsx")
        }
    }

    /** Debug runs the file at [path] (UI thread). zh-CN: 调试运行 [path] 处的文件 (界面线程). */
    @JvmStatic
    fun start(context: Context, path: String) = start(context, DebugProgram.File(path))

    /** Debug runs [program] (UI thread). zh-CN: 调试运行 [program] (界面线程). */
    @JvmStatic
    fun start(context: Context, program: DebugProgram) {
        val handle = try {
            DebugCore.instance.runWaitingForDebugger(program)
        } catch (e: DebugException) {
            val text = when (e.error) {
                DebugError.ENGINE_UNAVAILABLE -> context.getString(R.string.text_debug_run_engine_unavailable)
                else -> context.getString(R.string.text_debug_run_failed, e.message ?: e.error.code)
            }
            ViewUtils.showToast(context, text, true)
            return
        }
        WaitDialog(context, handle).show()
    }

    private class WaitDialog(private val context: Context, private val handle: DebugWaitHandle) : DebugWaitListener {

        private val appContext = context.applicationContext
        private var dialog: MaterialDialog? = null

        private val tick = object : Runnable {
            override fun run() {
                val dialog = dialog ?: return
                if (handle.state != DebugWaitState.WAITING) return
                runCatching { dialog.setContent(content()) }
                mainHandler.postDelayed(this, TICK_MS)
            }
        }

        fun show() {
            dialog = MaterialDialog.Builder(context)
                .title(R.string.text_debug_run)
                .content(content())
                .negativeText(R.string.dialog_button_cancel)
                .onNegative { _, _ -> handle.cancel() }
                .positiveText(R.string.text_run_directly)
                .onPositive { _, _ -> handle.runNow() }
                .cancelable(false)
                .widgetThemeColor()
                .show()
            handle.addListener(this)
            // The state may have changed before the listener was added. zh-CN: 添加监听器之前状态可能已经变化.
            mainHandler.post { onState(handle.state) }
            mainHandler.postDelayed(tick, TICK_MS)
        }

        override fun onStateChanged(handle: DebugWaitHandle, state: DebugWaitState) {
            mainHandler.post { onState(state) }
        }

        private fun onState(state: DebugWaitState) {
            val dialog = dialog ?: return
            when (state) {
                DebugWaitState.WAITING -> runCatching { dialog.setContent(content()) }
                DebugWaitState.ATTACHED -> runCatching { dialog.setContent(appContext.getString(R.string.text_debug_run_attached)) }
                DebugWaitState.RELEASED, DebugWaitState.CANCELLED, DebugWaitState.TIMED_OUT -> {
                    close()
                    if (state == DebugWaitState.TIMED_OUT) {
                        ViewUtils.showToast(appContext, R.string.text_debug_run_timed_out, true)
                    }
                }
            }
        }

        private fun close() {
            handle.removeListener(this)
            mainHandler.removeCallbacks(tick)
            dialog?.let { runCatching { if (it.isShowing) it.dismiss() } }
            dialog = null
        }

        private fun content(): String {
            val left = handle.remainingMs()
            val waiting = when {
                left < 0 -> appContext.getString(R.string.text_debug_run_waiting_no_limit)
                else -> appContext.getString(R.string.text_debug_run_waiting, (left + 999) / 1000)
            }
            return when {
                handle.isServerRunning -> waiting
                else -> waiting + "\n\n" + appContext.getString(R.string.text_debug_run_server_not_running)
            }
        }
    }
}
