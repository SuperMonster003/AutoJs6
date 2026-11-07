package org.autojs.autojs.ui.explorer

/**
 * The state of the path menu panel that outlives one action (docs/explorer/ROADMAP.md D14 / D16 / D17, T19): the page
 * shown (the home page, or the second-level page of the favorites or the recent items in the same panel) and the scroll
 * position of each, and what an action does to the panel ([outcomeOf]):
 *
 * - actions that change the current path (navigation buttons, storage entries, Android/data and Android/obb, opening a
 *   directory or locating an entry) and actions that leave the panel for another screen (opening a file, copying the
 *   path, which only shows a toast) dismiss it, and the next panel starts on the home page at the top;
 * - actions that open a dialog or the settings page (access method, privileged edit backups, file manager settings,
 *   columns, file extensions, set as working directory, the menus of the second-level pages and of their entries) keep
 *   it: the dialog shows above the panel, and the panel is as it was (expanded "More", scroll position, page) after it
 *   closes;
 * - a dialog that takes text input needs the keyboard, which the panel would hold back: the panel closes for it
 *   ([Outcome.SUSPEND]) and opens again in the same state ([resume]) when the dialog closes;
 * - actions inside the panel ("More", switching pages, the hidden files switch, pinning, removing, dragging) keep it.
 *
 * Expanding "More" scrolls to the end so that its rows are in view (D14, [scrollAfterMore]). The "More" expansion
 * itself is a remembered state key (T9), not part of this object.
 *
 * zh-CN: 路径菜单面板跨越单次操作的状态 (ROADMAP D14 / D16 / D17, T19): 当前显示的页 (主页, 或同一面板内收藏夹 / 最近访问的二级页)
 * 与各页的滚动位置, 以及每种操作对面板的影响 ([outcomeOf]):
 *
 * - 改变当前路径的操作 (导航按钮, 存储条目, Android/data 与 Android/obb, 打开目录或跳转到条目位置) 以及转到别处的操作 (打开文件,
 *   复制路径, 只显示 toast) 收起面板, 下次打开时从主页顶部开始;
 * - 打开对话框或设置页的操作 (访问方式, 特权编辑备份, 文件管理器设置, 列数, 文件扩展名, 设为工作目录, 二级页及其条目的菜单) 保留
 *   面板: 对话框显示在面板之上, 关闭后面板保持原状 ("更多" 是否展开, 滚动位置, 所在页);
 * - 需要输入文字的对话框要用软键盘, 面板会挡住它: 先收起面板 ([Outcome.SUSPEND]), 对话框关闭后按原状态重新打开 ([resume]);
 * - 面板内的操作 ("更多", 切换页, 隐藏文件开关, 置顶, 移除, 拖动) 保留面板.
 *
 * 展开 "更多" 后滚动到末尾, 让展开的行可见 (D14, [scrollAfterMore]). "更多" 的展开状态本身是记忆型状态键 (T9), 不在本对象中.
 */
internal class ExplorerPathMenuPage {

    enum class Page { HOME, FAVORITES, RECENT }

    enum class Action {
        /** The current path changes. zh-CN: 当前路径改变. */
        NAVIGATE,

        /** A file opens in another screen or dialog of its own. zh-CN: 文件在另一个界面或其自身的对话框中打开. */
        OPEN_FILE,

        /** The path is copied (a toast tells it). zh-CN: 复制路径 (以 toast 提示). */
        COPY_PATH,

        /** A dialog opens above the panel. zh-CN: 在面板之上打开对话框. */
        DIALOG,

        /** The settings page opens. zh-CN: 打开设置页. */
        SETTINGS,

        /** A dialog that takes text input opens. zh-CN: 打开需要输入文字的对话框. */
        INPUT_DIALOG,

        /** Something changes inside the panel. zh-CN: 面板内部发生变化. */
        IN_PANEL,
    }

    enum class Outcome {
        KEEP,
        DISMISS,

        /** Closed now, opened again in the same state later ([resume]). zh-CN: 现在收起, 之后按原状态重新打开 ([resume]). */
        SUSPEND,
    }

    enum class Scroll {
        /** Keep the scroll position. zh-CN: 保持滚动位置. */
        KEEP,

        /** Scroll to the end of the page. zh-CN: 滚动到页面末尾. */
        END,
    }

    /** The page shown. zh-CN: 当前显示的页. */
    var page: Page = Page.HOME
        private set

    /** The scroll position of the home page (px). zh-CN: 主页的滚动位置 (像素). */
    var homeScrollY: Int = 0
        private set

    /** The scroll position of the second-level page shown (px). zh-CN: 当前二级页的滚动位置 (像素). */
    var pageScrollY: Int = 0
        private set

    /** Whether the panel was closed to be opened again in this state. zh-CN: 面板是否为稍后按此状态重新打开而收起. */
    var isSuspended: Boolean = false
        private set

    /**
     * Shows [target]: a second-level page starts at the top, the home page keeps its position. False when it is shown
     * already.
     * zh-CN: 显示 [target]: 二级页从顶部开始, 主页保持其位置. 已在显示时返回 false.
     */
    fun open(target: Page): Boolean {
        if (target == page) return false
        page = target
        pageScrollY = 0
        return true
    }

    /** Back from a second-level page to the home page; false on the home page. zh-CN: 从二级页返回主页; 在主页时返回 false. */
    fun back(): Boolean = page != Page.HOME && open(Page.HOME)

    /** Records the scroll position of the page shown. zh-CN: 记录当前页的滚动位置. */
    fun saveScroll(y: Int) {
        if (page == Page.HOME) homeScrollY = y.coerceAtLeast(0) else pageScrollY = y.coerceAtLeast(0)
    }

    /** The scroll position to restore for the page shown. zh-CN: 当前页要恢复的滚动位置. */
    val scrollY: Int get() = if (page == Page.HOME) homeScrollY else pageScrollY

    fun outcomeOf(action: Action): Outcome = when (action) {
        Action.NAVIGATE, Action.OPEN_FILE, Action.COPY_PATH -> Outcome.DISMISS
        Action.DIALOG, Action.SETTINGS, Action.IN_PANEL -> Outcome.KEEP
        Action.INPUT_DIALOG -> Outcome.SUSPEND
    }

    /**
     * The scroll after "More" was toggled: expanded, to the end (D14); collapsed, kept (the panel shrinks).
     * zh-CN: 切换 "更多" 之后的滚动: 展开时滚到末尾 (D14); 收起时保持 (面板随之变矮).
     */
    fun scrollAfterMore(expanded: Boolean): Scroll = if (expanded) Scroll.END else Scroll.KEEP

    /**
     * The panel closed: for [Outcome.SUSPEND] the state stays for [resume]; otherwise the next panel starts on the home
     * page at the top.
     * zh-CN: 面板已收起: [Outcome.SUSPEND] 时保留状态供 [resume] 使用; 否则下次打开时从主页顶部开始.
     */
    fun onDismissed(outcome: Outcome) {
        if (outcome == Outcome.SUSPEND) {
            isSuspended = true
            return
        }
        isSuspended = false
        page = Page.HOME
        homeScrollY = 0
        pageScrollY = 0
    }

    /**
     * The panel opens again after a suspension: true when the saved state applies (else it starts afresh).
     * zh-CN: 暂时收起后重新打开面板: 保存的状态适用时返回 true (否则从头开始).
     */
    fun resume(): Boolean = isSuspended.also { isSuspended = false }

    companion object {

        /**
         * Whether a horizontal swipe by [dx] (px, positive to the right) on an entry of a second-level page goes toward
         * the end of the line, which pins the entry (D17 / T20); toward the start removes it. Mirrored when [rtl].
         * zh-CN: 二级页条目上水平位移 [dx] (像素, 向右为正) 的滑动是否朝向行尾 (置顶该条目, D17 / T20); 朝向行首则移除. [rtl] 时镜像.
         */
        fun isTowardEnd(dx: Float, rtl: Boolean): Boolean = if (rtl) dx < 0 else dx > 0
    }
}
