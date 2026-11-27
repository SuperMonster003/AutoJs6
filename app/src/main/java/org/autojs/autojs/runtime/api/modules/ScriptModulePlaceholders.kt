package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.runtime.api.modules.alarms.AlarmsJsErrors
import org.autojs.autojs.runtime.api.modules.mediastudio.MediaStudioJsErrors
import org.autojs.autojs.runtime.exception.PackagedAppModuleUnavailableException
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.autojs.autojs.util.RhinoUtils
import org.mozilla.javascript.Callable
import org.mozilla.javascript.Context
import org.mozilla.javascript.Function
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.LambdaFunction
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.ScriptableObject.DONTENUM
import org.mozilla.javascript.ScriptableObject.EMPTY
import org.mozilla.javascript.ScriptableObject.PERMANENT
import org.mozilla.javascript.ScriptableObject.READONLY
import org.mozilla.javascript.SerializableCallable
import org.mozilla.javascript.SlotMapOwner
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.VarScope
import java.util.function.Supplier
import org.mozilla.javascript.ScriptRuntime as RhinoScriptRuntime

/**
 * A script module that a packaged app does not include (docs/inrt-slim/ROADMAP.md D54, P6.24): when the module at [path] is
 * listed in `ScriptModuleLayer.ORDER` but missing from the registry of the build (its class is in the app flavor only), the
 * mounter binds this placeholder object at the module's place instead, under [names] with [attributes] (top-level modules:
 * name and `$name`; sub-modules: their name on the parent object), so a script sees the same names and members and gets
 * the module's own error type with the code [PackagedAppUnavailable.CODE] and the text "only available in AutoJs6"
 * (P6.10) from every member that does something. Registered in [ScriptModulePlaceholders.TABLE]; an entry has no effect
 * while the registry has the module (AutoJs6, and packaged apps until the module moves to the app flavor).
 *
 * zh-CN: 打包应用不包含的脚本模块 (docs/inrt-slim/ROADMAP.md D54, P6.24): 位于 [path] 的模块列在 `ScriptModuleLayer.ORDER` 中却不在本次构建的注册表里
 * (其类只在 app 风味中) 时, 挂载器在该模块的位置改为绑定这个占位对象, 名称为 [names], 特性为 [attributes] (顶层模块: 名称与 `$名称`; 子模块: 父对象上的名称),
 * 脚本看到的名称与成员不变, 凡是要做事的成员都抛出模块原有的错误类型, 错误码为 [PackagedAppUnavailable.CODE], 文字为 "只在 AutoJs6 中可用" (P6.10).
 * 登记在 [ScriptModulePlaceholders.TABLE] 中; 注册表里有该模块时 (AutoJs6, 以及模块搬到 app 风味之前的打包应用) 登记项不起作用.
 */
class ScriptModulePlaceholder(
    /** The module path of `ScriptModuleLayer.ORDER`: `camera`, or `plugins.tools` for a sub-module. zh-CN: ORDER 中的模块路径. */
    val path: String,
    /** How the members fail. zh-CN: 成员如何失败. */
    val error: ScriptModulePlaceholderError,
    /** The members in the order the module binds them. zh-CN: 成员, 按模块绑定它们的顺序. */
    val members: List<ScriptModulePlaceholderMember>,
    /** As `@ScriptModule(dollarPrefix)`: also bound as `$name`. zh-CN: 同 `@ScriptModule(dollarPrefix)`: 另以 `$名称` 绑定. */
    val dollarPrefix: Boolean = true,
    /** As `@ScriptModule(attributes)`. zh-CN: 同 `@ScriptModule(attributes)`. */
    val attributes: Int = PERMANENT,
) {

    /** The name of the module object on the global object or its parent. zh-CN: 模块对象在全局对象或父对象上的名称. */
    val name: String get() = path.substringAfterLast('.')

    /** The path of the parent module, null for a top-level module. zh-CN: 父模块的路径, 顶层模块为 null. */
    val parent: String? get() = path.substringBeforeLast('.', "").ifEmpty { null }

    /** The names the module object is bound under. zh-CN: 模块对象绑定的名称. */
    val names: List<String> get() = if (dollarPrefix) listOf(name, "\$$name") else listOf(name)

}

/**
 * How the members of a placeholder module fail, matching the module's own errors.
 * zh-CN: 占位模块的成员如何失败, 与模块自己的错误一致.
 */
sealed interface ScriptModulePlaceholderError {

    /**
     * The module throws instances of a script-visible error class (`camera.CameraError`, `gallery.GalleryError`,
     * `terminal.TerminalError`, `installer.InstallerError`): the placeholder defines a class of that [name] on its object
     * (`Error.prototype` below it, `name`, `code`, `message`, `toString()` as `Name [CODE]: message`), throws an instance with
     * the code, and rejects with one from `*Async` members. [fields] are the extra fields the module's errors always have
     * (`camera`: `details` with null entries; `installer`: `retryable: false`); [readOnly] makes `code` and [fields]
     * read-only and permanent as `InstallerError` defines them. [constructor] gives the module's own class instead of a class
     * of that name, for a sub-module whose errors are those of its parent (`alarms.timers` throws `alarms.AlarmError`, P6.26),
     * so `e instanceof alarms.AlarmError` holds; the instance gets `(message, code)`.
     * zh-CN: 模块抛出脚本可见错误类的实例: 占位对象上定义同名 [name] 的类 (其下为 `Error.prototype`, 有 `name`, `code`, `message`, `toString()` 为
     * `Name [CODE]: message`), 抛出带错误码的实例, `*Async` 成员以它拒绝. [fields] 是模块错误总带有的额外字段 (`camera`: 各项为 null 的 `details`;
     * `installer`: `retryable: false`); [readOnly] 让 `code` 与 [fields] 像 `InstallerError` 那样只读且不可删除. [constructor] 改为给出模块自己的类,
     * 而不是另建同名的类, 用于错误就是父模块错误的子模块 (`alarms.timers` 抛出 `alarms.AlarmError`, P6.26), 使 `e instanceof alarms.AlarmError` 成立;
     * 实例以 `(message, code)` 构造.
     */
    class ScriptClass(
        val name: String,
        val fields: Map<String, Any?> = emptyMap(),
        val readOnly: Boolean = false,
        val constructor: ((Context, VarScope) -> Function)? = null,
    ) : ScriptModulePlaceholderError {
        init {
            require(IDENTIFIER.matches(name)) { "Not an identifier: $name" }
        }
    }

    /**
     * The module throws Kotlin exceptions (`yolo`'s `YoloScriptException`, the IllegalStateException of `plugins.tools`):
     * synchronous members throw [PackagedAppModuleUnavailableException] (an IllegalStateException with the code, mapped by
     * the mounter like the module's own), `*Async` members reject with an `Error` that has the `code` property.
     * zh-CN: 模块抛出 Kotlin 异常: 同步成员抛出 [PackagedAppModuleUnavailableException] (带错误码的 IllegalStateException, 挂载器按模块自己的异常处理),
     * `*Async` 成员以带 `code` 属性的 `Error` 拒绝.
     */
    object KotlinException : ScriptModulePlaceholderError

    companion object {
        private val IDENTIFIER = Regex("[A-Za-z_][A-Za-z0-9_]*")
    }

}

/**
 * A member of a placeholder module. A name ending with `Async` makes a function asynchronous: it returns a Promise.
 * zh-CN: 占位模块的成员. 名称以 `Async` 结尾的函数是异步的: 返回 Promise.
 */
sealed class ScriptModulePlaceholderMember(val name: String, val attributes: Int) {

    /** A function that fails (rejects when asynchronous). zh-CN: 失败的函数 (异步时拒绝). */
    class Fails(name: String, val length: Int = 0, attributes: Int = PERMANENT) : ScriptModulePlaceholderMember(name, attributes)

    /** A function that returns [value] (resolves with it when asynchronous). zh-CN: 返回 [value] 的函数 (异步时以它兑现). */
    class Returns(name: String, val value: ScriptModulePlaceholderValue, val length: Int = 0, attributes: Int = PERMANENT) : ScriptModulePlaceholderMember(name, attributes)

    /**
     * A discovery function of `camera` (an optional callback as the only argument, a Promise on the UI thread, the value
     * elsewhere): gives [value], or fails when it is null.
     * zh-CN: `camera` 的探查函数 (唯一的参数是可选回调, UI 线程上返回 Promise, 其他线程返回值): 给出 [value], 为 null 时失败.
     */
    class Discovery(name: String, val value: ScriptModulePlaceholderValue?, val length: Int = 0, attributes: Int = PERMANENT) : ScriptModulePlaceholderMember(name, attributes)

    /** A read-only accessor that returns [value]. zh-CN: 返回 [value] 的只读访问器. */
    class Getter(name: String, val value: ScriptModulePlaceholderValue, attributes: Int = PERMANENT) : ScriptModulePlaceholderMember(name, attributes)

    /** A plain object with [members] (`terminal.npm`, `installer.authorizer`). zh-CN: 带 [members] 的普通对象. */
    class Nested(name: String, val members: List<ScriptModulePlaceholderMember>, attributes: Int = PERMANENT) : ScriptModulePlaceholderMember(name, attributes)

    /** The error class of a [ScriptModulePlaceholderError.ScriptClass] module, under its class name. zh-CN: 错误类, 以类名绑定. */
    class ErrorClass(name: String, attributes: Int = PERMANENT) : ScriptModulePlaceholderMember(name, attributes)

}

/**
 * What the members of a placeholder module that answer without failing give.
 * zh-CN: 占位模块中不失败的成员给出的值.
 */
enum class ScriptModulePlaceholderValue {
    /** `false`: `isAvailable` / `isAvailableAsync`. */
    FALSE,
    /** `[]`: `plugins.tools.list` / `plugins.tools.providers`, `installer.authorizer.available`. */
    EMPTY_ARRAY,
    /** `"unavailable"`: `terminal.state`. */
    UNAVAILABLE,
    /** `{ available: false, reason }` with the message as `reason`: `installer.status`. */
    UNAVAILABLE_STATUS,
}

/**
 * The placeholder table and the placeholder objects (docs/inrt-slim/ROADMAP.md D54, P6.24).
 *
 * To register a module that moves to the app flavor (P6.25 / P6.26): add a [ScriptModulePlaceholder] to [TABLE] with its
 * path in `ScriptModuleLayer.ORDER`, its error kind and every member of the module object in binding order (the
 * `@ScriptFunction` / `@ScriptGetter` members, then what its `@ScriptInstall` defines); `ScriptModulePlaceholdersTest` checks
 * the entry against the module's generated spec while the module is still in main. Members answer
 * [ScriptModulePlaceholderMember.Fails] unless the module has a state query (`isAvailable`, a list, a state name).
 *
 * zh-CN: 占位表与占位对象 (docs/inrt-slim/ROADMAP.md D54, P6.24). 登记一个要搬到 app 风味的模块 (P6.25 / P6.26): 在 [TABLE] 中加一个
 * [ScriptModulePlaceholder], 写明它在 `ScriptModuleLayer.ORDER` 中的路径, 错误种类, 以及模块对象的每个成员 (按绑定顺序: `@ScriptFunction` /
 * `@ScriptGetter` 成员, 然后是 `@ScriptInstall` 定义的内容); 模块仍在 main 中时由 `ScriptModulePlaceholdersTest` 按生成的规格核对. 除了状态查询
 * (`isAvailable`, 列表, 状态名) 外, 成员一律为 [ScriptModulePlaceholderMember.Fails].
 */
object ScriptModulePlaceholders {

    private val CAMERA = ScriptModulePlaceholder(
        "camera",
        ScriptModulePlaceholderError.ScriptClass("CameraError", mapOf("details" to mapOf("holder" to null, "cameraId" to null, "limit" to null, "reason" to null))),
        listOf(
            ScriptModulePlaceholderMember.Discovery("isAvailable", ScriptModulePlaceholderValue.FALSE),
            ScriptModulePlaceholderMember.Discovery("capabilities", null),
            ScriptModulePlaceholderMember.Discovery("requestPermission", null),
            ScriptModulePlaceholderMember.Discovery("list", null),
            ScriptModulePlaceholderMember.Fails("open"),
            ScriptModulePlaceholderMember.Fails("capture"),
            ScriptModulePlaceholderMember.Fails("captureAsync"),
            ScriptModulePlaceholderMember.ErrorClass("CameraError"),
        ),
    )

    private val GALLERY = ScriptModulePlaceholder(
        "gallery",
        ScriptModulePlaceholderError.ScriptClass("GalleryError"),
        listOf("pick", "pickAsync", "view", "viewAsync", "edit", "editAsync", "convert", "convertAsync").map { ScriptModulePlaceholderMember.Fails(it) } + listOf(
            ScriptModulePlaceholderMember.Returns("isAvailable", ScriptModulePlaceholderValue.FALSE),
            ScriptModulePlaceholderMember.Returns("isAvailableAsync", ScriptModulePlaceholderValue.FALSE),
            ScriptModulePlaceholderMember.ErrorClass("GalleryError"),
        ),
    )

    private val TERMINAL = ScriptModulePlaceholder(
        "terminal",
        ScriptModulePlaceholderError.ScriptClass("TerminalError"),
        listOf("open", "openAsync", "sessions", "sessionsAsync", "session", "close", "closeAsync", "closeAll", "closeAllAsync", "show", "showAsync")
            .map { ScriptModulePlaceholderMember.Fails(it) } + listOf(
            ScriptModulePlaceholderMember.Returns("state", ScriptModulePlaceholderValue.UNAVAILABLE),
            ScriptModulePlaceholderMember.Returns("isAvailable", ScriptModulePlaceholderValue.FALSE),
            ScriptModulePlaceholderMember.Returns("isAvailableAsync", ScriptModulePlaceholderValue.FALSE),
        ) + listOf("exec", "execAsync", "env", "envAsync").map { ScriptModulePlaceholderMember.Fails(it) } + listOf(
            ScriptModulePlaceholderMember.ErrorClass("TerminalError"),
            ScriptModulePlaceholderMember.Nested(
                "npm",
                listOf("run", "runAsync").map { ScriptModulePlaceholderMember.Fails(it, attributes = READONLY or DONTENUM or PERMANENT) },
            ),
        ),
    )

    private val YOLO = ScriptModulePlaceholder(
        "yolo",
        ScriptModulePlaceholderError.KotlinException,
        listOf(ScriptModulePlaceholderMember.Fails("load")),
    )

    private val INSTALLER = ScriptModulePlaceholder(
        "installer",
        ScriptModulePlaceholderError.ScriptClass("InstallerError", mapOf("retryable" to false), readOnly = true),
        listOf(
            "install", "installAsync", "session", "uninstall", "uninstallAsync", "inspect", "inspectAsync",
            "isDefault", "setDefault", "setDefaultAsync", "users", "usersAsync",
        ).map { ScriptModulePlaceholderMember.Fails(it) } + listOf(
            ScriptModulePlaceholderMember.Returns("isAvailable", ScriptModulePlaceholderValue.FALSE),
            ScriptModulePlaceholderMember.Getter("status", ScriptModulePlaceholderValue.UNAVAILABLE_STATUS),
            ScriptModulePlaceholderMember.ErrorClass("InstallerError"),
            ScriptModulePlaceholderMember.Nested(
                "authorizer",
                listOf(
                    ScriptModulePlaceholderMember.Getter("available", ScriptModulePlaceholderValue.EMPTY_ARRAY, READONLY or PERMANENT),
                    ScriptModulePlaceholderMember.Fails("state", attributes = READONLY or PERMANENT),
                    ScriptModulePlaceholderMember.Fails("request", attributes = READONLY or PERMANENT),
                    ScriptModulePlaceholderMember.Fails("requestAsync", attributes = READONLY or PERMANENT),
                ),
            ),
        ),
    )

    private val PLUGINS_TOOLS = ScriptModulePlaceholder(
        "plugins.tools",
        ScriptModulePlaceholderError.KotlinException,
        listOf(
            ScriptModulePlaceholderMember.Returns("list", ScriptModulePlaceholderValue.EMPTY_ARRAY),
            ScriptModulePlaceholderMember.Returns("providers", ScriptModulePlaceholderValue.EMPTY_ARRAY),
            ScriptModulePlaceholderMember.Fails("call", length = 1),
            ScriptModulePlaceholderMember.Fails("callAsync"),
        ),
        dollarPrefix = false,
    )

    /** The sub-modules of `alarms` throw `alarms.AlarmError` (P6.26). zh-CN: `alarms` 的子模块抛出 `alarms.AlarmError` (P6.26). */
    private val ALARM_ERROR = ScriptModulePlaceholderError.ScriptClass("AlarmError", constructor = AlarmsJsErrors::constructor)

    private fun alarmsSubModule(name: String, vararg members: String) =
        ScriptModulePlaceholder("alarms.$name", ALARM_ERROR, members.map { ScriptModulePlaceholderMember.Fails(it) }, dollarPrefix = false)

    private val ALARMS_RINGTONES = alarmsSubModule("ringtones", "list", "getDefault")

    private val ALARMS_TIMERS = alarmsSubModule("timers", "start", "get", "list", "pause", "resume", "addTime", "reset", "cancel")

    private val ALARMS_STOPWATCH = alarmsSubModule("stopwatch", "state", "start", "pause", "resume", "lap", "reset")

    private val ALARMS_HOLIDAYS = alarmsSubModule("holidays", "regions", "isHoliday", "isWorkday", "list", "info", "refresh", "refreshAsync")

    /** `video.subtitles` throws `video.MediaStudioError` (P6.26). zh-CN: `video.subtitles` 抛出 `video.MediaStudioError` (P6.26). */
    private val VIDEO_SUBTITLES = ScriptModulePlaceholder(
        "video.subtitles",
        ScriptModulePlaceholderError.ScriptClass("MediaStudioError", constructor = MediaStudioJsErrors::constructor),
        listOf("parse", "parseAsync", "write", "writeAsync").map { ScriptModulePlaceholderMember.Fails(it) },
        dollarPrefix = false,
    )

    /**
     * The placeholder table: every module that a packaged app may lack, by path. zh-CN: 占位表: 打包应用可能缺少的每个模块, 按路径.
     */
    @JvmField
    val TABLE: List<ScriptModulePlaceholder> = listOf(
        YOLO, PLUGINS_TOOLS, INSTALLER, GALLERY, TERMINAL, CAMERA, ALARMS_RINGTONES, ALARMS_TIMERS, ALARMS_STOPWATCH, ALARMS_HOLIDAYS,
        VIDEO_SUBTITLES,
    )

    /** The entry of [path] in [table]. zh-CN: [table] 中 [path] 的登记项. */
    @JvmStatic
    @JvmOverloads
    fun find(path: String, table: List<ScriptModulePlaceholder> = TABLE): ScriptModulePlaceholder? = table.firstOrNull { it.path == path }

    /**
     * Runs a member of a placeholder object: the mounter maps what it throws as for the module's own members
     * (`ScriptErrorMapper`). zh-CN: 运行占位对象的一个成员: 挂载器像处理模块自身成员那样处理它抛出的异常.
     */
    fun interface Guard {
        fun run(member: String, block: () -> Any?): Any?
    }

    /**
     * The placeholder object of [placeholder] in [scope]: a plain object with the members of the entry.
     * zh-CN: [scope] 中 [placeholder] 的占位对象: 带有登记项成员的普通对象.
     */
    @JvmStatic
    fun newObject(placeholder: ScriptModulePlaceholder, scope: VarScope, guard: Guard = Guard { _, block -> block() }): ScriptableObject {
        val obj = RhinoUtils.newNativeObject(scope)
        defineMembers(obj, placeholder.path, placeholder.members, placeholder.error, scope, guard)
        return obj
    }

    private fun defineMembers(obj: ScriptableObject, path: String, members: List<ScriptModulePlaceholderMember>, error: ScriptModulePlaceholderError, scope: VarScope, guard: Guard) {
        members.forEach { member ->
            val memberPath = "$path.${member.name}"
            when (member) {
                is ScriptModulePlaceholderMember.Fails -> obj.defineProperty(member.name, function(scope, member.name, member.length, memberPath, guard) { cx, s, _ ->
                    if (isAsync(member.name)) promise(cx, s, "reject", errorValue(cx, s, error, memberPath)) else throw failure(cx, s, error, memberPath)
                }, member.attributes)
                is ScriptModulePlaceholderMember.Returns -> obj.defineProperty(member.name, function(scope, member.name, member.length, memberPath, guard) { cx, s, _ ->
                    val value = toJs(member.value, s, memberPath)
                    if (isAsync(member.name)) promise(cx, s, "resolve", value) else value
                }, member.attributes)
                is ScriptModulePlaceholderMember.Discovery -> obj.defineProperty(member.name, function(scope, member.name, member.length, memberPath, guard) { cx, s, args ->
                    discovery(cx, s, args, member.value, error, memberPath)
                }, member.attributes)
                is ScriptModulePlaceholderMember.Getter -> obj.defineProperty(member.name, Supplier {
                    guard.run(memberPath) { toJs(member.value, scope, memberPath) }
                }, null, member.attributes)
                is ScriptModulePlaceholderMember.Nested -> obj.defineProperty(member.name, RhinoUtils.newNativeObject(scope).also { nested ->
                    defineMembers(nested, memberPath, member.members, error, scope, guard)
                }, member.attributes)
                is ScriptModulePlaceholderMember.ErrorClass -> {
                    val scriptClass = requireNotNull(error as? ScriptModulePlaceholderError.ScriptClass) { "$memberPath: $path has no error class" }
                    require(scriptClass.name == member.name) { "$memberPath: the error class of $path is ${scriptClass.name}" }
                    obj.defineProperty(member.name, RhinoUtils.withRhinoContext { cx -> errorClass(cx, scope, scriptClass) }, member.attributes)
                }
            }
        }
    }

    private fun isAsync(name: String) = name.endsWith("Async")

    private fun function(scope: VarScope, name: String, length: Int, member: String, guard: Guard, body: (Context, VarScope, Array<out Any?>) -> Any?): LambdaFunction {
        return LambdaFunction(scope, name, length, SerializableCallable { cx, s, _, args -> guard.run(member) { body(cx, s, args) } }, false)
    }

    /**
     * As `Camera.discovery`: a function as the only argument is called later with `(value, null)` or `(null, error)`; on the
     * UI thread the result is a Promise; elsewhere the value is returned or the error thrown.
     */
    private fun discovery(cx: Context, scope: VarScope, args: Array<out Any?>, value: ScriptModulePlaceholderValue?, error: ScriptModulePlaceholderError, member: String): Any? {
        val callback = args.singleOrNull() as? Function
        return when {
            callback != null -> {
                val outcome = if (value != null) arrayOf(toJs(value, scope, member), null) else arrayOf(null, errorValue(cx, scope, error, member))
                // Called from a Promise job as the module calls it from the script's looper, never before this call returns.
                val settled = promise(cx, scope, "resolve", Undefined.instance)
                val then = ScriptableObject.getProperty(RhinoScriptRuntime.toObject(cx, scope, settled), "then") as Callable
                then.call(cx, scope, RhinoScriptRuntime.toObject(cx, scope, settled), arrayOf(LambdaFunction(scope, "", 1, SerializableCallable { c, s, _, _ ->
                    callback.call(c, s, Undefined.SCRIPTABLE_UNDEFINED, outcome)
                }, false)))
                Undefined.instance
            }
            onUiThread() -> if (value != null) promise(cx, scope, "resolve", toJs(value, scope, member)) else promise(cx, scope, "reject", errorValue(cx, scope, error, member))
            value != null -> toJs(value, scope, member)
            else -> throw failure(cx, scope, error, member)
        }
    }

    private fun onUiThread(): Boolean = try {
        RhinoUtils.isUiThread()
    } catch (_: RuntimeException) {
        // JVM unit tests have no main looper.
        false
    }

    /** `Promise[method](value)` with the global `Promise` of [scope]. */
    private fun promise(cx: Context, scope: VarScope, method: String, value: Any?): Any? {
        val promise = RhinoScriptRuntime.toObject(cx, scope, RhinoScriptRuntime.name(cx, scope, "Promise"))
        return (ScriptableObject.getProperty(promise, method) as Callable).call(cx, scope, promise, arrayOf(value))
    }

    private fun toJs(value: ScriptModulePlaceholderValue, scope: VarScope, member: String): Any? = when (value) {
        ScriptModulePlaceholderValue.FALSE -> false
        ScriptModulePlaceholderValue.EMPTY_ARRAY -> RhinoUtils.newNativeArray(scope)
        ScriptModulePlaceholderValue.UNAVAILABLE -> "unavailable"
        ScriptModulePlaceholderValue.UNAVAILABLE_STATUS -> RhinoUtils.newNativeObject(scope).apply {
            defineProperty("available", false, EMPTY)
            defineProperty("reason", PackagedAppUnavailable.message(member), EMPTY)
        }
    }

    /** What a failing member throws. zh-CN: 失败的成员抛出的异常. */
    private fun failure(cx: Context, scope: VarScope, error: ScriptModulePlaceholderError, member: String): RuntimeException = when (error) {
        is ScriptModulePlaceholderError.ScriptClass -> {
            val line = intArrayOf(0)
            val source = Context.getSourcePositionFromStack(line)
            JavaScriptException(errorValue(cx, scope, error, member), source, line[0])
        }
        ScriptModulePlaceholderError.KotlinException -> PackagedAppModuleUnavailableException(member)
    }

    /**
     * The script value of the error of [member]: an instance of the module's error class, or an `Error` with `code`.
     * zh-CN: [member] 的错误的脚本值: 模块错误类的实例, 或带 `code` 的 `Error`.
     */
    @JvmStatic
    fun errorValue(cx: Context, scope: VarScope, error: ScriptModulePlaceholderError, member: String): Scriptable = PackagedAppUnavailable.coded(member) { code, message ->
        when (error) {
            is ScriptModulePlaceholderError.ScriptClass -> errorClass(cx, scope, error).construct(cx, scope, arrayOf(message, code)).also { instance ->
                val attributes = if (error.readOnly) READONLY or PERMANENT else EMPTY
                if (error.readOnly) ScriptableObject.defineProperty(instance, "code", code, attributes)
                error.fields.forEach { (key, value) -> ScriptableObject.defineProperty(instance, key, fieldValue(scope, value), attributes) }
            }
            ScriptModulePlaceholderError.KotlinException -> (RhinoScriptRuntime.newObject(RhinoScriptRuntime.name(cx, scope, "Error"), cx, scope, arrayOf(message)) as Scriptable).also { instance ->
                ScriptableObject.defineProperty(instance, "code", code, EMPTY)
            }
        }
    }

    private fun fieldValue(scope: VarScope, value: Any?): Any? = when (value) {
        is Map<*, *> -> RhinoUtils.newNativeObject(scope).apply { value.forEach { (k, v) -> defineProperty(k.toString(), fieldValue(scope, v), EMPTY) } }
        else -> value
    }

    /** The error class of [error] in [scope]. zh-CN: [scope] 中 [error] 的错误类. */
    private fun errorClass(cx: Context, scope: VarScope, error: ScriptModulePlaceholderError.ScriptClass): Function =
        error.constructor?.invoke(cx, scope) ?: errorClass(cx, scope, error.name)

    /**
     * The error class [name] of [scope], defined once per top-level scope as the module's error class is.
     * zh-CN: [scope] 的错误类 [name], 与模块的错误类一样按顶层作用域定义一次.
     */
    private fun errorClass(cx: Context, scope: VarScope, name: String): Function {
        val key = "$ERROR_CLASS_KEY$name"
        val holder = scope as? SlotMapOwner<*>
        (holder?.getAssociatedValue(key) as? Function)?.let { return it }
        val created = cx.evaluateString(scope, ERROR_CLASS_SOURCE.replace(CLASS_TOKEN, name), "packaged-app-$name.js", 1, null) as Function
        return holder?.associateValue(key, created) as? Function ?: created
    }

    private const val ERROR_CLASS_KEY = "org.autojs.autojs.runtime.api.modules.ScriptModulePlaceholders.errorClass."

    private const val CLASS_TOKEN = "__CLASS__"

    /** The shape of the modules' error classes (`GalleryJsErrors.SOURCE`), with `__CLASS__` as the class name. */
    private const val ERROR_CLASS_SOURCE = """(function () {
    function __CLASS__(message, code) {
        if (!(this instanceof __CLASS__)) {
            return new __CLASS__(message, code);
        }
        var text = message === undefined || message === null ? '' : String(message);
        Object.defineProperty(this, 'message', { value: text, writable: true, configurable: true, enumerable: false });
        this.code = code === undefined || code === null ? 'INTERNAL' : String(code);
        var stack = new Error(text).stack;
        if (typeof stack === 'string') {
            Object.defineProperty(this, 'stack', { value: stack, writable: true, configurable: true, enumerable: false });
        }
    }
    __CLASS__.prototype = Object.create(Error.prototype, {
        constructor: { value: __CLASS__, writable: true, configurable: true },
        name: { value: '__CLASS__', writable: true, configurable: true },
        toString: {
            value: function () { return this.name + ' [' + this.code + ']: ' + this.message; },
            writable: true,
            configurable: true
        }
    });
    return __CLASS__;
})()"""

}
