package org.autojs.autojs.ui.project

import android.content.Context
import android.os.Environment
import org.autojs.autojs.permission.AllFilesAccessPermission
import java.io.File

/**
 * What the build page checks before it starts a build (docs/feedback-680/ROADMAP.md P10.2 (b)): a project or output
 * path on shared storage needs all files access (Android 11+) or the storage permissions (Android 10 and below);
 * without it the page cannot read the project and the APK cannot be written, so the build does not start and a dialog
 * lists what to grant. Paths in the app's own directories need nothing.
 * zh-CN: 打包页开始打包前的检查 (docs/feedback-680/ROADMAP.md P10.2 (b)): 项目或输出路径位于共享存储时需要所有文件访问权限
 * (Android 11+) 或存储权限 (Android 10 及以下); 缺少时打包页读不到项目, 也写不了 APK, 因此不开始打包, 而是用对话框列出要授予的项目.
 * 位于应用自有目录的路径不需要权限.
 */
object BuildPrecheck {

    enum class Requirement {
        ALL_FILES_ACCESS,
    }

    private val SHARED_STORAGE_PREFIXES = listOf("/storage", "/sdcard", "/mnt/sdcard", "/mnt/user")

    @JvmStatic
    fun check(context: Context, paths: List<String?>): List<Requirement> {
        val appSpecificRoots = buildList {
            context.getExternalFilesDir(null)?.parentFile?.let { add(it.path) }
            context.obbDir?.let { add(it.path) }
            @Suppress("DEPRECATION")
            context.externalMediaDirs.filterNotNull().forEach { add(it.path) }
        }
        @Suppress("DEPRECATION")
        val sharedRoots = SHARED_STORAGE_PREFIXES + Environment.getExternalStorageDirectory().path
        return missingRequirements(
            paths = paths,
            sharedStorageRoots = sharedRoots,
            appSpecificRoots = appSpecificRoots,
            hasAllFilesAccess = AllFilesAccessPermission(context).has(),
        )
    }

    /** Pure for the JVM tests. zh-CN: 纯函数, 供 JVM 测试. */
    @JvmStatic
    fun missingRequirements(
        paths: List<String?>,
        sharedStorageRoots: List<String>,
        appSpecificRoots: List<String>,
        hasAllFilesAccess: Boolean,
    ): List<Requirement> {
        if (hasAllFilesAccess) {
            return emptyList()
        }
        val needsSharedStorage = paths.any { path ->
            !path.isNullOrBlank() && isOnSharedStorage(path, sharedStorageRoots, appSpecificRoots)
        }
        return if (needsSharedStorage) listOf(Requirement.ALL_FILES_ACCESS) else emptyList()
    }

    @JvmStatic
    fun isOnSharedStorage(path: String, sharedStorageRoots: List<String>, appSpecificRoots: List<String>): Boolean {
        val normalized = normalize(path)
        if (appSpecificRoots.any { isSameOrUnder(normalized, normalize(it)) }) {
            return false
        }
        return sharedStorageRoots.any { isSameOrUnder(normalized, normalize(it)) }
    }

    private fun isSameOrUnder(path: String, root: String): Boolean =
        root.isNotEmpty() && (path == root || path.startsWith("$root/"))

    private fun normalize(path: String): String {
        val unified = path.trim().replace('\\', '/')
        val collapsed = File(unified).normalize().path.replace('\\', '/')
        return collapsed.trimEnd('/').ifEmpty { "/" }
    }
}
