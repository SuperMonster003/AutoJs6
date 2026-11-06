package org.autojs.autojs.util

import android.content.Context
import android.util.Log
import androidx.annotation.WorkerThread
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import io.reactivex.schedulers.Schedulers
import org.autojs.autojs.annotation.MinSize
import org.autojs.autojs.core.pref.Language
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.permission.AllFilesAccessPermission
import org.autojs.autojs.util.EnvironmentUtils.externalStorageDirectory
import org.autojs.autojs.util.EnvironmentUtils.externalStoragePath
import org.autojs.autojs.util.WorkingDirectoryAutoCreatePolicy.Outcome
import org.autojs.autojs6.R
import java.io.File

object WorkingDirectoryUtils {

    private const val LOG_TAG = "WorkingDirectoryUtils"

    var history: LinkedHashSet<String>
        get() = MiscStateKeys.linkedSet(MiscStateKeys.WORKING_DIRECTORY_HISTORY)
        private set(value) = MiscStateKeys.setLinkedSet(MiscStateKeys.WORKING_DIRECTORY_HISTORY, value)

    @JvmStatic
    var path: String
        get() = ExplorerKeys.WORKING_DIRECTORY.get().let {
            WorkingDirectoryPathPolicy.resolveStored(it, externalStoragePath)
        }
        set(path) {
            val scriptDirPath = WorkingDirectoryPathPolicy.decodeAbsolute(path)?.let {
                WorkingDirectoryPathPolicy.encodeAbsolute(it, externalStoragePath)
            } ?: toRelativePath(path)
            ExplorerKeys.WORKING_DIRECTORY.set(scriptDirPath)
        }

    /** File-picker and Explorer results are already absolute, unlike legacy preference input. */
    @JvmStatic
    fun setAbsolutePath(path: String) {
        ExplorerKeys.WORKING_DIRECTORY.set(WorkingDirectoryPathPolicy.encodeAbsolute(path, externalStoragePath))
    }

    @JvmStatic
    val relativePath
        get() = toRelativePath(path)

    @MinSize(1)
    fun getRecommendedDefaultPaths() = getDefaultPathCandidates().map { getDir(it) }.toSet()

    @MinSize(1)
    private fun getDefaultPathCandidates() = mutableSetOf(
        Language.getPrefLanguage(),
        Language.AUTO,
    ).plus(Language.values().filter { File(externalStorageDirectory, getDir(it)).exists() })

    private fun getDir(language: Language) = LocaleUtils.getResources(language.locale).getString(R.string.default_value_working_directory)

    @JvmStatic
    fun determineIfNeeded() {
        if (MiscStateKeys.WORKING_DIRECTORY_INITIALIZED.isStored()) {
            return
        }
        MiscStateKeys.WORKING_DIRECTORY_INITIALIZED.set(true)
        if (ExplorerKeys.WORKING_DIRECTORY.isStored()) {
            return
        }
        // @Hint by SuperMonster003 on Oct 14, 2022.
        //  ! Get the newest last modified and non-empty directory from default paths.
        //  ! If null, the first path of default paths will be used.
        //  ! zh-CN:
        //  ! 从默认路径中获取一个最新修改过的非空目录.
        //  ! 如果为空, 则使用默认路径的第一个.
        val newestNonEmptyDir = getRecommendedDefaultPaths()
            .map { File(externalStorageDirectory, it) }
            .filter { it.listFiles()?.isNotEmpty() ?: false }
            .maxByOrNull { it.lastModified() }
        val selectedDir = newestNonEmptyDir?.let {
            toRelativePath(it.path)
        } ?: getRecommendedDefaultPaths().firstOrNull()
        selectedDir?.let { ExplorerKeys.WORKING_DIRECTORY.set(it) }
    }

    /**
     * Creates the stored working directory on an IO thread when it lies in shared storage, is missing and storage
     * access was granted (docs/explorer/ROADMAP.md D1 / T1). Called after `determineIfNeeded` on launch, after all
     * files access was granted, and by the Explorer when the working directory turns out to be missing. A failure is
     * only logged; the Explorer panel tells the user. [onResult] runs on the main thread.
     *
     * zh-CN: 在 IO 线程创建存储的工作目录, 前提是它位于共享存储内, 目录缺失且已授予存储权限 (docs/explorer/ROADMAP.md D1 / T1).
     * 调用时机: 启动时 `determineIfNeeded` 之后, 授予全部文件访问之后, 文件管理器发现工作目录缺失时. 失败只记日志,
     * 由文件管理器的面板提示用户. [onResult] 在主线程执行.
     */
    @JvmStatic
    @JvmOverloads
    fun ensureExists(context: Context, onResult: ((Outcome) -> Unit)? = null): Disposable {
        val appContext = context.applicationContext
        return Single.fromCallable { ensureExistsBlocking(appContext) }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ outcome -> onResult?.invoke(outcome) }, { e -> Log.w(LOG_TAG, "ensureExists() failed", e) })
    }

    /** The blocking form of [ensureExists] for callers already off the main thread. zh-CN: [ensureExists] 的阻塞形式, 供已在后台线程的调用方使用. */
    @JvmStatic
    @WorkerThread
    fun ensureExistsBlocking(context: Context): Outcome {
        val target = path
        val outcome = WorkingDirectoryAutoCreatePolicy.apply(
            path = target,
            storageRoot = externalStoragePath,
            hasPermission = AllFilesAccessPermission(context).has(),
            isDirectory = { File(it).isDirectory },
            mkdirs = { File(it).mkdirs() },
        )
        when (outcome) {
            Outcome.CREATED -> Log.i(LOG_TAG, "Created the working directory $target")
            Outcome.FAILED -> Log.w(LOG_TAG, "Failed to create the working directory $target")
            else -> Log.d(LOG_TAG, "Working directory $target: $outcome")
        }
        return outcome
    }

    @JvmStatic
    fun toRelativePath(scriptDirPath: String) = WorkingDirectoryPathPolicy.toRelativePath(scriptDirPath, externalStoragePath)

    internal fun resolveInputPath(input: String, selectedAbsolutePath: String? = null): String =
        WorkingDirectoryPathPolicy.resolveInput(input, externalStoragePath, selectedAbsolutePath)

    internal fun displayStoredPath(value: String): String = WorkingDirectoryPathPolicy.displayStored(value)

    internal fun decodeStoredAbsolutePath(value: String): String? = WorkingDirectoryPathPolicy.decodeAbsolute(value)

    internal fun isInternalStoragePath(value: String): Boolean = WorkingDirectoryPathPolicy.isWithinStorage(value, externalStoragePath)

    @JvmStatic
    fun addIntoHistory(item: CharSequence) {
        history = linkedSetOf(toRelativePath(item.toString())).apply { addAll(history) }
    }

    @JvmStatic
    fun addAbsoluteIntoHistory(path: String) {
        history = linkedSetOf(WorkingDirectoryPathPolicy.encodeAbsolute(path, externalStoragePath)).apply { addAll(history) }
    }

    fun removeFromHistory(item: CharSequence) {
        history = history.apply { remove(toRelativePath(item.toString())) }
    }

}
