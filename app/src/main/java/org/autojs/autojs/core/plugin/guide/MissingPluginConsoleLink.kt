package org.autojs.autojs.core.plugin.guide

import android.content.Context
import android.os.Build
import androidx.core.content.ContextCompat
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.guide.MissingPluginGuideLedger.Plugin
import org.autojs.autojs6.R
import java.util.concurrent.ConcurrentHashMap

/**
 * The console line of the missing plugin guide and its "Install" link (docs/feedback-680/ROADMAP.md P5.4, Q26 B).
 *
 * When no page of this app is in the foreground, [MissingPluginGuide] prints [line] to the global console besides the
 * notification, so the guide is not lost without notification permission. The console finds the line again by its text
 * ([find]) and turns "Install" into a link that opens the plugin install wizard with these plugins selected, the same
 * entry as the dialog's "Install". Finding the line by its text keeps the link working for log entries restored after
 * the system stopped the app in the background (P4.4); a line printed in another app language stays plain text.
 *
 * zh-CN: 缺插件引导的控制台行及其 "去安装" 链接 (docs/feedback-680/ROADMAP.md P5.4, Q26 B).
 *
 * 本应用没有前台页面时, [MissingPluginGuide] 除通知外还把 [line] 打印到全局控制台, 这样没有通知权限时引导也不会丢失.
 * 控制台按文本重新找到这一行 ([find]), 把 "去安装" 变为链接, 打开预选这些插件的插件安装向导, 与对话框的 "去安装" 是同一个入口.
 * 按文本查找使链接对系统在后台结束应用后恢复的日志条目 (P4.4) 同样有效; 以其他应用语言打印的行保持为普通文本.
 */
object MissingPluginConsoleLink {

    private const val TITLE_SEPARATOR = ", "

    private val PLACEHOLDER = Regex("%([12])\\\$s")

    private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

    /**
     * Titles of the plugins guided in this process -> their package names, for titles the catalog does not know.
     * zh-CN: 本进程中引导过的插件标题 -> 包名, 用于目录不认识的标题.
     */
    private val packagesByTitle = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedPattern: Triple<String, String, Regex?>? = null

    /** A found guide line: the range of its "Install" label and the plugins to select. zh-CN: 找到的引导行: "去安装" 标签的范围与要预选的插件. */
    data class Match(val linkStart: Int, val linkEnd: Int, val packageNames: List<String>)

    /**
     * The context whose resources follow the app language, as the script engine service uses for its messages.
     * zh-CN: 资源跟随应用语言的 Context, 与脚本引擎服务输出消息所用的一致.
     */
    fun languageContext(context: Context): Context {
        val app = context.applicationContext ?: context
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) app else ContextCompat.getContextForLanguage(app)
    }

    /** The guide line for [plugins], in the language of [context]. zh-CN: [plugins] 的引导行, 使用 [context] 的语言. */
    fun line(context: Context, plugins: List<Plugin>): String {
        plugins.forEach { packagesByTitle[it.title] = it.packageName }
        return context.getString(
            R.string.text_missing_plugin_guide_console_line,
            plugins.joinToString(TITLE_SEPARATOR) { it.title },
            label(context),
        )
    }

    /** The unformatted guide line of [context]. zh-CN: [context] 的未格式化引导行. */
    fun template(context: Context): String = context.getString(R.string.text_missing_plugin_guide_console_line)

    /** The "Install" label of [context], shared with the dialog. zh-CN: [context] 的 "去安装" 标签, 与对话框共用. */
    fun label(context: Context): String = context.getString(R.string.dialog_button_missing_plugin_guide_install)

    /**
     * Finds the guide line built from [template] with [label] in [text]; null when there is none.
     * zh-CN: 在 [text] 中查找由 [template] 与 [label] 构成的引导行; 没有时为 null.
     */
    fun find(text: String, template: String, label: String): Match? {
        if (label.isEmpty() || !text.contains(label)) return null
        val regex = patternOf(template, label) ?: return null
        val result = regex.find(text) ?: return null
        val titles = result.groups[1] ?: return null
        val link = result.groups[2] ?: return null
        return Match(link.range.first, link.range.last + 1, packagesOf(titles.value))
    }

    /** Opens the plugin install wizard with [packageNames] selected. zh-CN: 打开预选 [packageNames] 的插件安装向导. */
    fun open(context: Context, packageNames: List<String>) = PluginCenterActivity.launchInstallWizard(context, packageNames)

    /**
     * Package names of the plugins listed in [titles]; titles that name no known plugin are left out.
     * zh-CN: [titles] 列出的插件的包名; 不对应已知插件的标题被略去.
     */
    internal fun packagesOf(titles: String): List<String> = titles.split(TITLE_SEPARATOR)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { title ->
            packagesByTitle[title]
                ?: PluginInstallWizardCatalog.entries.firstOrNull { MissingPluginGuide.displayTitle(it.fallbackTitle) == title }?.packageName
                ?: title.takeIf { PACKAGE_NAME.matches(it) }
        }
        .distinct()

    private fun patternOf(template: String, label: String): Regex? {
        cachedPattern?.let { (t, l, regex) -> if (t == template && l == label) return regex }
        val regex = buildPattern(template, label)
        cachedPattern = Triple(template, label, regex)
        return regex
    }

    /**
     * Group 1 is the titles, group 2 the label. Every translation puts the titles (%1$s) before the label (%2$s);
     * a template that does not gets no link.
     * zh-CN: 第 1 组为标题, 第 2 组为标签. 所有译文都把标题 (%1$s) 放在标签 (%2$s) 之前; 不是这样的模板不生成链接.
     */
    private fun buildPattern(template: String, label: String): Regex? {
        val placeholders = PLACEHOLDER.findAll(template).toList()
        if (placeholders.map { it.groupValues[1] } != listOf("1", "2")) return null
        val (titles, link) = placeholders
        return Regex(
            Regex.escape(template.substring(0, titles.range.first)) +
                "(.+?)" +
                Regex.escape(template.substring(titles.range.last + 1, link.range.first)) +
                "(" + Regex.escape(label) + ")" +
                Regex.escape(template.substring(link.range.last + 1)),
        )
    }

}
