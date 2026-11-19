package org.autojs.autojs.core.plugin.explorer

import android.content.ComponentName
import org.autojs.autojs.core.plugin.AidlPluginHost

// Formerly in ExplorerActionRegistry.kt; on its own so that it stays with the launchers and output coordinators of
// main when the registry moves to the app flavor (docs/inrt-slim/ROADMAP.md P4.2).
// zh-CN: 原先在 ExplorerActionRegistry.kt 中; 单独成文件, 注册表移到 app 变体后它仍与 main 的启动器和输出协调器在一起
// (docs/inrt-slim/ROADMAP.md P4.2).
//
// Created by Claude (Opus 5.5) on Nov 19, 2026.

internal data class ResolvedExplorerAction(
    val packageName: String,
    val component: ComponentName,
    val actionLabel: String,
    val menuTitle: String,
    val descriptor: ExplorerActionDescriptor,
    val pluginTarget: AidlPluginHost.Discovered,
    /** The display name of the plugin. zh-CN: 插件的显示名. */
    val pluginTitle: String = packageName,
    /**
     * The first-level menu of the plugin in the file and directory menus (D21): its `menuGroupLabel`, else [pluginTitle].
     * zh-CN: 插件在文件菜单与目录菜单中的一级菜单 (D21): 其 `menuGroupLabel`, 否则为 [pluginTitle].
     */
    val menuGroupTitle: String = pluginTitle,
)
