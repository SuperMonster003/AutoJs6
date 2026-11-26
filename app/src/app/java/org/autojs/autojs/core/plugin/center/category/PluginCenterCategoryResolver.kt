package org.autojs.autojs.core.plugin.center.category

import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory

/**
 * Category of a Plugin Center row. The built-in catalog of the install wizard is the only source (plugin-center
 * roadmap T14): an official row takes the category the catalog gives its package, a third-party row and a package the
 * catalog does not know (an unlisted official plugin, a legacy SDK plugin without an index entry) belong to
 * [PluginInstallWizardCategory.OTHERS].
 *
 * zh-CN: 插件中心条目的分类. 安装向导的内置目录是唯一来源 (plugin-center roadmap T14): 官方条目取目录为其包名给出的分类,
 * 第三方条目与目录不认识的包 (未收录的官方插件, 没有索引条目的旧 SDK 插件) 归入 [PluginInstallWizardCategory.OTHERS].
 */
object PluginCenterCategoryResolver {

    fun categoryOf(packageName: String, source: PluginIndexSource): PluginInstallWizardCategory = when (source) {
        PluginIndexSource.THIRD_PARTY -> PluginInstallWizardCategory.OTHERS
        PluginIndexSource.OFFICIAL -> PluginInstallWizardCatalog.find(packageName)?.category ?: PluginInstallWizardCategory.OTHERS
    }

    fun categoryOf(item: PluginCenterItem): PluginInstallWizardCategory = categoryOf(item.packageName, item.source)

}
