package org.autojs.autojs.core.plugin.javapackage

import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageCatalog.Entry
import org.autojs.autojs.core.plugin.scriptmodule.ScriptModuleUsageScanner
import java.io.File

/**
 * The exported packages of [PluginJavaPackageCatalog] the scripts of a project name (Java Libraries roadmap P2.1, D15,
 * Q2 = a): the package name on its own or followed by a `.` (`org.apache.commons.lang3.StringUtils`,
 * `Packages.com.fasterxml.jackson.databind.ObjectMapper`), never inside a longer name. A static text scan over the files
 * [ScriptModuleUsageScanner.scripts] reads (encrypted scripts and files over 4 MB skipped): a name in a comment or a string
 * counts too, so the app only takes one plugin more; a name built at run time is missed, and the packaged app then falls
 * back to the installed plugin.
 *
 * zh-CN: 项目脚本中出现的 [PluginJavaPackageCatalog] 导出包 (Java Libraries ROADMAP P2.1, D15, Q2 = a): 包名单独出现或后跟 `.`
 * (`org.apache.commons.lang3.StringUtils`, `Packages.com.fasterxml.jackson.databind.ObjectMapper`), 不计更长名字中的部分.
 * 对 [ScriptModuleUsageScanner.scripts] 读取的文件做静态文本扫描 (跳过加密脚本与超过 4 MB 的文件): 注释或字符串中的名字也算,
 * 只是多带一个插件; 运行时拼接出的名字会漏掉, 打包应用此时回退到已安装的插件.
 */
internal object JavaPackageUsageScanner {

    private val PATTERNS: List<Pair<Entry, Regex>> = PluginJavaPackageCatalog.ENTRIES.map { entry ->
        entry to Regex("""(?<![\w$])${Regex.escape(entry.prefix)}(?![\w$])""")
    }

    /** The entries [text] names, in catalog order. zh-CN: [text] 中出现的登记项, 按登记表顺序. */
    fun scan(text: CharSequence): Set<Entry> =
        PATTERNS.filter { (_, pattern) -> pattern.containsMatchIn(text) }.mapTo(LinkedHashSet()) { it.first }

    /**
     * The entries the scripts of [source] name, in catalog order; [excludedDirs] (canonical) are skipped as in the project
     * archive, and [checkCancelled] runs before each file.
     * zh-CN: [source] 的脚本中出现的登记项, 按登记表顺序; 与项目归档一样跳过 [excludedDirs] (规范路径), 每个文件之前调用 [checkCancelled].
     */
    fun scan(source: File, excludedDirs: List<File> = emptyList(), checkCancelled: () -> Unit = {}): Set<Entry> {
        val found = HashSet<Entry>()
        for (text in ScriptModuleUsageScanner.scripts(source, excludedDirs, checkCancelled)) {
            PATTERNS.forEach { (entry, pattern) -> if (entry !in found && pattern.containsMatchIn(text)) found += entry }
            if (found.size == PATTERNS.size) break
        }
        return PluginJavaPackageCatalog.ENTRIES.filterTo(LinkedHashSet()) { it in found }
    }

}
