package org.autojs.autojs.core.plugin.center

/**
 * Rows that cannot install (the "Deferred plugins" page, plugin-center P23.2, maintainer 2026-11-18: "cannot be installed,
 * the button greyed out"): the main action keeps its place and its download icon but is greyed out and does not respond, a
 * long press on the icon opens the details instead of installing, and the line under the description shows [noteOf]
 * instead of a download state. Everything else of the row stays as it is.
 *
 * zh-CN: 不能安装的行 ("暂缓的插件" 页面, plugin-center P23.2, 维护者 2026-11-18: "不能安装 (按钮灰色)"): 主操作保留位置与下载图标, 但置灰且不响应,
 * 长按图标打开详情而不是安装, 描述下方的一行显示 [noteOf] 而不是下载状态. 行的其余部分保持不变.
 *
 * Created by Claude (Opus 5.5) on Nov 18, 2026.
 */
fun interface PluginCenterRowLock {

    /** The line under the description of [item], null for none. zh-CN: [item] 描述下方的一行, 为 null 时不显示. */
    fun noteOf(item: PluginCenterItem): CharSequence?
}
