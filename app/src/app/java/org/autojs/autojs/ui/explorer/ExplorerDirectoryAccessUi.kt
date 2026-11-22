package org.autojs.autojs.ui.explorer

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.os.ConfigurationCompat
import androidx.core.text.BidiFormatter
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.afollestad.materialdialogs.MaterialDialog
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.Disposable
import io.reactivex.functions.BiFunction
import io.reactivex.schedulers.Schedulers
import org.autojs.autojs.core.plugin.explorer.explorerArchiveFailureReason
import org.autojs.autojs.model.explorer.ExplorerDirectoryAccessException
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.ExplorerPage
import org.autojs.autojs.model.explorer.PrivilegedAccessMode
import org.autojs.autojs.permission.AllFilesAccessPermission
import org.autojs.autojs.permission.ShizukuPermission
import org.autojs.autojs.pio.PFile
import org.autojs.autojs.pio.PFiles
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.explorer.DirectoryAccessOptionState.Kind
import org.autojs.autojs.ui.explorer.DirectoryAccessOptionState.Label
import org.autojs.autojs.ui.explorer.DirectoryAccessOptionState.ShizukuState
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.RootUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import rikka.shizuku.Shizuku
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** Permission requests stay explicit; a failed list operation never silently starts su. */
internal class ExplorerDirectoryAccessUi(private val explorer: ExplorerView) {
    private val context get() = explorer.context
    private var awaitingAllFilesAt: String? = null
    private var awaitingShizukuAt: String? = null
    private var permissionListener: Shizuku.OnRequestPermissionResultListener? = null
    private var dialog: MaterialDialog? = null
    private var stateRequest: Disposable? = null
    private var ensureRequest: Disposable? = null

    private val foregroundColor get() = themeColor(android.R.attr.textColorPrimary, R.color.text_color_primary)
    private val secondary get() = themeColor(android.R.attr.textColorSecondary, R.color.text_color_primary_alpha_70)
    private val accent: Int
        get() {
            val theme = ThemeColorManager.colorPrimary
            val surface = context.getColor(R.color.item_background_dark)
            return if (ColorUtils.calculateContrast(theme, surface) >= 3.0) theme
            else ColorUtils.blendARGB(theme, foregroundColor, 0.6f)
        }

    /**
     * Shows the access options once their states were read off the main thread (Shizuku binder, package lookup and
     * the su probe of `RootUtils`), so creating the dialog never touches the disk.
     *
     * zh-CN: 在主线程之外读取各项状态 (Shizuku binder, 包查询, `RootUtils` 的 su 探测) 后再显示访问方式, 创建对话框时不读磁盘.
     */
    fun showOptions() {
        dialog?.dismiss()
        stateRequest?.dispose()
        val target = explorer.currentPageState.page?.path ?: return
        val mode = explorer.privilegedAccessMode
        val appContext = context.applicationContext
        val root = Single.fromCallable { RootUtils.isRootAvailable() }
            .subscribeOn(Schedulers.io())
            // An unanswered probe is not proof of absence: keep the row available.
            // zh-CN: 探测未应答不能证明没有 Root: 该行保持可用.
            .timeout(ROOT_PROBE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
            .onErrorReturnItem(true)
        val permissions = Single.fromCallable { readShizukuState(appContext) to AllFilesAccessPermission(appContext).has() }
            .subscribeOn(Schedulers.io())
        stateRequest = Single.zip(
            permissions, root,
            BiFunction<Pair<ShizukuState, Boolean>, Boolean, DirectoryAccessOptionState.Input> { (shizuku, allFiles), rootAvailable ->
                DirectoryAccessOptionState.Input(mode, allFiles, shizuku, rootAvailable)
            },
        )
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ input ->
                stateRequest = null
                if (explorer.isAttachedToWindow && explorer.currentPageState.page?.path == target) {
                    showOptions(target, input)
                }
            }, { e ->
                stateRequest = null
                Log.w(LOG_TAG, "Failed to read directory access states", e)
            })
    }

    private fun showOptions(target: String, input: DirectoryAccessOptionState.Input) {
        dialog?.dismiss()
        var created: MaterialDialog? = null
        val body = column().apply { setPadding(dp(8), 0, dp(8), dp(4)) }
        body.addView(pathRow(target))
        DirectoryAccessOptionState.options(input).forEach { option ->
            body.addView(optionRow(option) {
                created?.dismiss()
                choose(option, target)
            })
        }
        created = MaterialDialog.Builder(context)
            .title(R.string.text_explorer_access_options)
            .customView(body, true)
            .negativeText(R.string.dialog_button_cancel)
            .showAdaptive()
            .also(ExplorerDialogWidth::apply)
        dialog = created
    }

    private fun choose(option: DirectoryAccessOptionState.Option, target: String) {
        awaitingAllFilesAt = null
        awaitingShizukuAt = null
        removePermissionListener()
        // Shizuku that is not installed is reported by the Shizuku request itself.
        // zh-CN: Shizuku 未安装的情况由 Shizuku 申请流程自行提示.
        when (option.unavailableReason) {
            Label.SHIZUKU_NOT_RUNNING -> ViewUtils.showToast(context, R.string.text_explorer_access_unavailable_shizuku_not_running, true)
            Label.ROOT_UNAVAILABLE -> ViewUtils.showToast(context, R.string.text_explorer_access_unavailable_root, true)
            else -> Unit
        }
        when (option.kind) {
            Kind.STANDARD -> explorer.setDirectoryAccessMode(null)
            Kind.ALL_FILES -> requestAllFilesAccess(target)
            Kind.SHIZUKU -> requestShizuku(target)
            Kind.ROOT -> explorer.setDirectoryAccessMode(PrivilegedAccessMode.ROOT)
        }
    }

    /**
     * Opens the system page for all files access (Android 10 and below: the legacy storage permission dialog). When
     * the window regains focus with the access granted, the working directory is created and [target] reloaded.
     *
     * zh-CN: 打开系统的全部文件访问授权页 (Android 10 及以下为旧存储权限对话框). 窗口重新获得焦点且已授权时, 创建工作目录并重新加载 [target].
     */
    fun requestAllFilesAccess(target: String? = explorer.currentPageState.page?.path) {
        target ?: return
        awaitingAllFilesAt = target
        if (!AllFilesAccessPermission(context).request()) awaitingAllFilesAt = null
    }

    private fun requestShizuku(target: String) {
        if (ShizukuPermission(context).has()) {
            explorer.setDirectoryAccessMode(PrivilegedAccessMode.SHIZUKU)
            return
        }
        awaitingShizukuAt = target
        if (!WrappedShizuku.isRunning() || Shizuku.isPreV11()) {
            ShizukuPermission(context).request()
            return
        }
        removePermissionListener()
        permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode != REQUEST_CODE) return@OnRequestPermissionResultListener
            explorer.post {
                removePermissionListener()
                val pending = awaitingShizukuAt
                awaitingShizukuAt = null
                if (grantResult == PackageManager.PERMISSION_GRANTED && pending == explorer.currentPageState.page?.path && explorer.isAttachedToWindow) {
                    explorer.setDirectoryAccessMode(PrivilegedAccessMode.SHIZUKU)
                }
            }
        }.also(Shizuku::addRequestPermissionResultListener)
        runCatching { Shizuku.requestPermission(REQUEST_CODE) }.onFailure {
            removePermissionListener()
            ShizukuPermission(context).request()
        }
    }

    fun onWindowFocusGained() {
        val pendingAllFiles = awaitingAllFilesAt
        if ((pendingAllFiles != null || explorer.isAwaitingStoragePermission) && AllFilesAccessPermission(context).has()) {
            awaitingAllFilesAt = null
            // D1 b / T3: create the working directory first, then reload the page that asked for the access.
            // zh-CN: D1 b / T3: 先创建工作目录, 再重新加载发起授权的页面.
            ensureRequest?.dispose()
            ensureRequest = WorkingDirectoryUtils.ensureExists(context) {
                ensureRequest = null
                if (!explorer.isAttachedToWindow) return@ensureExists
                val current = explorer.currentPageState.page?.path
                if (if (pendingAllFiles != null) pendingAllFiles == current else explorer.isAwaitingStoragePermission) {
                    explorer.setDirectoryAccessMode(null)
                }
            }
        }
        if (awaitingShizukuAt != null && ShizukuPermission(context).has()) {
            val pending = awaitingShizukuAt
            awaitingShizukuAt = null
            removePermissionListener()
            if (pending == explorer.currentPageState.page?.path) explorer.setDirectoryAccessMode(PrivilegedAccessMode.SHIZUKU)
        }
    }

    fun detach() {
        removePermissionListener()
        stateRequest?.dispose()
        stateRequest = null
        ensureRequest?.dispose()
        ensureRequest = null
        dialog?.dismiss()
        dialog = null
        awaitingAllFilesAt = null
        awaitingShizukuAt = null
    }

    private fun removePermissionListener() {
        permissionListener?.let(Shizuku::removeRequestPermissionResultListener)
        permissionListener = null
    }

    private fun pathRow(target: String) = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(8))
        background = ripple()
        isClickable = true
        isFocusable = true
        contentDescription = context.getString(R.string.text_copy_path) + ": " + target
        buttonRole(this)
        addView(label(target, 12f).apply {
            setTextColor(secondary)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.MIDDLE
            textDirection = View.TEXT_DIRECTION_LTR
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, weighted())
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_content_copy_black_24dp)
            imageTintList = ColorStateList.valueOf(secondary)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(8) })
        setOnClickListener {
            ClipboardUtils.setClip(context, target)
            ViewUtils.showToast(context, R.string.text_already_copied_to_clip)
        }
    }

    private fun optionRow(option: DirectoryAccessOptionState.Option, onClick: () -> Unit) = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(64)
        setPadding(0, dp(6), dp(8), dp(6))
        background = ripple(if (option.current) ColorUtils.setAlphaComponent(accent, 36) else Color.TRANSPARENT)
        isClickable = true
        isFocusable = true
        alpha = if (option.available) 1f else DISABLED_ALPHA
        val iconColor = if (option.current) accent else foregroundColor
        addView(ImageView(context).apply {
            setImageResource(iconOf(option.kind))
            imageTintList = ColorStateList.valueOf(iconColor)
            scaleType = ImageView.ScaleType.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        val texts = column()
        val title = context.getString(titleOf(option.kind))
        val summary = context.getString(summaryOf(option.kind))
        texts.addView(label(title, 14f).apply { if (option.current) setTextColor(accent) })
        texts.addView(label(summary, 12f).apply { setTextColor(secondary) })
        val labels = option.labels.map { context.getString(textOf(it)) }
        if (labels.isNotEmpty()) {
            texts.addView(row().apply {
                setPadding(0, dp(4), 0, 0)
                option.labels.forEachIndexed { index, value ->
                    addView(chip(labels[index], value), LinearLayout.LayoutParams(-2, -2).apply { if (index > 0) marginStart = dp(6) })
                }
            })
        }
        addView(texts, weighted())
        contentDescription = (listOf(title, summary) + labels).joinToString(", ")
        buttonRole(this)
        setOnClickListener { onClick() }
    }

    private fun chip(text: String, label: Label) = label(text, 11f).apply {
        val color = when (label) {
            Label.CURRENT, Label.GRANTED, Label.AVAILABLE -> accent
            else -> secondary
        }
        setTextColor(color)
        background = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setStroke(dp(1), ColorUtils.setAlphaComponent(color, 140))
        }
        setPadding(dp(6), dp(1), dp(6), dp(1))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun label(value: String, size: Float) = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(foregroundColor)
    }

    private fun themeColor(attribute: Int, fallback: Int): Int {
        val values = context.obtainStyledAttributes(intArrayOf(attribute))
        return try {
            values.getColor(0, context.getColor(fallback))
        } finally {
            values.recycle()
        }
    }

    private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }
    private fun weighted() = LinearLayout.LayoutParams(0, -2, 1f)
    private fun rounded(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(8).toFloat() }
    private fun ripple(color: Int = Color.TRANSPARENT) =
        RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 35)), rounded(color), rounded(Color.WHITE))
    private fun dp(value: Int) = (context.resources.displayMetrics.density * value).roundToInt()
    private fun buttonRole(view: View) = ViewCompat.setAccessibilityDelegate(view, object : AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = Button::class.java.name
        }
    })

    companion object {
        private const val LOG_TAG = "ExplorerDirectoryAccess"
        private const val REQUEST_CODE = 0x6458
        private const val ROOT_PROBE_TIMEOUT_MILLIS = 3000L
        private const val DISABLED_ALPHA = 0.5f

        private fun readShizukuState(context: Context): ShizukuState = when {
            WrappedShizuku.isRunning() -> if (ShizukuPermission(context).has()) ShizukuState.GRANTED else ShizukuState.NOT_GRANTED
            !WrappedShizuku.isInstalled(context) -> ShizukuState.NOT_INSTALLED
            else -> ShizukuState.NOT_RUNNING
        }

        private fun iconOf(kind: Kind) = when (kind) {
            Kind.STANDARD -> R.drawable.ic_explorer_access_standard
            Kind.ALL_FILES -> R.drawable.ic_explorer_access_all_files
            Kind.SHIZUKU -> R.drawable.ic_explorer_access_shizuku
            Kind.ROOT -> R.drawable.ic_explorer_access_root
        }

        private fun titleOf(kind: Kind) = when (kind) {
            Kind.STANDARD -> R.string.text_explorer_access_normal
            Kind.ALL_FILES -> R.string.text_all_files_access
            Kind.SHIZUKU -> R.string.text_explorer_access_shizuku
            Kind.ROOT -> R.string.text_explorer_access_root
        }

        private fun summaryOf(kind: Kind) = when (kind) {
            Kind.STANDARD -> R.string.text_explorer_access_option_normal_summary
            Kind.ALL_FILES -> R.string.text_explorer_access_option_all_files_summary
            Kind.SHIZUKU -> R.string.text_explorer_access_option_shizuku_summary
            Kind.ROOT -> R.string.text_explorer_access_option_root_summary
        }

        private fun textOf(label: Label) = when (label) {
            Label.CURRENT -> R.string.text_explorer_access_state_current
            Label.GRANTED -> R.string.text_explorer_access_state_granted
            Label.NOT_GRANTED -> R.string.text_explorer_access_state_not_granted
            Label.AVAILABLE -> R.string.text_explorer_access_state_available
            Label.SHIZUKU_MISSING -> R.string.text_explorer_access_state_shizuku_missing
            Label.SHIZUKU_NOT_RUNNING -> R.string.text_explorer_access_state_shizuku_not_running
            Label.ROOT_UNAVAILABLE -> R.string.text_explorer_access_state_root_unavailable
        }

        /** Maps a listing failure onto the panel policy (T2). zh-CN: 把列目录失败映射到面板策略的输入 (T2). */
        fun failureOf(error: Throwable): ExplorerAccessErrorPolicy.Failure = when ((error as? ExplorerDirectoryAccessException)?.reason) {
            ExplorerDirectoryAccessException.Reason.NOT_FOUND -> ExplorerAccessErrorPolicy.Failure.NOT_FOUND
            ExplorerDirectoryAccessException.Reason.NOT_DIRECTORY -> ExplorerAccessErrorPolicy.Failure.NOT_DIRECTORY
            ExplorerDirectoryAccessException.Reason.ACCESS_DENIED -> ExplorerAccessErrorPolicy.Failure.ACCESS_DENIED
            ExplorerDirectoryAccessException.Reason.READ_FAILED -> ExplorerAccessErrorPolicy.Failure.READ_FAILED
            null -> ExplorerAccessErrorPolicy.Failure.OTHER
        }

        /**
         * The text of the panel for [path]; for [ExplorerAccessErrorPolicy.State.ARCHIVE_FAILED] [path] is the location in
         * the archive ([ExplorerAccessErrorPolicy.archiveLocation]) and the explanation is the text of the cause when it is
         * known, the exception message only going to the log (3-Tally Sheet Q287 (a)).
         * zh-CN: [path] 的面板文字; [ExplorerAccessErrorPolicy.State.ARCHIVE_FAILED] 时 [path] 为压缩包内的位置
         * ([ExplorerAccessErrorPolicy.archiveLocation]), 说明为已知原因的文字, 异常信息只写进日志 (3-Tally Sheet Q287 (a)).
         */
        fun errorMessage(context: Context, path: String, panel: ExplorerAccessErrorPolicy.Panel, error: Throwable): String {
            val text = when (panel.state) {
                ExplorerAccessErrorPolicy.State.PERMISSION_REQUIRED -> if (panel.legacyStoragePermission) {
                    R.string.text_explorer_access_permission_required_legacy
                } else R.string.text_explorer_access_permission_required
                ExplorerAccessErrorPolicy.State.MISSING -> R.string.text_explorer_access_missing
                ExplorerAccessErrorPolicy.State.FAILED -> R.string.text_explorer_access_failed
                ExplorerAccessErrorPolicy.State.ARCHIVE_FAILED -> R.string.text_explorer_access_archive_failed
            }
            // The permission text names the path inline; keep it from breaking right after a slash. Names in an archive may
            // be written right to left, so the location is isolated from the text around it.
            // zh-CN: 授权文案在句中给出路径; 避免在斜杠后折行. 压缩包内的名称可能从右到左书写, 因此位置与周围文字隔离.
            val argument = when (panel.state) {
                ExplorerAccessErrorPolicy.State.PERMISSION_REQUIRED -> unbreakablePath(path)
                ExplorerAccessErrorPolicy.State.ARCHIVE_FAILED -> BidiFormatter.getInstance(locale(context)).unicodeWrap(path)
                else -> path
            }
            return context.getString(text, argument) + when {
                panel.state == ExplorerAccessErrorPolicy.State.ARCHIVE_FAILED ->
                    ExplorerActionFailureText.archiveListingMessage(context, error.explorerArchiveFailureReason())?.let { "\n\n$it" }.orEmpty()
                panel.restrictedHint -> "\n\n" + context.getString(R.string.text_explorer_access_restricted)
                panel.showErrorDetail -> error.message?.let { "\n\n$it" }.orEmpty()
                else -> ""
            }
        }

        private fun locale(context: Context): Locale =
            ConfigurationCompat.getLocales(context.resources.configuration)[0] ?: Locale.getDefault()

        /** Joins the segments with WORD JOINER (U+2060), so the line breaks before the path, not inside it. */
        private fun unbreakablePath(path: String) = path.replace("/", "/" + Char(0x2060))

        fun actionText(action: ExplorerAccessErrorPolicy.Action) = when (action) {
            ExplorerAccessErrorPolicy.Action.GRANT_PERMISSION -> R.string.text_explorer_access_grant
            ExplorerAccessErrorPolicy.Action.REFRESH -> R.string.text_refresh
            ExplorerAccessErrorPolicy.Action.ACCESS_OPTIONS -> R.string.text_explorer_access_options
            ExplorerAccessErrorPolicy.Action.REOPEN_ARCHIVE -> R.string.text_explorer_access_reopen_archive
            ExplorerAccessErrorPolicy.Action.GO_BACK -> R.string.text_back
        }

        fun showFileInfo(explorer: ExplorerView, item: ExplorerItem) {
            val context = explorer.context
            MaterialDialog.Builder(context)
                .title(item.name)
                .content(buildList {
                    add(item.path)
                    if (item !is ExplorerPage) add(PFiles.formatSizeWithUnit(item.size))
                    add(PFile.getFullDateString(item.lastModified()))
                    if (item !is ExplorerPage) add(context.getString(R.string.text_explorer_privileged_file_hint))
                }.joinToString("\n\n"))
                .neutralText(R.string.text_copy_path)
                .onNeutral { _, _ ->
                    ClipboardUtils.setClip(context, item.path)
                    ViewUtils.showToast(context, R.string.text_already_copied_to_clip)
                }
                .positiveText(R.string.dialog_button_dismiss)
                .showAdaptive()
                .also(ExplorerDialogWidth::apply)
        }
    }
}
