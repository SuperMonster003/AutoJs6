package org.autojs.autojs.core.accessibility

/**
 * The toast shown with the accessibility settings page names the entry to turn on by the label it
 * is listed under there, which is the label of the running app: a packaged app lists its own service
 * under its own name, while its app_name resource stays "AutoJs6" (feedback-680 P16.3).
 *
 * zh-CN: 打开无障碍设置页时的 toast 按服务在列表里显示的名称 (即当前应用的标签) 提示要开启哪一项:
 * 打包应用的服务列在打包应用自己的名称下, 而它的 app_name 资源仍是 "AutoJs6" (feedback-680 P16.3).
 */
object A11ySettingsGuideMessage {

    @JvmStatic
    fun of(pleaseChoose: String, appLabel: CharSequence?, fallbackName: String): String {
        val name = appLabel?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackName
        return "$pleaseChoose $name"
    }

}
