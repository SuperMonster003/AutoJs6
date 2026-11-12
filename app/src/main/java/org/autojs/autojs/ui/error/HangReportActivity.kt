package org.autojs.autojs.ui.error

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.tool.hang.HangReportStore
import org.autojs.autojs.tool.hang.MainThreadWatchdog
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityHangReportBinding

/**
 * Developer options > Hang reports (feedback-680 P14.4): shows one report (newest first) or the freeze records, and
 * copies or sends what is shown.
 *
 * zh-CN: 开发者选项 > 无响应报告 (feedback-680 P14.4): 显示一份报告 (默认最新) 或冻结记录, 可复制或发送当前内容.
 */
class HangReportActivity : BaseActivity() {

    private sealed interface Entry {
        data class Report(val report: HangReportStore.Report) : Entry
        data class Freezes(val freezes: List<HangReportStore.Freeze>) : Entry
    }

    private lateinit var binding: ActivityHangReportBinding
    private var mEntries: List<Entry> = emptyList()
    private var mCurrent: Entry? = null
    private var mText: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHangReportBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setToolbarAsBack(R.string.text_hang_reports)
        binding.select.setOnClickListener { showEntries() }
        binding.copy.setOnClickListener {
            ClipboardUtils.setClip(this, mText)
            ViewUtils.showToast(this, R.string.text_already_copied_to_clip)
        }
        binding.send.setOnClickListener { send() }
        load(intent.getStringExtra(EXTRA_REPORT), intent.getBooleanExtra(EXTRA_FREEZES, false))
    }

    private fun load(preferredReport: String?, preferFreezes: Boolean) {
        setBusy(true)
        val store = MainThreadWatchdog.store(applicationContext)
        lifecycleScope.launch {
            val entries = withContext(Dispatchers.IO) {
                buildList {
                    runCatching { store.listReports() }.getOrDefault(emptyList()).forEach { add(Entry.Report(it)) }
                    runCatching { store.listFreezes() }.getOrDefault(emptyList()).takeIf { it.isNotEmpty() }?.let { add(Entry.Freezes(it)) }
                }
            }
            mEntries = entries
            val target = when {
                preferFreezes -> entries.firstOrNull { it is Entry.Freezes }
                preferredReport != null -> entries.firstOrNull { it is Entry.Report && it.report.file.name == preferredReport }
                else -> null
            } ?: entries.firstOrNull()
            show(target)
        }
    }

    private fun show(entry: Entry?) {
        setBusy(true)
        lifecycleScope.launch {
            val text = entry?.let { withContext(Dispatchers.IO) { render(it) } }
            mCurrent = entry.takeIf { text != null }
            mText = text ?: getString(R.string.text_hang_reports_empty)
            binding.current.text = mCurrent?.let { label(it) } ?: ""
            binding.current.visibility = if (mCurrent != null) View.VISIBLE else View.GONE
            binding.report.text = mText
            setBusy(false)
        }
    }

    /** Null when the report was rotated away meanwhile. zh-CN: 报告已被轮换删除时为 null. */
    private fun render(entry: Entry): String? = when (entry) {
        is Entry.Report -> runCatching { entry.report.file.readText() }.getOrNull()
        is Entry.Freezes -> buildString {
            appendLine(getString(R.string.text_hang_freeze_records_hint))
            appendLine()
            entry.freezes.forEach { appendLine(HangReportTexts.freeze(this@HangReportActivity, it)) }
        }
    }

    private fun label(entry: Entry): String = when (entry) {
        is Entry.Report -> "${HangReportTexts.kind(this, entry.report.kind)} · ${HangReportTexts.time(entry.report.wallTime)}"
        is Entry.Freezes -> getString(R.string.text_hang_freeze_records, entry.freezes.size)
    }

    private fun showEntries() {
        val entries = mEntries
        if (entries.isEmpty()) return
        MaterialDialog.Builder(this)
            .title(R.string.text_hang_reports)
            .items(entries.map { label(it) })
            .itemsCallback { dialog, _, which, _ ->
                dialog.dismiss()
                entries.getOrNull(which)?.let { show(it) }
            }
            .negativeText(R.string.dialog_button_dismiss)
            .negativeColorRes(R.color.dialog_button_default)
            .widgetThemeColor()
            .showAdaptive()
    }

    private fun send() {
        when (val entry = mCurrent) {
            is Entry.Report -> IntentUtils.sendFile(this, entry.report.file.absolutePath)
            is Entry.Freezes -> IntentUtils.shareText(this, mText)
            null -> Unit
        }
    }

    private fun setBusy(busy: Boolean) {
        binding.progress.visibility = if (busy) View.VISIBLE else View.GONE
        binding.select.isEnabled = !busy && mEntries.size > 1
        binding.copy.isEnabled = !busy && mCurrent != null
        binding.send.isEnabled = !busy && mCurrent != null
    }

    companion object {

        private const val EXTRA_REPORT = "report"
        private const val EXTRA_FREEZES = "freezes"

        @JvmStatic
        @JvmOverloads
        fun launch(context: Context, report: String? = null, freezes: Boolean = false) {
            Intent(context, HangReportActivity::class.java)
                .putExtra(EXTRA_REPORT, report)
                .putExtra(EXTRA_FREEZES, freezes)
                .startSafely(context)
        }
    }
}
