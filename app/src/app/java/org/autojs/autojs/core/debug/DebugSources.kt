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
 * Where a source comes from, the `origin` of the protocol (3-Probe Debugger P1.6).
 * zh-CN: 源的来处, 即协议的 `origin` (3-Probe Debugger P1.6).
 */
enum class DebugSourceOrigin(val key: String) {
    /** A file on the device, reachable by its path. zh-CN: 设备上的文件, 可按路径访问. */
    FILE("file"),

    /** Text sent by a client, or a main script with no path (Q59). zh-CN: 客户端发来的文本, 或没有路径的主脚本 (Q59). */
    REMOTE("remote"),

    /** A compiled or cached copy, such as JavaScript made from TypeScript, or a module from a URL (Q59). zh-CN: 编译或缓存的副本, 例如由 TypeScript 生成的 JavaScript, 或从 URL 加载的模块 (Q59). */
    CACHE("cache"),

    /** Code of `eval` or of the `Function` constructor. zh-CN: `eval` 或 `Function` 构造器的代码. */
    EVAL("eval"),

    /** A built-in module of the host or of a plugin, always internal. zh-CN: 宿主或插件的内置模块, 总是内部源. */
    BUILTIN("builtin"),
}

/** The language of a source (P1.6). zh-CN: 源的语言 (P1.6). */
enum class DebugSourceLanguage(val key: String, val mimeType: String) {
    JAVASCRIPT("javascript", "text/javascript"),
    TYPESCRIPT("typescript", "text/typescript"),
}

/**
 * A source of a target as the frontend sees it. [reference] stays the same while the target lives and is the DAP
 * `sourceReference`; [name] is the normalized source name that breakpoints use. An internal source (T43) is skipped by
 * justMyCode (D20). A TypeScript source run through its generated JavaScript names that source in [generatedName] (P1.6).
 * zh-CN: 前端看到的目标的一个源. [reference] 在目标存续期间不变, 即 DAP 的 `sourceReference`; [name] 是断点使用的规范化源名. 内部源 (T43) 被 justMyCode (D20) 跳过.
 * 经由生成的 JavaScript 运行的 TypeScript 源在 [generatedName] 中给出该生成源 (P1.6).
 */
data class DebugSourceInfo(
    val reference: Int,
    val name: String,
    val kind: DebugSourceKind,
    val isInternal: Boolean,
    val origin: DebugSourceOrigin = DebugSourceOrigin.FILE,
    val language: DebugSourceLanguage = DebugSourceLanguage.JAVASCRIPT,
    val generatedName: String? = null,
)

/**
 * The text of a source (P1.6), at most [DebugSourceEntry.MAX_CONTENT_BYTES] UTF-8 bytes; [truncated] when cut there.
 * zh-CN: 源的文本 (P1.6), 至多 [DebugSourceEntry.MAX_CONTENT_BYTES] 个 UTF-8 字节; 在此截断时 [truncated] 为 true.
 */
data class DebugSourceContent(val content: String, val mimeType: String, val truncated: Boolean = false)

/**
 * The line mapping between a generated source and its original (P1.6), such as JavaScript compiled from TypeScript.
 * zh-CN: 生成源与原始源之间的行映射 (P1.6), 例如由 TypeScript 编译出的 JavaScript.
 */
internal interface DebugSourceMap {

    /** The original line of generated [line], or -1 when it has no mapping. zh-CN: 生成行 [line] 对应的原始行, 没有映射时为 -1. */
    fun originalLineOf(line: Int): Int

    /** The generated lines that map to original [line], ascending; empty when none. zh-CN: 映射到原始行 [line] 的生成行, 升序; 没有时为空. */
    fun generatedLinesOf(line: Int): IntArray

}

/**
 * A generated source that the engine runs in place of [originalName] ([generatedName] is the name Rhino compiles it with),
 * given to [DebugTarget.useSourceMaps] before it compiles. [originalText] reads the original text when asked.
 * zh-CN: 引擎代替 [originalName] 运行的生成源 ([generatedName] 为 Rhino 编译它时的名称), 在编译之前交给 [DebugTarget.useSourceMaps]. [originalText] 在需要时读取原始文本.
 */
internal class DebugMappedSource(
    val generatedName: String,
    val originalName: String,
    val map: DebugSourceMap,
    val language: DebugSourceLanguage = DebugSourceLanguage.TYPESCRIPT,
    val originalText: () -> String? = { null },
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

    /**
     * The origin of a normalized source name (P1.6): see [DebugSourceOrigin]. A path is a cache copy when it is below the
     * cache of an app or ends with `.generated.js` (single TypeScript files compile to `<path>.generated.js`).
     * zh-CN: 规范化源名的来处 (P1.6), 见 [DebugSourceOrigin]. 路径位于应用缓存目录下, 或以 `.generated.js` 结尾 (单个 TypeScript 文件编译为
     * `<路径>.generated.js`) 时为缓存副本.
     */
    fun originOf(name: String, isInternal: Boolean): DebugSourceOrigin = when (kindOf(name)) {
        DebugSourceKind.EVAL -> DebugSourceOrigin.EVAL
        DebugSourceKind.ASSET, DebugSourceKind.PLUGIN -> DebugSourceOrigin.BUILTIN
        DebugSourceKind.REMOTE -> DebugSourceOrigin.REMOTE
        DebugSourceKind.URL -> DebugSourceOrigin.CACHE
        DebugSourceKind.FILE -> if (CACHE_PATH.containsMatchIn(name) || name.endsWith(GENERATED_JS)) DebugSourceOrigin.CACHE else DebugSourceOrigin.FILE
        DebugSourceKind.OTHER -> if (isInternal) DebugSourceOrigin.BUILTIN else DebugSourceOrigin.REMOTE
    }

    /** The language of a source name, by its extension. zh-CN: 源名的语言, 按扩展名判断. */
    fun languageOf(name: String): DebugSourceLanguage {
        val base = stripGenerated(name).substringAfterLast('/').lowercase()
        return if (TYPESCRIPT_EXTENSIONS.any { base.endsWith(it) }) DebugSourceLanguage.TYPESCRIPT else DebugSourceLanguage.JAVASCRIPT
    }

    private const val GENERATED_JS = ".generated.js"
    private val TYPESCRIPT_EXTENSIONS = listOf(".ts", ".mts", ".cts", ".tsx")
    private val CACHE_PATH = Regex("^(?:/data/data/[^/]+/(?:cache|code_cache)/|/storage/emulated/\\d+/Android/data/[^/]+/cache/)")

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
internal class DebugSourceEntry(val reference: Int, val name: String, val kind: DebugSourceKind, isInternal: Boolean) {

    /**
     * Whether the source is internal (T43), by its name ([DebugSourceNames.isInternal]); a generated source takes the value of
     * its original in [DebugTarget.useSourceMaps] (3-Probe Debugger T305): the JavaScript of a TypeScript text launched as
     * `x.ts` is named `x.ts.generated.js`, which is not a path, yet it is the user's code.
     * zh-CN: 源是否为内部源 (T43), 按名称判断 ([DebugSourceNames.isInternal]); 生成源在 [DebugTarget.useSourceMaps] 中改为与其原始源一致
     * (3-Probe Debugger T305): 以 `x.ts` 文本启动的 TypeScript 编出的 JavaScript 名为 `x.ts.generated.js`, 不是路径, 但仍是用户代码.
     */
    @Volatile
    var isInternal: Boolean = isInternal

    /** Where the source comes from (P1.6). zh-CN: 源的来处 (P1.6). */
    @Volatile
    var origin: DebugSourceOrigin = DebugSourceNames.originOf(name, isInternal)

    @Volatile
    var language: DebugSourceLanguage = DebugSourceNames.languageOf(name)

    /** The text Rhino compiled the newest top-level script of this source from (P1.6). zh-CN: Rhino 编译本源最新顶层脚本所用的文本 (P1.6). */
    @Volatile
    var text: String? = null

    // A generated source: its line map and the source the frontend sees in its place. An original source: its generated
    // source and the reader of its text. Set once by [DebugTarget.useSourceMaps], before the generated source compiles.
    // zh-CN: 生成源: 其行映射与前端在其位置上看到的源. 原始源: 其生成源与文本读取函数. 由 [DebugTarget.useSourceMaps] 在生成源编译之前设置一次.
    @Volatile
    var map: DebugSourceMap? = null

    @Volatile
    var original: DebugSourceEntry? = null

    @Volatile
    var generated: DebugSourceEntry? = null

    @Volatile
    var originalText: (() -> String?)? = null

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

    val info: DebugSourceInfo get() = DebugSourceInfo(reference, name, kind, isInternal, origin, language, generated?.name)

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

    /**
     * An original source takes the breakable lines of its generated source, mapped to its own lines (P1.6); returns true
     * when it was not loaded before. Call with the lock of the target.
     * zh-CN: 原始源取其生成源的可断行并换算为自己的行 (P1.6); 此前未加载时返回 true. 调用时持有目标的锁.
     */
    fun adoptLinesLocked(generated: DebugSourceEntry, map: DebugSourceMap): Boolean {
        val lines = HashSet<Int>()
        generated.breakableLines.forEach { line -> map.originalLineOf(line).takeIf { it > 0 }?.let { lines += it } }
        breakableLines = lines.toIntArray().apply { sort() }
        val first = !isLoaded
        isLoaded = true
        return first
    }

    /**
     * The first line among [lines] (ascending) where a script of this source can stop, or -1 (P1.6: the generated line where
     * a breakpoint on an original line stops).
     * zh-CN: [lines] (升序) 中本源脚本第一个可以停下的行, 没有时为 -1 (P1.6: 原始行上的断点在生成源中停下的行).
     */
    fun firstBreakableOf(lines: IntArray): Int {
        val breakable = breakableLines
        for (line in lines) if (breakable.binarySearch(line) >= 0) return line
        return -1
    }

    /** The source shown to the frontend for [line] of this source: the original one for a mapped line (P1.6). zh-CN: 本源第 [line] 行对前端显示的源: 有映射的行为原始源 (P1.6). */
    fun shownEntry(line: Int): DebugSourceEntry {
        val original = original ?: return this
        val map = map ?: return this
        return if (map.originalLineOf(line) > 0) original else this
    }

    /** The line shown to the frontend for [line] of this source (P1.6). zh-CN: 本源第 [line] 行对前端显示的行号 (P1.6). */
    fun shownLine(line: Int): Int {
        if (original == null) return line
        val mapped = map?.originalLineOf(line) ?: return line
        return if (mapped > 0) mapped else line
    }

    /**
     * The text of this source (P1.6): the text it compiled from, else the original text from its map, else the file. Null when
     * none can be had.
     * zh-CN: 本源的文本 (P1.6): 编译时所用的文本, 否则取映射给出的原始文本, 再否则读文件. 都取不到时为 null.
     */
    fun content(): DebugSourceContent? {
        val text = text
            ?: originalText?.let { read -> runCatching { read() }.getOrNull() }
            ?: if (kind == DebugSourceKind.FILE) readFile() else null
        text ?: return null
        val cut = DebugValueFormatter.cutText(text, MAX_CONTENT_BYTES)
        return DebugSourceContent(cut.text, language.mimeType, cut.truncated)
    }

    private fun readFile(): String? = runCatching {
        val file = java.io.File(name)
        if (!file.isFile) return null
        file.inputStream().use { input ->
            val bytes = ByteArray(MAX_CONTENT_BYTES + 4)
            var size = 0
            while (size < bytes.size) {
                val read = input.read(bytes, size, bytes.size - size)
                if (read < 0) break
                size += read
            }
            String(bytes, 0, size, Charsets.UTF_8)
        }
    }.getOrNull()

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

        /** The most UTF-8 bytes of source text given at once (P1.6). zh-CN: 一次给出的源文本至多的 UTF-8 字节数 (P1.6). */
        const val MAX_CONTENT_BYTES = 4 * 1024 * 1024

        /** The top-level script of [script]. zh-CN: [script] 所属的顶层脚本. */
        fun rootOf(script: DebuggableScript): DebuggableScript {
            var current = script
            while (true) current = current.parent ?: return current
        }
    }

}
