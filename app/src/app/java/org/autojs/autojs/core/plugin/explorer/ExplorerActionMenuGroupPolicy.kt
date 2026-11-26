package org.autojs.autojs.core.plugin.explorer

import org.autojs.plugin.explorer.api.ExplorerActionProtocol

/**
 * The first-level menu of a plugin in the file and directory menus (docs/explorer/ROADMAP.md D21 / T24, protocol v27):
 * the plugin names it through the catalog keys `menuGroupLabelResourceName` / `menuGroupLabelFallback` (the same form
 * as an action label), and its file menu actions go into that menu. The keys are read from catalogs of every protocol
 * version, so a plugin may declare them without raising its protocol version; a catalog without them (every catalog
 * before v27) gets a menu named after the plugin. A v27 catalog with file menu actions must declare them
 * ([isLabelMissing]); the host falls back the same way and logs the omission.
 *
 * zh-CN: 插件在文件菜单与目录菜单中的一级菜单 (docs/explorer/ROADMAP.md D21 / T24, 协议 v27): 插件经 catalog 键
 * `menuGroupLabelResourceName` / `menuGroupLabelFallback` (与动作标签同形式) 命名, 其文件菜单动作放在该菜单中. 任何协议版本的
 * catalog 都会读取这两个键, 因此插件可以不提高协议版本就声明它们; 没有这两个键的 catalog (v27 之前的全部 catalog) 得到以插件名命名的
 * 菜单. 注册了文件菜单动作的 v27 catalog 必须声明 ([isLabelMissing]); 宿主同样回退并记录日志.
 */
internal object ExplorerActionMenuGroupPolicy {

    /** The protocol version that defines the keys. zh-CN: 定义这两个键的协议版本. */
    const val PROTOCOL_VERSION = 27

    private val resourceNamePattern = Regex("[a-z][a-z0-9_]*")

    /**
     * The menu name a catalog declares: a string resource of the plugin and the text used when it cannot be read.
     * zh-CN: catalog 声明的菜单名: 插件的字符串资源, 以及无法读取时使用的文本.
     */
    data class Label(val resourceName: String?, val fallback: String?)

    /**
     * The declared label, or null when neither a valid resource name nor a displayable fallback is given.
     * zh-CN: 声明的菜单名; 既没有有效资源名也没有可显示的备用文本时为 null.
     */
    @JvmStatic
    fun label(resourceName: String?, fallback: String?): Label? {
        val name = resourceName?.trim()?.takeIf { resourceNamePattern.matches(it) }
        val text = ExplorerActionCatalogPolicy.sanitizeDisplayText(fallback, ExplorerActionProtocol.MAX_LABEL_LENGTH)
        return if (name == null && text == null) null else Label(name, text)
    }

    /**
     * The title of the menu: the resolved label, else the display name of the plugin, else its package name.
     * zh-CN: 菜单标题: 解析后的菜单名, 否则为插件显示名, 再否则为包名.
     */
    @JvmStatic
    fun title(resolvedLabel: String?, pluginTitle: String?, packageName: String): String =
        ExplorerActionCatalogPolicy.sanitizeDisplayText(resolvedLabel, ExplorerActionProtocol.MAX_LABEL_LENGTH)
            ?: ExplorerActionCatalogPolicy.sanitizeDisplayText(pluginTitle, ExplorerActionProtocol.MAX_LABEL_LENGTH)
            ?: packageName

    /**
     * Whether [descriptor] shows in the file and directory menus: an overflow action, or a primary action the host
     * lists in the menu as well (a read-only archive browsed in the host's own view).
     * zh-CN: [descriptor] 是否出现在文件菜单与目录菜单中: 溢出菜单动作, 或宿主同时列入菜单的主动作 (在宿主自己的视图中浏览的只读压缩包).
     */
    @JvmStatic
    fun isFileMenuAction(descriptor: ExplorerActionDescriptor): Boolean =
        ExplorerActionPolicy.allows(ExplorerSurface.MAIN_FILES, ExplorerActionEntryPoint.OVERFLOW_MENU, descriptor)

    /**
     * Whether a catalog of [protocolVersion] with [descriptors] omits the label it must declare (v27 or later with
     * file menu actions).
     * zh-CN: [protocolVersion] 版本, 含 [descriptors] 的 catalog 是否缺少必须声明的菜单名 (v27 及以后且有文件菜单动作).
     */
    @JvmStatic
    fun isLabelMissing(protocolVersion: Int, descriptors: List<ExplorerActionDescriptor>, label: Label?): Boolean =
        label == null && protocolVersion >= PROTOCOL_VERSION && descriptors.any(::isFileMenuAction)
}
