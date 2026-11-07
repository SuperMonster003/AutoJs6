package org.autojs.autojs.model.explorer

/**
 * What tapping an entry of the favorites or the recent items does (docs/explorer/ROADMAP.md D17 / T21, the setting
 * `ExplorerKeys.EXPLORER_SHORTCUT_CLICK_ACTION`): [ASK] each time (the default; the question can store the choice),
 * the [DEFAULT] action (a directory opens, a file does what a tap in the file list does), or [LOCATE] (the parent
 * directory opens and the entry is highlighted).
 *
 * zh-CN: 点按收藏夹或最近访问条目时的行为 (ROADMAP D17 / T21, 设置 `ExplorerKeys.EXPLORER_SHORTCUT_CLICK_ACTION`): 每次询问
 * ([ASK], 默认; 询问框可记住所选), 默认行为 ([DEFAULT], 文件夹进入该目录, 文件与在文件列表中点按相同), 跳转到文件位置 ([LOCATE],
 * 打开父目录并高亮该条目).
 */
enum class ExplorerShortcutClickAction {
    ASK,
    DEFAULT,
    LOCATE,
}
