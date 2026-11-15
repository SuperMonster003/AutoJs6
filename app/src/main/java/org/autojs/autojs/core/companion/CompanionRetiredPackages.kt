package org.autojs.autojs.core.companion

/**
 * Retired package names of official plugins and the packages that replace them, for the hint of the selection page
 * (appendix C Q18 A: such a plugin is planned as any other, with the replacement named). A copy of `replacements` in
 * `retired-packages.json` of the repository AutoJs6-Official-Plugins-Index (schema 1, 10 names on 2026-11-15); the app
 * does not download that file, and a name missing here only goes without the hint.
 *
 * zh-CN: 官方插件已退役的包名及替代它们的包, 供选择页提示 (附录 C Q18 A: 照常计划, 只写出替代包名). 取自仓库 AutoJs6-Official-Plugins-Index 的
 * `retired-packages.json` 中的 `replacements` (schema 1, 2026-11-15 共 10 个); 应用不下载该文件, 此处没有的包名只是不显示提示.
 */
object CompanionRetiredPackages {

    private const val PREFIX = "io.github.supermonster003.autojs6.plugin."

    @JvmField
    val REPLACEMENTS: Map<String, String> = mapOf(
        "ai.agent" to "three.stove.agent",
        "screencolorpicker" to "three.color.picker",
        "accessibilitycompat" to "three.adapt.a11y",
        "angus.mail" to "three.stamp.mail",
        "videoplayer" to "three.amber.player",
        "readium.epub.reader" to "three.folio.epub",
        "imageviewer" to "three.maple.image",
        "imagetools" to "three.maple.image",
        "archivemanager" to "three.stack.archive",
        "opencc" to "three.hanzi.cc",
    ).entries.associate { (old, new) -> PREFIX + old to PREFIX + new }
}
