package org.autojs.autojs.ui.explorer

import android.annotation.SuppressLint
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
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import org.autojs.autojs.core.debug.ui.DebugRun
import org.autojs.autojs.core.plugin.explorer.ExplorerActionEntryPoint
import org.autojs.autojs.core.plugin.explorer.ExplorerHostEngineActionPolicy
import org.autojs.autojs.core.plugin.explorer.ExplorerActionExecution
import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.core.accessibility.LayoutSnapshotFiles
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerFileItem
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerItem
import org.autojs.autojs.core.plugin.installer.PackageInstallRouter
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.PrivilegedExplorerItem
import org.autojs.autojs.model.explorer.WorkspaceFileProvider
import org.autojs.autojs.model.script.ScriptFile
import org.autojs.autojs.model.script.Scripts
import org.autojs.autojs.script.AutoJs4ScriptSource
import org.autojs.autojs.pio.PFile
import org.autojs.autojs.pio.PFiles
import org.autojs.autojs.theme.ThemeColorManagerCompat
import org.autojs.autojs.ui.autojs4.AutoJs4RuntimePluginUi
import org.autojs.autojs.ui.settings.ExplorerMenuCustomizationActivity
import org.autojs.autojs.ui.floating.layoutinspector.LayoutSnapshotViewer
import org.autojs.autojs.ui.main.scripts.ApkInfoDialogManager
import org.autojs.autojs.ui.main.scripts.ImageInfoDialogManager
import org.autojs.autojs.ui.main.scripts.MediaInfoDialogManager
import org.autojs.autojs.ui.widget.BindableViewHolder
import org.autojs.autojs.ui.widget.FirstCharView
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.FileUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ExplorerFileBinding
import org.autojs.autojs6.databinding.ExplorerFirstCharIconBinding
import java.io.File

private const val LOG_TAG = "ExplorerItemView"

private data class ExplorerItemMainContent(
    val icon: FileUtils.TYPE.Icon,
    val executable: Boolean,
    val name: CharSequence,
    val date: CharSequence,
    val size: CharSequence,
)

internal interface ExplorerItemViewHost {
    val context: Context
    val explorerView: ExplorerView
    val actionIconTint: ColorStateList
    val isInSelectionMode: Boolean
    val pluginActionProvider: ExplorerPluginActionProvider?
    val pluginActionSurface: ExplorerSurface

    fun selectItem(item: ExplorerItem)
    fun enterSelectionMode(item: ExplorerItem): Boolean
    fun blockListScrollUntilTouchRelease()
    fun toggleItemSelection(item: ExplorerItem)
    fun isItemSelected(item: ExplorerItem): Boolean
    fun selectPluginAction(item: ExplorerItem, actions: List<ResolvedExplorerAction>): ResolvedExplorerAction?
    fun openArchiveEntry(item: ArchiveExplorerFileItem, action: ExplorerPrimaryAction?)
    fun notifyItemOperated(item: ExplorerItem)
    fun launchOfficialMediaOrShowGuidance(
        entryPoint: ExplorerActionEntryPoint,
        item: ExplorerItem,
        preResolvedAction: ResolvedExplorerAction? = null,
    ): Boolean
    fun launchDocumentPreviewerOrShowGuidance(
        entryPoint: ExplorerActionEntryPoint,
        item: ExplorerItem,
        preResolvedAction: ResolvedExplorerAction? = null,
    ): Boolean
    fun resolvePluginAction(entryPoint: ExplorerActionEntryPoint, item: ExplorerItem): ResolvedExplorerAction?
    fun launchPluginAction(
        entryPoint: ExplorerActionEntryPoint,
        pluginAction: ResolvedExplorerAction,
        item: ExplorerItem,
    ): Boolean
    fun dispatchHostItemClick(itemView: View, item: ExplorerItem)
    fun hideHostDialog()
    fun showHostDialog()
    fun onBuiltInMenuItem(item: MenuItem): Boolean
    fun dispatchPluginAction(
        context: Context,
        surface: ExplorerSurface,
        entryPoint: ExplorerActionEntryPoint,
        items: List<ExplorerItem>,
        action: ResolvedExplorerAction,
    ): Result<Unit>
}

/**
 * The default click of a file row, also used by the favorite and recent files of the path menu (D4: a file favorite
 * opens like a click on its row). Opening records the file as a recent item where the view records them (T8).
 * zh-CN: 文件行的默认单击, 路径菜单的收藏与最近访问中的文件也用它打开 (D4: 文件收藏点开等同单击文件行). 打开时在记录最近访问的
 * 视图中记为最近打开的文件 (T8).
 */
internal fun ExplorerItemViewHost.openByDefaultClick(itemView: View, item: ExplorerItem) {
    if (item is PrivilegedExplorerItem) {
        explorerView.openPrivilegedFile(item)
        return
    }
    explorerView.recordRecentFile(item)
    // A saved layout opens in the layout inspector rather than in the text editor.
    // zh-CN: 已保存的布局在布局分析中打开, 而非文本编辑器.
    if (item !is ArchiveExplorerItem && LayoutSnapshotFiles.isLayoutFile(item.name)) {
        LayoutSnapshotViewer.open(context, item.path)
        notifyItemOperated(item)
        return
    }
    if (item is ArchiveExplorerFileItem) {
        openArchiveEntry(
            item,
            ExplorerPrimaryActionResolver.resolve(item.type),
        )
        notifyItemOperated(item)
        return
    }
    // Package files, images and audio / video show what the row's "Info" shows; the row buttons view or play them.
    // zh-CN: 软件包, 图片与音视频显示与行内 "信息" 相同的内容; 查看或播放使用行内按钮.
    if (ExplorerItemActionPolicy.opensInformationOnClick(item, pluginActionSurface)) {
        showItemInfo(item, primaryPluginAction = null)
        return
    }
    if (
        launchOfficialMediaOrShowGuidance(
            ExplorerActionEntryPoint.DEFAULT_CLICK,
            item,
        )
    ) {
        notifyItemOperated(item)
        return
    }
    if (
        launchDocumentPreviewerOrShowGuidance(
            ExplorerActionEntryPoint.DEFAULT_CLICK,
            item,
        )
    ) {
        notifyItemOperated(item)
        return
    }
    val pluginAction = resolvePluginAction(
        ExplorerActionEntryPoint.DEFAULT_CLICK,
        item,
    )
    if (pluginAction == null) {
        dispatchHostItemClick(itemView, item)
        return
    }
    if (ExplorerActionExecution.withFallback(
            attempt = {
                launchPluginAction(
                    ExplorerActionEntryPoint.DEFAULT_CLICK,
                    pluginAction,
                    item,
                )
            },
            fallback = { dispatchHostItemClick(itemView, item) },
        )
    ) {
        notifyItemOperated(item)
    }
}

/**
 * The information of [item], shown by the row's "Info" button and by a click on a package file, an image or audio / video
 * ([ExplorerItemActionPolicy.opensInformationOnClick]). [primaryPluginAction] of an archive the host browses opens its
 * archive management instead.
 * zh-CN: [item] 的信息, 由行内 "信息" 按钮以及单击软件包, 图片或音视频时显示 ([ExplorerItemActionPolicy.opensInformationOnClick]).
 * 宿主浏览的压缩包的 [primaryPluginAction] 改为打开其压缩包管理.
 */
internal fun ExplorerItemViewHost.showItemInfo(item: ExplorerItem, primaryPluginAction: ResolvedExplorerAction?) {
    // Hide host overlay dialog so the info dialog can be shown on top.
    // zh-CN: 隐藏宿主 overlay 对话框, 让信息对话框显示在最上层.
    hideHostDialog()

    when {
        primaryPluginAction?.descriptor?.presentation ==
            org.autojs.plugin.explorer.api.ExplorerActionValues.PRESENTATION_HOST_EXPLORER -> {
            val action = pluginActionProvider?.actionsFor(
                pluginActionSurface,
                ExplorerActionEntryPoint.OVERFLOW_MENU,
                item,
            )?.firstOrNull { it.descriptor.id == "manage-archive" } ?: return
            launchPluginAction(ExplorerActionEntryPoint.OVERFLOW_MENU, action, item)
            notifyItemOperated(item)
        }
        item.type.isImageFile() -> {
            ImageInfoDialogManager.showImageInfoDialog(context, File(item.path)) {
                showHostDialog()
            }
            notifyItemOperated(item)
        }
        item.isInstallable -> {
            val archiveActions = pluginActionProvider?.actionsFor(
                pluginActionSurface,
                ExplorerActionEntryPoint.OVERFLOW_MENU,
                item,
            ).orEmpty().filter {
                it.descriptor.presentation == org.autojs.plugin.explorer.api.ExplorerActionValues.PRESENTATION_HOST_EXPLORER ||
                    it.descriptor.id == "extract-to"
            }.associate { action ->
                action.menuTitle to {
                    launchPluginAction(ExplorerActionEntryPoint.OVERFLOW_MENU, action, item)
                    Unit
                }
            }
            ApkInfoDialogManager.showApkInfoDialogWithActions(context, item.toScriptFile(), archiveActions) {
                // Restore host dialog after the info dialog is dismissed.
                // zh-CN: 信息对话框关闭后恢复宿主对话框.
                showHostDialog()
            }
            notifyItemOperated(item)
        }
        item.isMediaMenu || item.isMediaPlayable -> {
            MediaInfoDialogManager.showMediaInfoDialog(
                context = context,
                explorerItem = item,
                builderApplier = null,
                onDismissListener = {
                    // Restore host dialog after the info dialog is dismissed.
                    // zh-CN: 信息对话框关闭后恢复宿主对话框.
                    showHostDialog()
                },
                onPlayRequested = {
                    launchOfficialMediaOrShowGuidance(
                        ExplorerActionEntryPoint.MEDIA_INFO_DIALOG,
                        item,
                    ) || (
                        resolvePluginAction(ExplorerActionEntryPoint.MEDIA_INFO_DIALOG, item)?.let { action ->
                            launchPluginAction(ExplorerActionEntryPoint.MEDIA_INFO_DIALOG, action, item)
                        } == true
                    )
                },
            )
            notifyItemOperated(item)
        }
    }
}

internal class ExplorerItemViewHolder(
    itemView: View,
    private val host: ExplorerItemViewHost,
) : BindableViewHolder<Any>(itemView) {

    private val mFirstChar: FirstCharView

    private val mName: TextView
    private val mFileDate: TextView
    private val mFileSize: TextView

    private val mActionIconContainer: ViewGroup
    private val mPrimaryViewer: ImageView
    private val mInstall: View
    private val mRun: ImageView
    private val mEdit: View
    private val mInfo: View

    private val mItem: View
    private val mOptions: View

    // Narrow rows (appendix B Q17): the parts that hide and what the bind code asked of the action buttons.
    // zh-CN: 窄行 (附录 B Q17): 可隐藏的部分, 以及绑定代码对行内操作按钮的请求.
    private val mRow: ExplorerRowLayout
    private val mIconContainer: View
    private val mTextColumn: View
    private val mFileSeparator: TextView
    private var mActionContainerRequested = GONE
    private var mRowLayout = ExplorerRowCompaction.Layout.FULL
    private val mTextMinimum by lazy {
        val secondLine = ExplorerRowLayout.textWidth(mFileDate, PFile.getFullDateString(ExplorerRowLayout.REFERENCE_DATE)) +
                ExplorerRowLayout.textWidth(mFileSeparator) +
                ExplorerRowLayout.textWidth(mFileSize, PFiles.formatSizeWithUnit(ExplorerRowLayout.REFERENCE_SIZE))
        maxOf(secondLine, (ExplorerRowLayout.NAME_MINIMUM_DP * itemView.resources.displayMetrics.density).toInt())
    }

    private lateinit var mExplorerItem: ExplorerItem
    private var mBindGeneration = 0
    private var mActionBindGeneration = 0
    private var mPrimaryPluginAction: ResolvedExplorerAction? = null

    init {
        val explorerFileBinding = ExplorerFileBinding.bind(itemView)
        val firstCharIconBinding = ExplorerFirstCharIconBinding.bind(itemView)

        mFirstChar = firstCharIconBinding.firstChar

        mName = explorerFileBinding.name
        mFileDate = explorerFileBinding.scriptFileDate
        mFileSize = explorerFileBinding.scriptFileSize

        mActionIconContainer = explorerFileBinding.actionIconContainer

        mItem = explorerFileBinding.item
        mRow = explorerFileBinding.item.also { it.beforeMeasure = ::compactRow }
        mIconContainer = mFirstChar.parent as View
        mTextColumn = mName.parent as View
        mFileSeparator = explorerFileBinding.scriptFileSeparator
        mPrimaryViewer = explorerFileBinding.primaryViewer.apply {
            setOnClickListener { withItemSelected { openPrimaryViewer() } }
        }
        mRun = explorerFileBinding.run.apply { setOnClickListener { withItemSelected { run() } } }
        mEdit = explorerFileBinding.edit.apply { setOnClickListener { withItemSelected { edit() } } }
        mInfo = explorerFileBinding.info.apply { setOnClickListener { withItemSelected { showInfo() } } }
        mInstall = explorerFileBinding.install.apply { setOnClickListener { withItemSelected { install() } } }

        mOptions = explorerFileBinding.more.apply { setOnClickListener { withItemSelected { showOptionsMenu() } } }

        listOf(mPrimaryViewer, mRun, mEdit, mInfo, mInstall, mOptions).forEach { view ->
            ImageViewCompat.setImageTintList(view, host.actionIconTint)
        }

        mItem.setOnClickListener { withItemSelected { onItemClick() } }
        mItem.setOnLongClickListener {
            if (withItemSelected { host.enterSelectionMode(mExplorerItem) }) {
                host.blockListScrollUntilTouchRelease()
            }
            true
        }
    }

    @Suppress("PARAMETER_NAME_CHANGED_ON_OVERRIDE")
    override fun bind(item: Any, position: Int) {
        if (item !is ExplorerItem) return
        mExplorerItem = item
        mPrimaryPluginAction = null
        val bindGeneration = ++mBindGeneration

        bindMainContent(item, bindGeneration)
        bindSelectionState(item)
        bindActions(item, bindGeneration, clearExisting = true)
    }

    private fun bindMainContent(item: ExplorerItem, bindGeneration: Int) {
        Observable.fromCallable {
            ExplorerItemMainContent(
                icon = ExplorerViewHelper.getIcon(item),
                executable = item.isExecutable,
                name = ExplorerViewHelper.getDisplayName(host.context, item),
                date = PFile.getFullDateString(item.lastModified()),
                size = PFiles.formatSizeWithUnit(item.size),
            )
        }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { content ->
                if (bindGeneration != mBindGeneration) return@subscribe
                mName.text = content.name
                mFileDate.text = content.date
                mFileSize.text = content.size
                mFirstChar.setIcon(content.icon)
                if (content.executable) {
                    val themeColorForContrast = ColorUtils.adjustColorForContrast(
                        host.context.getColor(R.color.item_background_dark),
                        ThemeColorManagerCompat.getColorPrimary(),
                        1.15,
                    )
                    mFirstChar.setIconTextColorByThemeColorLuminance()
                    mFirstChar.setStrokeColor(themeColorForContrast)
                    mFirstChar.setFillColor(themeColorForContrast)
                } else {
                    mFirstChar.setIconTextColorDayNight()
                    mFirstChar.setStrokeColorDayNight()
                    mFirstChar.setFillTransparent()
                }
                mFirstChar.visibility = VISIBLE
                // The second line may hide its date or size for the new texts (a hidden text does not ask for a layout itself).
                // zh-CN: 第二行可能按新文本隐藏日期或大小 (已隐藏的文本自身不会请求布局).
                mRow.requestLayout()
            }
    }

    /**
     * Hides the parts of a narrow row before it is measured (appendix B Q17): first the inline action buttons (they move
     * to the top of the more menu), then the icon, the date and the size. The name always stays.
     *
     * zh-CN: 在测量前隐藏窄行中的部分 (附录 B Q17): 先收起行内操作按钮 (移到更多菜单顶部), 再依次隐藏图标, 日期与大小. 名称始终保留.
     */
    private fun compactRow(width: Int) {
        val actions = when (mActionContainerRequested) {
            GONE -> 0
            else -> mActionIconContainer.children.sumOf { ExplorerRowLayout.fixedWidth(it) }
        }
        val layout = ExplorerRowCompaction.resolve(
            ExplorerRowCompaction.Widths(
                row = width,
                fixed = mRow.paddingLeft + mRow.paddingRight +
                        ExplorerRowLayout.horizontalMargins(mTextColumn) +
                        ExplorerRowLayout.fixedWidth(mOptions),
                icon = ExplorerRowLayout.fixedWidth(mFirstChar) +
                        ExplorerRowLayout.horizontalMargins(mIconContainer) +
                        mIconContainer.paddingLeft + mIconContainer.paddingRight,
                iconlessGap = 0,
                actions = actions,
                textMinimum = mTextMinimum,
            ),
        )
        mRowLayout = layout
        applyActionContainerVisibility()
        setVisibilityIf(mIconContainer, !layout.iconHidden)
        val secondLine = ExplorerRowCompaction.secondLine(
            available = layout.textWidth,
            date = ExplorerRowLayout.textWidth(mFileDate),
            separator = ExplorerRowLayout.textWidth(mFileSeparator),
            size = ExplorerRowLayout.textWidth(mFileSize),
        )
        setVisibilityIf(mFileDate, secondLine.dateShown)
        setVisibilityIf(mFileSeparator, secondLine.dateShown && secondLine.sizeShown)
        setVisibilityIf(mFileSize, secondLine.sizeShown)
    }

    private fun setActionContainerVisibility(visible: Boolean) = setActionContainerVisibility(if (visible) VISIBLE else GONE)

    private fun setActionContainerVisibility(visibility: Int) {
        if (mActionContainerRequested != visibility) {
            mActionContainerRequested = visibility
            // The buttons take part in the width of the row: measure it again, also while they are collapsed.
            // zh-CN: 按钮参与行宽计算: 重新测量, 收起时也是如此.
            mRow.requestLayout()
        }
        applyActionContainerVisibility()
    }

    private fun applyActionContainerVisibility() {
        val collapsed = mRowLayout.actionsCollapsed && mActionContainerRequested != GONE
        setVisibilityIf(mActionIconContainer, if (collapsed) GONE else mActionContainerRequested)
    }

    /**
     * The inline action buttons a narrow row collapsed, in their row order, for the top of the more menu.
     *
     * zh-CN: 窄行收起的行内操作按钮 (按行内顺序), 用于更多菜单顶部.
     */
    private fun collapsedActions(): List<View> {
        if (!mRowLayout.actionsCollapsed || mActionContainerRequested != VISIBLE) return emptyList()
        return mActionIconContainer.children.filter { it.visibility == VISIBLE }.toList()
    }

    fun refreshActions() {
        if (!::mExplorerItem.isInitialized) return
        bindActions(mExplorerItem, mBindGeneration, clearExisting = false)
    }

    private fun bindActions(
        item: ExplorerItem,
        bindGeneration: Int,
        clearExisting: Boolean,
    ) {
        val actionBindGeneration = ++mActionBindGeneration
        if (clearExisting) {
            setActionContainerVisibility(false)
        }

        Observable.fromCallable {
            val pluginPrimaryAction = if (item is ArchiveExplorerItem || item is PrivilegedExplorerItem) {
                null
            } else {
                runCatching {
                    host.pluginActionProvider?.actionsFor(
                        host.pluginActionSurface,
                        ExplorerActionEntryPoint.PRIMARY_BUTTON,
                        item,
                    )?.let { actions -> host.selectPluginAction(item, actions) }
                }.onFailure { error ->
                    Log.w(LOG_TAG, "Failed to resolve primary Explorer plugin action", error)
                }.getOrNull()
            }
            ExplorerItemActionPolicy.resolve(item, pluginPrimaryAction)
        }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { state ->
                if (
                    bindGeneration != mBindGeneration ||
                    actionBindGeneration != mActionBindGeneration
                ) {
                    return@subscribe
                }

                mPrimaryPluginAction = state.pluginPrimaryAction
                val hasPrimaryAction = state.primaryAction != null || state.pluginPrimaryAction != null
                val hasActionIcons = hasPrimaryAction ||
                    state.editVisible ||
                    state.runVisible ||
                    state.installVisible ||
                    state.infoVisible
                if (host.isInSelectionMode) {
                    setActionContainerVisibility(if (hasActionIcons) INVISIBLE else GONE)
                    setVisibilityIf(mOptions, INVISIBLE)
                    return@subscribe
                }
                if (hasActionIcons) {
                    state.primaryAction?.let(::bindPrimaryViewer)
                        ?: state.pluginPrimaryAction?.let(::bindPrimaryPluginAction)
                    state.pluginPrimaryAction?.let { action ->
                        mPrimaryViewer.contentDescription = action.menuTitle
                    }
                    setVisibilityIf(mPrimaryViewer, hasPrimaryAction)
                    setVisibilityIf(mEdit, state.editVisible)
                    bindRunAction(state.runAsMedia)
                    setVisibilityIf(mRun, state.runVisible)
                    setVisibilityIf(mInstall, state.installVisible)
                    setVisibilityIf(mInfo, state.infoVisible)
                    setActionContainerVisibility(true)
                } else {
                    setActionContainerVisibility(false)
                }
            }
    }

    private fun setVisibilityWith(view: View, callable: () -> Boolean) {
        Observable.fromCallable(callable)
            .subscribeOn(Schedulers.computation())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { isVisible ->
                if (view.isVisible != isVisible) {
                    view.isVisible = isVisible
                }
            }
    }

    private fun setVisibilityIf(view: View, visibility: Int) {
        if (view.visibility != visibility) {
            view.visibility = visibility
        }
    }

    private fun setVisibilityIf(view: View, visible: Boolean) {
        setVisibilityIf(view, if (visible) VISIBLE else GONE)
    }

    override fun onViewRecycled() {
        super.onViewRecycled()
        mBindGeneration++
        mActionBindGeneration++
        mName.text = null
        mFileDate.text = null
        mFileSize.text = null
        mItem.setBackgroundColor(host.context.getColor(R.color.item_background_dark))
        setVisibilityIf(mFirstChar, INVISIBLE)
        setActionContainerVisibility(false)
        setVisibilityIf(mOptions, true)
    }

    private fun onItemClick() {
        if (host.isInSelectionMode) {
            host.toggleItemSelection(mExplorerItem)
            return
        }
        host.openByDefaultClick(itemView, mExplorerItem)
    }

    private fun bindSelectionState(item: ExplorerItem) {
        val selected = host.isItemSelected(item)
        mItem.isSelected = selected
        mItem.setBackgroundColor(host.context.getColor(if (selected) R.color.window_background_selected else R.color.item_background_dark))
        setVisibilityIf(
            mOptions,
            when {
                item is ArchiveExplorerItem -> GONE
                host.isInSelectionMode -> INVISIBLE
                else -> VISIBLE
            },
        )
        if (host.isInSelectionMode) {
            if (mActionContainerRequested == VISIBLE) {
                setActionContainerVisibility(INVISIBLE)
            }
        }
    }

    private fun bindPrimaryViewer(action: ExplorerPrimaryAction) {
        val (iconRes, contentDescriptionRes) = when (action) {
            ExplorerPrimaryAction.DOCUMENT_PREVIEWER -> {
                R.drawable.ic_previewer_web_page to R.string.text_preview
            }
            ExplorerPrimaryAction.IMAGE_VIEW -> {
                R.drawable.ic_eye to R.string.text_view
            }
            ExplorerPrimaryAction.IMAGE_VIEW_EXTERNAL -> {
                R.drawable.ic_eye to R.string.text_view
            }
            ExplorerPrimaryAction.MEDIA_PLAY -> {
                R.drawable.ic_play_media to R.string.text_play
            }
        }
        mPrimaryViewer.setImageResource(iconRes)
        mPrimaryViewer.contentDescription = host.context.getString(contentDescriptionRes)
    }

    // Only an archive the host browses reaches here (ExplorerItemActionPolicy); it shows the host's eye.
    // zh-CN: 只有宿主浏览的压缩包会走到这里 (ExplorerItemActionPolicy), 显示宿主的 "查看" 图标.
    private fun bindPrimaryPluginAction(action: ResolvedExplorerAction) {
        mPrimaryViewer.setImageResource(R.drawable.ic_eye)
        mPrimaryViewer.contentDescription = action.menuTitle
    }

    private fun bindRunAction(asMedia: Boolean) {
        mRun.setImageResource(
            if (asMedia) R.drawable.ic_play_media else R.drawable.ic_run_explorer_btn,
        )
        mRun.contentDescription = host.context.getString(
            if (asMedia) R.string.text_play else R.string.text_run,
        )
    }

    private fun openPrimaryViewer() {
        val action = ExplorerPrimaryActionResolver.resolve(mExplorerItem.type)
        val pluginAction = mPrimaryPluginAction
        if (action == null && pluginAction == null) return
        host.hideHostDialog()
        host.explorerView.recordRecentFile(mExplorerItem)
        if (mExplorerItem is ArchiveExplorerFileItem) {
            host.openArchiveEntry(mExplorerItem as ArchiveExplorerFileItem, action)
            host.notifyItemOperated(mExplorerItem)
            return
        }
        if (
            host.launchOfficialMediaOrShowGuidance(
                entryPoint = ExplorerActionEntryPoint.PRIMARY_BUTTON,
                item = mExplorerItem,
                preResolvedAction = pluginAction,
            )
        ) {
            host.notifyItemOperated(mExplorerItem)
            return
        }
        if (
            host.launchDocumentPreviewerOrShowGuidance(
                entryPoint = ExplorerActionEntryPoint.PRIMARY_BUTTON,
                item = mExplorerItem,
                preResolvedAction = pluginAction,
            )
        ) {
            host.notifyItemOperated(mExplorerItem)
            return
        }
        val fallback = { openHostPrimaryViewer(action) }
        if (pluginAction != null) {
            ExplorerActionExecution.withFallback(
                attempt = {
                    host.launchPluginAction(
                        ExplorerActionEntryPoint.PRIMARY_BUTTON,
                        pluginAction,
                        mExplorerItem,
                    )
                },
                fallback = fallback,
            )
        } else {
            fallback()
        }
        host.notifyItemOperated(mExplorerItem)
    }

    private fun openHostPrimaryViewer(action: ExplorerPrimaryAction?) {
        when (action) {
            ExplorerPrimaryAction.DOCUMENT_PREVIEWER -> {
                host.launchDocumentPreviewerOrShowGuidance(
                    ExplorerActionEntryPoint.PRIMARY_BUTTON,
                    mExplorerItem,
                )
            }
            ExplorerPrimaryAction.IMAGE_VIEW,
            ExplorerPrimaryAction.IMAGE_VIEW_EXTERNAL,
            null,
            -> {
                mExplorerItem.view(host.context)
            }
            ExplorerPrimaryAction.MEDIA_PLAY -> {
                mExplorerItem.play(host.context)
            }
        }
    }

    private fun run() {
        host.hideHostDialog()
        host.explorerView.recordRecentFile(mExplorerItem)
        when {
            mExplorerItem.isExecutable -> {
                Scripts.runInteractive(host.context, ScriptFile(mExplorerItem.path))
                host.notifyItemOperated(mExplorerItem)
            }
            host.launchOfficialMediaOrShowGuidance(
                ExplorerActionEntryPoint.PRIMARY_BUTTON,
                mExplorerItem,
            ) -> {
                host.notifyItemOperated(mExplorerItem)
            }
            mExplorerItem.isMediaPlayable -> {
                mExplorerItem.play(host.explorerView)
                host.notifyItemOperated(mExplorerItem)
            }
        }
    }

    private fun edit() {
        host.hideHostDialog()
        host.explorerView.recordRecentFile(mExplorerItem)

        when {
            mExplorerItem.isTextEditable -> {
                Scripts.edit(host.context, ScriptFile(mExplorerItem.path))
                host.notifyItemOperated(mExplorerItem)
            }
            mExplorerItem.isExternalEditable -> {
                mExplorerItem.edit(host.explorerView)
                host.notifyItemOperated(mExplorerItem)
            }
        }
    }

    private fun showInfo(
        item: ExplorerItem = mExplorerItem,
        primaryPluginAction: ResolvedExplorerAction? = mPrimaryPluginAction,
    ) = host.showItemInfo(item, primaryPluginAction)

    private fun install() {
        host.hideHostDialog()
        when {
            mExplorerItem.isInstallable -> {
                PackageInstallRouter.install(host.explorerView.context, File(mExplorerItem.path))
                host.notifyItemOperated(mExplorerItem)
            }
            else -> {
                mExplorerItem.view(host.explorerView)
                host.notifyItemOperated(mExplorerItem)
            }
        }
    }

    @SuppressLint("CheckResult")
    private fun showOptionsMenu() {
        if (mExplorerItem is PrivilegedExplorerItem) {
            host.explorerView.showPrivilegedFileMenu(mOptions, mExplorerItem)
            return
        }
        val actionItem = mExplorerItem
        val actionPrimaryPlugin = mPrimaryPluginAction
        val popupMenu = PopupMenu(host.context, mOptions)
        val menu = popupMenu.menu
        // A narrow row offers its collapsed buttons first, before the inflated items (appendix B Q17).
        // zh-CN: 窄行把收起的按钮放在最前, 位于加载的菜单项之前 (附录 B Q17).
        val collapsedMenuItems = collapsedActions().associateBy { view ->
            View.generateViewId().also { menuId -> menu.add(Menu.NONE, menuId, Menu.NONE, view.contentDescription) }
        }
        popupMenu.inflate(R.menu.menu_script_options)
        // Keep the host package information reachable when a plugin fills its row icon slot.
        if (!actionItem.isInstallable || mInfo.isVisible) {
            menu.removeItem(R.id.action_info)
        }
        if (!mExplorerItem.type.isImageFile()) {
            menu.removeItem(R.id.action_edit_by_other_apps)
        }
        if (!mExplorerItem.isExecutable) {
            menu.removeItem(R.id.action_create_shortcut)
            menu.removeItem(R.id.action_timed_task)
            menu.removeItem(R.id.action_run_repeatedly)
            menu.removeItem(R.id.action_floating_run)
        }
        if (!mExplorerItem.isExecutable || !DebugRun.isCandidateName(mExplorerItem.name)) {
            menu.removeItem(R.id.action_debug_run)
        }
        if (!mExplorerItem.canMove()) {
            menu.removeItem(R.id.action_move_to)
        }
        if (!mExplorerItem.canCopy()) {
            menu.removeItem(R.id.action_copy_to)
        }
        host.explorerView.crossPaneTransfer.prepareMenu(menu, mExplorerItem)
        if (!mExplorerItem.canRename()) {
            menu.removeItem(R.id.action_rename)
        }
        if (!mExplorerItem.canDelete()) {
            menu.removeItem(R.id.action_delete)
        }
        if (!mExplorerItem.isTextEditable) {
            menu.removeItem(R.id.action_version_history)
        }
        if (!mExplorerItem.canBuildApk()) {
            menu.removeItem(R.id.action_build_apk)
        }
        if (!mExplorerItem.canSetAsWorkingDir()) {
            menu.removeItem(R.id.action_set_as_working_dir)
        }
        host.explorerView.prepareFavoriteMenuItem(menu, mExplorerItem)
        val samplePath = PFile(host.context.filesDir, WorkspaceFileProvider.SAMPLE_PATH).path
        if (!mExplorerItem.path.startsWith(samplePath)) {
            menu.removeItem(R.id.action_reset)
        }
        // "Run with AutoJs4" is offered only for the files AutoJs4 can execute (.js and .auto), and only while the AutoJs4
        // Runtime plugin is installed (D20: no install item, the Plugin Center offers the plugin); the items come from the
        // host (AutoJs4 Runtime 1.0.1, views without plugin actions) or from the plugin's catalog (1.1.0 and later, P8.2),
        // never from both.
        // zh-CN: "使用 AutoJs4 运行" 只用于 AutoJs4 能执行的文件 (.js 与 .auto), 且仅在安装了 AutoJs4 Runtime 插件时提供
        // (D20: 不再有安装项, 插件中心提供该插件); 这些项来自宿主 (AutoJs4 Runtime 1.0.1, 以及没有插件动作的视图) 或插件的 catalog
        // (1.1.0 及以后, P8.2), 不会同时来自两者.
        val autoJs4File = AutoJs4ScriptSource.isAutoJs4FileType(mExplorerItem.type)
        val allPluginActions = host.pluginActionProvider?.fileMenuActions().orEmpty()
        if (!autoJs4File || !ExplorerOptionsMenu.isAutoJs4Shown(AutoJs4RuntimePluginUi.isInstalled(host.context), allPluginActions)) {
            menu.removeItem(R.id.action_run_with_autojs4)
            menu.removeItem(R.id.action_compare_with_autojs4)
        }
        val pluginActions = runCatching {
            host.pluginActionProvider?.actionsFor(
                host.pluginActionSurface,
                ExplorerActionEntryPoint.OVERFLOW_MENU,
                actionItem,
            ).orEmpty().filter { ExplorerHostEngineActionPolicy.appliesTo(it.descriptor, directory = false, autoJs4File = autoJs4File, project = false) }
        }.getOrElse { error ->
            Log.w(LOG_TAG, "Failed to resolve Explorer plugin actions", error)
            emptyList()
        }
        // The menu layout (D20 / D21): "More" last, each plugin under its first-level menu, the user's layout over it.
        // zh-CN: 菜单布局 (D20 / D21): "更多" 在最后, 每个插件位于其一级菜单下, 再叠加用户布局.
        val pluginMenuItems = ExplorerOptionsMenu.arrange(
            context = host.context,
            menu = menu,
            leading = collapsedMenuItems.keys,
            pluginActions = pluginActions,
            allPluginActions = allPluginActions,
        ).pluginActions
        popupMenu.setOnMenuItemClickListener { menuItem ->
            // A submenu opens by itself. zh-CN: 子菜单自行打开.
            if (menuItem.hasSubMenu()) return@setOnMenuItemClickListener false
            collapsedMenuItems[menuItem.itemId]?.let { view ->
                view.performClick()
                return@setOnMenuItemClickListener true
            }
            if (menuItem.itemId == R.id.action_customize_menu) {
                ExplorerMenuCustomizationActivity.launch(host.context)
                return@setOnMenuItemClickListener true
            }
            if (menuItem.itemId == R.id.action_info) {
                showInfo(actionItem, actionPrimaryPlugin)
                return@setOnMenuItemClickListener true
            }
            val pluginAction = pluginMenuItems[menuItem.itemId]
            if (pluginAction == null) {
                return@setOnMenuItemClickListener host.onBuiltInMenuItem(menuItem)
            }
            host.dispatchPluginAction(
                host.context,
                host.pluginActionSurface,
                ExplorerActionEntryPoint.OVERFLOW_MENU,
                listOf(actionItem),
                pluginAction,
            )
                .onSuccess { host.notifyItemOperated(mExplorerItem) }
                .onFailure { error ->
                    Log.w(LOG_TAG, "Failed to launch Explorer plugin action from the file menu", error)
                    ExplorerActionFailureText.showToast(host.context, error, pluginAction)
                }
            true
        }
        popupMenu.show()
    }

    private fun <R> withItemSelected(func: () -> R): R {
        host.selectItem(mExplorerItem)
        return func.invoke()
    }
}
