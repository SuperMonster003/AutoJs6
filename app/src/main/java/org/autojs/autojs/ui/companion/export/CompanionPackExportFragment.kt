package org.autojs.autojs.ui.companion.export

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import java.io.File

/**
 * The page side of the export wizard of a companion pack (ROADMAP P2.4, T21): what the wizard needs from the page that
 * runs it. zh-CN: 伴生包导出向导所需的页面能力 (ROADMAP P2.4, T21).
 */
interface CompanionPackExportHost {

    val hostActivity: FragmentActivity

    /**
     * The state of the running wizard, kept with the instance state of the page; null when none runs.
     * zh-CN: 运行中向导的状态, 随页面实例状态保存; 没有向导时为 null.
     */
    var exportState: CompanionPackExportState?

    /** The facts read for the running wizard, kept across a recreation. zh-CN: 为运行中向导读取的事实, 页面重建后保留. */
    var facts: CompanionExportFacts?

    /** The dialog shown now (device tests drive the wizard through it). zh-CN: 当前显示的对话框 (设备测试经由它驱动向导). */
    var shownDialog: MaterialDialog?

    /**
     * Opens the system page that creates a document named [fileName] (`application/octet-stream`, so that the provider
     * keeps the `.aj6pack` suffix); the result reaches [awaitDocument].
     * zh-CN: 打开系统的创建文档页面, 文件名为 [fileName] (`application/octet-stream`, 提供方因此保留 `.aj6pack` 后缀); 结果经 [awaitDocument] 取得.
     */
    fun requestDocument(fileName: String)

    /**
     * The document created after [requestDocument], also when the result reaches a recreated page; null when canceled.
     * zh-CN: [requestDocument] 之后创建的文档, 结果到达重建后的页面时同样可取得; 取消时为 null.
     */
    suspend fun awaitDocument(): Uri?
}

/**
 * Runs the export wizard of a companion pack over "Manage AutoJs6 settings" (T21): a fragment without a view, added to
 * the activity by [start], that keeps the wizard state with its instance state and resumes the wizard after the page
 * is recreated, holds the facts in a view model across a rotation, and removes itself when the wizard ends. A page
 * that finishes while the pack is written deletes the incomplete document (R5).
 *
 * zh-CN: 在 "管理 AutoJs6 设置" 页面之上运行伴生包导出向导 (T21): 由 [start] 添加到活动的无视图 fragment, 把向导状态随实例状态保存, 页面重建后恢复向导,
 * 用 view model 在旋转屏幕时保留事实, 向导结束时移除自身. 写出期间页面结束时删除不完整的文档 (R5).
 */
class CompanionPackExportFragment : Fragment(), CompanionPackExportHost {

    class FactsModel : ViewModel() {
        var facts: CompanionExportFacts? = null
    }

    override val hostActivity: FragmentActivity
        get() = requireActivity()

    override var exportState: CompanionPackExportState? = null

    override var facts: CompanionExportFacts?
        get() = model.facts
        set(value) {
            model.facts = value
        }

    override var shownDialog: MaterialDialog? = null

    private val model: FactsModel by lazy { ViewModelProvider(requireActivity())[FactsModel::class.java] }

    // A new instance gets the result of a request made by the one before it (rotation, process death).
    // zh-CN: 新的实例接收前一个实例发出的请求的结果 (旋转屏幕, 进程被回收).
    private var document = CompletableDeferred<Uri?>()

    private val createDocument = registerForActivityResult(ActivityResultContracts.CreateDocument(MIME_TYPE)) { uri ->
        document.complete(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = CompanionPackExportState.fromText(savedInstanceState?.getString(STATE))
        val initial = saved ?: run {
            // A new wizard: what an earlier one left in the cache is stale.
            clearCache(requireContext())
            facts = null
            CompanionPackExportState.fromText(arguments?.getString(STATE)) ?: CompanionPackExportWizard.initialState()
        }
        exportState = initial
        lifecycleScope.launch {
            lifecycle.withStarted { }
            CompanionPackExportWizard(this@CompanionPackExportFragment).run(initial)
            facts = null
            if (isAdded) parentFragmentManager.beginTransaction().remove(this@CompanionPackExportFragment).commitAllowingStateLoss()
        }
    }

    override fun requestDocument(fileName: String) {
        document = CompletableDeferred()
        createDocument.launch(fileName)
    }

    override suspend fun awaitDocument(): Uri? = document.await()

    override fun onSaveInstanceState(outState: Bundle) {
        exportState?.let { outState.putString(STATE, it.toText()) }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        // Leaving the page for good while the pack is written: the incomplete document is deleted (R5).
        val state = exportState
        val activity = activity
        if (activity != null && activity.isFinishing && !activity.isChangingConfigurations && state?.step == CompanionPackExportState.Step.WRITE) {
            state.document?.let { runCatching { CompanionPackExporter.delete(activity.applicationContext, Uri.parse(it)) } }
            clearCache(activity.applicationContext)
        }
        super.onDestroy()
    }

    companion object {

        const val TAG = "companion_pack_export"

        /** The type of the created document; any other type may make the provider append its own suffix. */
        const val MIME_TYPE = "application/octet-stream"

        private const val STATE = "companion_export_state"

        /**
         * Starts the wizard over the activity of [manager] unless one runs already; [initial] starts it at another step
         * (device tests of the write).
         * zh-CN: 在 [manager] 所属活动之上启动向导 (已在运行时不重复启动); [initial] 让向导从其他步骤开始 (写出的设备测试).
         */
        @JvmStatic
        @JvmOverloads
        fun start(manager: FragmentManager, initial: CompanionPackExportState? = null) {
            if (manager.findFragmentByTag(TAG) != null) return
            val fragment = CompanionPackExportFragment().apply { if (initial != null) arguments = Bundle().apply { putString(STATE, initial.toText()) } }
            manager.beginTransaction().add(fragment, TAG).commit()
        }

        /** The cache directory of the export (the settings archive). zh-CN: 导出所用的缓存目录 (设置归档). */
        @JvmStatic
        fun cacheDir(context: Context): File = File(context.cacheDir, "companion-export")

        @JvmStatic
        fun clearCache(context: Context) {
            cacheDir(context).deleteRecursively()
        }
    }
}
