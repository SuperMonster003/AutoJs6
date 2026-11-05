package org.autojs.autojs.core.plugin.javapackage

/**
 * The Java packages of the libraries AutoJs6 included before 6.8.0. An [Entry] is a package an official plugin took over
 * and exports to scripts again: a script that names one of its classes (`net.sourceforge.pinyin4j.PinyinHelper`,
 * `importClass(...)`) gets the class from the installed plugin ([PluginJavaPackages]), or guidance to install it
 * ([PluginJavaPackageMessages]). A plugin exports a package only when the package is listed here for that plugin and
 * declared in the plugin's [META_DATA_EXPORTS], so no plugin can shadow other names. A [Retired] package is exported by no
 * plugin: its classes are never loaded, and a script that names one is told that the library is gone and what replaces it.
 *
 * zh-CN: AutoJs6 在 6.8.0 之前内置的库的 Java 包. [Entry] 是由官方插件接管, 并再次导出给脚本的包: 脚本引用其中的类时
 * (`net.sourceforge.pinyin4j.PinyinHelper`, `importClass(...)`), 从已安装的插件取得该类 ([PluginJavaPackages]), 或得到安装指引
 * ([PluginJavaPackageMessages]). 插件只能导出这里为它登记, 且在其 [META_DATA_EXPORTS] 中声明的包, 因此任何插件都不能遮蔽其他名称.
 * [Retired] 是没有插件导出的包: 其中的类从不加载, 脚本引用时只得知该库已不再内置, 以及替代它的模块.
 */
internal object PluginJavaPackageCatalog {

    /** A package of the catalog. zh-CN: 登记表中的一个包. */
    sealed interface Item {
        val prefix: String
    }

    /**
     * The plugin [packageName] (Plugin Center [engine], title [title]) exports the Java package [prefix] since its version
     * [minVersionName].
     */
    data class Entry(
        override val prefix: String,
        val packageName: String,
        val engine: String,
        val title: String,
        val minVersionName: String,
    ) : Item

    /**
     * The Java package [prefix] of [library], which AutoJs6 no longer includes; the script modules [modules], provided by the
     * plugins [plugins] (titles, in the same order), replace it, or nothing does when they are empty.
     * zh-CN: [library] 的 Java 包 [prefix], AutoJs6 已不再内置; 由插件 [plugins] (标题, 顺序相同) 提供的脚本模块 [modules] 替代它,
     * 两者为空时没有替代.
     */
    data class Retired(
        override val prefix: String,
        val library: String,
        val modules: List<String> = emptyList(),
        val plugins: List<String> = emptyList(),
    ) : Item

    /** Application meta-data of a plugin: the Java packages it exports, separated by commas. zh-CN: 插件导出的 Java 包, 以逗号分隔. */
    const val META_DATA_EXPORTS = "org.autojs.plugin.javaPackages.EXPORTS"

    val ENTRIES: List<Entry> = listOf(
        Entry("net.sourceforge.pinyin4j", "io.github.supermonster003.autojs6.plugin.pinyin4j", "pinyin4j", "Pinyin4j", "1.4.0"),
        Entry("org.apache.commons.lang3", "io.github.supermonster003.autojs6.plugin.java.libraries", "java-libraries", "Java Libraries", "1.0.0"),
        Entry("org.apache.commons.io", "io.github.supermonster003.autojs6.plugin.java.libraries", "java-libraries", "Java Libraries", "1.0.0"),
        Entry("com.fasterxml.jackson", "io.github.supermonster003.autojs6.plugin.java.libraries", "java-libraries", "Java Libraries", "1.0.0"),
    )

    // The libraries removed in 6.8.0 whose packages the host no longer has (a package it still has never gets here).
    // zh-CN: 6.8.0 移除且宿主中已不存在其包的库 (宿主仍有的包不会走到这里).
    val RETIRED: List<Retired> = listOf(
        Retired("com.zqc.opencc", "OpenCC (android-opencc)", listOf("opencc"), listOf("3-Hanzi CC")),
        Retired("com.google.mlkit.vision.barcode", "ML Kit Barcode Scanning", listOf("barcode"), listOf("ML Kit Barcode")),
        Retired("com.google.mlkit.vision.text", "ML Kit Text Recognition", listOf("ocr"), listOf("ML Kit OCR (Chinese)")),
        Retired("com.google.mlkit", "ML Kit", listOf("ocr", "barcode"), listOf("ML Kit OCR (Chinese)", "ML Kit Barcode")),
        Retired("javax.mail", "JavaMail", listOf("mail"), listOf("3-Stamp Mail")),
        Retired("javax.activation", "JavaMail", listOf("mail"), listOf("3-Stamp Mail")),
        Retired("com.sun.mail", "JavaMail", listOf("mail"), listOf("3-Stamp Mail")),
        Retired("com.huaban.analysis.jieba", "Jieba Analysis"),
        Retired("com.ibm.icu", "ICU4J"),
        Retired("org.apache.log4j", "Log4j"),
        Retired("de.mindpipe.android.logging.log4j", "Android Logging Log4j"),
        Retired("com.vladsch.flexmark", "Flexmark"),
        Retired("org.kohsuke.github", "GitHub API"),
        Retired("com.jaredrummler.android.device", "Android Device Names"),
        Retired("org.spongycastle", "Spongy Castle"),
    )

    val PACKAGE_NAMES: Set<String> = ENTRIES.mapTo(LinkedHashSet()) { it.packageName }

    private val byPrefix: Map<String, Item> = (ENTRIES + RETIRED).associateBy { it.prefix }

    /**
     * The item whose package is [name] or contains it (a class, a nested class or a subpackage), the longest such package
     * first, or null. Asked only for names that nothing else had: one map lookup per dot of [name].
     * zh-CN: [name] 所在 (或等于) 的包对应的登记项 (类, 嵌套类或子包), 优先取最长的包, 没有时为 null. 只对其他地方都找不到的名字调用:
     * [name] 每有一个点查一次表.
     */
    fun itemOf(name: String): Item? {
        byPrefix[name]?.let { return it }
        var end = name.lastIndexOf('.')
        while (end > 0) {
            byPrefix[name.substring(0, end)]?.let { return it }
            end = name.lastIndexOf('.', end - 1)
        }
        return null
    }

    /** The exported package of [name] (see [itemOf]), or null. zh-CN: [name] 所在的导出包 (见 [itemOf]), 没有时为 null. */
    fun entryOf(name: String): Entry? = itemOf(name) as? Entry

    /** The retired package of [name] (see [itemOf]), or null. zh-CN: [name] 所在的已不再内置的包 (见 [itemOf]), 没有时为 null. */
    fun retiredOf(name: String): Retired? = itemOf(name) as? Retired

    /** The packages of a [META_DATA_EXPORTS] value. zh-CN: [META_DATA_EXPORTS] 取值中的包. */
    fun parseExports(value: String?): Set<String> =
        value?.split(',')?.map { it.trim() }?.filterTo(LinkedHashSet()) { it.isNotEmpty() } ?: emptySet()

}
