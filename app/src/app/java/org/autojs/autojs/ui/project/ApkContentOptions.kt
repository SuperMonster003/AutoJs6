package org.autojs.autojs.ui.project

import org.autojs.autojs.apkbuilder.ApkBuildLibrary
import java.util.Locale

/**
 * The rules behind the "APK contents" section of the build page (docs/inrt-slim/ROADMAP.md P1.5, P2.6, P3.3): which
 * languages are kept, and whether "Runtime DEX compilation" is in `libs`. Pure, for the JVM tests; the page passes the
 * language tags of [org.autojs.autojs.core.pref.Language].
 *
 * zh-CN: 打包页 "打包内容" 一段的规则 (docs/inrt-slim/ROADMAP.md P1.5, P2.6, P3.3): 保留哪些语言, 以及 "运行时 DEX 编译" 是否在
 * `libs` 中. 纯函数, 供 JVM 测试; 语言标签由打包页按 [org.autojs.autojs.core.pref.Language] 传入.
 */
object ApkContentOptions {

    /**
     * Always kept by the APK Builder plugin (the fallback when the system language is not kept), so the page shows it as
     * checked and not changeable. zh-CN: APK Builder 插件始终保留 (系统语言未保留时的回落语言), 因此打包页显示为固定勾选.
     */
    const val FIXED_LOCALE = "en"

    private val CHINESE_ALIASES = mapOf(
        "zh" to "zh-Hans",
        "zh-cn" to "zh-Hans",
        "zh-sg" to "zh-Hans",
        "zh-hans-cn" to "zh-Hans",
        "zh-hk" to "zh-Hant-HK",
        "zh-mo" to "zh-Hant-HK",
        "zh-tw" to "zh-Hant-TW",
    )

    /**
     * The tags of [allTags] checked for the `locales` of project.json: every tag when [projectLocales] is empty (D10:
     * every language is kept), otherwise the listed ones that the page knows (ignoring case, with the common Chinese
     * aliases) plus [FIXED_LOCALE]. Unknown tags are left out; the plugin would ignore them anyway (D14).
     * zh-CN: project.json 的 `locales` 对应勾选 [allTags] 中的哪些标签: [projectLocales] 为空时全部勾选 (D10: 全部保留), 否则勾选所列且
     * 打包页认识的标签 (不区分大小写, 认常见的中文别名), 再加 [FIXED_LOCALE]. 不认识的标签不勾选; 插件本来也会忽略它们 (D14).
     */
    @JvmStatic
    fun checkedLocales(projectLocales: List<String>, allTags: List<String>): Set<String> {
        val listed = projectLocales.mapNotNull { canonicalTag(it, allTags) }.toSet()
        if (listed.isEmpty() && projectLocales.none { it.isNotBlank() }) {
            return allTags.toCollection(LinkedHashSet())
        }
        return allTags.filterTo(LinkedHashSet()) { it in listed || it == FIXED_LOCALE }
    }

    /**
     * The `locales` to write for the [checked] tags: empty (no field) when every tag of [allTags] is checked, otherwise
     * the checked tags plus [FIXED_LOCALE] in the order of [allTags].
     * zh-CN: 勾选 [checked] 时应写入的 `locales`: [allTags] 全部勾选时为空 (不写字段), 否则为所勾选的标签加 [FIXED_LOCALE], 按 [allTags] 的顺序.
     */
    @JvmStatic
    fun localesToWrite(checked: Collection<String>, allTags: List<String>): List<String> {
        val kept = allTags.filter { it in checked || it == FIXED_LOCALE }
        return if (kept.size == allTags.size) emptyList() else kept
    }

    /** Whether [locales] keeps every language (nothing to trim). zh-CN: [locales] 是否为全部保留 (无需裁剪). */
    @JvmStatic
    fun keepsEveryLanguage(locales: List<String>, allTags: List<String>): Boolean =
        localesToWrite(checkedLocales(locales, allTags), allTags).isEmpty()

    private fun canonicalTag(raw: String, allTags: List<String>): String? {
        val text = raw.trim().replace('_', '-')
        if (text.isEmpty()) return null
        allTags.firstOrNull { it.equals(text, ignoreCase = true) }?.let { return it }
        val alias = CHINESE_ALIASES[text.lowercase(Locale.ROOT)] ?: return null
        return allTags.firstOrNull { it == alias }
    }

    @JvmStatic
    fun isRuntimeDexCompilationSelected(libs: List<String>): Boolean =
        libs.any(ApkBuildLibrary.RUNTIME_DEX_COMPILATION::matches)

    /**
     * [libs] with "Runtime DEX compilation" written as its label when [selected], and without any of its spellings
     * otherwise; the other items keep their order.
     * zh-CN: [selected] 时把 "运行时 DEX 编译" 以 label 写入 [libs], 否则去掉它的全部写法; 其余项保持顺序.
     */
    @JvmStatic
    fun withRuntimeDexCompilation(libs: List<String>, selected: Boolean): ArrayList<String> {
        val out = libs.filterNotTo(ArrayList()) { ApkBuildLibrary.RUNTIME_DEX_COMPILATION.matches(it) }
        if (selected) out.add(ApkBuildLibrary.RUNTIME_DEX_COMPILATION.label)
        return out
    }
}
