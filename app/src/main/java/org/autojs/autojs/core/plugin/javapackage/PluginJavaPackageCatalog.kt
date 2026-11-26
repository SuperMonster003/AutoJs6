package org.autojs.autojs.core.plugin.javapackage

import org.autojs.autojs.runtime.exception.PackagedAppText
import org.autojs.autojs6.R

/**
 * The Java packages of the libraries AutoJs6 included before 6.8.0. An [Entry] is a package an official plugin took over
 * and exports to scripts again: a script that names one of its classes (`net.sourceforge.pinyin4j.PinyinHelper`,
 * `importClass(...)`) gets the class from the installed plugin ([PluginJavaPackages]), or guidance to install it
 * ([PluginJavaPackageMessages]). A plugin exports a package only when the package is listed here for that plugin and
 * declared in the plugin's [META_DATA_EXPORTS], so no plugin can shadow other names. A [Retired] package is exported by no
 * plugin: its classes are never loaded, and a script that names one is told that the library is gone and what replaces it.
 * A [HostOnly] package is one AutoJs6 includes and its packaged apps do not (docs/inrt-slim/ROADMAP.md D43, D44): AutoJs6
 * finds its classes before it gets here, and a packaged app that names one is told that the library is only available in
 * AutoJs6, with an alternative when there is one.
 *
 * zh-CN: AutoJs6 在 6.8.0 之前内置的库的 Java 包. [Entry] 是由官方插件接管, 并再次导出给脚本的包: 脚本引用其中的类时
 * (`net.sourceforge.pinyin4j.PinyinHelper`, `importClass(...)`), 从已安装的插件取得该类 ([PluginJavaPackages]), 或得到安装指引
 * ([PluginJavaPackageMessages]). 插件只能导出这里为它登记, 且在其 [META_DATA_EXPORTS] 中声明的包, 因此任何插件都不能遮蔽其他名称.
 * [Retired] 是没有插件导出的包: 其中的类从不加载, 脚本引用时只得知该库已不再内置, 以及替代它的模块.
 * [HostOnly] 是 AutoJs6 包含而打包应用不包含的包 (docs/inrt-slim/ROADMAP.md D43, D44): AutoJs6 在走到这里之前就找到了其中的类,
 * 打包应用引用其中的类时得知该库只在 AutoJs6 中可用, 有替代办法时一并给出.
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

    /**
     * The Java package [prefix] of [library], which AutoJs6 includes and its packaged apps do not (inrt-slim D43, D44); a
     * packaged app that names one of its classes gets "only available in AutoJs6" and [alternative], the suggestion of what to
     * do instead, when there is one (docs/inrt-slim/ROADMAP.md P6.10).
     * zh-CN: [library] 的 Java 包 [prefix], AutoJs6 包含而打包应用不包含 (inrt-slim D43, D44); 打包应用引用其中的类时得到 "只在
     * AutoJs6 中可用", 有替代办法时再接上 [alternative] (docs/inrt-slim/ROADMAP.md P6.10).
     */
    data class HostOnly(
        override val prefix: String,
        val library: String,
        val alternative: PackagedAppText? = null,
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

    // The libraries that only the app flavor depends on since inrt-slim P6.9 (app/build.gradle.kts "appImplementation"): the
    // packaged apps do not include them. A library moved to the app flavor later gets its packages here as well, and its
    // packages go to tools/size/inrt-excluded-packages.txt (the gate that inrt does not reference them).
    // zh-CN: inrt-slim P6.9 起只有 app 风味依赖的库 (app/build.gradle.kts 的 "appImplementation"), 打包应用不包含它们. 之后移到 app 风味的库
    // 同样在这里登记其包, 并把包写进 tools/size/inrt-excluded-packages.txt (inrt 不引用它们的门禁).
    val HOST_ONLY: List<HostOnly> = listOf(
        HostOnly("com.google.zxing", "ZXing", PackagedAppText(R.string.text_packaged_app_alternative_zxing, ZXING_ALTERNATIVE)),
        HostOnly("com.google.zxing.client.android", "ZXing Android Embedded"),
        HostOnly("com.google.zxing.integration.android", "ZXing Android Embedded"),
        HostOnly("com.journeyapps.barcodescanner", "ZXing Android Embedded"),
        HostOnly("de.psdev.licensesdialog", "LicensesDialog"),
        HostOnly("org.jdeferred", "JDeferred"),
        HostOnly("com.jaredrummler.android.colorpicker", "ColorPicker"),
        HostOnly("com.jaredrummler.android.widget", "AnimatedSvgView"),
        HostOnly("com.jaredrummler.android.animatedsvgview", "AnimatedSvgView"),
        HostOnly("com.wdullaer.materialdatetimepicker", "Material Date Time Picker"),
        HostOnly("com.android.apksig", "apksig"),
        HostOnly("com.mcal.apksigner", "ApkSigner keystore reader"),
        HostOnly("io.noties.markwon", "Markwon"),
        HostOnly("io.noties.prism4j", "Prism4j"),
        HostOnly("org.commonmark", "CommonMark"),
        HostOnly("retrofit2", "Retrofit"),
    )

    val PACKAGE_NAMES: Set<String> = ENTRIES.mapTo(LinkedHashSet()) { it.packageName }

    private val byPrefix: Map<String, Item> = (ENTRIES + RETIRED + HOST_ONLY).associateBy { it.prefix }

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

    /**
     * The package of [name] that packaged apps do not include (see [itemOf]), or null.
     * zh-CN: [name] 所在的打包应用不包含的包 (见 [itemOf]), 没有时为 null.
     */
    fun hostOnlyOf(name: String): HostOnly? = itemOf(name) as? HostOnly

    /** The packages of a [META_DATA_EXPORTS] value. zh-CN: [META_DATA_EXPORTS] 取值中的包. */
    fun parseExports(value: String?): Set<String> =
        value?.split(',')?.map { it.trim() }?.filterTo(LinkedHashSet()) { it.isNotEmpty() } ?: emptySet()

    /** The default English of `text_packaged_app_alternative_zxing`. zh-CN: `text_packaged_app_alternative_zxing` 的默认英文. */
    internal const val ZXING_ALTERNATIVE = "To use ZXing, put its core jar (com.google.zxing:core) in the project and load it with runtime.loadJar: jars in the project are converted to DEX when the app is packaged."

}
