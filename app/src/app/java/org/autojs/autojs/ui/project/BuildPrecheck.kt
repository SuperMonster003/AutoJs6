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

    /** A call of `loadJar` / `loadAar` / `loadDex` in the project sources. zh-CN: 项目源码中的一处 `loadJar` / `loadAar` / `loadDex` 调用. */
    data class RuntimeDexLoad(val relativePath: String, val call: String)

    private val RUNTIME_DEX_LOAD_CALL = Regex("""\b(loadJar|loadAar|loadDex)\s*\(""")
    private val SCRIPT_EXTENSIONS = setOf("js", "mjs", "cjs", "jsx", "ts", "mts", "cts", "tsx")
    private val SKIPPED_DIR_NAMES = setOf("node_modules", "build")
    private const val MAX_SCANNED_FILES = 4000
    private const val MAX_SCANNED_FILE_BYTES = 2L * 1024 * 1024

    /**
     * The project sources that call `loadJar(` / `loadAar(` / `loadDex(` (docs/inrt-slim/ROADMAP.md P2.6, D11), at most
     * [limit] of them: the build page then hints at "Runtime DEX compilation" without selecting it. Script files only
     * (js / ts family), skipping [excludedDirs], `node_modules`, `build` and hidden directories, files over 2 MiB and
     * everything after 4000 files.
     * zh-CN: 调用了 `loadJar(` / `loadAar(` / `loadDex(` 的项目源码 (docs/inrt-slim/ROADMAP.md P2.6, D11), 最多 [limit] 处:
     * 打包页据此提示 "运行时 DEX 编译", 但不代为勾选. 只看脚本文件 (js / ts 系列), 跳过 [excludedDirs], `node_modules`, `build` 与
     * 隐藏目录, 超过 2 MiB 的文件, 以及第 4000 个文件之后的部分.
     */
    @JvmStatic
    @JvmOverloads
    fun findRuntimeDexLoads(source: File, excludedDirs: List<File> = emptyList(), limit: Int = 3): List<RuntimeDexLoad> {
        val found = ArrayList<RuntimeDexLoad>()
        if (limit <= 0 || !source.exists()) return found
        val root = if (source.isDirectory) source else source.parentFile ?: source
        val excluded = excludedDirs.mapNotNull { runCatching { it.canonicalFile }.getOrNull() }.toSet()
        var scanned = 0
        val files = source.walkTopDown()
            .onEnter { dir ->
                dir == source || (!dir.name.startsWith(".") && dir.name !in SKIPPED_DIR_NAMES &&
                        runCatching { dir.canonicalFile }.getOrNull() !in excluded)
            }
            .filter { it.isFile && it.extension.lowercase() in SCRIPT_EXTENSIONS && it.length() <= MAX_SCANNED_FILE_BYTES }
        for (file in files) {
            if (found.size >= limit || scanned >= MAX_SCANNED_FILES) break
            scanned += 1
            val match = runCatching { RUNTIME_DEX_LOAD_CALL.find(file.readText()) }.getOrNull() ?: continue
            val relative = file.relativeToOrNull(root)?.invariantSeparatorsPath ?: file.name
            found.add(RuntimeDexLoad(relative, match.groupValues[1]))
        }
        return found
    }

    private fun isSameOrUnder(path: String, root: String): Boolean =
        root.isNotEmpty() && (path == root || path.startsWith("$root/"))

    private fun normalize(path: String): String {
        val unified = path.trim().replace('\\', '/')
        val collapsed = File(unified).normalize().path.replace('\\', '/')
        return collapsed.trimEnd('/').ifEmpty { "/" }
    }
}
