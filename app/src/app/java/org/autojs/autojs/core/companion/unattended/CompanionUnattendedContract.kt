package org.autojs.autojs.core.companion.unattended

import org.autojs.autojs.core.companion.CompanionPackManifest.FilePolicy
import org.autojs.autojs.core.pref.SettingsJson

/**
 * The contract of the unattended entry of companion packs, version [VERSION] (docs/dev/companion-unattended-contract-v1.md,
 * docs/companion/ROADMAP.md P6.2, T13, T26, appendix G): the provider `<package>.companion` answers `adb shell content
 * call` with the methods [METHOD_INFO], [METHOD_APPLY], [METHOD_STATUS] and [METHOD_CANCEL], for the shell and root
 * uids only ([isAllowedCaller], R2). Every answer is one JSON object in the string [KEY_JSON] of the returned bundle,
 * ASCII only ([json]), with `contract`, `ok` and `code` ([Code]); a failure is such an answer too, never an exception
 * (an exception of the provider still gives exit code 0 to adb, T26). Arguments name files of the inbox
 * (`Android/data/<package>/files/companion/inbox/`, [isFileName]) and never hold a `:` (the content tool splits
 * `--extra key:type:value` at it). Pure JVM (R9).
 *
 * zh-CN: 伴生包无人值守入口的契约, 版本 [VERSION] (契约文档 docs/dev/companion-unattended-contract-v1.md, ROADMAP P6.2, T13, T26, 附录 G):
 * provider `<包名>.companion` 以方法 [METHOD_INFO], [METHOD_APPLY], [METHOD_STATUS], [METHOD_CANCEL] 应答 `adb shell content call`, 只接受
 * shell 与 root 的 uid ([isAllowedCaller], R2). 每个应答都是返回 Bundle 中字符串键 [KEY_JSON] 的一个 JSON 对象, 只含 ASCII ([json]),
 * 带 `contract`, `ok` 与 `code` ([Code]); 失败同样以这样的应答返回, 从不抛异常 (provider 抛异常时 adb 的退出码仍为 0, T26). 参数只是
 * inbox (`Android/data/<包名>/files/companion/inbox/`) 下的文件名 ([isFileName]), 不含 `:` (内容工具按它拆分 `--extra 键:类型:值`). 纯 JVM (R9).
 */
object CompanionUnattendedContract {

    const val VERSION = 1

    /** The authority is the package name of AutoJs6 with this suffix. zh-CN: 授权名为 AutoJs6 包名加此后缀. */
    const val AUTHORITY_SUFFIX = ".companion"

    /** The key of the answer in the returned bundle (T26). zh-CN: 返回 Bundle 中应答所在的键 (T26). */
    const val KEY_JSON = "json"

    /**
     * The inboxes, relative to `Context.getExternalFilesDir(null)` (written by `adb push`) and to
     * `Context.getNoBackupFilesDir()` (written by `adb shell content write --uri content://<authority>/inbox/<name>`,
     * for devices whose shell cannot reach `Android/data`, P6.1 / T13).
     * zh-CN: inbox 相对 `getExternalFilesDir(null)` (由 `adb push` 写入) 与 `getNoBackupFilesDir()` (由 `adb shell content write --uri
     * content://<授权名>/inbox/<名称>` 写入, 用于 shell 无法访问 `Android/data` 的设备, P6.1 / T13) 的路径.
     */
    const val INBOX = "companion/inbox"

    /** The first path segment of a file of the inbox written through the provider. zh-CN: 经 provider 写入的 inbox 文件的首个路径段. */
    const val INBOX_SEGMENT = "inbox"

    const val METHOD_INFO = "info"
    const val METHOD_APPLY = "apply"
    const val METHOD_STATUS = "status"
    const val METHOD_CANCEL = "cancel"

    const val EXTRA_SECTIONS = "sections"
    const val EXTRA_CATEGORIES = "categories"
    const val EXTRA_FILE_POLICY = "filePolicy"
    const val EXTRA_PASSWORD_FILE = "passwordFile"

    /**
     * `apply`: the plugins whose settings to import, package names separated by commas; an empty string imports none
     * (appendix C Q38 B). Added within contract 1: [FEATURE_PLUGINS] in `info` tells a client a host takes it.
     * zh-CN: `apply`: 要导入设置的插件, 以逗号分隔的包名; 空串表示不导入插件设置 (附录 C Q38 B). 契约 1 之内新增: `info` 的
     * [FEATURE_PLUGINS] 告诉客户端宿主接受它.
     */
    const val EXTRA_PLUGINS = "plugins"

    /**
     * The name of the [EXTRA_PLUGINS] extra in [FEATURES]. zh-CN: [FEATURES] 中表示接受 [EXTRA_PLUGINS] 的名称.
     */
    const val FEATURE_PLUGINS = "plugins"

    /**
     * What this host adds to contract 1, listed by `info` as `features` (T44): a client checks it before it asks for
     * one, since an older host rejects an unknown extra with `BAD_ARGUMENT` only once the device was changed.
     * zh-CN: 本宿主在契约 1 之上新增的能力, 由 `info` 的 `features` 列出 (T44): 客户端在使用前先检查, 因为旧宿主要到设备已被改动之后才以
     * `BAD_ARGUMENT` 拒绝未知的 extra.
     */
    @JvmField
    val FEATURES: List<String> = listOf(FEATURE_PLUGINS)

    /** `status`: how long to wait for the task to end, in milliseconds (long polling). zh-CN: `status` 等待任务结束的毫秒数 (长轮询). */
    const val EXTRA_WAIT = "wait"

    /** The longest [EXTRA_WAIT]. zh-CN: [EXTRA_WAIT] 的上限. */
    const val MAX_WAIT_MILLIS = 30_000L

    /** `android.os.Process.SHELL_UID` (the adb shell). zh-CN: adb shell 的 uid. */
    const val SHELL_UID = 2000

    /** `android.os.Process.ROOT_UID` (`su`). zh-CN: root (`su`) 的 uid. */
    const val ROOT_UID = 0

    const val MAX_FILE_NAME_LENGTH = 128

    private val FILE_NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]*")

    private val CATEGORY_ID = Regex("[a-z][a-z0-9_]{0,63}")

    private val TASK_ID = Regex("[a-z0-9-]{1,64}")

    private val PACKAGE_NAME = Regex("""[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+""")

    /**
     * The codes of the answers and of the tasks; new codes may come in a later version of the contract, old ones keep
     * their meaning (a client treats an unknown code as a failure).
     * zh-CN: 应答与任务的结果码; 契约的后续版本可能增加新的码, 已有的码含义不变 (客户端把未知的码当作失败).
     */
    enum class Code {
        /** The call did what it was asked. zh-CN: 调用已完成所请求的事. */
        OK,

        /** `apply`: the task started, `taskId` names it. zh-CN: `apply`: 任务已开始, `taskId` 为其 id. */
        STARTED,

        /** `apply`: another task is running (one at a time). zh-CN: `apply`: 另一个任务正在运行 (同一时间只允许一个). */
        BUSY,

        /** `apply`: the pack is not in the inbox. zh-CN: `apply`: inbox 中没有该伴生包. */
        NOT_FOUND,

        /** The pack failed a check (`detail` is the reason of pack-format-v1.md section 6). zh-CN: 伴生包未通过校验. */
        INVALID_PACK,

        /** An argument or an extra is missing, unknown or malformed (`detail` names it). zh-CN: 参数缺失, 未知或格式错误. */
        BAD_ARGUMENT,

        UNKNOWN_METHOD,

        /** `status` / `cancel`: no task of that id (or none at all). zh-CN: 没有该 id 的任务 (或没有任何任务). */
        NO_TASK,

        /** `apply`: `passwordFile` names a file that is not in the inbox. zh-CN: `passwordFile` 指定的文件不在 inbox 中. */
        PASSWORD_FILE_MISSING,

        /** The password file is empty. zh-CN: 口令文件为空. */
        PASSWORD_EMPTY,

        /** Task: the password opens none of the sealed parts; nothing was applied. zh-CN: 任务: 口令打不开任何加密部分; 未应用任何内容. */
        PASSWORD_WRONG,

        /** Task: the process ended while the task ran. zh-CN: 任务: 任务运行时进程结束. */
        INTERRUPTED,

        /** Task: stopped by `cancel` before it started to change anything. zh-CN: 任务: 在开始修改之前被 `cancel` 停止. */
        CANCELLED,

        INTERNAL_ERROR,
    }

    /** The parts of a pack an `apply` may take. zh-CN: `apply` 可以应用的部分. */
    enum class Section(val id: String) {
        SETTINGS("settings"),
        PERMISSIONS("permissions"),
        FILES("files");

        companion object {
            @JvmStatic
            fun of(id: String): Section? = entries.firstOrNull { it.id == id }
        }
    }

    /** The states of a task. zh-CN: 任务的状态. */
    enum class TaskState(val id: String, val finished: Boolean) {
        RUNNING("running", false),
        DONE("done", true),
        FAILED("failed", true),
        CANCELLED("cancelled", true);

        companion object {
            @JvmStatic
            fun of(id: String?): TaskState? = entries.firstOrNull { it.id == id }
        }
    }

    /**
     * What `apply` asks for: the [pack] and the [passwordFile] are names in the inbox; [categories] null means the
     * selection of the import (plus the sealed parts a password opens, T15), [filePolicy] null the policy the pack
     * suggests (D13), [plugins] null the plugin settings the import ticks (plus the sealed ones a password opens), an
     * empty list no plugin settings (Q38 B).
     * zh-CN: `apply` 的请求: [pack] 与 [passwordFile] 为 inbox 中的文件名; [categories] 为 null 时取导入的默认勾选 (另加口令打开的加密部分,
     * T15), [filePolicy] 为 null 时取伴生包建议的策略 (D13), [plugins] 为 null 时取导入默认勾选的插件设置 (另加口令打开的加密插件), 空列表表示
     * 不导入插件设置 (Q38 B).
     */
    data class ApplyRequest @JvmOverloads constructor(
        val pack: String,
        val sections: Set<Section>,
        val categories: List<String>?,
        val filePolicy: FilePolicy?,
        val passwordFile: String?,
        val plugins: List<String>? = null,
    ) {
        /** The request without anything secret, for the task record. zh-CN: 不含任何秘密的请求, 用于任务记录. */
        fun toJson(): Map<String, Any?> = linkedMapOf(
            "pack" to pack,
            "sections" to Section.entries.filter { it in sections }.map { it.id },
            "categories" to categories,
            "filePolicy" to filePolicy?.id,
            "passwordFile" to (passwordFile != null),
            "plugins" to plugins,
        )
    }

    /** A rejected call: its [code] and a short [detail] (an argument name, a reason). zh-CN: 被拒绝的调用: 结果码与简短说明. */
    data class Rejection(val code: Code, val detail: String)

    /** The result of [parseApply]: a request or a rejection. zh-CN: [parseApply] 的结果: 请求或拒绝. */
    sealed class Parsed {
        data class Request(val request: ApplyRequest) : Parsed()
        data class Rejected(val rejection: Rejection) : Parsed()
    }

    /** True for the shell and root uids, the only callers of the entry (R2, D17). zh-CN: shell 与 root 的 uid 为 true, 入口只接受它们 (R2, D17). */
    @JvmStatic
    fun isAllowedCaller(uid: Int): Boolean = uid == SHELL_UID || uid == ROOT_UID

    /**
     * True for a plain file name of the inbox: letters, digits, `.`, `_` and `-`, starting with a letter or a digit, at
     * most [MAX_FILE_NAME_LENGTH] characters and no `..`, so it never leaves the inbox and never holds a `:` (T26).
     * zh-CN: inbox 中的普通文件名为 true: 字母, 数字, `.`, `_` 与 `-`, 以字母或数字开头, 至多 [MAX_FILE_NAME_LENGTH] 个字符且不含 `..`,
     * 因此不会离开 inbox, 也不含 `:` (T26).
     */
    @JvmStatic
    fun isFileName(name: String?): Boolean =
        name != null && name.length <= MAX_FILE_NAME_LENGTH && FILE_NAME.matches(name) && ".." !in name

    /**
     * The file name a write through the provider addresses: `inbox/<name>` with a [isFileName] name and a mode that
     * writes without reading (`w`, `wt`), else null (the provider then refuses it).
     * zh-CN: 经 provider 写入时指向的文件名: `inbox/<名称>` (名称符合 [isFileName]) 且模式为只写 (`w`, `wt`), 否则为 null (provider 随即拒绝).
     */
    @JvmStatic
    fun inboxWriteName(segments: List<String>, mode: String): String? {
        if (mode != "w" && mode != "wt") return null
        if (segments.size != 2 || segments[0] != INBOX_SEGMENT) return null
        return segments[1].takeIf(::isFileName)
    }

    /**
     * The name the file [name] of the inbox has while a write through the provider is under way: hidden, since
     * [isFileName] refuses it, so `apply` and `info` never see a partial file (`adb exec-in` returns before the content
     * tool on the device is done, P6.5).
     * zh-CN: 经 provider 写入期间 inbox 中文件 [name] 使用的名称: [isFileName] 不接受它, 因此 `apply` 与 `info` 不会看到写了一半的文件
     * (`adb exec-in` 会在设备上的 content 工具写完之前返回, P6.5).
     */
    @JvmStatic
    fun partialName(name: String): String = ".$name.part"

    /** True for an id of a task (a UUID in lower case). zh-CN: 任务 id (小写 UUID) 为 true. */
    @JvmStatic
    fun isTaskId(id: String?): Boolean = id != null && TASK_ID.matches(id)

    /**
     * Checks the argument and the extras of `apply` ([extras] holds the raw values of the bundle); every extra is a
     * string, an unknown extra is rejected, so a typo never applies more than asked for. [EXTRA_PLUGINS] is the one
     * extra whose empty value means something (no plugin settings, Q38 B).
     * zh-CN: 检查 `apply` 的参数与 extras ([extras] 为 Bundle 中的原始值); 每个 extra 都是字符串, 未知的 extra 被拒绝, 因此拼写错误不会导致应用超出请求的内容.
     * 只有 [EXTRA_PLUGINS] 的空值有含义 (不导入插件设置, Q38 B).
     */
    @JvmStatic
    fun parseApply(arg: String?, extras: Map<String, Any?>): Parsed {
        fun bad(detail: String) = Parsed.Rejected(Rejection(Code.BAD_ARGUMENT, detail))
        if (arg.isNullOrEmpty()) return bad("arg: the file name of the pack in the inbox")
        if (!isFileName(arg)) return bad("arg: not a file name of the inbox")
        val known = setOf(EXTRA_SECTIONS, EXTRA_CATEGORIES, EXTRA_FILE_POLICY, EXTRA_PASSWORD_FILE, EXTRA_PLUGINS)
        extras.keys.firstOrNull { it !in known }?.let { return bad("$it: unknown extra") }
        extras.entries.firstOrNull { it.value !is String }?.let { return bad("${it.key}: not a string") }
        fun text(key: String): String? = extras[key] as String?

        val sections = when (val value = text(EXTRA_SECTIONS)) {
            null -> Section.entries.toSet()
            else -> {
                val ids = value.split(',').map { it.trim() }
                if (ids.any { it.isEmpty() }) return bad("$EXTRA_SECTIONS: empty item")
                ids.map { Section.of(it) ?: return bad("$EXTRA_SECTIONS: unknown section $it") }.toSet()
            }
        }
        val categories = when (val value = text(EXTRA_CATEGORIES)) {
            null -> null
            else -> {
                val ids = value.split(',').map { it.trim() }
                if (ids.any { it.isEmpty() }) return bad("$EXTRA_CATEGORIES: empty item")
                ids.firstOrNull { !CATEGORY_ID.matches(it) }?.let { return bad("$EXTRA_CATEGORIES: not a category id") }
                ids.distinct()
            }
        }
        if (categories != null && Section.SETTINGS !in sections) return bad("$EXTRA_CATEGORIES: the settings are not among the sections")
        val plugins = when (val value = text(EXTRA_PLUGINS)) {
            null -> null
            "" -> emptyList()
            else -> {
                val names = value.split(',').map { it.trim() }
                if (names.any { it.isEmpty() }) return bad("$EXTRA_PLUGINS: empty item")
                names.firstOrNull { it.length > 255 || !PACKAGE_NAME.matches(it) }?.let { return bad("$EXTRA_PLUGINS: not a package name") }
                names.distinct()
            }
        }
        if (plugins != null && Section.SETTINGS !in sections) return bad("$EXTRA_PLUGINS: the settings are not among the sections")
        val policy = when (val value = text(EXTRA_FILE_POLICY)) {
            null -> null
            else -> FilePolicy.entries.firstOrNull { it.id == value } ?: return bad("$EXTRA_FILE_POLICY: skip or overwrite")
        }
        val password = text(EXTRA_PASSWORD_FILE)
        if (password != null && (!isFileName(password) || password == arg)) return bad("$EXTRA_PASSWORD_FILE: not another file name of the inbox")
        return Parsed.Request(ApplyRequest(arg, sections, categories, policy, password, plugins))
    }

    /**
     * The milliseconds `status` waits ([EXTRA_WAIT], a number or a numeric string, at most [MAX_WAIT_MILLIS]); 0 when
     * absent, null when malformed. Other extras of `status` and `cancel` are rejected by the caller.
     * zh-CN: `status` 等待的毫秒数 ([EXTRA_WAIT], 数字或数字字符串, 至多 [MAX_WAIT_MILLIS]); 缺省为 0, 格式错误为 null.
     */
    @JvmStatic
    fun parseWait(value: Any?): Long? {
        val millis = when (value) {
            null -> return 0L
            is Int -> value.toLong()
            is Long -> value
            is String -> value.toLongOrNull() ?: return null
            else -> return null
        }
        return if (millis < 0) null else millis.coerceAtMost(MAX_WAIT_MILLIS)
    }

    /** The first fields of every answer. zh-CN: 每个应答的开头字段. */
    @JvmStatic
    fun answer(code: Code, vararg fields: Pair<String, Any?>): Map<String, Any?> = linkedMapOf<String, Any?>(
        "contract" to VERSION,
        "ok" to (code == Code.OK || code == Code.STARTED),
        "code" to code.name,
    ).apply { fields.forEach { (key, value) -> put(key, value) } }

    @JvmStatic
    fun rejected(rejection: Rejection, vararg fields: Pair<String, Any?>): Map<String, Any?> = answer(rejection.code, "detail" to rejection.detail, *fields)

    /**
     * The JSON text of an answer: one line, every character outside printable ASCII escaped as `\uXXXX`, so the text
     * the content tool prints is the same on every device and shell (T26).
     * zh-CN: 应答的 JSON 文本: 单行, 可打印 ASCII 以外的字符一律转义为 `\uXXXX`, 因此内容工具打印的文本在任何设备与 shell 上都相同 (T26).
     */
    @JvmStatic
    fun json(value: Map<String, Any?>): String {
        val text = SettingsJson.stringify(value)
        val out = StringBuilder(text.length + 16)
        text.forEach { c -> if (c.code in 0x20..0x7E) out.append(c) else out.append("\\u%04x".format(c.code)) }
        return out.toString()
    }
}
