package org.autojs.autojs.core.plugin.center.wizard

// Formerly in PluginInstallWizardDialog.kt; on its own so that this pure rule and its test stay in main when the
// dialog moves to the app flavor (docs/inrt-slim/ROADMAP.md P4.2).
// zh-CN: 原先在 PluginInstallWizardDialog.kt 中; 单独成文件, 对话框移到 app 变体后这条纯规则及其测试仍留在 main
// (docs/inrt-slim/ROADMAP.md P4.2).
//
// Created by Claude (Opus 5.5) on Nov 19, 2026.

/**
 * Width of the plugin install wizard on a wide screen (plugin-center Q59 A): from [WIDE_SCREEN_DP] (the expanded window
 * class) the wizard takes [SCREEN_SHARE] of the screen width up to [MAX_WIDTH_DP], so a 1280dp landscape tablet shows
 * about 3 columns and a 914dp portrait one 2 under "Auto"; narrower screens keep the width of MaterialDialog.
 *
 * zh-CN: 宽屏上插件安装向导的宽度 (plugin-center Q59 A): 屏幕宽度达到 [WIDE_SCREEN_DP] (expanded 窗口级别) 时向导取屏宽的
 * [SCREEN_SHARE], 上限 [MAX_WIDTH_DP], 因此 "自动" 下 1280dp 横屏平板约 3 列, 914dp 竖屏约 2 列; 更窄的屏幕保留 MaterialDialog 的宽度.
 */
internal object PluginInstallWizardWidth {

    const val WIDE_SCREEN_DP = 840

    const val SCREEN_SHARE = 0.9f

    const val MAX_WIDTH_DP = 1200

    /** The wizard width in dp for [screenWidthDp], or null to keep the width of MaterialDialog. zh-CN: 向导宽度 (dp), null 表示保留. */
    fun widthDp(screenWidthDp: Int): Int? = when {
        screenWidthDp < WIDE_SCREEN_DP -> null
        else -> minOf((screenWidthDp * SCREEN_SHARE).toInt(), MAX_WIDTH_DP)
    }
}
