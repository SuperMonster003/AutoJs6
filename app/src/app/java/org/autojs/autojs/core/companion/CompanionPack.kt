package org.autojs.autojs.core.companion

import org.autojs.autojs.core.pref.archive.SettingsArchive
import java.io.IOException
import java.util.Locale

/**
 * The layout of a companion pack, format v1 (docs/companion/pack-format-v1.md, ROADMAP T1 / T3): a zip (without zip64)
 * of [MANIFEST], the embedded settings archive [SETTINGS], the AutoJs6 package `host/<file>.apk`, plugin packages
 * `plugins/<packageName>/<file>.apk` and files `files/<path>`, in this order ([EntryKind]). Entry names are accepted
 * only in these five shapes ([kindOf]); names with `..`, `.`, empty segments, a leading `/`, a backslash, characters
 * that FAT file systems refuse or a trailing `/` (directory entries) are refused. Pure JVM (ROADMAP R9).
 *
 * zh-CN: 伴生包格式 v1 的结构 (docs/companion/pack-format-v1.md, ROADMAP T1 / T3): 不用 zip64 的 zip, 依次为 [MANIFEST],
 * 内嵌设置归档 [SETTINGS], AutoJs6 安装包 `host/<文件名>.apk`, 插件安装包 `plugins/<包名>/<文件名>.apk` 与文件 `files/<路径>`
 * ([EntryKind]). 条目名只接受这五种形状 ([kindOf]); 含 `..`, `.`, 空段, 以 `/` 开头, 含反斜杠或 FAT 文件系统不接受的字符,
 * 以及以 `/` 结尾 (目录条目) 的名称一律拒绝. 纯 JVM (ROADMAP R9).
 */
object CompanionPack {

    const val FORMAT = "autojs6-companion-pack"
    const val FORMAT_VERSION = 1

    /** The file name extension (D6), without the dot. zh-CN: 文件后缀 (D6), 不含点. */
    const val EXTENSION = "aj6pack"

    const val MANIFEST = "pack.json"
    const val SETTINGS = "settings/archive.zip"
    const val HOST_DIR = "host/"
    const val PLUGINS_DIR = "plugins/"
    const val FILES_DIR = "files/"

    /** The limit of `pack.json` once inflated (T3). zh-CN: `pack.json` 解压后的大小上限 (T3). */
    const val MAX_MANIFEST_BYTES: Long = 1024L * 1024

    /** The limit of the embedded settings archive: that of the archive itself (T3, T4). zh-CN: 内嵌设置归档的上限, 即归档自身的上限. */
    const val MAX_SETTINGS_BYTES: Long = SettingsArchive.MAX_BYTES

    /**
     * The limit of a pack and of every entry in it: below 4 GiB, so that no size or offset reaches the zip64 marker
     * `0xFFFFFFFF` (T1).
     * zh-CN: 整包与其中每个条目的上限: 小于 4 GiB, 使任何大小与偏移都达不到 zip64 标记值 `0xFFFFFFFF` (T1).
     */
    const val MAX_PACK_BYTES: Long = 0xFFFFFFFEL

    /**
     * The limits a reader or writer applies; the defaults are those of the format, tests use smaller ones.
     * zh-CN: 读写时采用的上限; 默认即格式规定的上限, 测试可用更小的值.
     */
    data class Limits @JvmOverloads constructor(
        val manifestBytes: Long = MAX_MANIFEST_BYTES,
        val settingsBytes: Long = MAX_SETTINGS_BYTES,
        val packBytes: Long = MAX_PACK_BYTES,
    )

    /** The limit of a path under `files/`, and of one of its segments, in UTF-8 bytes. zh-CN: `files/` 下路径及其每一段的 UTF-8 字节数上限. */
    const val MAX_PATH_BYTES = 1024
    const val MAX_SEGMENT_BYTES = 255

    /**
     * 3-Setup Installer: the plugin that installs the others silently when a privileged authorizer is available, so an
     * apply installs it first (T7).
     * zh-CN: 3-Setup Installer: 有特权授权方式时静默安装其他插件, 因此应用时先装它 (T7).
     */
    const val INSTALLER_PACKAGE = "io.github.supermonster003.autojs6.plugin.three.setup.installer"

    /**
     * The kinds of entries in the order a pack holds them (T1); [compressed] tells whether the entry is written
     * DEFLATED (else STORED, which the reader requires for packages and the settings archive).
     * zh-CN: 条目种类, 顺序即包内顺序 (T1); [compressed] 表示写出时是否用 DEFLATED (否则为 STORED, 读取方要求安装包与设置归档为 STORED).
     */
    enum class EntryKind(val compressed: Boolean) {
        MANIFEST(true),
        SETTINGS(false),
        HOST_APK(false),
        PLUGIN_APK(false),
        FILE(true),
    }

    /** An application id: two or more dot-separated Java identifiers, as in settings archives. */
    private val PACKAGE_NAME = Regex("""[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+""")

    private val APK_FILE_NAME = Regex("""[A-Za-z0-9][A-Za-z0-9._+-]*\.apk""")

    private val SHA_256 = Regex("[0-9a-f]{64}")

    private val ABI = Regex("[A-Za-z0-9_-]+")

    private val PERMISSION_ID = Regex("[a-z][a-z0-9_]*")

    private const val MAX_PACKAGE_NAME_LENGTH = 255

    /** Characters that FAT file systems refuse in a name, besides control characters (Android `FileUtils.isValidFatFilenameChar`). */
    private const val FAT_FORBIDDEN = "\"*:<>?\\|"

    @JvmStatic
    fun isPackageName(name: String): Boolean = name.length <= MAX_PACKAGE_NAME_LENGTH && PACKAGE_NAME.matches(name)

    /** True for the file name of a package entry: `[A-Za-z0-9][A-Za-z0-9._+-]*.apk`, at most 255 bytes. */
    @JvmStatic
    fun isApkFileName(name: String): Boolean = name.length <= MAX_SEGMENT_BYTES && APK_FILE_NAME.matches(name)

    /** True for a SHA-256 digest as the manifest writes it: 64 lower-case hex digits. */
    @JvmStatic
    fun isSha256(value: String): Boolean = SHA_256.matches(value)

    @JvmStatic
    fun isAbi(value: String): Boolean = value.length <= 64 && ABI.matches(value)

    /** True for an id of the permission wizard (D14): the pattern of its entries, which also holds for newer ones. */
    @JvmStatic
    fun isPermissionId(value: String): Boolean = value.length <= 64 && PERMISSION_ID.matches(value)

    /**
     * True for a path under `files/` (R6): relative, segments separated by `/`, none empty, `.` or `..`, no control
     * character, backslash or other character FAT refuses, at most [MAX_SEGMENT_BYTES] per segment and
     * [MAX_PATH_BYTES] in all (UTF-8).
     * zh-CN: 是否为 `files/` 下的路径 (R6): 相对路径, 以 `/` 分段, 不含空段, `.` 或 `..`, 不含控制字符, 反斜杠或其他 FAT 不接受的字符,
     * 每段至多 [MAX_SEGMENT_BYTES] 字节, 全长至多 [MAX_PATH_BYTES] 字节 (UTF-8).
     */
    @JvmStatic
    fun isFilePath(path: String): Boolean {
        if (path.isEmpty() || path.toByteArray(Charsets.UTF_8).size > MAX_PATH_BYTES) return false
        return path.split('/').all { segment ->
            segment.isNotEmpty() && segment != "." && segment != ".." &&
                segment.toByteArray(Charsets.UTF_8).size <= MAX_SEGMENT_BYTES &&
                segment.none { it < ' ' || it == '\u007f' || it in FAT_FORBIDDEN }
        }
    }

    /**
     * The key under which two paths under `files/` are the same file on a case-insensitive file system (shared storage
     * on Android): the path in lower case ([Locale.ROOT]).
     * zh-CN: 在不区分大小写的文件系统 (Android 的共享存储) 上判定两个路径是否为同一文件的键: 路径的小写形式 ([Locale.ROOT]).
     */
    @JvmStatic
    fun pathKey(path: String): String = path.lowercase(Locale.ROOT)

    /**
     * The kind of the zip entry [name], or null when it is none of the five shapes of T1 (the reader refuses it with
     * [CompanionPackException.Reason.BAD_ENTRY_NAME]).
     * zh-CN: zip 条目 [name] 的种类; 不是 T1 的五种形状时为 null (读取方以 `BAD_ENTRY_NAME` 拒绝).
     */
    @JvmStatic
    fun kindOf(name: String): EntryKind? = when {
        name == MANIFEST -> EntryKind.MANIFEST
        name == SETTINGS -> EntryKind.SETTINGS
        name.startsWith(HOST_DIR) -> EntryKind.HOST_APK.takeIf { isApkFileName(name.substring(HOST_DIR.length)) }
        name.startsWith(PLUGINS_DIR) -> {
            val rest = name.substring(PLUGINS_DIR.length)
            val slash = rest.indexOf('/')
            EntryKind.PLUGIN_APK.takeIf { slash > 0 && isPackageName(rest.substring(0, slash)) && isApkFileName(rest.substring(slash + 1)) }
        }
        name.startsWith(FILES_DIR) -> EntryKind.FILE.takeIf { isFilePath(name.substring(FILES_DIR.length)) }
        else -> null
    }

    /** The entry of the AutoJs6 package [fileName]: `host/<fileName>`. */
    @JvmStatic
    fun hostApkEntry(fileName: String): String {
        require(isApkFileName(fileName)) { "Invalid package file name \"$fileName\"" }
        return HOST_DIR + fileName
    }

    /** The entry of the package [fileName] of the plugin [packageName]: `plugins/<packageName>/<fileName>`. */
    @JvmStatic
    fun pluginApkEntry(packageName: String, fileName: String): String {
        require(isPackageName(packageName)) { "Invalid plugin package name \"$packageName\"" }
        require(isApkFileName(fileName)) { "Invalid package file name \"$fileName\"" }
        return "$PLUGINS_DIR$packageName/$fileName"
    }

    /** The entry of the file [path] (relative to the working directory): `files/<path>`. */
    @JvmStatic
    fun fileEntry(path: String): String {
        require(isFilePath(path)) { "Invalid file path \"$path\"" }
        return FILES_DIR + path
    }

    /** The package name in a plugin package entry `plugins/<packageName>/<file>.apk`, or null for other entries. */
    @JvmStatic
    fun pluginOf(entry: String): String? = entry.takeIf { kindOf(it) == EntryKind.PLUGIN_APK }
        ?.substring(PLUGINS_DIR.length)?.substringBefore('/')

    /**
     * The default file name of an export (P2.4), for example `autojs6-companion-20261114-210000.aj6pack`, from the
     * time [stamp] formatted as `yyyyMMdd-HHmmss`.
     * zh-CN: 导出的默认文件名 (P2.4), 例如 `autojs6-companion-20261114-210000.aj6pack`, [stamp] 为 `yyyyMMdd-HHmmss` 格式的时间.
     */
    @JvmStatic
    fun defaultFileName(stamp: String): String = "autojs6-companion-$stamp.$EXTENSION"
}

/**
 * Why a companion pack cannot be read or written (docs/companion/pack-format-v1.md section 6); [entry] names the zip
 * entry concerned when there is one. The codes are shared with `tools/companion/pack_inspect.py`, whose `FAIL` lines
 * start with them, and with the command line tool (P7.2).
 *
 * zh-CN: 伴生包无法读取或写出的原因 (pack-format-v1.md 第 6 节); 涉及具体 zip 条目时 [entry] 为其名称. 错误码与
 * `tools/companion/pack_inspect.py` (其 `FAIL` 行以错误码开头) 及命令行工具 (P7.2) 共用.
 */
class CompanionPackException @JvmOverloads constructor(
    val reason: Reason,
    message: String,
    val entry: String? = null,
    cause: Throwable? = null,
) : IOException(message, cause) {

    enum class Reason {
        /** Not a zip, or a zip without any entry. zh-CN: 不是 zip, 或没有任何条目. */
        NOT_A_ZIP,

        /** The first entry is not `pack.json`, or there is none. zh-CN: 第一个条目不是 `pack.json` (或没有). */
        MANIFEST_NOT_FIRST,

        /** `pack.json`, the settings archive, an entry or the pack exceeds its limit. zh-CN: 超过大小上限. */
        TOO_LARGE,

        /** `pack.json` is malformed, of another format, misses a field or has a wrong value. zh-CN: 清单不合法. */
        INVALID_MANIFEST,

        /** An entry name outside the five shapes of T1 (`..`, absolute, backslash, directory entry ...). zh-CN: 条目名不合法. */
        BAD_ENTRY_NAME,

        /** The same entry name twice. zh-CN: 条目名重复. */
        DUPLICATE_ENTRY,

        /** Entries out of the order of T1. zh-CN: 条目顺序不符合 T1. */
        ENTRY_ORDER,

        /** A package or the settings archive is not STORED. zh-CN: 安装包或设置归档不是 STORED. */
        BAD_COMPRESSION,

        /** An entry that `pack.json` does not list. zh-CN: 清单未列出的条目. */
        UNLISTED_ENTRY,

        /** An entry that `pack.json` lists is missing. zh-CN: 清单列出而缺少的条目. */
        MISSING_ENTRY,

        /** An entry has another size than `pack.json` lists. zh-CN: 条目大小与清单不符. */
        SIZE_MISMATCH,

        /** An entry has another SHA-256 than `pack.json` lists. zh-CN: 条目 SHA-256 与清单不符. */
        HASH_MISMATCH,

        /** The embedded settings archive is not a readable settings archive v1. zh-CN: 内嵌设置归档不可读. */
        INVALID_SETTINGS,

        /** The data ends early, or the end of central directory record is missing. zh-CN: 数据提前结束或缺少中央目录结尾记录. */
        TRUNCATED,

        /** Damaged zip data (a CRC, a header, a compressed stream, the central directory). zh-CN: zip 数据损坏. */
        CORRUPT,

        /** The source changed between two reads, or between measuring and writing. zh-CN: 两次读取 (或测量与写出) 之间来源发生变化. */
        SOURCE_CHANGED,

        /** Cancelled by the caller. zh-CN: 调用方取消. */
        CANCELLED,

        /** Reading the source or writing the target failed. zh-CN: 读取来源或写入目标失败. */
        IO_ERROR,
    }
}

/**
 * Progress and cancellation of a read or a write; [isCancelled] is checked between buffers and stops the work with
 * [CompanionPackException.Reason.CANCELLED].
 * zh-CN: 读写的进度与取消; 每处理一个缓冲区检查一次 [isCancelled], 为 true 时以 `CANCELLED` 结束.
 */
interface CompanionPackProgress {

    fun isCancelled(): Boolean = false

    /** [done] of [total] bytes of the current operation. zh-CN: 当前操作已处理 [total] 字节中的 [done] 字节. */
    fun onProgress(done: Long, total: Long) {}

    companion object {
        @JvmField
        val NONE: CompanionPackProgress = object : CompanionPackProgress {}
    }
}
