package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPackException.Reason
import org.autojs.autojs.core.pref.SettingsJson

/**
 * `pack.json` of a companion pack (docs/companion/pack-format-v1.md section 3, ROADMAP T2): the format and its version,
 * the creation time and name, the AutoJs6 that exported it (and its package when embedded), the device, the plugins
 * (each with its embedded package, or none for a manifest-only plugin, D3), the embedded settings archive, the
 * permission profile (D14) and the files (D13).
 *
 * Read and written through [SettingsJson] (duplicate keys, non-finite numbers and malformed text are refused, T2).
 * Reading is lenient where the format allows growth: unknown fields are ignored and a [formatVersion] above
 * [CompanionPack.FORMAT_VERSION] is accepted with [Warning.NEWER_FORMAT]; anything an apply relies on is checked
 * ([Reason.INVALID_MANIFEST], or [Reason.TOO_LARGE] for sizes beyond the limits). [toText] writes the text byte for
 * byte as the example of the format document.
 *
 * zh-CN: 伴生包的 `pack.json` (pack-format-v1.md 第 3 节, ROADMAP T2): 格式与版本, 创建时间与名称, 导出它的 AutoJs6 (内嵌时含其安装包),
 * 设备, 插件 (各自的内嵌安装包, 仅清单的插件没有, D3), 内嵌设置归档, 权限配置 (D14) 与文件 (D13). 经 [SettingsJson] 读写 (拒绝重复键,
 * 非有限数与语法错误, T2). 在格式允许扩展处宽松读取: 忽略未知字段, 接受高于 [CompanionPack.FORMAT_VERSION] 的 [formatVersion] 并给出
 * [Warning.NEWER_FORMAT]; 应用所依赖的内容都要校验 (`INVALID_MANIFEST`, 超过大小上限时为 `TOO_LARGE`). [toText] 写出的文本与格式文档的
 * 示例逐字节一致.
 */
data class CompanionPackManifest @JvmOverloads constructor(
    val createdAt: String,
    val name: String,
    val host: Host,
    val device: Device,
    val plugins: List<Plugin>,
    val settings: Settings? = null,
    val permissions: Permissions? = null,
    val files: Files? = null,
    val formatVersion: Int = CompanionPack.FORMAT_VERSION,
) {

    /** An entry of the zip with its SHA-256 and size. zh-CN: zip 中的一个条目及其 SHA-256 与大小. */
    data class Blob(val file: String, val sha256: String, val sizeBytes: Long)

    /**
     * The AutoJs6 that exported the pack: [abis] and [signerSha256] describe its package, [apk] is that package when
     * embedded (T18).
     * zh-CN: 导出本包的 AutoJs6: [abis] 与 [signerSha256] 描述其安装包, 内嵌时 [apk] 为该安装包 (T18).
     */
    data class Host @JvmOverloads constructor(
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val abis: List<String> = emptyList(),
        val signerSha256: List<String> = emptyList(),
        val apk: Blob? = null,
    )

    /** The device of the export; [abis] in its order of preference. zh-CN: 导出所在的设备; [abis] 按设备的优先顺序. */
    data class Device(val model: String, val sdk: Int, val abis: List<String>)

    /**
     * A plugin: an official one (D4), with its [apk] when embedded or none for a manifest-only plugin (D3). [abis] are
     * those of the package of the export device (empty: no native code), [minSdk] and [requiresHostVersion] (an
     * AutoJs6 versionCode) its requirements when known; [signerSha256] is shown and warns early, the decision is
     * taken on the package itself (T6).
     * zh-CN: 一个插件: 官方插件 (D4), 内嵌时 [apk] 为其安装包, 仅清单的插件没有 (D3). [abis] 为导出设备上该安装包的 ABI (空: 没有原生代码),
     * [minSdk] 与 [requiresHostVersion] (AutoJs6 的 versionCode) 为已知的要求; [signerSha256] 用于显示与提前提示, 判定以安装包本身为准 (T6).
     */
    data class Plugin @JvmOverloads constructor(
        val packageName: String,
        val title: String,
        val versionCode: Long,
        val versionName: String,
        val abis: List<String> = emptyList(),
        val minSdk: Int? = null,
        val requiresHostVersion: Long? = null,
        val signerSha256: List<String> = emptyList(),
        val apk: Blob? = null,
    )

    /**
     * The embedded settings archive (T4) and what an overview shows of it without opening it: the numbers of
     * categories and plugin directories, whether a file is sealed and whether there is a password slot.
     * zh-CN: 内嵌设置归档 (T4) 以及概览页无需打开它即可显示的内容: 分类数与插件目录数, 是否有加密文件, 是否有口令槽.
     */
    data class Settings(
        val archive: Blob,
        val categories: Int,
        val plugins: Int,
        val sealed: Boolean,
        val passwordSlot: Boolean,
    )

    /** The permission profile (D14): ids of the permission wizard and the accessibility service. zh-CN: 权限配置 (D14). */
    data class Permissions @JvmOverloads constructor(val entries: List<String>, val accessibilityService: Boolean = false)

    /** The files and the policy for existing ones the exporter suggests (D13). zh-CN: 文件, 以及导出方建议的同名策略 (D13). */
    data class Files @JvmOverloads constructor(val entries: List<FileEntry>, val policyHint: FilePolicy = FilePolicy.SKIP)

    /** A file relative to the working directory, held by `files/<path>`. zh-CN: 相对工作目录的文件, 位于 `files/<path>`. */
    data class FileEntry(val path: String, val sizeBytes: Long, val sha256: String) {
        val entry: String
            get() = CompanionPack.FILES_DIR + path
    }

    /** What to do with a file that already exists (D13). zh-CN: 已存在同名文件时的策略 (D13). */
    enum class FilePolicy(val id: String) {
        SKIP("skip"),
        OVERWRITE("overwrite");

        companion object {
            /** The policy of [id]; an unknown hint reads as [SKIP] (it is only a hint). */
            @JvmStatic
            fun of(id: String?): FilePolicy = entries.firstOrNull { it.id == id } ?: SKIP
        }
    }

    /** What an overview warns about (P3.1). zh-CN: 概览页提示的事项 (P3.1). */
    enum class Warning {
        /** [formatVersion] is above [CompanionPack.FORMAT_VERSION]: fields of the newer format are ignored. */
        NEWER_FORMAT,

        /** The pack was exported by another AutoJs6 package (an `inrt` build, another application id). */
        OTHER_HOST_PACKAGE,
    }

    /** An entry the manifest lists, in the order of the zip (T1). zh-CN: 清单列出的条目, 按 zip 内顺序 (T1). */
    data class Listed(val name: String, val kind: CompanionPack.EntryKind, val sizeBytes: Long, val sha256: String)

    val isNewerFormat: Boolean
        get() = formatVersion > CompanionPack.FORMAT_VERSION

    fun warnings(hostPackageName: String): Set<Warning> = linkedSetOf<Warning>().apply {
        if (isNewerFormat) add(Warning.NEWER_FORMAT)
        if (host.packageName != hostPackageName) add(Warning.OTHER_HOST_PACKAGE)
    }

    /**
     * The entries besides `pack.json` in the order of T1: the settings archive, the AutoJs6 package, the plugin
     * packages in the order of [plugins], the files in the order of [files].
     * zh-CN: `pack.json` 以外的条目, 按 T1 的顺序: 设置归档, AutoJs6 安装包, 按 [plugins] 顺序的插件安装包, 按 [files] 顺序的文件.
     */
    val listed: List<Listed>
        get() = buildList {
            settings?.archive?.let { add(Listed(it.file, CompanionPack.EntryKind.SETTINGS, it.sizeBytes, it.sha256)) }
            host.apk?.let { add(Listed(it.file, CompanionPack.EntryKind.HOST_APK, it.sizeBytes, it.sha256)) }
            plugins.forEach { p -> p.apk?.let { add(Listed(it.file, CompanionPack.EntryKind.PLUGIN_APK, it.sizeBytes, it.sha256)) } }
            files?.entries?.forEach { add(Listed(it.entry, CompanionPack.EntryKind.FILE, it.sizeBytes, it.sha256)) }
        }

    fun toJson(): Map<String, Any?> = linkedMapOf(
        "format" to CompanionPack.FORMAT,
        "formatVersion" to formatVersion,
        "createdAt" to createdAt,
        "name" to name,
        "host" to linkedMapOf(
            "packageName" to host.packageName,
            "versionCode" to host.versionCode,
            "versionName" to host.versionName,
            "abis" to host.abis,
            "signerSha256" to host.signerSha256,
            "apk" to host.apk?.let(::blobJson),
        ),
        "device" to linkedMapOf("model" to device.model, "sdk" to device.sdk, "abis" to device.abis),
        "plugins" to plugins.map {
            linkedMapOf(
                "packageName" to it.packageName,
                "title" to it.title,
                "versionCode" to it.versionCode,
                "versionName" to it.versionName,
                "abis" to it.abis,
                "minSdk" to it.minSdk,
                "requiresHostVersion" to it.requiresHostVersion,
                "signerSha256" to it.signerSha256,
                "apk" to it.apk?.let(::blobJson),
            )
        },
        "settings" to settings?.let {
            blobJson(it.archive).apply {
                put("categories", it.categories)
                put("plugins", it.plugins)
                put("sealed", it.sealed)
                put("passwordSlot", it.passwordSlot)
            }
        },
        "permissions" to permissions?.let { linkedMapOf("entries" to it.entries, "accessibilityService" to it.accessibilityService) },
        "files" to files?.let { f ->
            linkedMapOf(
                "policyHint" to f.policyHint.id,
                "entries" to f.entries.map { linkedMapOf("path" to it.path, "sizeBytes" to it.sizeBytes, "sha256" to it.sha256) },
            )
        },
    )

    /** The text of `pack.json`: indented by 2, LF, no final line break (UTF-8). zh-CN: `pack.json` 的文本: 缩进 2, LF, 末尾无换行. */
    fun toText(): String = SettingsJson.stringify(toJson(), indent = 2)

    /**
     * Checks what [fromJson] checks, for a manifest built in code (the writer, P1.3); throws [CompanionPackException].
     * zh-CN: 对代码中构造的清单 (写入器, P1.3) 做与 [fromJson] 相同的校验; 不符时抛 [CompanionPackException].
     */
    fun validate(): CompanionPackManifest = fromJson(SettingsJson.parse(toText())).let { this }

    companion object {

        /** [fromJson] of the text of `pack.json`. zh-CN: 由 `pack.json` 的文本解码. */
        @JvmStatic
        fun fromText(text: String): CompanionPackManifest {
            val json = try {
                SettingsJson.parse(text)
            } catch (e: SettingsJson.SettingsJsonException) {
                throw CompanionPackException(Reason.INVALID_MANIFEST, "pack.json: ${e.message}", CompanionPack.MANIFEST, e)
            }
            return fromJson(json)
        }

        /**
         * The manifest of the JSON value [json]; throws [CompanionPackException] ([Reason.INVALID_MANIFEST], or
         * [Reason.TOO_LARGE] when a listed size exceeds its limit), naming the field by its path.
         * zh-CN: JSON 值 [json] 对应的清单; 不符时抛 [CompanionPackException] (`INVALID_MANIFEST`, 列出的大小超过上限时为 `TOO_LARGE`),
         * 消息中以路径指明字段.
         */
        @JvmStatic
        fun fromJson(json: Any?): CompanionPackManifest {
            val root = Node(json, "").obj()
            val format = root["format"].str()
            if (format != CompanionPack.FORMAT) root["format"].invalid("is \"$format\", not \"${CompanionPack.FORMAT}\"")
            val formatVersion = root["formatVersion"].int(min = 1)
            val createdAt = root["createdAt"].str().also { if (!TIME.matches(it)) root["createdAt"].invalid("is not a time like 2026-11-14T21:00:00+08:00") }
            val name = root["name"].optStr() ?: ""
            val host = root["host"].obj().let { h ->
                val packageName = h["packageName"].packageName()
                Host(
                    packageName = packageName,
                    versionCode = h["versionCode"].long(min = 1),
                    versionName = h["versionName"].str(),
                    abis = h["abis"].optAbis(),
                    signerSha256 = h["signerSha256"].optDigests(),
                    apk = h["apk"].optBlob { file -> CompanionPack.kindOf(file) == CompanionPack.EntryKind.HOST_APK },
                )
            }
            val device = root["device"].obj().let { d -> Device(d["model"].str(), d["sdk"].int(min = 1), d["abis"].abis()) }
            val plugins = root["plugins"].array().map { node ->
                val p = node.obj()
                val packageName = p["packageName"].packageName()
                Plugin(
                    packageName = packageName,
                    title = p["title"].str(),
                    versionCode = p["versionCode"].long(min = 1),
                    versionName = p["versionName"].str(),
                    abis = p["abis"].optAbis(),
                    minSdk = p["minSdk"].optInt(min = 1),
                    requiresHostVersion = p["requiresHostVersion"].optLong(min = 0),
                    signerSha256 = p["signerSha256"].optDigests(),
                    apk = p["apk"].optBlob { file -> CompanionPack.pluginOf(file) == packageName },
                )
            }
            val settings = root["settings"].optObj()?.let { s ->
                val file = s["file"].str()
                if (file != CompanionPack.SETTINGS) s["file"].invalid("is \"$file\", not \"${CompanionPack.SETTINGS}\"")
                Settings(
                    archive = Blob(file, s["sha256"].digest(), s["sizeBytes"].size(CompanionPack.MAX_SETTINGS_BYTES)),
                    categories = s["categories"].int(min = 0),
                    plugins = s["plugins"].int(min = 0),
                    sealed = s["sealed"].bool(),
                    passwordSlot = s["passwordSlot"].bool(),
                )
            }
            val permissions = root["permissions"].optObj()?.let { p ->
                val entries = p["entries"].array().map { node -> node.str().also { if (!CompanionPack.isPermissionId(it)) node.invalid("is not a permission id") } }
                p["entries"].checkUnique(entries) { it }
                Permissions(entries, p["accessibilityService"].optBool() ?: false)
            }
            val files = root["files"].optObj()?.let { f ->
                val entries = f["entries"].array().map { node ->
                    val e = node.obj()
                    val path = e["path"].str().also { if (!CompanionPack.isFilePath(it)) e["path"].invalid("is not a relative path (section 2.3)") }
                    FileEntry(path, e["sizeBytes"].size(CompanionPack.MAX_PACK_BYTES), e["sha256"].digest())
                }
                f["entries"].checkUnique(entries.map { it.path }, CompanionPack::pathKey)
                checkNoFileIsADirectory(f["entries"], entries.map { it.path })
                Files(entries, FilePolicy.of(f["policyHint"].optStr()))
            }
            root["plugins"].checkUnique(plugins.map { it.packageName }) { it }
            val manifest = CompanionPackManifest(createdAt, name, host, device, plugins, settings, permissions, files, formatVersion)
            val total = manifest.listed.sumOf { it.sizeBytes }
            if (total > CompanionPack.MAX_PACK_BYTES) {
                throw CompanionPackException(Reason.TOO_LARGE, "pack.json: the entries add up to $total bytes, more than ${CompanionPack.MAX_PACK_BYTES}", CompanionPack.MANIFEST)
            }
            return manifest
        }

        /** `yyyy-MM-ddTHH:mm:ss` with optional fractions and an offset (`Z` or `+hh:mm`). */
        private val TIME = Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,9})?(Z|[+-]\d{2}:\d{2})""")

        private fun blobJson(blob: Blob): LinkedHashMap<String, Any?> = linkedMapOf("file" to blob.file, "sha256" to blob.sha256, "sizeBytes" to blob.sizeBytes)

        /** A file of the list that is also a directory of another one (`a` and `a/b`) cannot be written (R6). */
        private fun checkNoFileIsADirectory(node: Node, paths: List<String>) {
            val keys = paths.map(CompanionPack::pathKey).toHashSet()
            paths.forEach { path ->
                var slash = path.indexOf('/')
                while (slash > 0) {
                    val parent = path.substring(0, slash)
                    if (CompanionPack.pathKey(parent) in keys) node.invalid("lists \"$parent\" both as a file and as a directory of \"$path\"")
                    slash = path.indexOf('/', slash + 1)
                }
            }
        }
    }

    /** A JSON value and its path in `pack.json`, for the messages of [Reason.INVALID_MANIFEST]. */
    private class Node(val value: Any?, val path: String) {

        operator fun get(name: String): Node = Node((value as Map<*, *>)[name], if (path.isEmpty()) name else "$path.$name")

        fun invalid(message: String): Nothing =
            throw CompanionPackException(Reason.INVALID_MANIFEST, if (path.isEmpty()) "pack.json $message" else "pack.json: $path $message", CompanionPack.MANIFEST)

        private fun missingOr(expected: String): Nothing = if (value == null) invalid("is missing") else invalid("is ${describe(value)}, expected $expected")

        fun obj(): Node = also { if (value !is Map<*, *>) missingOr("an object") }

        fun optObj(): Node? = if (value == null) null else obj()

        fun array(): List<Node> = (value as? List<*> ?: missingOr("an array")).mapIndexed { i, v -> Node(v, "$path[$i]") }

        fun str(): String = value as? String ?: missingOr("a string")

        fun optStr(): String? = if (value == null) null else str()

        fun bool(): Boolean = value as? Boolean ?: missingOr("a boolean")

        fun optBool(): Boolean? = if (value == null) null else bool()

        /** An integer written without a fraction or an exponent (`SettingsJson` reads it as an Int or a Long). */
        fun long(min: Long): Long {
            val n = when (value) {
                is Int -> value.toLong()
                is Long -> value
                else -> missingOr("an integer")
            }
            return n.takeIf { it >= min } ?: invalid("is $n, less than $min")
        }

        fun optLong(min: Long): Long? = if (value == null) null else long(min)

        fun int(min: Int): Int {
            val n = value as? Int ?: if (value is Long) invalid("is $value, out of range") else missingOr("an integer")
            return n.takeIf { it >= min } ?: invalid("is $n, less than $min")
        }

        fun optInt(min: Int): Int? = if (value == null) null else int(min)

        fun size(limit: Long): Long = long(min = 0).also {
            if (it > limit) throw CompanionPackException(Reason.TOO_LARGE, "pack.json: $path is $it, more than $limit", CompanionPack.MANIFEST)
        }

        fun packageName(): String = str().also { if (!CompanionPack.isPackageName(it)) invalid("is not a package name") }

        fun digest(): String = str().also { if (!CompanionPack.isSha256(it)) invalid("is not a SHA-256 of 64 lower-case hex digits") }

        fun abis(): List<String> = array().map { node -> node.str().also { if (!CompanionPack.isAbi(it)) node.invalid("is not an ABI") } }

        fun optAbis(): List<String> = if (value == null) emptyList() else abis()

        fun optDigests(): List<String> = if (value == null) emptyList() else array().map { it.digest() }

        /** An optional package entry whose `file` passes [accepts] (its shape and, for a plugin, its directory). */
        fun optBlob(accepts: (String) -> Boolean): Blob? = optObj()?.let { b ->
            val file = b["file"].str()
            if (!accepts(file)) b["file"].invalid("is not a package entry of this shape (section 2.2)")
            Blob(file, b["sha256"].digest(), b["sizeBytes"].size(CompanionPack.MAX_PACK_BYTES))
        }

        fun <T> checkUnique(values: List<T>, key: (T) -> Any) {
            val seen = HashSet<Any>()
            values.forEach { if (!seen.add(key(it))) invalid("lists \"$it\" more than once") }
        }

        private fun describe(v: Any?): String = when (v) {
            is String -> "a string"
            is Boolean -> "a boolean"
            is Number -> if (v is Double) "a number with a fraction" else "a number"
            is List<*> -> "an array"
            is Map<*, *> -> "an object"
            else -> "a ${v?.javaClass?.simpleName}"
        }
    }
}
