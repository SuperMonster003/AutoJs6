package org.autojs.autojs.core.plugin.explorer

import org.autojs.plugin.explorer.api.ExplorerActionValues

internal object ExplorerActionMatchingPolicy {

    /**
     * The ids of [packageName]'s [descriptors] that match [targets], with the host rules of official packages applied
     * ([ExplorerPdfActionPolicy], [ExplorerSheetActionPolicy]); the registry uses it for both the menus and the check
     * before a launch. [odsDeclared] tells whether the official sheet plugin serves ods now (plugin roadmap P12.3).
     * zh-CN: [packageName] 的 [descriptors] 中匹配 [targets] 的 id, 并应用官方包的宿主规则 ([ExplorerPdfActionPolicy], [ExplorerSheetActionPolicy]);
     * 注册表在菜单与启动前的复查中都用它. [odsDeclared] 表示官方表格插件当前是否支持 ods (插件路线图 P12.3).
     */
    fun matchingActionIds(
        packageName: String,
        descriptors: List<ExplorerActionDescriptor>,
        targets: List<ExplorerActionTarget>,
        odsDeclared: Boolean = false,
    ): Set<String> {
        val descriptorsById = descriptors.associateBy(ExplorerActionDescriptor::id)
        return matchingActionIds(descriptors, targets).filterTo(linkedSetOf()) { id ->
            descriptorsById[id]?.let {
                ExplorerPdfActionPolicy.allows(packageName, it, targets.size) &&
                    ExplorerSheetActionPolicy.allows(packageName, it, targets, odsDeclared)
            } == true
        }
    }

    fun matchingActionIds(
        descriptors: List<ExplorerActionDescriptor>,
        targets: List<ExplorerActionTarget>,
    ): Set<String> {
        val descriptorsById = descriptors.associateBy(ExplorerActionDescriptor::id)
        return descriptors.mapNotNullTo(linkedSetOf()) { descriptor ->
            val probeTargetId = descriptor.probeForActionId
            when {
                probeTargetId == null && ExplorerActionCatalogPolicy.matches(descriptor, targets) ->
                    descriptor.id
                probeTargetId == null -> null
                targets.size != 1 || targets.single().kind != ExplorerActionValues.TARGET_FILE -> null
                else -> descriptorsById[probeTargetId]
                    ?.takeUnless { target -> ExplorerActionCatalogPolicy.matches(target, targets) }
                    ?.let { descriptor.id }
            }
        }
    }
}
