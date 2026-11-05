package org.autojs.autojs.core.pref

/**
 * Kinds of deployment items (docs/settings/ROADMAP.md D20, T18): an import step the user confirms before a key is
 * written. The key kinds come from a `SettingKey`; guard (e) of T5 checks that every kind in use has a registered
 * implementation. The plugin kinds (D29 / T27, P16.5) come from a plugin directory of the archive whose official plugin
 * is not installed, or not enabled, on this device: once the item has run, the directory is imported.
 *
 * zh-CN: 部署项种类 (ROADMAP D20, T18): 写入某个键之前需要用户确认的导入步骤. 键的种类由 `SettingKey` 携带; T5 守卫 (e) 检查每个
 * 使用中的种类都有已注册的实现. 插件的种类 (D29 / T27, P16.5) 来自归档中的插件目录, 其官方插件在本机未安装或未启用: 部署项运行后
 * 再导入该目录.
 */
enum class DeploymentKind {

    /** `key_working_directory`: create the target directory when it does not exist (appendix C Q1). */
    CREATE_DIRECTORY,

    /** `key_ace_editor_font`: download and apply the editor font when it is not installed (appendix C Q2). */
    DOWNLOAD_EDITOR_FONT,

    /** A plugin directory whose official plugin is not installed: install it through the plugin center (D29 / T27). */
    INSTALL_PLUGIN,

    /** A plugin directory whose official plugin is installed but not enabled: enable it in the plugin center (D29 / T27). */
    ENABLE_PLUGIN,
}
