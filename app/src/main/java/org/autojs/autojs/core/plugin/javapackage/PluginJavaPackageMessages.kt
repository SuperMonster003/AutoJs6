package org.autojs.autojs.core.plugin.javapackage

import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.plugin.guide.MissingPluginGuide
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Reason
import org.autojs.autojs.runtime.exception.PackagedAppUnavailable
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R

/**
 * The install and enable guidance for a class of [PluginJavaPackageCatalog] that cannot be loaded now, the notice for a
 * class of a retired package with the modules that replace it, and in a packaged app the notice for a class of a library
 * only AutoJs6 includes (inrt-slim D43, D44), from the host's string resources
 * (`strings_plugin_java_packages.xml`, 10 languages); without an Android context (JVM tests) the English text of the default
 * resources, which `PluginJavaPackageMessagesTest` keeps equal to them.
 *
 * Rhino gives a script no error where it names such a class: the name becomes a Java package, and the script fails where
 * it calls or constructs it, or passes it to `importClass`. Constructing and `importClass` name the package
 * (`[JavaPackage <name>]`); calling a method of it (`<method> is not a function, it is object.`) and a name looked up in an
 * imported package (`"<name>" is not defined.`) name only the last part, which [PluginJavaPackages.recentMisses] completes.
 * [forError] reads the error a script ended with once; the lookups before it only keep the names they missed.
 *
 * zh-CN: [PluginJavaPackageCatalog] 中当前不能加载的类的安装与启用指引, 已不再内置的包中的类的说明与替代模块, 以及打包应用中只有 AutoJs6
 * 包含的库的类的说明 (inrt-slim D43, D44), 取自宿主字符串资源 (`strings_plugin_java_packages.xml`,
 * 10 种语言); 没有 Android Context 时 (JVM 测试) 用默认资源的英文文本, 由 PluginJavaPackageMessagesTest 保证一致.
 * 脚本引用这类名字时 Rhino 并不报错: 名字成为一个 Java 包, 脚本在调用, 构造它或把它传给 `importClass` 时才失败. 构造与 `importClass`
 * 的消息带有包名 (`[JavaPackage <name>]`); 调用其方法 (`<method> is not a function, it is object.`) 与在导入的包中查找名字
 * (`"<name>" is not defined.`) 的消息只有最后一段, 由 [PluginJavaPackages.recentMisses] 补全. [forError] 只在脚本因错误结束时读一次
 * 错误消息, 之前的查找只记下未找到的名字.
 */
internal object PluginJavaPackageMessages {

    private const val MARK = "[JavaPackage "

    private const val MAX_CAUSES = 8

    // After a method called on a package: the property name, or the whole reference when the name is compiled into it.
    // zh-CN: 在包上调用的方法之后: 属性名, 或编译进名字的整个引用.
    private const val CALLED = " is not a function, it is object."

    // After a name an imported package does not have, in double quotes.
    // zh-CN: 导入的包中没有的名字 (双引号内) 之后.
    private const val UNDEFINED = "\" is not defined."

    /**
     * The guidance for [error], the error a script ended with, when its message or the message of a cause names a package
     * of the catalog whose plugin cannot be used now, or a retired package; otherwise null.
     * zh-CN: 脚本以 [error] 结束时的指引: 其消息 (或原因的消息) 提到登记表中插件当前不能使用的包, 或已不再内置的包; 否则为 null.
     */
    @JvmStatic
    @JvmOverloads
    fun forError(
        error: Throwable,
        unavailable: (String) -> Pair<PluginJavaPackageCatalog.Entry, Reason>? = PluginJavaPackages::unavailable,
        retiredOf: (String) -> PluginJavaPackageCatalog.Retired? = PluginJavaPackageCatalog::retiredOf,
        hostOnlyOf: (String) -> PluginJavaPackageCatalog.HostOnly? = PluginJavaPackageCatalog::hostOnlyOf,
        misses: () -> List<String> = PluginJavaPackages::recentMisses,
    ): String? {
        var current: Throwable? = error
        repeat(MAX_CAUSES) {
            val throwable = current ?: return null
            throwable.message?.let { message -> forMessage(message, unavailable, retiredOf, hostOnlyOf, misses)?.let { return it } }
            current = throwable.cause?.takeIf { it !== throwable }
        }
        return null
    }

    /**
     * [forError] for the run [runKey]; when the guidance is about a plugin that is not installed, also reports that plugin
     * to [MissingPluginGuide] (docs/feedback-680/ROADMAP.md P5.1).
     * zh-CN: 为运行 [runKey] 求 [forError]; 指引针对的是未安装的插件时, 同时把该插件上报给 [MissingPluginGuide] (docs/feedback-680/ROADMAP.md P5.1).
     */
    @JvmStatic
    fun forErrorOfRun(error: Throwable, runKey: Any?): String? {
        var missing: PluginJavaPackageCatalog.Entry? = null
        val guidance = forError(error, unavailable = { name ->
            PluginJavaPackages.unavailable(name)?.also { (entry, reason) ->
                if (reason == Reason.NOT_INSTALLED && missing == null) missing = entry
            }
        })
        val entry = missing
        if (guidance != null && entry != null && runKey != null) {
            MissingPluginGuide.report(runKey, listOf(MissingPluginGuide.plugin(entry.packageName, entry.title)))
        }
        return guidance
    }

    /**
     * The guidance for the first `[JavaPackage <name>]` of [message] that [unavailable], [retiredOf] or (in a packaged app)
     * [hostOnlyOf] answers; without one,
     * for the newest of [misses] the method or name of [message] completes: the class of a method called on a package, or
     * the name looked up in an imported package.
     * zh-CN: [message] 中第一个 [unavailable], [retiredOf] 或 (打包应用中) [hostOnlyOf] 有结果的 `[JavaPackage <name>]` 的指引; 没有时, 取 [misses] 中能补全
     * [message] 里方法或名字的最新一项: 在包上调用的方法所属的类, 或在导入的包中查找的名字.
     */
    internal fun forMessage(
        message: String,
        unavailable: (String) -> Pair<PluginJavaPackageCatalog.Entry, Reason>? = PluginJavaPackages::unavailable,
        retiredOf: (String) -> PluginJavaPackageCatalog.Retired? = PluginJavaPackageCatalog::retiredOf,
        hostOnlyOf: (String) -> PluginJavaPackageCatalog.HostOnly? = PluginJavaPackageCatalog::hostOnlyOf,
        misses: () -> List<String> = PluginJavaPackages::recentMisses,
    ): String? {
        var start = message.indexOf(MARK)
        while (start >= 0) {
            val end = message.indexOf(']', start + MARK.length)
            if (end < 0) return null
            val name = message.substring(start + MARK.length, end)
            guidance(name, unavailable, retiredOf, hostOnlyOf)?.let { return it }
            start = message.indexOf(MARK, end)
        }
        val called = nameBefore(message, message.indexOf(CALLED), dots = true)?.substringAfterLast('.')?.takeIf { it.isNotEmpty() }
        val undefined = if (called != null) null else message.indexOf(UNDEFINED).let { end ->
            nameBefore(message, end, dots = false)?.takeIf { end > it.length && message[end - it.length - 1] == '"' }
        }
        val last = called ?: undefined ?: return null
        val missed = misses().lastOrNull { it.endsWith(".$last") } ?: return null
        val name = if (called != null) missed.substringBeforeLast('.') else missed
        return guidance(name, unavailable, retiredOf, hostOnlyOf)
    }

    private fun guidance(
        name: String,
        unavailable: (String) -> Pair<PluginJavaPackageCatalog.Entry, Reason>?,
        retiredOf: (String) -> PluginJavaPackageCatalog.Retired?,
        hostOnlyOf: (String) -> PluginJavaPackageCatalog.HostOnly?,
    ): String? = unavailable(name)?.let { (entry, reason) -> unavailable(name, entry, reason) }
        ?: retiredOf(name)?.let { retired(name, it) }
        ?: hostOnlyOf(name)?.let { hostOnly(name, it) }

    /** The name (letters, digits, `_`, `$`, and `.` with [dots]) that ends at [end] of [message], or null when [end] < 1. */
    private fun nameBefore(message: String, end: Int, dots: Boolean): String? {
        if (end < 1) return null
        var start = end
        while (start > 0 && message[start - 1].let { it.isLetterOrDigit() || it == '_' || it == '$' || dots && it == '.' }) start--
        return if (start < end) message.substring(start, end) else null
    }

    /**
     * The message for the class [name] of [entry] that cannot be loaded for [reason]. A [packaged] app has no Plugin center,
     * so it gets one message for its user.
     * zh-CN: [entry] 中的类 [name] 因 [reason] 不能加载时的消息. 打包应用 ([packaged]) 没有插件中心, 改用一条面向使用者的消息.
     */
    fun unavailable(name: String, entry: PluginJavaPackageCatalog.Entry, reason: Reason, packaged: Boolean = BuildConfig.isInrt): String {
        val (resource, fallback) = when {
            packaged -> R.string.error_plugin_java_package_packaged to PACKAGED
            reason == Reason.NOT_INSTALLED -> R.string.error_plugin_java_package_not_installed to NOT_INSTALLED
            reason == Reason.UNAUTHORIZED -> R.string.error_plugin_java_package_not_authorized to UNAUTHORIZED
            reason == Reason.PLUGIN_DISABLED -> R.string.error_plugin_java_package_plugin_disabled to PLUGIN_DISABLED
            else -> R.string.error_plugin_java_package_incompatible to INCOMPATIBLE
        }
        return format(resource, fallback, name, entry.title, entry.minVersionName)
    }

    /**
     * The message for the class [name] of the retired package [item], with the modules that replace it. A [packaged] app has
     * no Plugin center, so it gets only the first sentence.
     * zh-CN: 已不再内置的包 [item] 中的类 [name] 的消息, 附替代它的模块. 打包应用 ([packaged]) 没有插件中心, 只给第一句.
     */
    fun retired(name: String, item: PluginJavaPackageCatalog.Retired, packaged: Boolean = BuildConfig.isInrt): String {
        if (packaged || item.modules.isEmpty()) {
            return format(R.string.error_plugin_java_package_retired, RETIRED, name, item.library)
        }
        val modules = item.modules.joinToString(" / ")
        val plugins = item.plugins.joinToString(" / ") { "\"$it\"" }
        return format(R.string.error_plugin_java_package_retired_replaced, RETIRED_REPLACED, name, item.library, modules, plugins)
    }

    /**
     * The message for the class [name] of [item], a library that AutoJs6 includes and packaged apps do not (inrt-slim D43,
     * D44, P6.10), followed by its alternative when there is one; null in AutoJs6 itself ([packaged] false), which has the
     * library: a name of it missing there is a name the library does not have.
     * zh-CN: [item] 中的类 [name] 的消息: 该库 AutoJs6 包含而打包应用不包含 (inrt-slim D43, D44, P6.10), 有替代办法时接在其后; 在 AutoJs6
     * 中 ([packaged] 为 false) 为 null: AutoJs6 带有该库, 找不到的名字是该库本来就没有的名字.
     */
    fun hostOnly(name: String, item: PluginJavaPackageCatalog.HostOnly, packaged: Boolean = BuildConfig.isInrt): String? {
        if (!packaged) return null
        return PackagedAppUnavailable.join(
            format(R.string.error_plugin_java_package_host_only, HOST_ONLY, name, item.library),
            item.alternative?.let { PackagedAppUnavailable.text(it) },
        )
    }

    private fun format(resource: Int, fallback: String, vararg args: String): String = try {
        GlobalAppContext.get().getString(resource, *args)
    } catch (_: RuntimeException) {
        String.format(java.util.Locale.ROOT, fallback, *args)
    }

    internal const val NOT_INSTALLED = "The Java class %1\$s is provided by the official plugin \"%2\$s\", which is not installed. Install the plugin in AutoJs6 > Plugin center."
    internal const val UNAUTHORIZED = "The Java class %1\$s is provided by the plugin \"%2\$s\", which is not authorized. Authorize the plugin in AutoJs6 > Plugin center."
    internal const val PLUGIN_DISABLED = "The Java class %1\$s is provided by the plugin \"%2\$s\", which is disabled. Enable the plugin in AutoJs6 > Plugin center."
    internal const val INCOMPATIBLE = "The Java class %1\$s is provided by the official plugin \"%2\$s\", but the installed version does not export it. Update the plugin to %3\$s or later in AutoJs6 > Plugin center."
    internal const val PACKAGED = "The Java class %1\$s is provided by the official plugin \"%2\$s\". Install and enable the plugin (%3\$s or later) on this device."
    internal const val RETIRED = "The Java class %1\$s belongs to %2\$s, which AutoJs6 no longer includes since 6.8.0."
    internal const val HOST_ONLY = "The Java class %1\$s belongs to %2\$s, which is only available in AutoJs6, not in packaged applications."
    internal const val RETIRED_REPLACED = "The Java class %1\$s belongs to %2\$s, which AutoJs6 no longer includes since 6.8.0. Use the %3\$s module instead, provided by the plugin %4\$s (AutoJs6 > Plugin center)."

}
