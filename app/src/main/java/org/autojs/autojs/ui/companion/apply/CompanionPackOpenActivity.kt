package org.autojs.autojs.ui.companion.apply

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.companion.CompanionPackException
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R

/**
 * "Open with AutoJs6" for companion packs (docs/companion/ROADMAP.md P4.1, T11): the exported entry of the `VIEW`
 * filters on `application/octet-stream`, `application/zip` and the suffix `.aj6pack`, transparent and without a
 * task of its own in the recent apps. It reads only `pack.json` (the first entry, T3) to tell a pack from any other
 * file: a pack (also one that fails later checks, which the failure page explains) goes on to
 * [CompanionPackApplyActivity] with the read access passed along; any other file (`NOT_A_ZIP`, `MANIFEST_NOT_FIRST`,
 * such as a plain zip or a settings archive) gets a note and the entry ends, removing the task it started (R1: the
 * entry never applies anything by itself).
 *
 * zh-CN: 伴生包的 "用 AutoJs6 打开" (ROADMAP P4.1, T11): 导出的入口, 接 `application/octet-stream`, `application/zip` 与后缀 `.aj6pack`
 * 的 `VIEW`, 透明且不在最近任务中留下自己的任务. 只读 `pack.json` (第一个条目, T3) 来区分伴生包与其他文件: 伴生包 (包括之后的校验会失败的,
 * 由失败页说明) 连同读取权限交给 [CompanionPackApplyActivity]; 其他文件 (`NOT_A_ZIP`, `MANIFEST_NOT_FIRST`, 例如普通 zip 或设置归档) 给出
 * 提示后结束, 并移除它启动的任务 (R1: 入口从不自行应用任何内容).
 */
class CompanionPackOpenActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated entry (rotation while the note shows) reads the file again and shows the note again.
        val uri = intent?.data
        if (uri == null || intent?.action != Intent.ACTION_VIEW) {
            end()
            return
        }
        val source = CompanionPackSource.of(uri)
        lifecycleScope.launch {
            val failure = try {
                withContext(Dispatchers.IO) { source.reader(this@CompanionPackOpenActivity).manifest() }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: CompanionPackException) {
                CompanionPackFailure.of(e)
            } catch (e: Exception) {
                CompanionPackFailure.of(e)
            }
            if (failure?.isNotAPack == true) {
                val name = withContext(Dispatchers.IO) { source.describe(this@CompanionPackOpenActivity).name }
                notAPack(name)
            } else {
                openOverview(intent)
            }
        }
    }

    private fun openOverview(received: Intent) {
        val uri = received.data ?: return end()
        try {
            startActivity(CompanionPackApplyActivity.intent(this, uri))
        } catch (e: ActivityNotFoundException) {
            ViewUtils.showToast(this, e.message ?: e.javaClass.simpleName, true)
        } catch (e: SecurityException) {
            // The read access of the sender cannot be passed on (a provider without grants): the page reads nothing.
            ViewUtils.showToast(this, e.message ?: e.javaClass.simpleName, true)
        }
        // Not end(): the page just started runs in this task, which it ends itself when it becomes its root.
        finish()
    }

    private fun notAPack(name: String) {
        if (isFinishing || isDestroyed) return
        MaterialDialog.Builder(this)
            .title(R.string.companion_pack_not_a_pack_title)
            .content(getString(R.string.companion_pack_open_not_a_pack, name))
            .widgetThemeColor()
            .positiveText(R.string.dialog_button_close)
            .positiveColorRes(R.color.dialog_button_attraction)
            .dismissListener { end() }
            .show()
    }

    /** Ends the entry, with the task it started when it is that task's root. zh-CN: 结束入口; 它是所启动任务的根时一并结束该任务. */
    private fun end() {
        if (isFinishing) return
        if (isTaskRoot) finishAndRemoveTask() else finish()
    }
}
