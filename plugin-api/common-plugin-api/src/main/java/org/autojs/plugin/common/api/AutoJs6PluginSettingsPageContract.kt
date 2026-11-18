package org.autojs.plugin.common.api

/**
 * "Open the plugin settings page of AutoJs6" for a plugin (plugin-center roadmap T58, P17.4): a plugin with a settings page
 * of its own offers a way back to the settings page AutoJs6 keeps for it (auto check for updates, release history, about
 * and the rest). Available from AutoJs6 6.8.1; the literals are frozen.
 *
 * Start an Activity with [ACTION_PLUGIN_SETTINGS] in package [HOST_PACKAGE_NAME] and the plugin's own package name in
 * [EXTRA_PACKAGE_NAME], from an Activity and without `FLAG_ACTIVITY_NEW_TASK`, so the page opens in the caller's task. The
 * entry is protected by [PLUGIN_PERMISSION] (signature level), so only packages signed like the host can start it. The host
 * opens the page only for a package it recognizes as an installed plugin and takes the title, the source and the rest from
 * its own records; it reads no other extra, component or page. When the settings page of that plugin is already open in
 * the same task (the plugin page was opened from it), the host returns to it instead of stacking another one, and the
 * pages above it close. A caller using `startActivityForResult` gets `RESULT_OK`, or `RESULT_CANCELED` with [EXTRA_ERROR].
 * Resolve the action first (`PackageManager.resolveActivity` with `setPackage(HOST_PACKAGE_NAME)`, and declare
 * `<queries><package android:name="org.autojs.autojs6" /></queries>`): AutoJs6 6.8.0 and earlier have no such entry, and
 * the plugin should then leave its menu item out.
 *
 * zh-CN: 插件 "打开 AutoJs6 的插件设置页" (plugin-center 路线图 T58, P17.4): 有自定义设置页的插件提供回到 AutoJs6 为它保留的通用设置页 (自动检查更新,
 * 发行历史, 关于等) 的入口. AutoJs6 6.8.1 起可用, 这些字面值已冻结.
 * 以 [ACTION_PLUGIN_SETTINGS] 启动 [HOST_PACKAGE_NAME] 包内的 Activity, [EXTRA_PACKAGE_NAME] 为插件自己的包名; 从 Activity 启动且不加
 * `FLAG_ACTIVITY_NEW_TASK`, 使页面在调用方的任务中打开. 入口受 signature 级的 [PLUGIN_PERMISSION] 保护, 只有与宿主同签名的包能启动.
 * 宿主只为它识别为已安装插件的包打开页面, 标题, 来源等由宿主按自己的记录取得; 不读取其他 extra, 组件或页面. 同一任务中已打开该插件的设置页时
 * (插件页面就是从它打开的), 宿主回到那一页而不再叠加新页, 其上的页面关闭. 用 `startActivityForResult` 调用时得到 `RESULT_OK`,
 * 或带 [EXTRA_ERROR] 的 `RESULT_CANCELED`. 先解析该 action (`PackageManager.resolveActivity` 并 `setPackage(HOST_PACKAGE_NAME)`, 清单声明
 * `<queries><package android:name="org.autojs.autojs6" /></queries>`): AutoJs6 6.8.0 及更早没有此入口, 此时插件不显示相应菜单项.
 */
object AutoJs6PluginSettingsPageContract {

    const val HOST_PACKAGE_NAME = "org.autojs.autojs6"

    const val ACTION_PLUGIN_SETTINGS = "org.autojs.autojs6.action.PLUGIN_SETTINGS"

    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"

    /** The package name of the plugin whose settings page opens (String). zh-CN: 要打开其设置页的插件包名 (String). */
    const val EXTRA_PACKAGE_NAME = "packageName"

    /** Error code in the result Intent of a refused request. zh-CN: 被拒绝时结果 Intent 中的错误码. */
    const val EXTRA_ERROR = "error"

    /**
     * [EXTRA_PACKAGE_NAME] is missing, not a String or not a package name (for example a component name).
     * zh-CN: [EXTRA_PACKAGE_NAME] 缺失, 不是 String 或不是包名 (例如组件名).
     */
    const val ERROR_INVALID_REQUEST = "INVALID_REQUEST"

    /**
     * The package is not installed, or AutoJs6 does not recognize it as a plugin.
     * zh-CN: 该包未安装, 或 AutoJs6 不认为它是插件.
     */
    const val ERROR_NOT_A_PLUGIN = "NOT_A_PLUGIN"
}
