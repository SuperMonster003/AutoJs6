package org.autojs.autojs.ui.companion.apply

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.companion.CompanionPackProgress
import org.autojs.autojs.core.companion.CompanionPackReader
import java.io.File
import java.util.UUID

/**
 * The state of "Apply companion pack" (docs/companion/ROADMAP.md P3.1), kept across a recreation of the page: the
 * source, and the [Page] shown for it. [open] reads `pack.json` first, so the overview appears at once, then runs the
 * first pass of the reader (T3) with the package digests (as `pack_inspect.py` checks them) and the copy of the
 * embedded settings archive to the cache; the overview tells the progress, a failure of either read turns into the
 * failure page.
 *
 * The steps after the overview (P3c: choices, confirmation, apply, result) start from [Page.Overview] with
 * [Check.Passed]: [Check.Passed.verified] holds the manifest and the copy of the settings archive (deleted when the
 * model is cleared or another file is opened), and [source] reopens the pack for the second pass.
 *
 * zh-CN: "应用伴生包" 的状态 (ROADMAP P3.1), 页面重建后保留: 来源与为它显示的 [Page]. [open] 先读 `pack.json`, 概览立即出现, 随后运行
 * 读取器的第一遍 (T3): 校验安装包摘要 (与 `pack_inspect.py` 相同) 并把内嵌设置归档复制到缓存; 概览显示进度, 两次读取中任一失败都转为失败页.
 * 概览之后的步骤 (P3c: 选择, 确认, 应用, 结果) 从 [Check.Passed] 的 [Page.Overview] 开始: [Check.Passed.verified] 含清单与设置归档的
 * 副本 (模型清除或打开其他文件时删除), [source] 可重新打开伴生包进行第二遍读取.
 */
class CompanionPackApplyModel(application: Application) : AndroidViewModel(application) {

    sealed interface Page {
        /** Waiting for the system page "open document". zh-CN: 等待系统 "打开文档" 页面. */
        data object ChooseFile : Page

        data class Reading(val source: CompanionPackSource, val description: CompanionPackSource.Description?) : Page

        data class Overview(
            val source: CompanionPackSource,
            val description: CompanionPackSource.Description,
            val overview: CompanionPackOverview,
            val check: Check,
        ) : Page

        data class Failed(val source: CompanionPackSource?, val description: CompanionPackSource.Description?, val failure: CompanionPackFailure) : Page
    }

    sealed interface Check {
        /** [percent] of the first pass done. zh-CN: 第一遍已完成的百分比. */
        data class Running(val percent: Int) : Check

        data class Passed(val verified: CompanionPackReader.Verified) : Check
    }

    private val _page = MutableStateFlow<Page?>(null)

    val page: StateFlow<Page?> = _page

    var source: CompanionPackSource? = null
        private set

    private var job: Job? = null

    private var settingsCopy: File? = null

    /** Whether nothing was asked of the model yet (a new page, or one recreated after the process ended). */
    val isIdle: Boolean
        get() = _page.value == null

    fun chooseFile() {
        reset()
        source = null
        _page.value = Page.ChooseFile
    }

    fun open(source: CompanionPackSource) {
        reset()
        this.source = source
        val app = getApplication<Application>()
        job = viewModelScope.launch { load(app, source) }
    }

    private suspend fun load(app: Application, source: CompanionPackSource) {
        _page.value = Page.Reading(source, null)
        val description = withContext(Dispatchers.IO) { source.describe(app) }
        _page.value = Page.Reading(source, description)
        val reader = source.reader(app)
        val manifest = try {
            withContext(Dispatchers.IO) { reader.manifest() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _page.value = Page.Failed(source, description, CompanionPackFailure.of(e))
            return
        }
        val overview = CompanionPackOverview.of(manifest, app.packageName)
        _page.value = Page.Overview(source, description, overview, Check.Running(0))
        val target = manifest.settings?.let { File(cacheDir(app), "settings-${UUID.randomUUID()}.zip") }
        try {
            val verified = withContext(Dispatchers.IO) {
                val context = coroutineContext
                var shown = 0
                reader.verify(target, hashPackages = true, progress = object : CompanionPackProgress {
                    override fun isCancelled(): Boolean = !context.isActive

                    override fun onProgress(done: Long, total: Long) {
                        val percent = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 99) else 0
                        if (percent != shown) {
                            shown = percent
                            _page.value = Page.Overview(source, description, overview, Check.Running(percent))
                        }
                    }
                })
            }
            settingsCopy = verified.settingsArchive
            _page.value = Page.Overview(source, description, overview, Check.Passed(verified))
        } catch (e: CancellationException) {
            target?.delete()
            throw e
        } catch (e: Exception) {
            _page.value = Page.Failed(source, description, CompanionPackFailure.of(e))
        }
    }

    private fun reset() {
        job?.cancel()
        job = null
        deleteCopy()
    }

    private fun deleteCopy() {
        settingsCopy?.delete()
        settingsCopy = null
    }

    override fun onCleared() {
        reset()
    }

    companion object {

        private const val CACHE_DIR = "companion-apply"

        /** Copies older than this are left by a page that ended with its process. */
        private const val STALE_MILLIS = 24L * 60 * 60 * 1000

        fun cacheDir(app: Application): File = File(app.cacheDir, CACHE_DIR).apply { mkdirs() }

        /**
         * Deletes copies left by pages that ended with their process (older than a day, so the copy of a page that runs
         * in another task stays).
         * zh-CN: 删除随进程结束的页面遗留的副本 (超过一天的, 因此另一个任务中运行的页面的副本不受影响).
         */
        fun clearStale(app: Application) {
            val now = System.currentTimeMillis()
            File(app.cacheDir, CACHE_DIR).listFiles()?.forEach { if (now - it.lastModified() > STALE_MILLIS) it.delete() }
        }
    }
}
