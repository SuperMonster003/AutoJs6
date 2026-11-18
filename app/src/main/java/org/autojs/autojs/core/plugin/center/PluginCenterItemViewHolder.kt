package org.autojs.autojs.core.plugin.center

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.format.Formatter
import android.view.Gravity
import android.view.TouchDelegate
import android.view.View
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import de.hdodenhof.circleimageview.CircleImageView
import me.zhanghai.android.materialprogressbar.MaterialProgressBar
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Button
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Presentation
import org.autojs.autojs.core.plugin.center.PluginCenterRowDownloadPolicy.Status
import org.autojs.autojs.core.plugin.center.download.PluginDownloadFailure
import org.autojs.autojs.core.plugin.center.download.PluginDownloadState
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.ViewUtils.colorFilterWithDesaturateOrNull
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.PluginCenterRecyclerViewItemBinding
import kotlin.math.roundToInt

class PluginCenterItemViewHolder(
    private val itemViewBinding: PluginCenterRecyclerViewItemBinding,
    private val listener: PluginCenterItemAdapter.Listener,
    private val downloads: PluginCenterRowDownloads = PluginCenterRowDownloads.NONE,
    // Set on a page whose rows cannot install (plugin-center P23.2). zh-CN: 行不能安装的页面设置此项 (plugin-center P23.2).
    private val lock: PluginCenterRowLock? = null,
) : RecyclerView.ViewHolder(itemViewBinding.root) {

    private val context = itemViewBinding.root.context

    private val themeColor = ThemeColorManager.colorPrimary
    private val adjustedTextContrastColor =
        ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), themeColor, 3.2)
    private val adjustedImageContrastColor =
        ColorUtils.adjustColorForContrast(context.getColor(R.color.window_background), themeColor, 2.3)
    private val colorPrimary = context.getColor(R.color.text_color_primary)
    private val colorPrimaryA30 = context.getColor(R.color.text_color_primary_alpha_30)
    private val colorPrimaryA20 = context.getColor(R.color.text_color_primary_alpha_20)
    private val colorPrimaryA70 = context.getColor(R.color.text_color_primary_alpha_70)
    private val colorCaution = context.getColor(R.color.dialog_button_caution)

    private val iconView: CircleImageView = itemViewBinding.icon

    private val titleView = itemViewBinding.title
    private val versionInfoView = itemViewBinding.versionInfo
    private val authorView = itemViewBinding.author
    private val descriptionView = itemViewBinding.description

    private val switchView = itemViewBinding.sw
    private val downloadButton = itemViewBinding.downloadButton
    private val moreButton = itemViewBinding.more

    private val updatableBadgeView = itemViewBinding.updatableBadge
    private val attentionBadgeView = itemViewBinding.attentionBadge
    private val versionInfoForUpdateView = itemViewBinding.versionInfoForUpdate
    private val updateLineView = itemViewBinding.updateLine
    private val btnUpdateView = itemViewBinding.btnUpdate
    private val middleAreaView = itemViewBinding.itemMiddleArea
    private val updateButtonTouchHeight = itemViewBinding.root.resources.getDimensionPixelSize(R.dimen.plugin_center_update_button_touch_height)
    private val updateButtonTouchRect = Rect()

    /** The "More" menu while it shows; tests read it. zh-CN: 正在显示的 "更多" 菜单; 供测试读取. */
    internal var shownMoreMenu: PopupMenu? = null
        private set

    private var lastBoundPackageName: String? = null
    private var hasRemoteIconRequest = false
    private lateinit var currentItem: PluginCenterItem

    // The download state of the bound plugin, observed from bind to recycle (plugin-center T9).
    // zh-CN: 已绑定插件的下载状态, 从绑定到回收期间观察 (plugin-center T9).
    private var downloadObservation: AutoCloseable? = null
    private var observedPackageName: String? = null
    private var downloadState: PluginDownloadState = PluginDownloadState.Idle

    /** What the row shows for its download now; tests read it. zh-CN: 行当前针对其下载显示的内容; 供测试读取. */
    internal var downloadPresentation: Presentation = PluginCenterRowDownloadPolicy.IDLE
        private set

    private var downloadRing: MaterialProgressBar? = null
    private var downloadStatusView: View? = null
    private var downloadStatusProgress: MaterialProgressBar? = null
    private var downloadStatusText: TextView? = null

    init {
        // The main action cell is as wide as the wider of the switch and the download button in every row, so its center and
        // the "More" cell stay at the same x whichever of the two a row shows (plugin-center T25).
        // zh-CN: 主操作格在每一行都取开关与下载按钮中较宽者的宽度, 因此无论行显示哪一个, 其中心与 "更多" 格的 x 都相同 (plugin-center T25).
        itemViewBinding.primaryAction.updateLayoutParams { width = primaryActionWidth(switchView) }
        // The text column is one accessibility stop and opens the details (D17); the buttons inside keep their own taps.
        // zh-CN: 文字列是一个无障碍焦点, 点按打开详情 (D17); 其中的按钮仍各自响应点按.
        itemViewBinding.textArea.setOnClickListener { listener.onDetails(currentItem) }
        btnUpdateView.setOnClickListener { listener.onUpdate(currentItem) }
        moreButton.setOnClickListener { showMoreMenu() }
        // The "Update" pill is only as high as its text line, so the version lines keep one spacing; a touch delegate on the
        // middle area gives it a touch height of 32dp (appendix A Q55).
        // zh-CN: "更新" 胶囊只与其文字行同高, 版本各行保持同一间距; 中间区域上的触摸代理使其可点高度为 32dp (附录 A Q55).
        val relayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateUpdateButtonTouchArea() }
        middleAreaView.addOnLayoutChangeListener(relayout)
        btnUpdateView.addOnLayoutChangeListener(relayout)
    }

    private fun updateUpdateButtonTouchArea() {
        if (!updateLineView.isVisible || !btnUpdateView.isVisible || btnUpdateView.height == 0) {
            if (middleAreaView.touchDelegate != null) middleAreaView.touchDelegate = null
            updateButtonTouchRect.setEmpty()
            return
        }
        val rect = Rect()
        btnUpdateView.getHitRect(rect)
        rect.offset(updateLineView.left, updateLineView.top)
        val extra = (updateButtonTouchHeight - rect.height()).coerceAtLeast(0)
        rect.top -= extra / 2
        rect.bottom += extra - extra / 2
        if (rect == updateButtonTouchRect && middleAreaView.touchDelegate != null) return
        updateButtonTouchRect.set(rect)
        middleAreaView.touchDelegate = TouchDelegate(rect, btnUpdateView)
    }

    private fun bindAttentionBadge(attention: PluginCenterAttention?) {
        attentionBadgeView.isVisible = attention != null
        when (attention) {
            null -> Unit
            PluginCenterAttention.NEW_INSTALL -> {
                attentionBadgeView.setText(R.string.text_plugin_attention_new_install)
                attentionBadgeView.setTextColor(adjustedTextContrastColor)
            }
            PluginCenterAttention.ENABLE_FAILED -> {
                attentionBadgeView.setText(R.string.text_plugin_attention_enable_failed)
                attentionBadgeView.setTextColor(context.getColor(R.color.dialog_button_caution))
            }
        }
    }

    fun bind(item: PluginCenterItem) {
        currentItem = item
        iconView.circleBackgroundColor = PluginIconBackgroundPolicy.resolve(
            item.packageName, ViewUtils.isNightModeEnabled, item.iconBackgroundColor,
            item.nightIconBackgroundColor, item.icon?.let(PluginInstalledIconResolver::backgroundForCurrentMode),
        )
        itemView.findViewById<android.widget.TextView>(R.id.native_alignment_badge).isVisible =
            PluginNativeAlignmentPolicy.needsWarning(item.nativePageAlignment, org.autojs.autojs.core.plugin.nativealign.NativePageSize.current())
        val previousPackageName = lastBoundPackageName
        lastBoundPackageName = item.packageName

        val cachedPackageIcon = getCachedRemotePackageIcon(item.packageName)
            ?: getCachedRemotePackageIcon(item.packageName, isNightModeEnabled = !ViewUtils.isNightModeEnabled)
        item.icon?.let {
            clearRemoteIconRequest()
            iconView.setImageDrawable(PluginInstalledIconResolver.forCurrentMode(it))
        } ?: item.remoteIconUrl?.takeIf { it.isNotBlank() }?.let { url ->
            val preferredUrl = PluginIconUrlResolver.resolveForCurrentMode(context, url, item.remoteNightIconUrl) ?: url
            val fallbackUrl = listOfNotNull(url, item.remoteNightIconUrl)
                .firstOrNull { it.isNotBlank() && it != preferredUrl }
            val fallback = getCachedRemoteIcon(preferredUrl)
                ?: cachedPackageIcon
                ?: fallbackUrl?.let(::getCachedRemoteIcon)
                ?: iconView.drawable
                    ?.takeIf { previousPackageName == item.packageName }
                    ?.let(::copyDrawableForIconCache)
                ?: buildFallbackIconDrawable()
            val packageCacheKey = packageIconCacheKey(item.packageName)
            var request = buildRemoteIconRequest(
                url = preferredUrl,
                fallback = fallback,
                cacheKeys = listOf(remoteIconCacheKey(preferredUrl), packageCacheKey),
            )
            if (fallbackUrl != null) {
                request = request.error(
                    buildRemoteIconRequest(
                        url = fallbackUrl,
                        fallback = fallback,
                        cacheKeys = listOf(remoteIconCacheKey(fallbackUrl), packageCacheKey),
                    )
                )
            }
            request.into(iconView)
            hasRemoteIconRequest = true
        } ?: run {
            clearRemoteIconRequest()
            iconView.setImageDrawable(
                cachedPackageIcon
                    ?: iconView.drawable?.takeIf { previousPackageName == item.packageName }
                    ?: buildFallbackIconDrawable()
            )
        }

        iconView.setOnClickListener {
            if (currentItem.isInstalled) {
                IntentUtils.launchAppDetailsSettings(context, currentItem.packageName)
            } else {
                listener.onDetails(currentItem)
            }
        }
        iconView.setOnLongClickListener {
            if (currentItem.isInstalled) {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(currentItem.packageName)
                if (launchIntent == null) {
                    ViewUtils.showToast(context, R.string.summary_plugin_no_launch_page, true)
                } else {
                    launchIntent.startSafely(context, true) { error ->
                        ViewUtils.showToast(context, error.message ?: context.getString(R.string.text_unavailable), true)
                    }
                }
            } else if (lock != null) {
                listener.onDetails(currentItem)
            } else {
                listener.onInstall(currentItem)
            }
            true
        }

        switchView.setOnCheckedChangeListener(null)
        switchView.isChecked = item.isEnabled
        val showInstallAction = !item.isInstalled
        switchView.isVisible = !showInstallAction
        downloadButton.isVisible = showInstallAction
        if (showInstallAction) {
            // The tap acts on the download state at tap time (D7). zh-CN: 点按时按当时的下载状态执行 (D7).
            downloadButton.setOnClickListener { listener.onInstall(currentItem) }
        } else {
            downloadButton.setOnClickListener(null)
        }

        bindAttentionBadge(item.attention)
        titleView.text = item.title.takeUnless { it.isBlank() }
            ?: "[ ${context.getString(R.string.text_unknown_title_for_plugin)} ]"
        versionInfoView.text = item.versionSummary.takeUnless { it.isBlank() }
            ?: "[ ${context.getString(R.string.text_unknown_version_for_plugin)} ]"
        authorView.text = item.author.takeUnless { it.isNullOrBlank() }
            ?: "[ ${context.getString(R.string.text_unknown_author_for_plugin)} ]"
        descriptionView.text = item.description.takeUnless { it.isNullOrBlank() }
            ?: if (item.isUnindexedLegacySdkPlugin()) {
                "[ ${context.getString(R.string.text_plugin_legacy_sdk_not_in_index)} ]"
            } else {
                "[ ${context.getString(R.string.text_unknown_description_for_plugin)} ]"
            }

        // D17: every row has the same two cells on the right, [main action][More]; the update of an installed plugin is the
        // "Update" button at the end of its new version line, the other actions are in "More" (T25, appendix A Q49).
        // zh-CN: D17: 每行右侧都是同样的两格 [主操作][更多]; 已安装插件的更新是新版本行末尾的 "更新" 按钮, 其余操作在 "更多" 中 (T25, 附录 A Q49).
        val showUpdate = item.isInstalled && item.isUpdatable
        updateLineView.isVisible = showUpdate
        if (showUpdate) {
            versionInfoForUpdateView.text = item.updatableVersionSummary
        }
        moreButton.contentDescription = context.getString(R.string.text_plugin_more_cd, item.displayTitle())
        if (previousPackageName != item.packageName) shownMoreMenu?.dismiss()

        val visualEnabled = if (item.isInstalled) switchView.isChecked else true
        observeDownload(item)
        applyUiBySwitch(visualEnabled, item)

        if (item.isInstalled) {
            switchView.setOnCheckedChangeListener { _, isChecked ->
                listener.onToggleEnable(currentItem, isChecked)
                applyUiBySwitch(isChecked, item)
            }
        } else {
            switchView.setOnCheckedChangeListener(null)
        }
    }

    fun recycle() {
        iconView.cancelPendingInputEvents()
        clearRemoteIconRequest()
        lastBoundPackageName = null
        stopObservingDownload()
        shownMoreMenu?.dismiss()
    }

    /**
     * Shows the "More" menu of the bound plugin: Settings (with a settings page), Details, Uninstall (installed); the items
     * are read again at tap time from the item bound then (P8.4, [PluginCenterRowMoreMenu]).
     * zh-CN: 显示已绑定插件的 "更多" 菜单: 设置 (有设置页时), 详情, 卸载 (已安装时); 菜单项在点按时按当时绑定的条目重新读取 (P8.4, [PluginCenterRowMoreMenu]).
     */
    private fun showMoreMenu() {
        val item = currentItem
        shownMoreMenu?.dismiss()
        val popup = PopupMenu(moreButton.context, moreButton, Gravity.END)
        popup.inflate(R.menu.menu_plugin_center_item)
        val entries = PluginCenterRowMoreMenu.entriesOf(item)
        PluginCenterRowMoreMenu.Entry.entries.filterNot { it in entries }.forEach { popup.menu.removeItem(it.menuItemId) }
        popup.setOnMenuItemClickListener { menuItem ->
            PluginCenterRowMoreMenu.Entry.entries.firstOrNull { it.menuItemId == menuItem.itemId }?.let { entry ->
                PluginCenterRowMoreMenu.dispatch(entry, currentItem, listener)
                true
            } ?: false
        }
        popup.setOnDismissListener { if (shownMoreMenu === popup) shownMoreMenu = null }
        shownMoreMenu = popup
        popup.show()
    }

    /**
     * Observes the download state of [item]'s plugin; a holder bound again to the same plugin keeps its observation and
     * renders the new item with the state it has. A state of another plugin never reaches the row: the observation of the
     * previous plugin is closed first and late callbacks of it are dropped.
     * zh-CN: 观察 [item] 所属插件的下载状态; 再次绑定到同一插件时保留观察, 以已有的状态渲染新条目. 其他插件的状态不会到达本行: 先关闭前一个插件的观察,
     * 其迟到的回调一律丢弃.
     */
    private fun observeDownload(item: PluginCenterItem) {
        val packageName = item.packageName
        if (observedPackageName == packageName && downloadObservation != null) {
            renderDownload()
            return
        }
        stopObservingDownload()
        observedPackageName = packageName
        renderDownload()
        downloadObservation = downloads.observe(packageName) { state ->
            if (observedPackageName != packageName) return@observe
            downloadState = state
            renderDownload()
        }
    }

    private fun stopObservingDownload() {
        downloadObservation?.close()
        downloadObservation = null
        observedPackageName = null
        downloadState = PluginDownloadState.Idle
    }

    private fun renderDownload() {
        val item = currentItem
        val presentation = PluginCenterRowDownloadPolicy.presentationOf(item, downloadState)
        downloadPresentation = presentation
        renderBadge(item, presentation)
        if (item.isInstalled) {
            renderUpdateButton(item, presentation)
            downloadRing?.isVisible = false
        } else {
            renderInstallButton(item, presentation)
        }
        renderStatus(presentation)
    }

    /**
     * The badge slot after the title: "Downloaded" (D1) before "Updatable" / "Reinstall required".
     * zh-CN: 标题后的徽标位置: "已下载" (D1) 优先于 "可更新" / "需要重新安装".
     */
    private fun renderBadge(item: PluginCenterItem, presentation: Presentation) {
        val showUpdate = item.isInstalled && item.isUpdatable
        updatableBadgeView.isVisible = presentation.downloaded || showUpdate
        updatableBadgeView.setText(
            when {
                presentation.downloaded -> R.string.text_plugin_downloaded
                item.requiresDowngradeReinstall -> R.string.text_reinstall_required
                else -> R.string.text_updatable
            },
        )
    }

    private fun renderInstallButton(item: PluginCenterItem, presentation: Presentation) {
        // All the icons are drawn in the same 24dp box of the 36dp button (T25); while installing only the ring shows.
        // zh-CN: 所有图标都绘制在 36dp 按钮内同一个 24dp 的框中 (T25); 安装期间只显示进度环.
        val (icon, descriptionRes) = when (presentation.button) {
            Button.DOWNLOAD -> R.drawable.ic_download_thicker to R.string.text_plugin_download_cd_download
            Button.CANCEL -> R.drawable.ic_stop_24dp to R.string.text_plugin_download_cd_cancel
            Button.INSTALL -> R.drawable.ic_install to R.string.text_plugin_download_cd_install
            Button.INSTALLING -> NO_ICON to R.string.text_plugin_download_cd_installing
            Button.FAILURE -> R.drawable.ic_warning_black_48dp to R.string.text_plugin_download_cd_failure
        }
        if (downloadButton.tag != icon) {
            if (icon == NO_ICON) downloadButton.setImageDrawable(null) else downloadButton.setImageResource(icon)
            downloadButton.tag = icon
        }
        val tint = when {
            lock != null -> colorPrimaryA30
            presentation.button == Button.FAILURE -> colorCaution
            presentation.button == Button.INSTALLING -> colorPrimaryA20
            else -> adjustedImageContrastColor
        }
        ImageViewCompat.setImageTintList(downloadButton, ColorStateList.valueOf(tint))
        downloadButton.isEnabled = lock == null && presentation.button != Button.INSTALLING
        downloadButton.contentDescription = when (lock) {
            null -> context.getString(descriptionRes, item.displayTitle())
            else -> context.getString(R.string.text_plugin_download_cd_deferred, item.displayTitle())
        }
        if (presentation.showsRing) {
            val ring = ensureRing()
            ring.isVisible = true
            applyProgress(ring, presentation.progress)
        } else {
            downloadRing?.isVisible = false
        }
    }

    private fun renderUpdateButton(item: PluginCenterItem, presentation: Presentation) {
        if (!item.isUpdatable) return
        btnUpdateView.setText(
            when (presentation.button) {
                Button.CANCEL -> R.string.dialog_button_cancel_download
                // A downloaded downgrade still uninstalls first (P3.5). zh-CN: 已下载的降级仍需先卸载 (P3.5).
                Button.INSTALL -> if (item.requiresDowngradeReinstall) R.string.text_reinstall else R.string.text_install
                Button.INSTALLING -> R.string.text_plugin_download_installing
                Button.DOWNLOAD, Button.FAILURE -> if (item.requiresDowngradeReinstall) R.string.text_reinstall else R.string.text_update
            },
        )
        btnUpdateView.isEnabled = presentation.button != Button.INSTALLING
        btnUpdateView.contentDescription = when (presentation.button) {
            Button.CANCEL -> context.getString(R.string.text_plugin_download_cd_cancel, item.displayTitle())
            Button.INSTALL -> context.getString(R.string.text_plugin_download_cd_install, item.displayTitle())
            Button.INSTALLING -> context.getString(R.string.text_plugin_download_cd_installing, item.displayTitle())
            Button.FAILURE -> context.getString(R.string.text_plugin_download_cd_failure, item.displayTitle())
            Button.DOWNLOAD -> null
        }
        applyUpdateButtonColors(switchView.isChecked)
    }

    private fun renderStatus(presentation: Presentation) {
        if (lock != null) {
            renderLockNote()
            return
        }
        val status = presentation.status
        if (status == null) {
            downloadStatusView?.isVisible = false
            return
        }
        ensureStatusViews()
        downloadStatusView?.isVisible = true
        downloadStatusProgress?.let { bar ->
            bar.isVisible = presentation.showsBar
            if (presentation.showsBar) applyProgress(bar, presentation.progress)
        }
        downloadStatusText?.let { text ->
            text.text = statusText(status)
            text.setTextColor(if (status is Status.Failed || status is Status.LastInstallFailure) colorCaution else colorPrimaryA70)
        }
    }

    /** The note of a row that cannot install, in place of the download state (P23.2). zh-CN: 不能安装的行的说明, 取代下载状态 (P23.2). */
    private fun renderLockNote() {
        val note = lock?.noteOf(currentItem)
        if (note.isNullOrEmpty()) {
            downloadStatusView?.isVisible = false
            return
        }
        ensureStatusViews()
        downloadStatusView?.isVisible = true
        downloadStatusProgress?.isVisible = false
        downloadStatusText?.let { text ->
            text.text = note
            text.setTextColor(colorPrimaryA70)
        }
    }

    private fun statusText(status: Status): String = when (status) {
        Status.Queued -> context.getString(R.string.text_plugin_download_queued)
        is Status.Verifying -> context.getString(R.string.text_plugin_download_verifying_progress, bytes(status.checkedBytes), totalBytes(status.totalBytes))
        is Status.Downloading -> status.retry?.let { retry ->
            context.getString(R.string.text_download_retrying, (retry.delayMillis / 1000L).toInt(), retry.retry, retry.of)
        } ?: if (status.totalBytes > 0) "${bytes(status.downloadedBytes)} / ${bytes(status.totalBytes)}" else bytes(status.downloadedBytes)
        is Status.Paused -> context.getString(R.string.text_plugin_download_paused, bytes(status.downloadedBytes), totalBytes(status.totalBytes))
        is Status.Installing -> context.getString(if (status.waiting) R.string.text_plugin_download_waiting_to_install else R.string.text_plugin_download_installing)
        is Status.LastInstallFailure -> context.getString(R.string.text_plugin_download_not_installed_reason, status.reason)
        is Status.Failed -> when (val failure = status.failure) {
            is PluginDownloadFailure.Fetch -> context.getString(
                R.string.text_plugin_download_failed_reason, PluginInstaller.toFailure(context, failure.failure).message.lineSequence().first(),
            )
            is PluginDownloadFailure.Package -> context.getString(R.string.text_plugin_package_check_failed)
        }
    }

    private fun bytes(value: Long) = Formatter.formatFileSize(context, value.coerceAtLeast(0L))

    private fun totalBytes(value: Long) = if (value > 0) bytes(value) else context.getString(R.string.text_unknown)

    private fun applyProgress(bar: MaterialProgressBar, progress: Int?) {
        if (progress == null) {
            if (!bar.isIndeterminate) bar.isIndeterminate = true
        } else {
            if (bar.isIndeterminate) bar.isIndeterminate = false
            bar.progress = progress
        }
    }

    private fun ensureRing(): MaterialProgressBar = downloadRing ?: (itemViewBinding.downloadRingStub.inflate() as MaterialProgressBar).also { ring ->
        ring.supportProgressTintList = ColorStateList.valueOf(adjustedImageContrastColor)
        ring.supportIndeterminateTintList = ColorStateList.valueOf(adjustedImageContrastColor)
        ring.supportProgressBackgroundTintList = ColorStateList.valueOf(colorPrimaryA20)
        downloadRing = ring
    }

    private fun ensureStatusViews() {
        if (downloadStatusView != null) return
        val view = itemViewBinding.downloadStatusStub.inflate()
        downloadStatusView = view
        downloadStatusProgress = view.findViewById<MaterialProgressBar>(R.id.download_status_progress).also { bar ->
            bar.supportProgressTintList = ColorStateList.valueOf(adjustedImageContrastColor)
            bar.supportIndeterminateTintList = ColorStateList.valueOf(adjustedImageContrastColor)
            bar.supportProgressBackgroundTintList = ColorStateList.valueOf(colorPrimaryA20)
        }
        // The line belongs to the text column, whose tap opens the details. zh-CN: 该行属于文字列, 点按文字列打开详情.
        downloadStatusText = view.findViewById(R.id.download_status_text)
    }

    private fun PluginCenterItem.displayTitle(): String = title.takeUnless { it.isBlank() } ?: packageName

    private fun clearRemoteIconRequest() {
        if (!hasRemoteIconRequest) return
        Glide.with(iconView).clear(iconView)
        hasRemoteIconRequest = false
    }

    private fun applyUiBySwitch(isOn: Boolean, item: PluginCenterItem) {
        applyUpdateButtonColors(isOn)

        // A row that is not installed has no switch, its colors follow the theme.
        // zh-CN: 未安装的行没有开关, 颜色跟随主题.
        if (isOn || !item.isInstalled) {
            versionInfoForUpdateView.setTextColor(adjustedTextContrastColor)
            updatableBadgeView.setTextColor(adjustedTextContrastColor)
        } else {
            versionInfoForUpdateView.setTextColor(colorPrimary)
            updatableBadgeView.setTextColor(colorPrimary)
        }

        iconView.colorFilterWithDesaturateOrNull(isOn, 0.5F)
    }

    /**
     * The "Update" button takes the color of its state: the theme color (gray when the plugin is off), the caution color
     * after a failure (a tap shows its details), faded while installing; its outline follows the text (P8.3).
     * zh-CN: "更新" 按钮按状态取色: 主题色 (插件关闭时为灰色), 失败后为警告色 (点按查看详情), 安装中变淡; 描边与文字同色 (P8.3).
     */
    private fun applyUpdateButtonColors(isOn: Boolean) {
        val color = when {
            !btnUpdateView.isEnabled -> colorPrimaryA30
            downloadPresentation.button == Button.FAILURE -> colorCaution
            isOn -> adjustedTextContrastColor
            else -> colorPrimary
        }
        btnUpdateView.setTextColor(color)
        updateButtonPill?.setStroke(updateButtonStrokeWidth, color)
    }

    private val updateButtonStrokeWidth = (context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)

    private val updateButtonPill: GradientDrawable? by lazy {
        (btnUpdateView.background?.mutate() as? LayerDrawable)
            ?.findDrawableByLayerId(R.id.plugin_center_update_button_pill) as? GradientDrawable
    }

    private fun buildFallbackIconDrawable() =
        AppCompatResources.getDrawable(iconView.context, R.drawable.ic_plugin_center_default)
            ?.mutate()
            ?.also { d ->
                DrawableCompat.setTint(d, adjustedImageContrastColor)
                DrawableCompat.setTintMode(d, PorterDuff.Mode.SRC_IN)
            }
            ?: AppCompatResources.getDrawable(iconView.context, R.mipmap.ic_app_shortcut_plugin_center_adaptive_round)

    private fun buildRemoteIconRequest(
        url: String,
        fallback: Drawable?,
        cacheKeys: List<String>,
    ): RequestBuilder<Drawable> =
        Glide.with(iconView)
            .load(url)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .skipMemoryCache(false)
            .placeholder(fallback)
            .error(fallback)
            .listener(
                object : RequestListener<Drawable> {
                    override fun onLoadFailed(
                        e: GlideException?,
                        model: Any?,
                        target: Target<Drawable>,
                        isFirstResource: Boolean,
                    ): Boolean = false

                    override fun onResourceReady(
                        resource: Drawable,
                        model: Any,
                        target: Target<Drawable>?,
                        dataSource: com.bumptech.glide.load.DataSource,
                        isFirstResource: Boolean,
                    ): Boolean {
                        cacheRemoteItemIcon(cacheKeys, resource)
                        return false
                    }
                },
            )

    private fun getCachedRemoteIcon(url: String): Drawable? =
        getCachedRemoteItemIcon(remoteIconCacheKey(url))

    private fun getCachedRemotePackageIcon(
        packageName: String,
        isNightModeEnabled: Boolean = ViewUtils.isNightModeEnabled,
    ): Drawable? =
        getCachedRemoteItemIcon(packageIconCacheKey(packageName, isNightModeEnabled))

    private fun getCachedRemoteItemIcon(cacheKey: String): Drawable? =
        remoteItemIconCache.get(cacheKey)?.takeUnless { bitmap ->
            bitmap.isRecycled.also { isRecycled ->
                if (isRecycled) {
                    remoteItemIconCache.remove(cacheKey)
                }
            }
        }?.let { bitmap ->
            BitmapDrawable(context.resources, bitmap).mutate()
        }

    private fun cacheRemoteItemIcon(cacheKeys: List<String>, drawable: Drawable) {
        val bitmap = copyBitmapForIconCache(drawable) ?: return
        cacheKeys.distinct().forEach { cacheKey ->
            remoteItemIconCache.put(cacheKey, bitmap)
        }
    }

    private fun copyDrawableForIconCache(drawable: Drawable): Drawable? =
        copyBitmapForIconCache(drawable)?.let { bitmap ->
            BitmapDrawable(context.resources, bitmap).mutate()
        }

    private fun copyBitmapForIconCache(drawable: Drawable): Bitmap? {
        val size = iconCacheSizePx()
        val source = runCatching { drawable.toBitmap(size, size) }.getOrNull()
            ?.takeUnless { it.isRecycled }
            ?: return null
        return runCatching {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull()
            ?.takeUnless { it.isRecycled }
    }

    private fun iconCacheSizePx(): Int =
        iconView.width.takeIf { it > 0 }
            ?: context.resources.getDimensionPixelSize(R.dimen.plugin_center_item_side_length)

    private fun remoteIconCacheKey(url: String) = "url:$url"

    private fun packageIconCacheKey(
        packageName: String,
        isNightModeEnabled: Boolean = ViewUtils.isNightModeEnabled,
    ) = "package:${if (isNightModeEnabled) "night" else "day"}:$packageName"

    /**
     * An installed SDK plugin that no plugin index lists, such as an Auto.js Pro era plugin: it brings no description
     * of its own, so the row says where it comes from instead of "unknown description" (feedback-680 F16, Q14).
     * Without an index entry the item has neither an installable release nor a remote icon.
     *
     * zh-CN: 本机安装但没有任何插件索引收录的 SDK 插件, 例如 Auto.js Pro 时期的插件: 它自身不带描述, 条目改为说明其来源,
     * 不再显示 "未知描述" (feedback-680 F16, Q14). 没有索引条目时, 条目既没有可安装的发行版, 也没有远程图标.
     */
    private fun PluginCenterItem.isUnindexedLegacySdkPlugin() =
        isInstalled && mechanism == PluginMechanism.SDK && installableApkUrl == null && remoteIconUrl == null

    companion object {
        private const val REMOTE_ICON_CACHE_SIZE_KB = 32 * 1024

        /** The download button shows no icon while installing (only the ring). zh-CN: 安装期间下载按钮不显示图标 (只显示进度环). */
        private const val NO_ICON = 0

        /**
         * The width of the main action cell: the wider of the switch (measured once per holder, without text it does not
         * depend on the font scale) and the download button (T25).
         * zh-CN: 主操作格的宽度: 开关 (每个 holder 测量一次, 没有文字, 与字体缩放无关) 与下载按钮中较宽者 (T25).
         */
        internal fun primaryActionWidth(switchView: View): Int {
            val buttonSize = switchView.resources.getDimensionPixelSize(R.dimen.plugin_center_download_button_size)
            val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            switchView.measure(unspecified, unspecified)
            return maxOf(buttonSize, switchView.measuredWidth)
        }

        private val remoteItemIconCache = object : android.util.LruCache<String, Bitmap>(REMOTE_ICON_CACHE_SIZE_KB) {
            override fun sizeOf(key: String, value: Bitmap): Int =
                if (value.isRecycled) 1 else (value.byteCount / 1024).coerceAtLeast(1)
        }

        /**
         * Drops the remote icons of the list items; developer options > clear plugin center cache calls it.
         * zh-CN: 丢弃列表条目的远程图标; 开发者选项 > 清理插件中心缓存 会调用它.
         */
        internal fun clearRemoteIconCache() = remoteItemIconCache.evictAll()
    }

}

