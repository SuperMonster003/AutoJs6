package org.autojs.autojs.core.plugin.center

import android.annotation.SuppressLint
import android.content.Context
import android.content.DialogInterface
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.text.format.Formatter
import android.util.LruCache
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.isVisible
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import java.lang.ref.WeakReference
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.noties.markwon.Markwon
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.core.plugin.center.download.PluginDownloads
import org.autojs.autojs.HostUi
import org.autojs.autojs.network.UpdateIgnoreStore
import org.autojs.autojs.runtime.api.modules.cvt.core.Bytes
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.dialog.InfoDialog
import org.autojs.autojs.ui.dialog.InfoDialogItems
import org.autojs.autojs.ui.settings.PluginReleaseHistorySources
import org.autojs.autojs.ui.settings.ReleaseHistoryRepository
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.DialogUtils.makeSettingsLaunchable
import org.autojs.autojs.util.DialogUtils.makeTextCopyable
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DisplayUtils
import org.autojs.autojs.util.TimeUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.ViewUtils.colorFilterWithDesaturateOrNull
import org.autojs.autojs.util.ViewUtils.toCircular
import org.autojs.autojs6.R

object PluginInfoDialogManager {

    // The open information dialog and the item it shows, so later plugin lists can refresh it. Weak, so a
    // dialog its activity dropped is not retained; the dialog itself keeps the entry alive while it shows.
    // zh-CN: 当前打开的信息对话框及其显示的条目, 供之后的插件列表刷新使用. 使用弱引用, 不保留被 Activity 丢弃的对话框;
    // 对话框显示期间由其自身保持该条目可达.
    private var current: WeakReference<ShownInfo>? = null
    private val remoteDialogIconCache = object : LruCache<String, Bitmap>(40) {}

    /**
     * Drops the remote icons of the information dialog; developer options > clear plugin center cache calls it.
     * zh-CN: 丢弃信息对话框的远程图标; 开发者选项 > 清理插件中心缓存 会调用它.
     */
    internal fun clearRemoteIconCache() = remoteDialogIconCache.evictAll()

    /** One shown information dialog; [item] follows in-place refreshes. zh-CN: 一个已显示的信息对话框; [item] 随原地刷新更新. */
    private class ShownInfo(
        val infoDialog: InfoDialog,
        var item: PluginCenterItem,
        val onUserAction: ((PluginCenterItem) -> Unit)?,
        val readOnly: Boolean,
        // A row of the "Deferred plugins" page (plugin-center P23.2). zh-CN: "暂缓的插件" 页面的行 (plugin-center P23.2).
        val deferred: PluginDeferredPage.Row? = null,
    ) {
        val dialog: MaterialDialog get() = infoDialog.dialog
    }

    /**
     * Follows a new plugin list while a dialog is open ([PluginInfoDialogRefreshPolicy]): an
     * unchanged item keeps the dialog as it is, changed rows are updated in place, and only a
     * change of the action buttons replaces the dialog. Replacing it for every list published
     * after a cold start made the dialog flash.
     *
     * zh-CN: 对话框打开期间跟随新的插件列表 ([PluginInfoDialogRefreshPolicy]): 条目未变化时保持不动,
     * 行内容变化时原地更新, 只有操作按钮变化才替换对话框. 此前冷启动后每发布一份列表就替换一次对话框, 造成闪烁.
     */
    fun refreshIfShowing(context: Context, allItems: List<PluginCenterItem>) {
        val shown = current?.get() ?: return
        if (!shown.dialog.isShowing) return
        // The details of a deferred release are not those of the list of Plugin Center, even for the same package (P23.2).
        // zh-CN: 暂缓发行的详情与插件中心列表的条目无关, 即使包名相同 (P23.2).
        if (shown.deferred != null) return
        val target = allItems.firstOrNull { it.packageName == shown.item.packageName } ?: return
        val refresh = PluginInfoDialogRefreshPolicy.decide(shown.item, target).let {
            if (shown.readOnly && it == PluginInfoDialogRefreshPolicy.Refresh.REBUILD) PluginInfoDialogRefreshPolicy.Refresh.IN_PLACE else it
        }
        when (refresh) {
            PluginInfoDialogRefreshPolicy.Refresh.NONE -> Unit
            PluginInfoDialogRefreshPolicy.Refresh.IN_PLACE -> {
                val rebindIcon = PluginInfoDialogRefreshPolicy.iconChanged(shown.item, target)
                shown.item = target
                bindInfo(context, shown.infoDialog, infoFor(context, target), rebindIcon)
            }
            PluginInfoDialogRefreshPolicy.Refresh.REBUILD -> {
                showPluginInfoDialog(context, target, shown.onUserAction, shown.readOnly)
                shown.dialog.dismiss()
            }
        }
    }

    @JvmStatic
    @JvmOverloads
    fun showPluginInfoDialog(
        context: Context,
        item: PluginCenterItem,
        onUserAction: ((PluginCenterItem) -> Unit)? = null,
        readOnly: Boolean = false,
    ): InfoDialog {
        val infoDialog = InfoDialog(context)
        val shown = ShownInfo(infoDialog, item, onUserAction, readOnly)
        val info = infoFor(context, item)
        addRows(infoDialog.items)

        infoDialog.builder
            .limitIconToDefaultSize()
            .title(info.title)
            .negativeText(R.string.dialog_button_dismiss)
            .onNegative { d, _ -> d.dismiss() }
            .autoDismiss(false)
            .apply {
                if (!readOnly) {
                    applyNeutralAction(context, shown)
                    applyPackageOptions(context, shown)
                }
            }
            // The dismiss listener lives as long as the dialog and keeps [shown] reachable for the weak [current].
            // zh-CN: 关闭监听与对话框同生命周期, 使 [shown] 对弱引用 [current] 保持可达.
            .let { infoDialog.show(DialogInterface.OnDismissListener { if (current?.get() === shown) current = null }) }

        current = WeakReference(shown)

        bindInfo(context, infoDialog, info, rebindIcon = true)
        if (item.isInstalled && !readOnly) {
            infoDialog.dialog.makeSettingsLaunchable({ it.iconView }, info.packageName)
        }

        // If the index does not provide size, try to HEAD request to get it, update display after success.
        // zh-CN: 若索引未给 size, 尝试 HEAD 获取, 成功后更新显示.
        if (info.packageSize <= 0) {
            info.apkUrl.takeUnless { it.isNullOrBlank() }?.let { url ->
                infoDialog.scope.launch {
                    val size = withContext(Dispatchers.IO) { PluginInstaller.probeContentLength(url) }
                    if (size != null && size > 0 && current?.get() === shown) {
                        infoDialog.items["pluginItemInfoPackageSize"].setValueIfAbsent(formatSize(size))
                    }
                }
            }
        }

        return infoDialog
    }

    /**
     * The details of a row of the "Deferred plugins" page (plugin-center P23.2): the dialog of a plugin that is not installed,
     * without "Install" and without the options of downloaded packages. Its state names the installed version, if any, and
     * the AutoJs6 versionCode the release needs; the neutral button opens the release history of the plugin (greyed out when
     * there is none).
     * zh-CN: "暂缓的插件" 页面中一行的详情 (plugin-center P23.2): 未安装插件的对话框, 没有 "安装", 也没有已下载安装包的选项. 状态一行注明已安装的版本
     * (若有) 与发行所需的 AutoJs6 versionCode; 中性按钮打开插件的发行历史 (没有时置灰).
     */
    fun showDeferredPluginInfoDialog(context: Context, item: PluginCenterItem, row: PluginDeferredPage.Row?): InfoDialog {
        val deferred = row ?: PluginDeferredPage.Row(item.requiresHostVersion)
        val infoDialog = InfoDialog(context)
        val shown = ShownInfo(infoDialog, item, onUserAction = null, readOnly = true, deferred = deferred)
        val info = infoFor(context, item, deferred)
        addRows(infoDialog.items)

        infoDialog.builder
            .limitIconToDefaultSize()
            .title(info.title)
            .negativeText(R.string.dialog_button_dismiss)
            .onNegative { d, _ -> d.dismiss() }
            .neutralText(R.string.dialog_button_release_history)
            .neutralColorRes(R.color.dialog_button_hint)
            .onNeutral { d, _ ->
                infoDialog.scope.launch {
                    if (PluginReleaseHistorySources.isAvailable(context, item.packageName, item.source)) {
                        HostUi.delegate.openPluginPackageReleaseHistory(context, item.packageName, item.title, item.source)
                    } else {
                        ViewUtils.showSnack(d.view, R.string.text_unavailable, false)
                    }
                }
            }
            .autoDismiss(false)
            .let { infoDialog.show(DialogInterface.OnDismissListener { if (current?.get() === shown) current = null }) }

        current = WeakReference(shown)
        bindInfo(context, infoDialog, info, rebindIcon = true)
        infoDialog.scope.launch {
            if (!PluginReleaseHistorySources.isAvailable(context, item.packageName, item.source) && current?.get() === shown) {
                infoDialog.dialog.getActionButton(DialogAction.NEUTRAL)?.setTextColor(context.getColor(R.color.dialog_button_unavailable))
            }
        }
        return infoDialog
    }

    private fun infoFor(context: Context, item: PluginCenterItem, deferred: PluginDeferredPage.Row? = null): PluginInfoBase = if (deferred != null) {
        PluginInfoInstallable(
            item = item,
            states = listOfNotNull(
                deferred.installedVersion?.let { context.getString(R.string.text_plugin_deferred_installed_version, it) }
                    ?: context.getString(R.string.text_not_installed),
                deferred.requiresHostVersion?.let { context.getString(R.string.text_plugin_deferred_requires_host_version, it) },
            ),
            lastInstallTime = item.lastInstallTime,
            lastUninstallTime = item.lastUninstallTime,
        )
    } else if (item.isInstalled) {
        PluginInfoInstalled(
            item = item,
            states = parseStates(context, item),
            updatableVersion = item.updatableVersionSummary,
            firstInstallTime = item.firstInstallTime,
            lastUpdateTime = item.lastUpdateTime,
        )
    } else {
        PluginInfoInstallable(
            item = item,
            states = listOf(context.getString(R.string.text_installable)),
            lastInstallTime = item.lastInstallTime,
            lastUninstallTime = item.lastUninstallTime,
        )
    }

    /**
     * The neutral button follows [PluginInfoDialogRefreshPolicy.neutralActionOf]; its callback reads the item
     * the dialog shows at click time, so in-place refreshes never leave it with stale download data.
     * zh-CN: 中性按钮由 [PluginInfoDialogRefreshPolicy.neutralActionOf] 决定; 回调在点击时读取对话框当前显示的条目,
     * 原地刷新后不会使用过期的下载信息.
     */
    private fun MaterialDialog.Builder.applyNeutralAction(context: Context, shown: ShownInfo) {
        when (PluginInfoDialogRefreshPolicy.neutralActionOf(shown.item)) {
            PluginInfoDialogRefreshPolicy.NeutralAction.INSTALL -> {
                // A running download offers its cancel instead (plugin-center P3.3). zh-CN: 下载进行中时改为提供取消 (plugin-center P3.3).
                val manager = PluginDownloads.manager(context)
                val downloading = manager.state(shown.item.packageName).let { it.isActive && it !is PluginDownloadState.Installing }
                neutralText(if (downloading) R.string.dialog_button_cancel_download else R.string.text_install)
                neutralColorRes(if (downloading) R.color.dialog_button_caution else R.color.dialog_button_attraction)
                onNeutral { d, _ ->
                    d.dismiss()
                    val action = PluginCenterRowDownloadPolicy.actionOf(shown.item, manager.state(shown.item.packageName))
                    when (action) {
                        PluginCenterRowDownloadPolicy.Action.CANCEL -> {
                            manager.cancel(shown.item.packageName)
                            return@onNeutral
                        }
                        PluginCenterRowDownloadPolicy.Action.NONE -> return@onNeutral
                        else -> Unit
                    }
                    val info = infoFor(context, shown.item)
                    val url = info.validateApkUrlAndPrompt(context, d) ?: return@onNeutral
                    shown.onUserAction?.invoke(info.item)
                    val start = {
                        CoroutineScope(Dispatchers.Main).launch {
                            PluginInstaller.installFromUrlWithPrompt(context, url, info.sha256)
                        }
                        Unit
                    }
                    // A downloaded package installs without the prompts that come before a download (D1).
                    // zh-CN: 已下载的安装包直接安装, 不再出现下载之前的提示 (D1).
                    if (action == PluginCenterRowDownloadPolicy.Action.INSTALL_DOWNLOADED) start()
                    else PluginInstallCompatibilityPrompt.runBeforeDownload(context, info.item) { start() }
                }
            }
            PluginInfoDialogRefreshPolicy.NeutralAction.VIEW_UPDATE,
            PluginInfoDialogRefreshPolicy.NeutralAction.VIEW_MATCHED_VERSION -> {
                neutralText(
                    if (shown.item.requiresDowngradeReinstall) {
                        R.string.dialog_button_view_matched_version
                    } else {
                        R.string.dialog_button_view_update
                    },
                )
                neutralColorRes(R.color.dialog_button_attraction)
                onNeutral { d, _ ->
                    showUpdatablePluginInfoDialog(context, PluginInfoUpdatable(shown.item), d, shown.onUserAction)
                }
            }
            PluginInfoDialogRefreshPolicy.NeutralAction.NONE -> Unit
        }
    }

    /**
     * The options of the dialog: "Choose ABI to download and install" whenever the index offers a release of the plugin
     * (docs/feedback-680/ROADMAP.md P31.2, downloaded or not), then "Download again" and "Delete the package" while the
     * package store holds the plugin's release (finished or partly downloaded, plugin-center P3.4, D1). The last two close
     * the dialog; the row follows the new state.
     * zh-CN: 对话框的选项: 只要索引提供该插件的版本 (无论是否已下载) 就提供 "选择 ABI 下载安装" (docs/feedback-680/ROADMAP.md P31.2); 安装包仓库保存着插件的发布
     * (已下载或部分下载) 时再提供 "重新下载" 与 "删除安装包" (plugin-center P3.4, D1). 后两者会关闭对话框; 列表行随新状态更新.
     */
    private fun MaterialDialog.Builder.applyPackageOptions(context: Context, shown: ShownInfo) {
        val item = shown.item
        val chooser = MaterialDialog.OptionMenuItemSpec(context.getString(R.string.text_plugin_choose_abi_to_install)) { dialog ->
            // The dialog stays until a package is chosen, so cancelling the selector returns to it.
            // zh-CN: 选定安装包之前对话框保持显示, 取消选择器时回到这里.
            PluginAbiChooserDialog.show(context, shown.item) { dialog.dismiss() }
        }.takeIf { PluginAbiChooserDialog.isAvailable(item) }
        val packageOptions = downloadedPackageOptions(context, item)
        val all = listOfNotNull(chooser) + packageOptions
        if (all.isNotEmpty()) options(all)
    }

    /**
     * "Download again" and "Delete the package" while the package store holds [item]'s release (see [applyPackageOptions]);
     * empty otherwise. zh-CN: 安装包仓库保存着 [item] 的发布时的 "重新下载" 与 "删除安装包" (见 [applyPackageOptions]); 否则为空.
     */
    private fun downloadedPackageOptions(context: Context, item: PluginCenterItem): List<MaterialDialog.OptionMenuItemSpec> {
        val release = PluginCenterRowDownloadPolicy.releaseOf(item) ?: return emptyList()
        val state = PluginCenterRowDownloadPolicy.relevantState(item, PluginDownloads.manager(context).state(item.packageName))
        if (state !is PluginDownloadState.Downloaded && state !is PluginDownloadState.Partial) return emptyList()
        val key = state.target?.key ?: return emptyList()
        return listOf(
            MaterialDialog.OptionMenuItemSpec(context.getString(R.string.text_plugin_download_again)) { dialog ->
                dialog.dismiss()
                CoroutineScope(Dispatchers.Main).launch {
                    val request = PluginDownloads.requestFor(context, release.url, release.sha256)
                    val started = request != null && PluginDownloads.downloadAgain(context, request)
                    if (!started) ViewUtils.showToast(context, R.string.text_unavailable, true)
                }
            },
            MaterialDialog.OptionMenuItemSpec(context.getString(R.string.text_plugin_download_delete_package)) { dialog ->
                dialog.dismiss()
                CoroutineScope(Dispatchers.Main).launch {
                    val deleted = PluginDownloads.deletePackage(context, item.packageName, key)
                    ViewUtils.showToast(context, if (deleted) R.string.text_plugin_download_package_deleted else R.string.text_unavailable, !deleted)
                }
            },
        )
    }

    /**
     * The download state of [item]'s release for the state row (plugin-center P3.4): downloaded with the reason the last
     * installation did not finish, a part, a running download or installation, or a failure.
     * zh-CN: 状态行中 [item] 发布的下载状态 (plugin-center P3.4): 已下载及上次安装未完成的原因, 未下完的部分, 进行中的下载或安装, 或失败.
     */
    private fun downloadStates(context: Context, item: PluginCenterItem): List<String> {
        val state = PluginCenterRowDownloadPolicy.relevantState(item, PluginDownloads.manager(context).state(item.packageName))
        fun size(bytes: Long) = if (bytes > 0) Formatter.formatFileSize(context, bytes) else context.getString(R.string.text_unknown)
        return when (state) {
            PluginDownloadState.Idle -> emptyList()
            is PluginDownloadState.Queued -> listOf(context.getString(R.string.text_plugin_download_queued))
            is PluginDownloadState.Verifying -> listOf(context.getString(R.string.text_verifying))
            is PluginDownloadState.Downloading -> listOf(context.getString(R.string.text_downloading))
            is PluginDownloadState.Partial -> listOf(context.getString(R.string.text_plugin_download_paused, size(state.downloadedBytes), size(state.totalBytes)))
            is PluginDownloadState.Downloaded -> listOfNotNull(
                context.getString(R.string.text_plugin_downloaded),
                state.lastInstallFailure?.takeIf { it.isNotBlank() }?.let { context.getString(R.string.text_plugin_download_not_installed_reason, it) },
            )
            is PluginDownloadState.Installing -> listOf(
                context.getString(if (state.waiting) R.string.text_plugin_download_waiting_to_install else R.string.text_plugin_download_installing),
            )
            is PluginDownloadState.Failed -> listOf(
                when (val failure = state.failure) {
                    is PluginDownloadFailure.Fetch -> context.getString(
                        R.string.text_plugin_download_failed_reason, PluginInstaller.toFailure(context, failure.failure).message.lineSequence().first(),
                    )
                    is PluginDownloadFailure.Package -> context.getString(R.string.text_plugin_package_check_failed)
                },
            )
        }
    }

    private fun addRows(items: InfoDialogItems) = items.apply {
        addItem(R.string.text_label_state, id = "state").maxLines = 5
        addItem(R.string.plugin_item_info_mechanism, id = "mechanism")
        addItem(R.string.text_source, id = "pluginItemInfoSource")
        addItem(R.string.apk_info_package_name, id = "packageName").maxLines = 5
        addItem(R.string.text_version, id = "version")
        addItem(R.string.plugin_item_info_updatable_version, id = "updatableVersion").isVisible = false
        addItem(R.string.plugin_item_info_author, id = "pluginItemInfoAuthor").maxLines = 5
        addItem(R.string.plugin_item_info_collaborators, id = "pluginItemInfoCollaboratorsFirst").isVisible = false
        addItem(R.string.plugin_item_info_collaborators, id = "pluginItemInfoCollaboratorsSecond").isVisible = false
        addItem(R.string.plugin_item_info_collaborators, id = "pluginItemInfoCollaboratorsThird").isVisible = false
        addItem(R.string.text_description, id = "description").maxLines = 20
        addItem(R.string.plugin_item_info_package_size, id = "pluginItemInfoPackageSize")
        addItem(R.string.plugin_item_info_supported_abis, id = "pluginItemInfoSupportedAbis").maxLines = 3
        addItem(R.string.plugin_item_info_installed_abis, id = "pluginItemInfoInstalledAbis").apply {
            maxLines = 3
            isVisible = false
        }
        addItem(R.string.plugin_item_info_chosen_abi, id = "pluginItemInfoChosenAbi").apply {
            maxLines = 5
            isVisible = false
        }
        addItem(R.string.plugin_item_info_first_install_time, id = "pluginItemInfoFirstInstallTime").isVisible = false
        addItem(R.string.plugin_item_info_last_update_time, id = "pluginItemInfoLastUpdateTime").isVisible = false
        addItem(R.string.plugin_item_info_last_install_time, id = "pluginItemInfoLastInstallTime").isVisible = false
        addItem(R.string.plugin_item_info_last_uninstall_time, id = "pluginItemInfoLastUninstallTime").isVisible = false
    }

    /**
     * Writes [info] into the rows of a shown dialog, for the first bind and for in-place refreshes alike.
     * Optional rows are hidden again first, so a refresh never keeps a row the new item no longer has;
     * a package size probed over HTTP is kept while the item still has none. The icon is bound again
     * only when its source changed ([rebindIcon]); otherwise only the enabled tint is reapplied.
     * zh-CN: 把 [info] 写入已显示对话框的各行, 首次绑定与原地刷新共用. 先重新隐藏可选行, 刷新后不会残留新条目已没有的行;
     * 条目仍无大小时保留经 HTTP 探测到的安装包大小. 仅当图标来源变化 ([rebindIcon]) 时重新绑定图标, 否则只重新应用启用状态着色.
     */
    private fun bindInfo(context: Context, infoDialog: InfoDialog, info: PluginInfoBase, rebindIcon: Boolean) {
        val items = infoDialog.items
        val dialog = infoDialog.dialog
        if (dialog.titleView.text?.toString() != info.title) {
            dialog.setTitle(info.title)
            // The copy action captured the previous title text.
            // zh-CN: 复制动作捕获的是之前的标题文本.
            dialog.makeTextCopyable { it.titleView }
        }

        items["version"].key = context.getString(R.string.text_version)
        OPTIONAL_ROWS.forEach { items[it].isVisible = false }
        restoreEssentialViews(items, context, info)

        if (info.states.isEmpty()) {
            items["state"].isVisible = false
        } else {
            items["state"].isVisible = true
            items["state"].setValue(info.states.joinToString(" ${context.getString(R.string.symbol_pipe)} "))
        }

        items["packageName"].setValue(info.packageName)
        items["mechanism"].setValue(info.mechanism)
        items["pluginItemInfoSource"].setValue(resolveSourceText(context, info))
        items["version"].setValue(info.version)
        items["pluginItemInfoAuthor"].setValue(info.author)
        items["description"].setValue(info.description)
        val packageSize = info.packageSize.takeIf { it > 0 }?.let { formatSize(it) }
        if (packageSize != null) {
            items["pluginItemInfoPackageSize"].setValue(packageSize)
        } else {
            items["pluginItemInfoPackageSize"].setValueIfAbsent(null)
        }
        items["pluginItemInfoSupportedAbis"].setValue(
            PluginAbiUtils.formatSupportedAbisForDisplay(
                info.supportedAbis,
                context.getString(R.string.text_unknown),
                context.getString(R.string.text_all),
            ),
        )
        // Installed ABIs come from the installed package itself; the row stays hidden for
        // uninstalled plugins and for packages without native code.
        // zh-CN: "已安装 ABI" 取自已安装包本身; 未安装或无原生代码时不显示该行.
        info.installedAbis?.takeIf { it.isNotEmpty() }?.let { installedAbis ->
            items["pluginItemInfoInstalledAbis"].apply {
                setValue(PluginAbiUtils.formatAbiListOrFallback(installedAbis, context.getString(R.string.text_unknown)))
                isVisible = true
            }
        }
        // The ABI remembered in "Choose ABI to download and install" (feedback-680 P31.3); hidden for "Automatic".
        // zh-CN: "选择 ABI 下载安装" 中记住的 ABI (feedback-680 P31.3); "自动" 时不显示.
        PluginAbiChooserDialog.chosenText(context, info.item)?.let { chosen ->
            items["pluginItemInfoChosenAbi"].apply {
                setValue(chosen)
                isVisible = true
            }
        }
        if (rebindIcon) {
            bindDialogIcon(context, dialog, info)
        } else {
            dialog.iconView.colorFilterWithDesaturateOrNull(info.isEnabled, PluginCenterItemViewHolder.offIconAlpha(dialog.iconView.context))
        }
    }

    private val OPTIONAL_ROWS = listOf(
        "updatableVersion",
        "pluginItemInfoCollaboratorsFirst",
        "pluginItemInfoCollaboratorsSecond",
        "pluginItemInfoCollaboratorsThird",
        "pluginItemInfoInstalledAbis",
        "pluginItemInfoChosenAbi",
        "pluginItemInfoFirstInstallTime",
        "pluginItemInfoLastUpdateTime",
        "pluginItemInfoLastInstallTime",
        "pluginItemInfoLastUninstallTime",
    )

    private fun resolveSourceText(context: Context, info: PluginInfoBase): String {
        val source = info.item.source.takeIf {
            !info.item.installableApkUrl.isNullOrBlank() ||
                    !info.item.updatableApkUrl.isNullOrBlank() ||
                    !info.item.remoteIconUrl.isNullOrBlank() ||
                    !info.item.instructionMarkdownUrl.isNullOrBlank() ||
                    info.item.isOfficialVerified
        }
        return when (source) {
            PluginIndexSource.OFFICIAL -> context.getString(R.string.text_plugin_official)
            PluginIndexSource.THIRD_PARTY -> context.getString(R.string.text_plugin_third_party)
            null -> context.getString(R.string.text_unknown)
        }
    }

    private fun resolveInitialDialogIcon(context: Context, info: PluginInfoBase): Drawable {
        info.icon?.let { return toDialogCircularIcon(context, PluginInstalledIconResolver.forCurrentMode(it)) }
        val remoteUrl = info.remoteIconUrl?.takeIf { it.isNotBlank() }
        val preferredUrl = PluginIconUrlResolver.resolveForCurrentMode(context, remoteUrl, info.remoteNightIconUrl) ?: remoteUrl
        preferredUrl
            ?.let { url -> getCachedRemoteDialogIcon(context, url) }
            ?.let { return it }
        remoteUrl
            ?.takeIf { it != preferredUrl }
            ?.let { url -> getCachedRemoteDialogIcon(context, url) }
            ?.let { return it }

        val fallbackDrawable = buildDefaultDialogIconDrawable(context)
            ?: AppCompatResources.getDrawable(context, R.mipmap.ic_app_shortcut_plugin_center_adaptive_round)
            ?: AppCompatResources.getDrawable(context, R.drawable.ic_three_dots_outline_small)
            ?: error("Dialog icon fallback resource is missing.")
        return toDialogCircularIcon(context, fallbackDrawable)
    }

    private fun bindDialogIcon(context: Context, dialog: MaterialDialog, info: PluginInfoBase) {
        val background = PluginIconBackgroundPolicy.resolve(
            info.packageName, ViewUtils.isNightModeEnabled,
            info.item.iconBackgroundColor, info.item.nightIconBackgroundColor,
            info.icon?.let(PluginInstalledIconResolver::backgroundForCurrentMode),
        )
        // Keep the surface separate so disabled artwork is desaturated without fading its background.
        // zh-CN: 背景独立绘制, 禁用图稿灰度化时不降低圆形底色的透明度.
        dialog.iconView.background = toDialogCircularIcon(context, ColorDrawable(background), Color.TRANSPARENT)
        val initialDialogIcon = resolveInitialDialogIcon(context, info)
        dialog.setIcon(initialDialogIcon)
        dialog.iconView.colorFilterWithDesaturateOrNull(info.isEnabled, PluginCenterItemViewHolder.offIconAlpha(dialog.iconView.context))
        if (info.icon != null) return
        val remoteUrl = info.remoteIconUrl?.takeIf { it.isNotBlank() } ?: return
        val preferredUrl = PluginIconUrlResolver.resolveForCurrentMode(context, remoteUrl, info.remoteNightIconUrl) ?: remoteUrl
        val fallbackUrl = listOfNotNull(remoteUrl, info.remoteNightIconUrl)
            .firstOrNull { it.isNotBlank() && it != preferredUrl }

        getCachedRemoteDialogIcon(context, preferredUrl)?.let { cached ->
            dialog.setIcon(cached)
            dialog.iconView.colorFilterWithDesaturateOrNull(info.isEnabled, PluginCenterItemViewHolder.offIconAlpha(dialog.iconView.context))
            return
        }
        val fallbackCached = fallbackUrl?.let { url ->
            getCachedRemoteDialogIcon(context, url)
        }
        if (fallbackCached != null) {
            // Use opposite-mode cache only as temporary placeholder; still fetch preferred mode icon.
            dialog.setIcon(fallbackCached)
            dialog.iconView.colorFilterWithDesaturateOrNull(info.isEnabled, PluginCenterItemViewHolder.offIconAlpha(dialog.iconView.context))
        }

        val requestPlaceholder = fallbackCached ?: initialDialogIcon
        var request = buildDialogRemoteIconRequest(
            context = context,
            dialog = dialog,
            info = info,
            remoteUrl = preferredUrl,
            initialDialogIcon = requestPlaceholder,
        )
        if (fallbackUrl != null) {
            request = request.error(
                buildDialogRemoteIconRequest(
                    context = context,
                    dialog = dialog,
                    info = info,
                    remoteUrl = fallbackUrl,
                    initialDialogIcon = requestPlaceholder,
                ),
            )
        }
        request.into(dialog.iconView)
    }

    private fun buildDialogRemoteIconRequest(
        context: Context,
        dialog: MaterialDialog,
        info: PluginInfoBase,
        remoteUrl: String,
        initialDialogIcon: Drawable,
    ): RequestBuilder<Drawable> {
        return Glide.with(dialog.iconView)
            .load(remoteUrl)
            .placeholder(initialDialogIcon)
            .error(initialDialogIcon)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .skipMemoryCache(false)
            .dontAnimate()
            .listener(
                object : RequestListener<Drawable> {
                    override fun onLoadFailed(
                        e: GlideException?,
                        model: Any?,
                        target: Target<Drawable>,
                        isFirstResource: Boolean,
                    ): Boolean {
                        dialog.setIcon(initialDialogIcon)
                        dialog.iconView.colorFilterWithDesaturateOrNull(info.isEnabled, PluginCenterItemViewHolder.offIconAlpha(dialog.iconView.context))
                        return true
                    }

                    override fun onResourceReady(
                        resource: Drawable,
                        model: Any,
                        target: Target<Drawable>?,
                        dataSource: DataSource,
                        isFirstResource: Boolean,
                    ): Boolean {
                        val circular = toDialogCircularIcon(context, resource)
                        cacheRemoteDialogIcon(remoteUrl, resource)
                        dialog.setIcon(circular)
                        dialog.iconView.colorFilterWithDesaturateOrNull(info.isEnabled, PluginCenterItemViewHolder.offIconAlpha(dialog.iconView.context))
                        return true
                    }
                },
            )
    }

    private fun getCachedRemoteDialogIcon(context: Context, remoteUrl: String): Drawable? =
        remoteDialogIconCache.get(remoteUrl)?.let { BitmapDrawable(context.resources, it) }
            ?.let { toDialogCircularIcon(context, it) }

    private fun cacheRemoteDialogIcon(remoteUrl: String, drawable: Drawable) {
        // Own the pixels independently of Glide, and apply themed borders only when displayed.
        // zh-CN: 独立持有像素, 避免 Glide 回收影响缓存; 描边在显示时按当前主题生成.
        drawable.toBitmap().copy(Bitmap.Config.ARGB_8888, false)?.let { remoteDialogIconCache.put(remoteUrl, it) }
    }

    private fun buildDefaultDialogIconDrawable(context: Context): Drawable? =
        AppCompatResources.getDrawable(context, R.drawable.ic_plugin_center_default)
            ?.mutate()
            ?.also { d ->
                val adjustedImageContrastColor = ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), ThemeColorManager.colorPrimary, 2.3)
                DrawableCompat.setTint(d, adjustedImageContrastColor)
                DrawableCompat.setTintMode(d, PorterDuff.Mode.SRC_IN)
            }

    private fun toDialogCircularIcon(
        context: Context,
        source: Drawable,
        borderColor: Int = context.getColor(R.color.plugin_center_item_icon_border),
    ): Drawable =
        source.toCircular(
            context = context,
            sizePx = DisplayUtils.dpToPx(48.0F).roundToInt(),
            borderWidthPx = context.resources.getDimensionPixelSize(R.dimen.plugin_center_item_icon_border_width),
            borderColor = borderColor,
        )

    internal fun showUpdatablePluginInfoDialog(
        context: Context,
        info: PluginInfoUpdatable,
        parentDialog: MaterialDialog? = null,
        onUserAction: ((PluginCenterItem) -> Unit)? = null,
    ) {
        val url = info.validateApkUrlAndPrompt(context, parentDialog) ?: return
        parentDialog?.dismiss()

        val ignoreUpdateOption = MaterialDialog.OptionMenuItemSpec(context.getString(R.string.dialog_button_ignore_current_update)) { updateDialog ->
            MaterialDialog.Builder(context)
                .title(R.string.text_prompt)
                .content(R.string.prompt_add_ignored_plugin_version)
                .negativeText(R.string.dialog_button_cancel)
                .positiveText(R.string.dialog_button_confirm)
                .positiveColorRes(R.color.dialog_button_caution)
                .onPositive { _, _ ->
                    onUserAction?.invoke(info.item)
                    info.versionCode?.takeIf { it > 0 }?.let {
                        UpdateIgnoreStore.ignoreVersion(info.packageName, it, info.item.versionName)
                    }
                    ViewUtils.showToast(context, R.string.text_done)
                    updateDialog.dismiss()
                }
                .showAdaptive()
        }

        val dialog = MaterialDialog.Builder(context)
            .title(info.version ?: info.title)
            .apply {
                if (!info.item.requiresDowngradeReinstall) {
                    options(listOf(ignoreUpdateOption))
                }
            }
            .content(R.string.text_retrieving_release_notes)
            .neutralText(R.string.dialog_button_release_history)
            .neutralColorRes(
                if (info.changelogUrl.isNullOrBlank() && info.changelogText.isNullOrBlank()) {
                    R.color.dialog_button_unavailable
                } else {
                    R.color.dialog_button_hint
                },
            )
            .onNeutral { d, _ ->
                if (info.changelogUrl.isNullOrBlank() && info.changelogText.isNullOrBlank()) {
                    ViewUtils.showSnack(d.view, R.string.text_unavailable, false)
                } else {
                    HostUi.delegate.openPluginReleaseHistory(
                        context = context,
                        title = info.title,
                        version = info.version,
                        changelogText = info.changelogText,
                        changelogUrl = info.changelogUrl,
                    )
                }
            }
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ -> d.dismiss() }
            .positiveText(
                if (info.item.requiresDowngradeReinstall) {
                    R.string.text_reinstall
                } else {
                    R.string.dialog_button_update_now
                },
            )
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { d, _ ->
                d.dismiss()
                onUserAction?.invoke(info.item)
                PluginInstallCompatibilityPrompt.runBeforeDownload(
                    context, info.item,
                    // A lower matched version: download and check it, uninstall, then install it from the store (P3.5).
                    // zh-CN: 较低的配套版本: 先下载并校验, 再卸载, 然后从仓库安装 (P3.5).
                    onReinstall = {
                        CoroutineScope(Dispatchers.Main).launch {
                            val request = PluginDownloads.requestFor(context, url, info.sha256)
                            if (request == null) info.item.uninstall(context) else PluginDownloads.reinstalls(context).start(request)
                        }
                    },
                ) {
                    CoroutineScope(Dispatchers.Main).launch {
                        PluginInstaller.installFromUrlWithPrompt(context, url, info.sha256)
                    }
                }
            }
            .autoDismiss(false)
            .showAdaptive()

        val notesJob = CoroutineScope(Dispatchers.Main).launch {
            val releaseNotes = ReleaseHistoryRepository().loadPluginReleaseNotes(
                url = info.changelogUrl,
                languageTag = ReleaseHistoryRepository.pluginLanguageTag(context),
                version = info.item.updatableVersionName.orEmpty(),
                inlineText = info.changelogText,
            ) ?: context.getString(R.string.text_no_release_notes)
            // The chosen ABI has no package in this update, so the automatic one is installed (feedback-680 P31.3, Q176).
            // zh-CN: 所选 ABI 在此更新中没有安装包, 改为安装自动挑选的包 (feedback-680 P31.3, Q176).
            val content = PluginAbiChooserDialog.updateFallbackNotice(context, info.item)?.let { notice ->
                buildString {
                    append("> ").append(notice).appendLine().appendLine()
                    append(releaseNotes)
                }
            } ?: releaseNotes
            if (dialog.isShowing) {
                dialog.contentView?.let { Markwon.create(context).setMarkdown(it, content) }
            }
        }
        dialog.setOnDismissListener { notesJob.cancel() }
    }

    private fun parseStates(context: Context, item: PluginCenterItem): List<String> {
        if (!item.isInstalled) {
            return listOf(context.getString(R.string.text_not_installed)) + downloadStates(context, item)
        }

        val states = mutableListOf<String>()

        val authText = when (item.authorizedState) {
            PluginAuthorizedState.OFFICIAL -> context.getString(R.string.text_plugin_official)
            PluginAuthorizedState.TRUSTED -> context.getString(R.string.text_plugin_trusted)
            PluginAuthorizedState.USER_GRANTED -> context.getString(R.string.text_plugin_authorized)
            PluginAuthorizedState.REQUIRED -> context.getString(R.string.text_plugin_authorization_required)
        }
        states += authText

        when (item.enabledState) {
            PluginEnabledState.READY -> states += context.getString(R.string.text_enabled)
            PluginEnabledState.DISABLED -> states += context.getString(R.string.text_disabled)
            is PluginEnabledState.ERROR -> {
                states += context.getString(R.string.text_disabled)
                states += context.getString(R.string.text_error)
            }
        }

        if (item.isUpdatable) {
            states += context.getString(R.string.text_updatable)
            states += downloadStates(context, item)
        }

        when (item.activatedState) {
            PluginActivatedState.RECOMMENDED -> states += context.getString(R.string.text_plugin_activation_recommended)
            PluginActivatedState.DONE -> states += context.getString(R.string.text_plugin_activated)
            else -> Unit
        }

        return states.filter { it.isNotBlank() }
    }

    private fun PluginInfoBase.validateApkUrlAndPrompt(context: Context, parentDialog: MaterialDialog?): String? {
        val url = this.apkUrl
        return when {
            url.isNullOrBlank() -> {
                MaterialDialog.Builder(context)
                    .title(R.string.text_prompt)
                    .content(R.string.error_no_available_url_provided_for_current_plugin)
                    .positiveText(R.string.dialog_button_dismiss)
                    .showAdaptive()
                parentDialog
                    ?.getActionButton(DialogAction.POSITIVE)
                    ?.setTextColor(context.getColor(R.color.dialog_button_unavailable))
                null
            }
            else -> url
        }
    }

    @SuppressLint("SetTextI18n")
    private fun restoreEssentialViews(items: InfoDialogItems, context: Context, info: PluginInfoBase) {
        if (info.collaborators.isNotEmpty()) {
            items["pluginItemInfoCollaboratorsFirst"].key = "${context.getString(R.string.plugin_item_info_collaborators)} [1/${info.collaborators.size}]"
            items["pluginItemInfoCollaboratorsFirst"].setValue(info.collaborators[0])
            items["pluginItemInfoCollaboratorsFirst"].isVisible = true
        }
        if (info.collaborators.size > 1) {
            items["pluginItemInfoCollaboratorsSecond"].key = "${context.getString(R.string.plugin_item_info_collaborators)} [2/${info.collaborators.size}]"
            items["pluginItemInfoCollaboratorsSecond"].setValue(info.collaborators[1])
            items["pluginItemInfoCollaboratorsSecond"].isVisible = true
        }
        if (info.collaborators.size > 2) {
            items["pluginItemInfoCollaboratorsThird"].key = "${context.getString(R.string.plugin_item_info_collaborators)} [3/${info.collaborators.size}]"
            items["pluginItemInfoCollaboratorsThird"].setValue(info.collaborators[2])
            items["pluginItemInfoCollaboratorsThird"].isVisible = true
        }
        when (info) {
            is PluginInfoUpdatable -> {
                /* No additional operations needed. */
            }
            is PluginInfoInstalled -> {
                info.updatableVersion?.let {
                    items["version"].key = context.getString(R.string.plugin_item_info_installed_version)
                    items["updatableVersion"].key = context.getString(
                        if (info.item.requiresDowngradeReinstall) {
                            R.string.plugin_item_info_matched_version
                        } else {
                            R.string.plugin_item_info_updatable_version
                        },
                    )
                    items["updatableVersion"].setValue(it)
                    items["updatableVersion"].isVisible = true
                }
                info.firstInstallTime?.setupListItemView(items["pluginItemInfoFirstInstallTime"])
                info.lastUpdateTime?.setupListItemView(items["pluginItemInfoLastUpdateTime"])
            }
            is PluginInfoInstallable -> {
                info.lastInstallTime?.setupListItemView(items["pluginItemInfoLastInstallTime"])
                info.lastUninstallTime?.setupListItemView(items["pluginItemInfoLastUninstallTime"])
            }
        }
    }

    private fun Long.setupListItemView(item: InfoDialogItems.Item) {
        this.takeIf { it > 0 }?.let {
            item.setValue(TimeUtils.formatTimestamp(it))
            item.isVisible = true
        }
    }

    private fun formatSize(size: Long): String = Bytes.string(
        source = size.toDouble(),
        fromUnit = "B",
        toUnit = "AUTO",
        useIecIdentifier = true,
        useSpace = true,
        fractionDigits = 1,
        trimTrailingZero = false,
        signature = "pluginItemInfo.getPackageSize",
    )

    private sealed interface PluginInfoBase {
        val item: PluginCenterItem
        val states: List<String> get() = emptyList()
        val isEnabled: Boolean get() = item.isEnabled
        val title: String get() = item.title
        val icon: Drawable? get() = item.icon
        val packageName: String get() = item.packageName
        val mechanism: String get() = item.mechanism.displayName
        val version: String? get() = item.versionSummary
        val versionCode: Long? get() = item.versionCode
        val remoteIconUrl: String? get() = item.remoteIconUrl
        val remoteNightIconUrl: String? get() = item.remoteNightIconUrl
        val author: String? get() = item.author
        val collaborators: List<String> get() = item.collaborators
        val description: String? get() = item.description
        val packageSize: Long
        val supportedAbis: List<String>? get() = item.supportedAbis
        val installedAbis: List<String>? get() = item.installedAbis
        val apkUrl: String? get() = item.installableApkUrl
        val sha256: String? get() = item.installableApkSha256
        val changelogUrl: String? get() = null
        val changelogText: String? get() = null
    }

    internal class PluginInfoUpdatable(
        override val item: PluginCenterItem,
        override val packageSize: Long = item.updatableApkSizeBytes ?: item.installableApkSizeBytes ?: 0L,
        override val version: String? = item.updatableVersionSummary,
        override val versionCode: Long? = item.updatableVersionCode,
        override val apkUrl: String? = item.updatableApkUrl ?: item.installableApkUrl,
        override val sha256: String? = item.updatableApkSha256 ?: item.installableApkSha256,
        override val changelogUrl: String? = item.updatableChangelogUrl,
        override val changelogText: String? = item.updatableChangelogText,
    ) : PluginInfoBase

    private data class PluginInfoInstallable(
        override val item: PluginCenterItem,
        override val states: List<String>,
        override val packageSize: Long = item.installableApkSizeBytes ?: 0L,
        val lastInstallTime: Long?,
        val lastUninstallTime: Long?,
    ) : PluginInfoBase

    private data class PluginInfoInstalled(
        override val item: PluginCenterItem,
        override val states: List<String>,
        override val packageSize: Long = item.packageSize,
        val updatableVersion: String? = null,
        val firstInstallTime: Long?,
        val lastUpdateTime: Long?,
    ) : PluginInfoBase

}
