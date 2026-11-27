package org.autojs.autojs.runtime.exception

import androidx.annotation.StringRes
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.JvmFileSource
import org.autojs.autojs.script.LuaScriptSource
import org.autojs.autojs.script.PythonScriptSource
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import java.util.Locale

/**
 * One text of the "only available in AutoJs6" messages (docs/inrt-slim/ROADMAP.md D49, P6.10): the string resource [res]
 * (`src/main/res/values*`, 11 language directories) and [english], its text in the default resources, used where no
 * Android context is available (JVM tests). `PackagedAppUnavailableTest` keeps the two equal.
 *
 * zh-CN: "只在 AutoJs6 中可用" 消息中的一段文字 (docs/inrt-slim/ROADMAP.md D49, P6.10): 字符串资源 [res] (`src/main/res/values*`,
 * 11 个语言目录) 与 [english], 即它在默认资源中的文本, 用于没有 Android Context 的场合 (JVM 测试). 两者由 PackagedAppUnavailableTest
 * 保持一致.
 */
class PackagedAppText(@StringRes val res: Int, val english: String)

/**
 * A script feature that AutoJs6 has and its packaged apps do not, because its code is in the app flavor only
 * (docs/inrt-slim/ROADMAP.md D49): [title] names it in the message, [alternative] is the suggestion that follows, if any;
 * [engine] is the name of its script engine when the feature is one (D53), which only the app flavor registers.
 *
 * To add one: the strings `text_packaged_app_feature_<key>` (and `text_packaged_app_alternative_<key>` for a suggestion) in
 * `src/main/res/values*` `strings.xml`, all 11 language directories; an entry here with their default English text; and a
 * call of [PackagedAppUnavailable.check] (or a throw of [PackagedAppUnavailableException]) where a packaged app reaches the
 * feature (for an engine, [engine] is enough: [PackagedAppUnavailable.checkEngine] runs where no engine has the name).
 * `PackagedAppUnavailableTest` checks every entry.
 *
 * zh-CN: AutoJs6 有而打包应用没有的脚本功能, 原因是其代码只在 app 风味中 (docs/inrt-slim/ROADMAP.md D49): [title] 是消息中的功能名,
 * [alternative] 是其后的替代建议 (可无); 功能是一种脚本引擎时 [engine] 为其引擎名 (D53), 只有 app 风味登记该引擎.
 * 新增一项: 在 `src/main/res/values*` 的 `strings.xml` 加字符串 `text_packaged_app_feature_<key>` (有建议时再加
 * `text_packaged_app_alternative_<key>`), 11 个语言目录写全; 在这里加一项并写明其默认英文文本; 在打包应用走到该功能的地方调用
 * [PackagedAppUnavailable.check] (或抛出 [PackagedAppUnavailableException]); 引擎只需写明 [engine], 找不到该名称的引擎时
 * [PackagedAppUnavailable.checkEngine] 会处理. 每一项都由 PackagedAppUnavailableTest 检查.
 */
enum class PackagedAppFeature(
    val title: PackagedAppText,
    val alternative: PackagedAppText? = null,
    val engine: String? = null,
) {

    /**
     * The build methods of the script class `ApkBuilder` (P6.11, D38): the template plugin's build service needs a
     * permission a packaged app does not get.
     * zh-CN: 脚本类 `ApkBuilder` 的构建方法 (P6.11, D38): 模板插件的构建服务需要打包应用得不到的权限.
     */
    APK_BUILDER(
        PackagedAppText(R.string.text_packaged_app_feature_apk_builder, "Building APKs with ApkBuilder"),
        PackagedAppText(R.string.text_packaged_app_alternative_apk_builder, "Build the APK in AutoJs6 instead."),
    ),

    /**
     * Running Python scripts (P6.12, D40): `.py` files and Python projects; the Python Runtime engine is in the app flavor.
     * zh-CN: 运行 Python 脚本 (P6.12, D40): `.py` 文件与 Python 项目; Python Runtime 引擎在 app 风味中.
     */
    PYTHON(PackagedAppText(R.string.text_packaged_app_feature_python, "Python scripts"), engine = PythonScriptSource.ENGINE),

    /**
     * Running Lua scripts (P6.23, D53): `.lua` files; the Lua Runtime engine is in the app flavor.
     * zh-CN: 运行 Lua 脚本 (P6.23, D53): `.lua` 文件; Lua Runtime 引擎在 app 风味中.
     */
    LUA(PackagedAppText(R.string.text_packaged_app_feature_lua, "Lua scripts"), engine = LuaScriptSource.ENGINE),

    /**
     * Running JavaScript with the QuickJS Runtime plugin (P6.23, D53): the `"quickjs"` directive and projects whose engine is
     * QuickJS; the QuickJS Runtime engine is in the app flavor.
     * zh-CN: 用 QuickJS Runtime 插件运行 JavaScript (P6.23, D53): `"quickjs"` 指令与引擎为 QuickJS 的项目; QuickJS Runtime 引擎在 app 风味中.
     */
    QUICKJS(PackagedAppText(R.string.text_packaged_app_feature_quickjs, "QuickJS scripts"), engine = JavaScriptSource.ENGINE_QUICKJS),

    /**
     * Running JVM source files (P6.27, D58): `.java` and `.kt` files, compiled and run by the Java Runtime and Kotlin Runtime
     * plugins; the JVM source engine and the clients of these plugins are in the app flavor.
     * zh-CN: 运行 JVM 源码文件 (P6.27, D58): 由 Java Runtime 与 Kotlin Runtime 插件编译并运行的 `.java` 与 `.kt` 文件; JVM 源码引擎与
     * 这些插件的客户端在 app 风味中.
     */
    JVM_SOURCE(PackagedAppText(R.string.text_packaged_app_feature_jvm_source, "Java/Kotlin source code (.java, .kt)"), engine = JvmFileSource.ENGINE),

    /**
     * Compiling TypeScript when a script runs (P6.13, D39): the TypeScript compiler plugin client is in the app flavor only;
     * TypeScript in a project is compiled when the project is packaged.
     * zh-CN: 运行脚本时编译 TypeScript (P6.13, D39): TypeScript 编译插件的客户端只在 app 风味中; 项目里的 TypeScript 在打包时编译.
     */
    TYPESCRIPT_COMPILATION(
        PackagedAppText(R.string.text_packaged_app_feature_typescript_compilation, "Compiling TypeScript at runtime"),
        PackagedAppText(
            R.string.text_packaged_app_alternative_typescript_compilation,
            "Compile TypeScript when packaging: TypeScript in the project is compiled to JavaScript when the app is packaged.",
        ),
    ),

    /**
     * The explicit R8 routes `runtime.loadJarWithR8` and `runtime.retraceR8Stack` (P6.13, D39): the R8 compiler plugin client
     * is in the app flavor only. `runtime.loadJar` and `runtime.loadJarWithClasspath` keep working with the local D8.
     * zh-CN: 显式 R8 路线 `runtime.loadJarWithR8` 与 `runtime.retraceR8Stack` (P6.13, D39): R8 编译插件的客户端只在 app 风味中.
     * `runtime.loadJar` 与 `runtime.loadJarWithClasspath` 照旧使用本地 D8.
     */
    R8_COMPILER(
        PackagedAppText(R.string.text_packaged_app_feature_r8_compiler, "Loading jars with R8 (runtime.loadJarWithR8, runtime.retraceR8Stack)"),
        PackagedAppText(
            R.string.text_packaged_app_alternative_r8_compiler,
            "Put the jar in the project and load it with runtime.loadJar: jars in the project are converted to DEX when the app is packaged.",
        ),
    ),

}

/**
 * The messages for what a packaged app does not include (docs/inrt-slim/ROADMAP.md D49, P6.10), in two parts: the feature or
 * library with "only available in AutoJs6, not in packaged applications", then the suggestion of what to do instead when
 * there is one. The text follows the language of the app; without an Android context (JVM tests) it is the English of the
 * default resources. Thrown as [PackagedAppUnavailableException] for a [PackagedAppFeature]; the Java packages of libraries
 * a packaged app does not include (`PluginJavaPackageCatalog.HOST_ONLY`) use the same parts in the script error guidance.
 *
 * zh-CN: 打包应用不包含的内容的消息 (docs/inrt-slim/ROADMAP.md D49, P6.10), 分两段: 功能或库加上 "只在 AutoJs6 中可用, 打包应用不支持",
 * 有替代建议时再接上建议. 文字跟随应用的语言; 没有 Android Context 时 (JVM 测试) 用默认资源的英文. [PackagedAppFeature] 以
 * [PackagedAppUnavailableException] 抛出; 打包应用不包含的库的 Java 包 (`PluginJavaPackageCatalog.HOST_ONLY`) 在脚本错误指引中使用同样
 * 的两段.
 */
object PackagedAppUnavailable {

    /** The default English of `error_packaged_app_unavailable`. zh-CN: `error_packaged_app_unavailable` 的默认英文. */
    internal const val TEMPLATE = "%1\$s: only available in AutoJs6, not in packaged applications."

    /**
     * The error code of a module member that a packaged app does not include (docs/inrt-slim/ROADMAP.md D54, P6.24): the
     * members of a placeholder module (`ScriptModulePlaceholders`) and the Node / Bun bridge answers of such a module
     * (`NodeBridgePluginModules.PACKAGED_APP`) fail with the module's own error type and this code.
     * zh-CN: 打包应用不包含的模块成员的错误码 (docs/inrt-slim/ROADMAP.md D54, P6.24): 占位模块 (`ScriptModulePlaceholders`) 的成员与这类模块的
     * Node / Bun 桥应答 (`NodeBridgePluginModules.PACKAGED_APP`) 以模块原有的错误类型和这个错误码失败.
     */
    const val CODE = "PACKAGED_APP_UNAVAILABLE"

    /**
     * The message for [title], a script name such as the member path `camera.capture`, e.g.
     * `camera.capture: only available in AutoJs6, not in packaged applications.` (the text of P6.10 without a suggestion).
     * zh-CN: [title] (脚本里的名称, 例如成员路径 `camera.capture`) 的消息, 例如 `camera.capture: 只在 AutoJs6 中可用, 打包应用不支持.`
     * (P6.10 的文字, 不带建议).
     */
    @JvmStatic
    fun message(title: String): String = message(title, ::androidText)

    internal fun message(title: String, lookup: (Int) -> String?): String =
        String.format(Locale.ROOT, lookup(R.string.error_packaged_app_unavailable) ?: TEMPLATE, title)

    /**
     * The coded form (P6.24): [build] makes the module's own error from [CODE] and the [message] of [title], so a script
     * catches the same error type as when the module is there; the result does not depend on whether the plugin is installed.
     * zh-CN: 带码用法 (P6.24): [build] 用 [CODE] 与 [title] 的 [message] 构造模块自己的错误, 脚本捕获到的错误类型与模块存在时相同; 结果与插件是否安装无关.
     */
    @JvmStatic
    fun <T> coded(title: String, build: (code: String, message: String) -> T): T = build(CODE, message(title))

    /**
     * [message] for a wire with a fixed set of error codes (the Bun host bridge, docs/inrt-slim/ROADMAP.md D65, P6.25): when
     * [code] is [CODE] or ends with `_` + [CODE] (`ERR_AUTOJS6_CAMERA_PACKAGED_APP_UNAVAILABLE`), the message carries the code
     * as `PACKAGED_APP_UNAVAILABLE: <message>`, the form of the yolo family, and the Bun host client makes it the error's code
     * again; any other message stays as it is.
     * zh-CN: 错误码集合固定的通道 (Bun 宿主桥, docs/inrt-slim/ROADMAP.md D65, P6.25) 上的 [message]: [code] 为 [CODE] 或以 `_` + [CODE]
     * 结尾 (`ERR_AUTOJS6_CAMERA_PACKAGED_APP_UNAVAILABLE`) 时, 消息以 `PACKAGED_APP_UNAVAILABLE: <消息>` 的形式 (yolo 族的形式) 携带错误码,
     * 由 Bun 宿主客户端还原为错误的 code; 其他消息保持原样.
     */
    @JvmStatic
    fun carriedInMessage(code: String?, message: String): String =
        if (code != null && CODED.containsMatchIn(code) && !message.startsWith("$CODE: ")) "$CODE: $message" else message

    private val CODED = Regex("(^|_)$CODE$")

    /**
     * The message for [feature], e.g. `Python scripts: only available in AutoJs6, not in packaged applications.`
     * zh-CN: [feature] 的消息, 例如 `Python 脚本: 只在 AutoJs6 中可用, 打包应用不支持.`
     */
    @JvmStatic
    fun message(feature: PackagedAppFeature): String = message(feature, ::androidText)

    /**
     * [message] with [lookup], which gives the unformatted text of a string resource, or null for the default English.
     * zh-CN: 用 [lookup] 求 [message]: [lookup] 给出字符串资源未格式化的文本, 为 null 时用默认英文.
     */
    internal fun message(feature: PackagedAppFeature, lookup: (Int) -> String?): String {
        val template = lookup(R.string.error_packaged_app_unavailable) ?: TEMPLATE
        return join(String.format(Locale.ROOT, template, text(feature.title, lookup)), feature.alternative?.let { text(it, lookup) })
    }

    /** [text] in the language of the app. zh-CN: 应用语言下的 [text]. */
    @JvmStatic
    fun text(text: PackagedAppText): String = text(text, ::androidText)

    internal fun text(text: PackagedAppText, lookup: (Int) -> String?): String = lookup(text.res) ?: text.english

    /**
     * The two parts of a message: [first], then [alternative] after a space when there is one.
     * zh-CN: 消息的两段: [first], 有 [alternative] 时以空格接在其后.
     */
    @JvmStatic
    fun join(first: String, alternative: String?): String = if (alternative.isNullOrBlank()) first else "$first $alternative"

    /**
     * Throws [PackagedAppUnavailableException] for [feature] in a packaged app ([packaged]); does nothing in AutoJs6.
     * zh-CN: 在打包应用中 ([packaged]) 为 [feature] 抛出 [PackagedAppUnavailableException]; 在 AutoJs6 中什么也不做.
     */
    @JvmStatic
    @JvmOverloads
    fun check(feature: PackagedAppFeature, packaged: Boolean = BuildConfig.isInrt) {
        if (packaged) throw PackagedAppUnavailableException(feature)
    }

    /**
     * [check] for the feature whose script engine is [engineName] ([PackagedAppFeature.engine]); does nothing for the other
     * engines. Called where no engine of that name is registered (`ScriptEngineManager.createEngineOfSourceOrThrow`).
     * zh-CN: 对脚本引擎为 [engineName] 的功能 ([PackagedAppFeature.engine]) 执行 [check]; 其他引擎什么也不做. 在没有登记该名称的引擎时调用
     * (`ScriptEngineManager.createEngineOfSourceOrThrow`).
     */
    @JvmStatic
    @JvmOverloads
    fun checkEngine(engineName: String?, packaged: Boolean = BuildConfig.isInrt) {
        engineName ?: return
        PackagedAppFeature.entries.firstOrNull { it.engine == engineName }?.let { check(it, packaged) }
    }

    private fun androidText(@StringRes res: Int): String? = try {
        GlobalAppContext.get().getString(res)
    } catch (_: RuntimeException) {
        null
    }

}
