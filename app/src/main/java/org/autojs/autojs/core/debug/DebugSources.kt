package org.autojs.autojs.core.debug

import org.mozilla.javascript.debug.DebuggableScript
import java.net.URI
import java.util.Collections
import java.util.WeakHashMap

/**
 * The kind of a source of a debugged execution (3-Probe Debugger ROADMAP P1.6, T43).
 * zh-CN: 被调试执行的源的种类 (3-Probe Debugger ROADMAP P1.6, T43).
 */
enum class DebugSourceKind(val key: String) {
    /** A file on the device, its name is the normalized device path. zh-CN: 设备上的文件, 名称为规范化后的设备路径. */
    FILE("file"),

    /** A text source sent by a client (`$remote/...`). zh-CN: 客户端发来的文本源 (`$remote/...`). */
    REMOTE("remote"),

    /** A built-in module of the host (`file:///android_asset/...`). zh-CN: 宿主内置模块 (`file:///android_asset/...`). */
    ASSET("asset"),

    /** A module given by a plugin (`file:///android_asset/plugin-modules/...`). zh-CN: 插件提供的模块 (`file:///android_asset/plugin-modules/...`). */
    PLUGIN("plugin"),

    /** A module loaded from a URL. zh-CN: 从 URL 加载的模块. */
    URL("url"),

    /** Code of `eval` or of the `Function` constructor (`<source>#<line>(eval)`). zh-CN: `eval` 或 `Function` 构造器的代码 (`<源>#<行>(eval)`). */
    EVAL("eval"),

    /** Any other name, such as `<init>` or a helper script of the host (`batch-rename-error.js`). zh-CN: 其他名称, 例如 `<init>` 或宿主的辅助脚本 (`batch-rename-error.js`). */
    OTHER("other"),
}

/**
 * A source of a target as the frontend sees it. [reference] stays the same while the target lives and is the DAP
 * `sourceReference`; [name] is the normalized source name that breakpoints use. An internal source (T43) is skipped by
 * justMyCode (D20).
 * zh-CN: 前端看到的目标的一个源. [reference] 在目标存续期间不变, 即 DAP 的 `sourceReference`; [name] 是断点使用的规范化源名. 内部源 (T43) 被 justMyCode (D20) 跳过.
 */
data class DebugSourceInfo(
    val reference: Int,
    val name: String,
    val kind: DebugSourceKind,
    val isInternal: Boolean,
)

/**
 * The normalized source names (P1.3 / P1.6). Rhino names a script by the name it was compiled with: the full path of the
 * main script, a `file:` URI for a module, a `$remote/` name for a text source. Breakpoints and sources are matched by the
 * normalized name, so `/sdcard/a.js`, `file:/storage/emulated/0/a.js` and `/storage/emulated/0/./a.js` are one source.
 * zh-CN: 规范化源名 (P1.3 / P1.6). Rhino 用编译时的名称命名脚本: 主脚本是完整路径, 模块是 `file:` URI, 文本源是 `$remote/` 名称. 断点与源按规范化源名匹配,
 * 因此 `/sdcard/a.js`, `file:/storage/emulated/0/a.js` 与 `/storage/emulated/0/./a.js` 是同一个源.
 */
object DebugSourceNames {

    const val REMOTE_PREFIX = "\$remote/"
    const val ASSET_PREFIX = "file:///android_asset/"
    const val PLUGIN_PREFIX = "file:///android_asset/plugin-modules/"

    private const val DEFAULT_PRIMARY_STORAGE = "/storage/emulated/0"
    private val STORAGE_ALIASES = listOf("/sdcard", "/mnt/sdcard", "/storage/self/primary")
    private const val USER_0_DATA = "/data/user/0"
    private const val APP_DATA = "/data/data"
    private val GENERATED_SUFFIX = Regex("#\\d+\\((?:eval|Function)\\)$")
    private val URL_SCHEME = Regex("^(?:https?|ftp)://", RegexOption.IGNORE_CASE)

    // The shared storage of the current user (`/sdcard` points there). zh-CN: 当前用户的共享存储 (`/sdcard` 指向它).
    private val primaryStorage: String by lazy {
        runCatching { android.os.Environment.getExternalStorageDirectory()?.absolutePath }.getOrNull()
            ?.takeIf { it.startsWith('/') }
            ?.let { normalizePath(it) }
            ?: DEFAULT_PRIMARY_STORAGE
    }

    /** The normalized form of [raw]. zh-CN: [raw] 的规范化形式. */
    fun normalize(raw: String): String {
        if (raw.isEmpty()) return raw
        // Generated code keeps the suffix of Rhino after the normalized name of the code that made it.
        // zh-CN: 生成的代码保留 Rhino 的后缀, 后缀之前是生成它的代码的规范化名称.
        GENERATED_SUFFIX.find(raw)?.let { suffix ->
            var base = raw.substring(0, suffix.range.first)
            var tail = suffix.value
            while (true) {
                val inner = GENERATED_SUFFIX.find(base) ?: break
                tail = inner.value + tail
                base = base.substring(0, inner.range.first)
            }
            return normalize(base) + tail
        }
        if (raw.regionMatches(0, "file:", 0, 5, ignoreCase = true)) {
            val path = runCatching { URI(raw).path }.getOrNull() ?: raw.substring(5)
            val normalized = normalizePath(path)
            return if (normalized.startsWith("/android_asset/")) "file://$normalized" else devicePath(normalized)
        }
        if (raw.startsWith('/')) return devicePath(normalizePath(raw))
        return raw
    }

    /** The kind of a normalized source name. zh-CN: 规范化源名的种类. */
    fun kindOf(name: String): DebugSourceKind = when {
        GENERATED_SUFFIX.containsMatchIn(name) -> DebugSourceKind.EVAL
        name.startsWith(PLUGIN_PREFIX) -> DebugSourceKind.PLUGIN
        name.startsWith(ASSET_PREFIX) -> DebugSourceKind.ASSET
        name.startsWith(REMOTE_PREFIX) -> DebugSourceKind.REMOTE
        name.startsWith('/') -> DebugSourceKind.FILE
        URL_SCHEME.containsMatchIn(name) -> DebugSourceKind.URL
        else -> DebugSourceKind.OTHER
    }

    /**
     * Whether a source is internal (T43): built-in and plugin modules, names that are not paths (other than [mainName], the
     * main script of the target), and code generated by them.
     * zh-CN: 源是否为内部源 (T43): 内置模块与插件模块, 不是路径的名称 ([mainName] 即目标主脚本除外), 以及由它们生成的代码.
     */
    fun isInternal(name: String, mainName: String?): Boolean {
        if (name == mainName) return false
        return when (kindOf(name)) {
            DebugSourceKind.ASSET, DebugSourceKind.PLUGIN, DebugSourceKind.OTHER -> true
            DebugSourceKind.EVAL -> isInternal(stripGenerated(name), mainName)
            else -> false
        }
    }

    private fun stripGenerated(name: String): String {
        var base = name
        while (true) {
            val match = GENERATED_SUFFIX.find(base) ?: return base
            base = base.substring(0, match.range.first)
        }
    }

    private fun devicePath(path: String): String {
        for (alias in STORAGE_ALIASES) {
            if (path == alias) return primaryStorage
            if (path.startsWith(alias) && path[alias.length] == '/') return primaryStorage + path.substring(alias.length)
        }
        // `/data/user/0` links to `/data/data`, the name that require gives to modules under the private files.
        // zh-CN: `/data/user/0` 链接到 `/data/data`, require 给私有目录下的模块的就是后者.
        if (path == USER_0_DATA) return APP_DATA
        if (path.startsWith(USER_0_DATA) && path[USER_0_DATA.length] == '/') return APP_DATA + path.substring(USER_0_DATA.length)
        return path
    }

    // Collapses repeated separators and resolves `.` and `..` without touching the file system.
    // zh-CN: 合并重复分隔符并解析 `.` 与 `..`, 不访问文件系统.
    internal fun normalizePath(path: String): String {
        if (!path.startsWith('/')) return path
        val parts = ArrayList<String>()
        for (part in path.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += part
            }
        }
        return parts.joinToString("/", prefix = "/")
    }

}

/**
 * One source of a target, by its normalized name. It holds the breakable lines of the scripts compiled from it (P1.3) and
 * the breakpoints of the controlling session ([breakpoints], read on the fast path of every line).
 * zh-CN: 目标的一个源 (按规范化源名). 保存由它编译出的脚本的可断行 (P1.3) 与控制会话的断点 ([breakpoints], 每一行的快速路径都会读取).
 */
internal class DebugSourceEntry(val reference: Int, val name: String, val kind: DebugSourceKind, val isInternal: Boolean) {

    // The top-level scripts of this source seen so far, weakly: code run by `eval` in a loop compiles a new one each time.
    // Rhino scripts keep the identity equality of Object. Guarded by the lock of the target.
    // zh-CN: 至今见过的本源顶层脚本, 弱引用: 循环中由 `eval` 运行的代码每次都编译出新脚本. Rhino 脚本沿用 Object 的同一性相等. 由目标的锁保护.
    private val roots: MutableSet<DebuggableScript> = Collections.newSetFromMap(WeakHashMap())

    @Volatile
    var lastRoot: DebuggableScript? = null
        private set

    /** Whether a script of this source was compiled or run. zh-CN: 本源是否已有脚本被编译或运行. */
    @Volatile
    var isLoaded = false
        private set

    /** The sorted lines where a script of this source can stop. zh-CN: 本源脚本可以停下的行 (已排序). */
    @Volatile
    var breakableLines: IntArray = EMPTY
        private set

    /** The breakpoints of the controlling session in this source, null when none. zh-CN: 控制会话在本源中的断点, 没有时为 null. */
    @JvmField
    @Volatile
    var breakpoints: BreakpointTable? = null

    val info = DebugSourceInfo(reference, name, kind, isInternal)

    /** Adds [root] and returns true when it is new. Call with the lock of the target. zh-CN: 加入 [root], 新加入时返回 true. 调用时持有目标的锁. */
    fun addRootLocked(root: DebuggableScript): Boolean {
        if (!roots.add(root)) {
            lastRoot = root
            return false
        }
        lastRoot = root
        val lines = HashSet<Int>()
        collectLines(root, lines)
        breakableLines.forEach { lines += it }
        breakableLines = lines.toIntArray().apply { sort() }
        isLoaded = true
        return true
    }

    /** The first breakable line at or after [line] (in the same source), or -1. zh-CN: [line] 及之后第一个可断行, 没有时为 -1. */
    fun breakableLineAtOrAfter(line: Int): Int {
        val lines = breakableLines
        val index = lines.binarySearch(line)
        val at = if (index >= 0) index else -index - 1
        return if (at < lines.size) lines[at] else -1
    }

    /** The breakable lines in [from]..[to], or null while the source is not loaded. zh-CN: [from]..[to] 内的可断行, 源尚未加载时为 null. */
    fun breakableLinesIn(from: Int, to: Int): List<Int>? {
        if (!isLoaded) return null
        return breakableLines.filter { it in from..to }
    }

    private fun collectLines(script: DebuggableScript, into: MutableSet<Int>) {
        script.lineNumbers?.forEach { if (it > 0) into += it }
        for (i in 0 until script.functionCount) collectLines(script.getFunction(i), into)
    }

    companion object {
        private val EMPTY = IntArray(0)

        /** The top-level script of [script]. zh-CN: [script] 所属的顶层脚本. */
        fun rootOf(script: DebuggableScript): DebuggableScript {
            var current = script
            while (true) current = current.parent ?: return current
        }
    }

}
