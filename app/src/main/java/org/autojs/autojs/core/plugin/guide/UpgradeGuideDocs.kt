package org.autojs.autojs.core.plugin.guide

import android.content.Context
import org.autojs.autojs.HostUi

/**
 * The documentation page "Upgrading from 6.7 to 6.8" (docs/feedback-680/ROADMAP.md P5.2 / P5.3), opened from the Plugin
 * center menu and the options of the plugin install wizard. Until the page is published (online documentation, and the
 * Offline Docs plugin after its next sync) the link reaches a missing page.
 *
 * zh-CN: 文档页 "从 6.7 升级到 6.8" (docs/feedback-680/ROADMAP.md P5.2 / P5.3), 从插件中心菜单与插件安装向导的选项打开. 页面发布
 * (在线文档, 以及下次同步后的离线文档插件) 之前, 链接指向的页面不存在.
 */
object UpgradeGuideDocs {

    const val DOCS_URL_SUFFIX = "upgradeTo68.html"

    @JvmStatic
    fun open(context: Context) {
        HostUi.delegate.openDocumentation(context, DOCS_URL_SUFFIX)
    }

}
