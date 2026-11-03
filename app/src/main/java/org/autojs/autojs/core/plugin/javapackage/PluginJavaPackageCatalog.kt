package org.autojs.autojs.core.plugin.javapackage

/**
 * The Java packages that official plugins took over from AutoJs6 (6.8.0) and export to scripts again: a script that names
 * one of their classes (`net.sourceforge.pinyin4j.PinyinHelper`, `importClass(...)`) gets the class from the installed
 * plugin ([PluginJavaPackages]), or guidance to install it ([PluginJavaPackageMessages]). A plugin exports a package only
 * when the package is listed here for that plugin and declared in the plugin's [META_DATA_EXPORTS], so no plugin can
 * shadow other names.
 *
 * zh-CN: 6.8.0 起由官方插件接管, 并再次导出给脚本的 Java 包: 脚本引用其中的类时 (`net.sourceforge.pinyin4j.PinyinHelper`,
 * `importClass(...)`), 从已安装的插件取得该类 ([PluginJavaPackages]), 或得到安装指引 ([PluginJavaPackageMessages]). 插件只能导出
 * 这里为它登记, 且在其 [META_DATA_EXPORTS] 中声明的包, 因此任何插件都不能遮蔽其他名称.
 */
internal object PluginJavaPackageCatalog {

    /**
     * The plugin [packageName] (Plugin Center [engine], title [title]) exports the Java package [prefix] since its version
     * [minVersionName].
     */
    data class Entry(
        val prefix: String,
        val packageName: String,
        val engine: String,
        val title: String,
        val minVersionName: String,
    )

    /** Application meta-data of a plugin: the Java packages it exports, separated by commas. zh-CN: 插件导出的 Java 包, 以逗号分隔. */
    const val META_DATA_EXPORTS = "org.autojs.plugin.javaPackages.EXPORTS"

    val ENTRIES: List<Entry> = listOf(
        Entry("net.sourceforge.pinyin4j", "io.github.supermonster003.autojs6.plugin.pinyin4j", "pinyin4j", "Pinyin4j", "1.4.0"),
    )

    val PACKAGE_NAMES: Set<String> = ENTRIES.mapTo(LinkedHashSet()) { it.packageName }

    private val byPrefix: Map<String, Entry> = ENTRIES.associateBy { it.prefix }

    /**
     * The entry whose package is [name] or contains it (a class, a nested class or a subpackage), or null. Asked only for
     * names that nothing else had: one map lookup per dot of [name].
     * zh-CN: [name] 所在 (或等于) 的包对应的登记项 (类, 嵌套类或子包), 没有时为 null. 只对其他地方都找不到的名字调用: [name] 每有一个点查一次表.
     */
    fun entryOf(name: String): Entry? {
        byPrefix[name]?.let { return it }
        var end = name.lastIndexOf('.')
        while (end > 0) {
            byPrefix[name.substring(0, end)]?.let { return it }
            end = name.lastIndexOf('.', end - 1)
        }
        return null
    }

    /** The packages of a [META_DATA_EXPORTS] value. zh-CN: [META_DATA_EXPORTS] 取值中的包. */
    fun parseExports(value: String?): Set<String> =
        value?.split(',')?.map { it.trim() }?.filterTo(LinkedHashSet()) { it.isNotEmpty() } ?: emptySet()

}
