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
 * 用 `startActivityForResult` 调用时得到 `RESULT_OK`, 或带 [EXTRA_ERROR] 的 `RESULT_CANCELED`.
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

    /** Display name of the calling plugin (String), shown in the "not saved yet" hint. zh-CN: 调用方插件的显示名称 (String), 显示在 "尚未保存" 提示中. */
    const val EXTRA_SOURCE = "source"

    /** Error code in the result Intent of a refused request. zh-CN: 被拒绝时结果 Intent 中的错误码. */
    const val EXTRA_ERROR = "error"

    /** [EXTRA_CODE] exceeds [MAX_CODE_BYTES] or [MAX_CODE_CHARS]. zh-CN: [EXTRA_CODE] 超过 [MAX_CODE_BYTES] 或 [MAX_CODE_CHARS]. */
    const val ERROR_CODE_TOO_LARGE = "CODE_TOO_LARGE"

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
}
