package org.autojs.plugin.common.api

/**
 * "New script" entry of AutoJs6 (3-Slate Studio roadmap D19): an official plugin hands generated code to the host, which
 * opens it in the editor as a new, unsaved file. The literals are frozen.
 *
 * Start an Activity with [ACTION_CREATE_SCRIPT] in package [HOST_PACKAGE_NAME]. The entry is protected by
 * [PLUGIN_PERMISSION], so only packages signed like the host can start it. [EXTRA_CODE] over [MAX_CODE_BYTES] UTF-8 bytes
 * or over [MAX_CODE_CHARS] chars is refused with a message. Check [MAX_CODE_CHARS] before sending: the Intent travels as
 * UTF-16, and when the launch transaction does not fit the Binder buffer the system kills the host process before the
 * host can refuse (measured on Android 15: a 503988 B launch parcel arrived, 523988 B failed). A caller using
 * `startActivityForResult` gets `RESULT_OK`, or `RESULT_CANCELED` with [EXTRA_ERROR].
 *
 * zh-CN: AutoJs6 的 "新建脚本" 入口 (3-Slate Studio 路线图 D19): 官方插件把生成的代码交给宿主, 宿主在编辑器中以未保存的新文件打开.
 * 这些字面值已冻结. 以 [ACTION_CREATE_SCRIPT] 启动 [HOST_PACKAGE_NAME] 包内的 Activity. 入口受 [PLUGIN_PERMISSION] 保护, 只有与宿主同签名的包能启动.
 * [EXTRA_CODE] 超过 [MAX_CODE_BYTES] 个 UTF-8 字节或超过 [MAX_CODE_CHARS] 个字符时拒绝并提示. 发送前先检查 [MAX_CODE_CHARS]: Intent 按 UTF-16 传输,
 * 启动事务超出 Binder 缓冲区时, 系统会在宿主拒绝之前杀掉宿主进程 (Android 15 实测: 503988 B 的启动 parcel 送达, 523988 B 失败).
 * 更大的代码经 [EXTRA_CODE_URI] 传递 (不超过 [MAX_CODE_URI_BYTES]). 用 `startActivityForResult` 调用时得到 `RESULT_OK`, 或带 [EXTRA_ERROR] 的 `RESULT_CANCELED`.
 */
object AutoJs6CreateScriptContract {

    const val HOST_PACKAGE_NAME = "org.autojs.autojs6"

    const val ACTION_CREATE_SCRIPT = "org.autojs.autojs.action.CREATE_SCRIPT"

    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"

    /** The script source (String). Missing means an empty script. zh-CN: 脚本源码 (String), 缺省时为空脚本. */
    const val EXTRA_CODE = "code"

    /**
     * Suggested file name (String), for example `trim-and-concat.js`. Only the last path segment is used; a name without
     * an extension gets `.js`, and a name taken in the working directory gets a sequence number (`name (1).js`).
     *
     * zh-CN: 建议文件名 (String), 例如 `trim-and-concat.js`. 只取最后一段; 没有扩展名时补 `.js`, 与工作目录中的文件重名时加序号 (`name (1).js`).
     */
    const val EXTRA_SUGGESTED_NAME = "suggestedName"

    /**
     * Content URI of the script source (`android.net.Uri`), for code over the limits of [EXTRA_CODE] (3-Slate Studio roadmap
     * P1.7, board Q28 (C)). Only `content://` URIs of the caller's own provider (for example a FileProvider) are accepted.
     * Put the URI in this extra and in the Intent's ClipData (`ClipData.newRawUri`), and add
     * `Intent.FLAG_GRANT_READ_URI_PERMISSION`: the grant covers the data and ClipData URIs, not extras. The content is UTF-8
     * text of at most [MAX_CODE_URI_BYTES] bytes. The host reads it before the editor opens and keeps a private copy, so the
     * grant only has to last until the result arrives. Not together with [EXTRA_CODE].
     *
     * zh-CN: 脚本源码的 content URI (`android.net.Uri`), 用于超过 [EXTRA_CODE] 上限的代码 (3-Slate Studio 路线图 P1.7, 看板 Q28 (C)). 只接受调用方
     * 自己的 provider (例如 FileProvider) 的 `content://` URI. 把 URI 放入此 extra 与 Intent 的 ClipData (`ClipData.newRawUri`), 并添加
     * `Intent.FLAG_GRANT_READ_URI_PERMISSION`: 授权只覆盖 data 与 ClipData 中的 URI, 不覆盖 extra. 内容为不超过 [MAX_CODE_URI_BYTES] 字节的 UTF-8 文本.
     * 宿主在打开编辑器之前读取并保留私有副本, 因此授权只需维持到收到结果. 不能与 [EXTRA_CODE] 同时使用.
     */
    const val EXTRA_CODE_URI = "codeUri"

    /** Display name of the calling plugin (String), shown in the "not saved yet" hint. zh-CN: 调用方插件的显示名称 (String), 显示在 "尚未保存" 提示中. */
    const val EXTRA_SOURCE = "source"

    /** Error code in the result Intent of a refused request. zh-CN: 被拒绝时结果 Intent 中的错误码. */
    const val EXTRA_ERROR = "error"

    /**
     * [EXTRA_CODE] exceeds [MAX_CODE_BYTES] or [MAX_CODE_CHARS], or the content of [EXTRA_CODE_URI] exceeds [MAX_CODE_URI_BYTES].
     * zh-CN: [EXTRA_CODE] 超过 [MAX_CODE_BYTES] 或 [MAX_CODE_CHARS], 或 [EXTRA_CODE_URI] 的内容超过 [MAX_CODE_URI_BYTES].
     */
    const val ERROR_CODE_TOO_LARGE = "CODE_TOO_LARGE"

    /**
     * The host may not read [EXTRA_CODE_URI]: no read grant, or a provider of the host itself.
     * zh-CN: 宿主无权读取 [EXTRA_CODE_URI]: 没有读取授权, 或为宿主自己的 provider.
     */
    const val ERROR_CODE_URI_DENIED = "CODE_URI_DENIED"

    /**
     * Reading [EXTRA_CODE_URI] failed (missing content, I/O error, or no data within [CODE_URI_TIMEOUT_MILLIS]).
     * zh-CN: 读取 [EXTRA_CODE_URI] 失败 (内容不存在, I/O 错误, 或 [CODE_URI_TIMEOUT_MILLIS] 内未读完).
     */
    const val ERROR_CODE_URI_UNREADABLE = "CODE_URI_UNREADABLE"

    /**
     * The request is malformed: an extra of the wrong type, [EXTRA_CODE] together with [EXTRA_CODE_URI], or a URI that is
     * not `content://`.
     * zh-CN: 请求格式不对: extra 类型错误, [EXTRA_CODE] 与 [EXTRA_CODE_URI] 同时出现, 或 URI 不是 `content://`.
     */
    const val ERROR_INVALID_REQUEST = "INVALID_REQUEST"

    /** The editor could not be opened. zh-CN: 无法打开编辑器. */
    const val ERROR_EDITOR_UNAVAILABLE = "EDITOR_UNAVAILABLE"

    /** Upper limit of [EXTRA_CODE] in UTF-8 bytes (512 KB). zh-CN: [EXTRA_CODE] 的 UTF-8 字节上限 (512 KB). */
    const val MAX_CODE_BYTES = 512 * 1024

    /**
     * Upper limit of [EXTRA_CODE] in chars (UTF-16 code units, `String.length`). It keeps the launch transaction (about
     * 2 bytes per char) and the host's hand-over to the editor well inside the Binder buffer; mostly ASCII code reaches it
     * long before [MAX_CODE_BYTES].
     *
     * zh-CN: [EXTRA_CODE] 的字符数上限 (UTF-16 码元, 即 `String.length`). 它让启动事务 (每个字符约 2 字节) 与宿主转交编辑器的事务都留在 Binder
     * 缓冲区之内; 以 ASCII 为主的代码会远早于 [MAX_CODE_BYTES] 触及此上限.
     */
    const val MAX_CODE_CHARS = 200_000

    /**
     * Upper limit of the content of [EXTRA_CODE_URI] in bytes (4 MiB, board Q31). The host copies it into a private file and
     * the editor opens files over 512 KiB in its large file mode.
     * zh-CN: [EXTRA_CODE_URI] 内容的字节上限 (4 MiB, 看板 Q31). 宿主把内容复制为私有文件, 编辑器以大文件模式打开超过 512 KiB 的文件.
     */
    const val MAX_CODE_URI_BYTES = 4 * 1024 * 1024

    /** How long the host waits for the content of [EXTRA_CODE_URI]. zh-CN: 宿主等待 [EXTRA_CODE_URI] 内容的时长. */
    const val CODE_URI_TIMEOUT_MILLIS = 10_000L
}
