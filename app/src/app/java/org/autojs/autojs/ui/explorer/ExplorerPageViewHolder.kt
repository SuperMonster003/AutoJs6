package org.autojs.autojs.ui.explorer

import android.content.Context
import android.content.res.ColorStateList
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.View.GONE
import android.view.View.INVISIBLE
import android.view.View.VISIBLE
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.ImageViewCompat
import io.reactivex.android.schedulers.AndroidSchedulers
import org.autojs.autojs.core.plugin.autojs4.AutoJs4Comparison
import org.autojs.autojs.core.plugin.explorer.ExplorerActionEntryPoint
import org.autojs.autojs.core.plugin.explorer.ExplorerHostEngineActionPolicy
import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerPage
import org.autojs.autojs.model.explorer.ExplorerFileItem
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.ExplorerPage
import org.autojs.autojs.model.explorer.ExplorerProjectPage
import org.autojs.autojs.model.explorer.PrivilegedExplorerItem
import org.autojs.autojs.model.explorer.ExplorerSamplePage
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.model.explorer.WorkspaceFileProvider
import org.autojs.autojs.model.script.ScriptFile
import org.autojs.autojs.pio.PFile
import org.autojs.autojs.model.script.Scripts
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.ui.autojs4.AutoJs4RuntimePluginUi
import org.autojs.autojs.ui.common.ScriptOperations
import org.autojs.autojs.ui.project.BuildActivity
import org.autojs.autojs.ui.settings.ExplorerMenuCustomizationActivity
import org.autojs.autojs.ui.widget.BindableViewHolder
import org.autojs.autojs.util.Observers
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.io.File
import org.autojs.autojs6.databinding.ExplorerDirectoryBinding

private const val LOG_TAG = "ExplorerPageView"

// The start margin of the text once the icon hides (the icon had 16dp on each side).
// zh-CN: 图标隐藏后文本的起始外边距 (图标两侧原各有 16dp).
private const val ICONLESS_GAP_DP = 12f

internal interface ExplorerPageViewHost {
    val context: Context
    val explorerView: ExplorerView
    val actionIconTint: ColorStateList
    val isInSelectionMode: Boolean
    val isProjectRecognitionEnabled: Boolean
    val isProjectEditable: Boolean
    val pluginActionProvider: ExplorerPluginActionProvider?
    val pluginActionSurface: ExplorerSurface
    val currentPage: ExplorerPage

    fun selectItem(item: ExplorerItem)
    fun enterSelectionMode(item: ExplorerItem): Boolean
    fun blockListScrollUntilTouchRelease()
    fun isItemSelected(item: ExplorerItem): Boolean
    fun toggleItemSelection(item: ExplorerItem)
    fun enterDirectChildPage(page: ExplorerPage)
    fun dispatchPluginAction(
        context: Context,
        surface: ExplorerSurface,
        entryPoint: ExplorerActionEntryPoint,
        items: List<ExplorerItem>,
        action: ResolvedExplorerAction,
    ): Result<Unit>
    fun notifyItemOperated(item: ExplorerItem)
    fun hideHostDialog()
    fun showErrorDialog(error: Throwable, titleRes: Int)
    fun resetSucceeded()
    fun resetFailed()
    fun onBuiltInMenuItem(item: MenuItem): Boolean
}
internal class ExplorerPageViewHolder(
    itemView: View,
    private val host: ExplorerPageViewHost,
) : BindableViewHolder<Any>(itemView) {

    private val binding = ExplorerDirectoryBinding.bind(itemView).also {
        it.item.setOnClickListener { withItemSelected { onItemClick() } }
        it.item.setOnLongClickListener {
            val enteredSelectionMode = withItemSelected {
                mExplorerPage?.let { page -> host.enterSelectionMode(page) }
            } == true
            if (enteredSelectionMode) {
                host.blockListScrollUntilTouchRelease()
            }
            true
        }
    }

    private var mName = binding.name
    private var mDirDate = binding.scriptDirDate
    private var mIcon = binding.icon
    private var mOptions = binding.more.also {
        it.setOnClickListener { withItemSelected { showOptionsMenu() } }
    }

    private var mExplorerPage: ExplorerPage? = null

    // Narrow rows (appendix B Q17): the icon hides first, then the date. The name always stays.
    // zh-CN: 窄行 (附录 B Q17): 先隐藏图标, 再隐藏日期. 名称始终保留.
    private val mTextColumn = mName.parent as View
    private val mTextColumnMarginStart = (mTextColumn.layoutParams as ViewGroup.MarginLayoutParams).marginStart
    private val mIconlessGap = (ICONLESS_GAP_DP * itemView.resources.displayMetrics.density).toInt()
    private val mTextMinimum by lazy {
        maxOf(
            ExplorerRowLayout.textWidth(mDirDate, PFile.getFullDateString(ExplorerRowLayout.REFERENCE_DATE)),
            (ExplorerRowLayout.NAME_MINIMUM_DP * itemView.resources.displayMetrics.density).toInt(),
        )
    }

    // A project folder runs and edits its project from the row, without being opened (maintainer, 2026-11-19).
    // zh-CN: 项目文件夹可在行内运行与编辑项目, 无需进入目录 (维护者, 2026-11-19).
    private val mActions = binding.actionIconContainer
    private val mRun = binding.run.also {
        it.setOnClickListener { withItemSelected { runProject() } }
    }
    private val mEdit = binding.edit.also {
        it.setOnClickListener { withItemSelected { editProject() } }
    }

    // The visibility bind asks for the buttons, and whether the row is too narrow for them (they move to the more menu).
    // zh-CN: bind 要求的按钮可见性, 以及行是否过窄 (过窄时按钮移到更多菜单).
    private var mActionsRequested = GONE
    private var mActionsCollapsed = false

    init {
        listOf(mRun, mEdit, mOptions).forEach { view ->
            ImageViewCompat.setImageTintList(view, host.actionIconTint)
        }
        binding.row.beforeMeasure = ::compactRow
    }

    private fun compactRow(width: Int) {
        val row = binding.row
        val layout = ExplorerRowCompaction.resolve(
            ExplorerRowCompaction.Widths(
                row = width,
                fixed = row.paddingLeft + row.paddingRight + mTextColumnMarginStart +
                        (mTextColumn.layoutParams as ViewGroup.MarginLayoutParams).marginEnd +
                        ExplorerRowLayout.fixedWidth(mOptions),
                icon = (mIcon.layoutParams?.width ?: 0).coerceAtLeast(0) + ExplorerRowLayout.horizontalMargins(mIcon),
                iconlessGap = mIconlessGap,
                actions = if (mActionsRequested == GONE) 0 else mActions.children.sumOf { ExplorerRowLayout.fixedWidth(it) },
                textMinimum = mTextMinimum,
            ),
        )
        mActionsCollapsed = layout.actionsCollapsed
        applyActionsVisibility()
        if (mIcon.isVisible == layout.iconHidden) {
            mIcon.isVisible = !layout.iconHidden
            mTextColumn.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                marginStart = mTextColumnMarginStart + if (layout.iconHidden) mIconlessGap else 0
            }
        }
        val dateShown = ExplorerRowCompaction.dateShown(layout.textWidth, ExplorerRowLayout.textWidth(mDirDate))
        if (mDirDate.isVisible != dateShown) {
            mDirDate.isVisible = dateShown
        }
        alignButtonsWithFileRows()
    }

    /**
     * The buttons of the file rows and of the path bar end at the edge of the list, while this row sits in a card with a
     * margin and the shadow padding of the compat card: the more button (and the run and edit buttons before it) move
     * outwards by that end inset so that the more buttons of all rows line up (maintainer, 2026-11-19).
     *
     * zh-CN: 文件行与路径栏的按钮紧贴列表边缘, 而目录行位于带外边距与兼容阴影内边距的卡片中: 更多按钮 (以及它前面的运行与编辑按钮)
     * 按卡片的末端缩进向外平移, 使各行的更多按钮对齐 (维护者, 2026-11-19).
     */
    private fun alignButtonsWithFileRows() {
        val card = binding.item
        val row = binding.row
        val margins = card.layoutParams as? ViewGroup.MarginLayoutParams
        val rtl = card.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val inset = if (rtl) {
            (margins?.leftMargin ?: 0) + card.paddingLeft + row.paddingLeft
        } else {
            (margins?.rightMargin ?: 0) + card.paddingRight + row.paddingRight
        }
        val translation = (if (rtl) -inset else inset).toFloat()
        if (mOptions.translationX != translation) {
            mOptions.translationX = translation
            mActions.translationX = translation
        }
    }

    private fun applyActionsVisibility() {
        val visibility = if (mActionsCollapsed && mActionsRequested != GONE) GONE else mActionsRequested
        if (mActions.visibility != visibility) {
            mActions.visibility = visibility
        }
    }

    /**
     * The run and edit buttons a narrow row collapsed, in their row order, for the top of the more menu.
     *
     * zh-CN: 窄行收起的运行与编辑按钮 (按行内顺序), 用于更多菜单顶部.
     */
    private fun collapsedActions(): List<View> {
        if (!mActionsCollapsed || mActionsRequested != VISIBLE) return emptyList()
        return mActions.children.filter { it.visibility == VISIBLE }.toList()
    }

    override fun bind(data: Any, position: Int) {
        if (data !is ExplorerPage) return
        mName.text = ExplorerViewHelper.getDisplayName(host.context, data)
        mDirDate.text = PFile.getFullDateString(data.lastModified())
        mIcon.setImageResource(ExplorerViewHelper.getIconRes(data))
        val selected = host.isItemSelected(data)
        binding.item.isSelected = selected
        binding.item.setCardBackgroundColor(host.context.getColor(if (selected) R.color.window_background_selected else R.color.item_background))
        mOptions.visibility = when {
            data is ExplorerSamplePage -> GONE
            data is ArchiveExplorerPage && !data.canRename() && !data.canDelete() -> GONE
            host.isInSelectionMode -> INVISIBLE
            else -> VISIBLE
        }
        val project = data as? ExplorerProjectPage
        mEdit.isVisible = host.isProjectEditable && !ExplorerProjectActions.isPythonProject(project?.projectConfig)
        mActionsRequested = when {
            project == null || !host.isProjectRecognitionEnabled -> GONE
            host.isInSelectionMode -> INVISIBLE
            else -> VISIBLE
        }
        applyActionsVisibility()
        mExplorerPage = data
        // The date may hide for the new text (a hidden text does not ask for a layout itself).
        // zh-CN: 日期可能按新文本隐藏 (已隐藏的文本自身不会请求布局).
        binding.row.requestLayout()
    }

    private fun onItemClick() {
        mExplorerPage?.let {
            if (host.isInSelectionMode) {
                host.toggleItemSelection(it)
                return
            }
        }
        mExplorerPage?.let { host.enterDirectChildPage(it) }
    }

    private fun runProject() {
        val project = mExplorerPage as? ExplorerProjectPage ?: return
        host.hideHostDialog()
        ExplorerProjectActions.run(host.context, project.path, ExplorerProjectActions.isPythonProject(project.projectConfig))
        host.notifyItemOperated(project)
    }

    private fun editProject() {
        val project = mExplorerPage as? ExplorerProjectPage ?: return
        host.hideHostDialog()
        ExplorerProjectActions.edit(host.context, project.path)
    }

    private fun showOptionsMenu() {
        val explorerPage = mExplorerPage ?: return
        if (explorerPage is PrivilegedExplorerItem) {
            host.explorerView.showPrivilegedFileMenu(mOptions, explorerPage)
            return
        }
        val popupMenu = PopupMenu(host.context, mOptions)
        val menu = popupMenu.menu
        // A narrow row offers its collapsed buttons first, as the file rows do (appendix B Q17).
        // zh-CN: 窄行把收起的按钮放在最前, 与文件行相同 (附录 B Q17).
        val collapsedMenuItems = collapsedActions().associateBy { view ->
            View.generateViewId().also { menuId -> menu.add(Menu.NONE, menuId, Menu.NONE, view.contentDescription) }
        }
        popupMenu.inflate(R.menu.menu_dir_options)
        if (!explorerPage.canMove()) {
            menu.removeItem(R.id.action_move_to)
        }
        if (!explorerPage.canCopy()) {
            menu.removeItem(R.id.action_copy_to)
        }
        host.explorerView.crossPaneTransfer.prepareMenu(menu, explorerPage)
        // Archive entries only have synthetic paths, which are of no use outside the archive view.
        // zh-CN: 压缩包条目只有合成路径, 离开压缩包视图后没有意义.
        if (explorerPage is ArchiveExplorerPage) {
            menu.removeItem(R.id.action_copy_path)
        }
        if (!explorerPage.canRename()) {
            menu.removeItem(R.id.action_rename)
        }
        if (!explorerPage.canDelete()) {
            menu.removeItem(R.id.action_delete)
        }
        // AutoJs4 runs projects only, and only while the AutoJs4 Runtime plugin is installed (D20: no install item); its
        // items come from the host (AutoJs4 Runtime 1.0.1, views without plugin actions) or from the plugin's catalog
        // (1.1.0 and later, P8.2), never from both.
        // zh-CN: AutoJs4 只运行项目, 且仅在安装了 AutoJs4 Runtime 插件时提供 (D20: 不再有安装项); 这些项来自宿主 (AutoJs4 Runtime 1.0.1,
        // 以及没有插件动作的视图) 或插件的 catalog (1.1.0 及以后, P8.2), 不会同时来自两者.
        val project = host.isProjectRecognitionEnabled && ProjectConfig.isProject(explorerPage)
        if (!project) {
            menu.removeItem(R.id.action_timed_task)
        }
        val allPluginActions = host.pluginActionProvider?.fileMenuActions().orEmpty()
        if (!project || !ExplorerOptionsMenu.isAutoJs4Shown(AutoJs4RuntimePluginUi.isInstalled(host.context), allPluginActions)) {
            menu.removeItem(R.id.action_run_with_autojs4)
            menu.removeItem(R.id.action_compare_with_autojs4)
        }
        if (!explorerPage.canSetAsWorkingDir()) {
            menu.removeItem(R.id.action_set_as_working_dir)
        }
        host.explorerView.prepareFavoriteMenuItem(menu, explorerPage)
        if (!explorerPage.canBuildApk()) {
            menu.removeItem(R.id.action_build_apk)
        }
        val samplePath = PFile(host.context.filesDir, WorkspaceFileProvider.SAMPLE_PATH).path
        if (!explorerPage.path.startsWith(samplePath)) {
            menu.removeItem(R.id.action_reset)
        }
        val pluginActions = runCatching {
            host.pluginActionProvider?.actionsFor(
                host.pluginActionSurface,
                ExplorerActionEntryPoint.OVERFLOW_MENU,
                explorerPage,
            ).orEmpty().filter { ExplorerHostEngineActionPolicy.appliesTo(it.descriptor, directory = true, autoJs4File = false, project = project) }
        }.getOrElse { error ->
            Log.w(LOG_TAG, "Failed to resolve Explorer directory plugin actions", error)
            emptyList()
        }
        // The menu layout shared with the file menu (D20 / D21). zh-CN: 与文件菜单共用的菜单布局 (D20 / D21).
        val pluginMenuItems = ExplorerOptionsMenu.arrange(
            context = host.context,
            menu = menu,
            leading = collapsedMenuItems.keys,
            pluginActions = pluginActions,
            allPluginActions = allPluginActions,
        ).pluginActions
        popupMenu.setOnMenuItemClickListener { item: MenuItem ->
            // A submenu opens by itself. zh-CN: 子菜单自行打开.
            if (item.hasSubMenu()) return@setOnMenuItemClickListener false
            collapsedMenuItems[item.itemId]?.let { view ->
                view.performClick()
                return@setOnMenuItemClickListener true
            }
            if (item.itemId == R.id.action_customize_menu) {
                ExplorerMenuCustomizationActivity.launch(host.context)
                return@setOnMenuItemClickListener true
            }
            pluginMenuItems[item.itemId]?.let { pluginAction ->
                host.dispatchPluginAction(
                    host.context,
                    host.pluginActionSurface,
                    ExplorerActionEntryPoint.OVERFLOW_MENU,
                    listOf(explorerPage),
                    pluginAction,
                )
                    .onSuccess { host.notifyItemOperated(explorerPage) }
                    .onFailure { error ->
                        Log.w(LOG_TAG, "Failed to launch Explorer plugin action from the directory menu", error)
                        ExplorerActionFailureText.showToast(host.context, error, pluginAction)
                    }
                return@setOnMenuItemClickListener true
            }
            val selectedItem = explorerPage
            if (selectedItem is ArchiveExplorerPage) {
                return@setOnMenuItemClickListener host.onBuiltInMenuItem(item)
            }
            val explorerView = host.explorerView
            when (item.itemId) {
                R.id.action_favorite -> explorerView.toggleFavorite(selectedItem)
                R.id.action_copy_to ->
                    ScriptOperations(host.context, explorerView, host.currentPage)
                        .copy(selectedItem.toScriptFile())
                        .ignoreElements()
                        .subscribe({}, { host.showErrorDialog(it, R.string.error_failed_to_copy) })
                R.id.action_copy_path ->
                    ExplorerViewHelper.copyPaths(host.context, listOf(selectedItem))
                R.id.action_move_to ->
                    ScriptOperations(host.context, explorerView, host.currentPage)
                        .move(selectedItem.toScriptFile())
                        .ignoreElements()
                        .subscribe({}, { host.showErrorDialog(it, R.string.error_failed_to_move) })
                R.id.action_copy_to_other_pane, R.id.action_move_to_other_pane ->
                    explorerView.crossPaneTransfer.start(listOf(selectedItem), move = item.itemId == R.id.action_move_to_other_pane, single = true)
                R.id.action_rename -> {
                    val renamed = selectedItem as? ExplorerFileItem
                    ScriptOperations(host.context, explorerView, host.currentPage)
                        .rename(renamed, explorerView.renameDialogOptions(renamed))
                        .ignoreElements()
                        .subscribe({}, { host.showErrorDialog(it, R.string.error_failed_to_rename) })
                }
                R.id.action_delete ->
                    ScriptOperations(host.context, explorerView, host.currentPage)
                        .delete(selectedItem.toScriptFile())
                R.id.action_timed_task -> {
                    host.hideHostDialog()
                    ScriptOperations(host.context, explorerView, host.currentPage)
                        .timedTask(selectedItem.toScriptFile())
                    host.notifyItemOperated(explorerPage)
                }
                R.id.action_set_as_working_dir ->
                    ScriptOperations(host.context, explorerView, host.currentPage)
                        .setAsWorkingDir(selectedItem.toScriptFile())
                R.id.action_run_with_autojs4 -> {
                    host.hideHostDialog()
                    AutoJs4RuntimePluginUi.runWithAutoJs4(host.context, File(selectedItem.path))
                    host.notifyItemOperated(explorerPage)
                }
                R.id.action_compare_with_autojs4 -> {
                    host.hideHostDialog()
                    AutoJs4Comparison.start(host.context, File(selectedItem.path))
                    host.notifyItemOperated(explorerPage)
                }
                R.id.action_build_apk -> {
                    host.hideHostDialog()
                    BuildActivity.launch(host.context, selectedItem.path)
                }
                R.id.action_reset -> {
                    val o = Explorers.Providers.workspace()
                        .resetSample(selectedItem.toScriptFile())
                    if (o == null) {
                        host.resetFailed()
                    } else {
                        o.observeOn(AndroidSchedulers.mainThread())
                            .subscribe({ file: ScriptFile ->
                                if (file.exists()) {
                                    host.resetSucceeded()
                                } else {
                                    host.resetFailed()
                                }
                            }, Observers.toastMessage())
                    }
                }
                else -> null
            } != null
        }
        popupMenu.show()
    }

    private fun <R> withItemSelected(func: () -> R): R {
        mExplorerPage?.let(host::selectItem)
        return func.invoke()
    }
}
