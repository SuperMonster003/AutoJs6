package org.autojs.autojs.ui.companion.apply

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.ui.companion.apply.CompanionPackApplyModel.Check
import org.autojs.autojs.ui.companion.apply.CompanionPackApplyModel.Page
import org.autojs.autojs.ui.wizard.WizardUi
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityCompanionPackApplyBinding
import java.io.File

/**
 * The page "Apply companion pack" (docs/companion/ROADMAP.md P3.1, D8, R1): it opens a pack given by "Open with
 * AutoJs6" ([CompanionPackOpenActivity], P4.1), by the scan of the setup wizards (P4.2) or chosen on the system page
 * "open document" (the settings page, P4.3, and "Other file"), and shows its overview: name, export time, device and
 * AutoJs6 of the export, the count and size of each part, the warnings of a newer format and of another host package,
 * the plugins in a fold, and the integrity check (the first pass of the reader) below. A pack that cannot be read
 * turns into the failure page, which tells why and offers another file. Nothing is applied here: the steps that apply
 * (P3c) start from "Continue" of a checked overview ([onContinue]).
 *
 * The page ends its task when it is the root of it (a file manager that starts it in a new task), so no empty task is
 * left in the recent apps.
 *
 * zh-CN: "应用伴生包" 页面 (ROADMAP P3.1, D8, R1): 打开由 "用 AutoJs6 打开" ([CompanionPackOpenActivity], P4.1), 设置向导的扫描 (P4.2)
 * 给出的伴生包, 或在系统 "打开文档" 页面选择的伴生包 (设置页 P4.3 与 "其他文件"), 并显示概览: 名称, 导出时间, 导出所在的设备与
 * AutoJs6, 各部分的数量与体积, 更高格式与其他宿主包名的警告, 折叠的插件列表, 以及其下的完整性校验 (读取器的第一遍). 无法读取的伴生包
 * 转为失败页, 说明原因并可改选文件. 本页不应用任何内容: 应用步骤 (P3c) 从校验通过后的 "继续" 开始 ([onContinue]).
 * 本页是所在任务的根时 (文件管理器在新任务中启动它), 结束时一并结束任务, 最近任务中不会留下空任务.
 */
class CompanionPackApplyActivity : BaseActivity() {

    private lateinit var binding: ActivityCompanionPackApplyBinding

    private val model: CompanionPackApplyModel by viewModels()

    /** The system page "open document" was launched and its result has not arrived yet (kept across recreation). */
    private var documentRequested = false

    /** The overview on screen, so progress of the check updates its status line only. */
    private var shownOverview: Page.Overview? = null

    private var status: CompanionPackViews.Status? = null

    private val openDocument = registerForActivityResult(OpenPackDocument()) { uri ->
        documentRequested = false
        when {
            uri != null -> model.open(CompanionPackSource.of(uri))
            // Nothing chosen and nothing shown yet: the page was only there to choose.
            model.page.value == Page.ChooseFile -> close()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCompanionPackApplyBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        title = getString(R.string.companion_pack_apply_title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { close() }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)
        WizardUi.tintLoadingProgress(binding.companionLoadingProgress)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        })

        documentRequested = savedInstanceState?.getBoolean(STATE_DOCUMENT_REQUESTED) ?: false
        if (model.isIdle) {
            if (savedInstanceState == null) CompanionPackApplyModel.clearStale(application)
            val source = CompanionPackSource.fromText(savedInstanceState?.getString(STATE_SOURCE)) ?: sourceOf(intent)
            if (source != null) {
                model.open(source)
            } else {
                model.chooseFile()
                if (!documentRequested) requestDocument()
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.page.collect { render(it) }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        model.source?.let { outState.putString(STATE_SOURCE, it.toText()) }
        outState.putBoolean(STATE_DOCUMENT_REQUESTED, documentRequested)
    }

    private fun requestDocument() {
        documentRequested = true
        try {
            openDocument.launch(arrayOf("*/*"))
        } catch (e: Exception) {
            documentRequested = false
            ViewUtils.showToast(this, e.message ?: e.javaClass.simpleName, true)
            if (model.page.value == Page.ChooseFile) close()
        }
    }

    private fun render(page: Page?) {
        when (page) {
            null, Page.ChooseFile -> showLoading(null)
            is Page.Reading -> showLoading(getString(R.string.companion_pack_reading))
            is Page.Overview -> showOverview(page)
            is Page.Failed -> showFailure(page)
        }
    }

    private fun showLoading(text: CharSequence?) {
        shownOverview = null
        status = null
        binding.companionContent.removeAllViews()
        binding.companionScroll.isVisible = false
        binding.companionLoading.isVisible = true
        binding.companionLoadingProgress.isVisible = text != null
        binding.companionLoadingText.text = text
        buttons(negative = R.string.dialog_button_cancel to { close() })
    }

    private fun showOverview(page: Page.Overview) {
        val shown = shownOverview
        if (shown == null || shown.source != page.source || shown.overview != page.overview) {
            buildOverview(page)
        }
        shownOverview = page
        val passed = page.check is Check.Passed
        when (val check = page.check) {
            is Check.Running -> status?.busy(getString(R.string.companion_pack_check_running, check.percent))
            is Check.Passed -> status?.done(R.drawable.ic_companion_pack_checked, successColor(), getString(R.string.companion_pack_check_passed))
        }
        buttons(
            neutral = R.string.companion_pack_other_file to { requestDocument() },
            negative = R.string.dialog_button_close to { close() },
            positive = (R.string.dialog_button_continue to { onContinue(page) }).takeIf { CONTINUE_AVAILABLE },
            positiveEnabled = passed,
        )
    }

    private fun buildOverview(page: Page.Overview) {
        val o = page.overview
        val content = binding.companionContent
        content.removeAllViews()
        binding.companionLoading.isVisible = false
        binding.companionScroll.isVisible = true
        binding.companionScroll.scrollTo(0, 0)
        val v = CompanionPackViews(this, content)
        val fileName = page.description.name
        val title = o.name.ifEmpty { fileName }
        val subtitle = listOfNotNull(fileName.takeIf { o.name.isNotEmpty() }, page.description.sizeBytes?.let(::size)).joinToString(" · ")
        v.header(R.drawable.ic_companion_pack, v.accent, title, subtitle)
        // Right under the title, so the check is seen without scrolling before "Continue".
        status = v.status()
        o.warnings.forEach { v.note(R.drawable.ic_companion_pack_warning, warningColor(), warningText(it, o)) }
        if (o.isEmpty) v.note(null, v.accent, getString(R.string.companion_pack_empty))

        v.section(getString(R.string.companion_pack_section_contents))
        v.facts(contentRows(o), none = getString(R.string.companion_pack_part_none))

        v.section(getString(R.string.companion_pack_section_origin))
        v.facts(
            listOf(
                getString(R.string.companion_pack_origin_time) to CompanionPackOverview.displayTime(o.createdAt),
                getString(R.string.companion_pack_origin_device) to "${o.device.model} · ${CompanionPackOverview.androidText(o.device.sdk)}",
                getString(R.string.companion_pack_origin_host) to "${o.host.versionName} (${o.host.versionCode})",
            ),
        )

        if (o.plugins.count > 0) {
            v.fold("${getString(R.string.companion_pack_plugin_list)} (${o.plugins.count})") {
                o.plugins.items.forEach { p ->
                    val where = p.apkBytes?.let { "${getString(R.string.companion_pack_plugin_embedded)} · ${size(it)}" }
                        ?: getString(R.string.companion_pack_plugin_listed_only)
                    item(p.title, "${p.versionName} (${p.versionCode}) · $where")
                }
            }
        }
    }

    private fun contentRows(o: CompanionPackOverview): List<Pair<CharSequence, CharSequence?>> = buildList {
        add(getString(R.string.companion_pack_part_plugins) to o.plugins.takeIf { it.count > 0 }?.let {
            val counts = getString(R.string.companion_pack_plugins_value, it.count, it.embedded, it.manifestOnly)
            if (it.embeddedBytes > 0) "$counts · ${size(it.embeddedBytes)}" else counts
        })
        add(getString(R.string.companion_pack_part_settings) to o.settings?.let {
            val parts = if (it.pluginFolders > 0) {
                getString(R.string.companion_pack_settings_value, it.categories, it.pluginFolders)
            } else {
                getString(R.string.companion_pack_settings_categories, it.categories)
            }
            val counts = "$parts · ${size(it.bytes)}"
            when {
                !it.sealed -> counts
                it.passwordSlot -> "$counts\n${getString(R.string.companion_pack_settings_password)}"
                else -> "$counts\n${getString(R.string.companion_pack_settings_device_only)}"
            }
        })
        add(getString(R.string.companion_pack_part_permissions) to o.permissions?.takeIf { it.entries > 0 || it.accessibilityService }?.let {
            if (it.accessibilityService) getString(R.string.companion_pack_permissions_value_a11y, it.entries) else getString(R.string.companion_pack_permissions_value, it.entries)
        })
        add(getString(R.string.companion_pack_part_files) to o.files?.takeIf { it.count > 0 }?.let {
            "${getString(R.string.companion_pack_files_value, it.count)} · ${size(it.bytes)}"
        })
        o.host.apkBytes?.let { add(getString(R.string.companion_pack_part_host) to "${o.host.versionName} (${o.host.versionCode}) · ${size(it)}") }
    }

    private fun warningText(warning: CompanionPackManifest.Warning, o: CompanionPackOverview): String = when (warning) {
        CompanionPackManifest.Warning.NEWER_FORMAT -> getString(R.string.companion_pack_warning_newer_format, o.formatVersion)
        CompanionPackManifest.Warning.OTHER_HOST_PACKAGE -> getString(R.string.companion_pack_warning_other_host, o.host.packageName)
    }

    private fun showFailure(page: Page.Failed) {
        shownOverview = null
        status = null
        val failure = page.failure
        val content = binding.companionContent
        content.removeAllViews()
        binding.companionLoading.isVisible = false
        binding.companionScroll.isVisible = true
        binding.companionScroll.scrollTo(0, 0)
        val v = CompanionPackViews(this, content)
        val titleRes = if (failure.isNotAPack) R.string.companion_pack_not_a_pack_title else R.string.companion_pack_failure_title
        val subtitle = page.description?.let { d -> listOfNotNull(d.name, d.sizeBytes?.let(::size)).joinToString(" · ") }
        v.header(R.drawable.ic_companion_pack_failed, errorColor(), getString(titleRes), subtitle)
        v.paragraph(getString(reasonRes(failure.kind)))
        v.fold(getString(R.string.companion_pack_failure_details)) {
            facts(listOf(getString(R.string.companion_pack_failure_code) to failure.code))
            paragraph(failure.detail, secondary = true)
        }
        buttons(
            negative = R.string.dialog_button_close to { close() },
            positive = R.string.companion_pack_choose_other to { requestDocument() },
        )
    }

    /**
     * Goes on with the steps that apply the checked pack (P3c: choices, confirmation, apply, result); the button is
     * hidden until they exist ([CONTINUE_AVAILABLE]).
     * zh-CN: 继续进入应用校验后伴生包的步骤 (P3c: 选择, 确认, 应用, 结果); 这些步骤完成前按钮隐藏 ([CONTINUE_AVAILABLE]).
     */
    @Suppress("UNUSED_PARAMETER")
    private fun onContinue(page: Page.Overview) = Unit

    private fun buttons(
        neutral: Pair<Int, () -> Unit>? = null,
        negative: Pair<Int, () -> Unit>? = null,
        positive: Pair<Int, () -> Unit>? = null,
        positiveEnabled: Boolean = true,
    ) {
        bind(binding.companionButtonNeutral, neutral)
        bind(binding.companionButtonNegative, negative)
        bind(binding.companionButtonPositive, positive)
        binding.companionButtonPositive.isEnabled = positiveEnabled
        binding.companionButtonPositive.alpha = if (positiveEnabled) 1f else WizardUi.LOCKED_CHECK_BOX_ALPHA
    }

    private fun bind(button: android.widget.Button, spec: Pair<Int, () -> Unit>?) {
        button.isVisible = spec != null
        if (spec != null) {
            button.setText(spec.first)
            button.setOnClickListener { spec.second() }
        }
    }

    private fun close() {
        if (isTaskRoot) finishAndRemoveTask() else finish()
    }

    private fun size(bytes: Long): String = Formatter.formatFileSize(this, bytes)

    @ColorInt
    private fun warningColor(): Int = readable(WARNING)

    @ColorInt
    private fun errorColor(): Int = readable(ERROR)

    @ColorInt
    private fun successColor(): Int = readable(ThemeColorManager.colorPrimary)

    @ColorInt
    private fun readable(@ColorInt color: Int): Int = ColorUtils.adjustColorForContrast(getColor(R.color.window_background), color, 3.0)

    /**
     * "Open document" for any type (packs come from chat apps, browsers and drives with all kinds of types) that also
     * shows the internal storage, which the picker of Android 7 hides.
     * zh-CN: 不限类型的 "打开文档" (伴生包可能来自聊天应用, 浏览器与网盘, 类型各异), 并显示 Android 7 选择器默认隐藏的内部存储.
     */
    private class OpenPackDocument : ActivityResultContracts.OpenDocument() {
        override fun createIntent(context: Context, input: Array<String>): Intent =
            super.createIntent(context, input).putExtra(EXTRA_SHOW_ADVANCED, true)
    }

    companion object {

        /**
         * Whether the overview offers "Continue"; false until the steps of P3c exist.
         * zh-CN: 概览页是否提供 "继续"; P3c 的步骤完成前为 false.
         */
        const val CONTINUE_AVAILABLE = false

        /** A file to open ([CompanionPackSource.of] a file), for the scan of the setup wizards. zh-CN: 要打开的文件路径 (设置向导扫描得到). */
        const val EXTRA_FILE = "org.autojs.autojs.companion.extra.FILE"

        private const val STATE_SOURCE = "companion_pack_source"
        private const val STATE_DOCUMENT_REQUESTED = "companion_pack_document_requested"

        /** `DocumentsContract.EXTRA_SHOW_ADVANCED`, not in the public SDK. */
        private const val EXTRA_SHOW_ADVANCED = "android.content.extra.SHOW_ADVANCED"

        @ColorInt
        private const val WARNING = 0xFFE69500.toInt()

        @ColorInt
        private const val ERROR = 0xFFD32F2F.toInt()

        /**
         * The page for [uri] (with read access granted along), or for the system page "open document" when null.
         * zh-CN: 打开 [uri] 的页面 (同时授予读取权限); 为 null 时先打开系统 "打开文档" 页面.
         */
        @JvmStatic
        @JvmOverloads
        fun intent(context: Context, uri: Uri? = null): Intent = Intent(context, CompanionPackApplyActivity::class.java).apply {
            if (uri != null) {
                data = uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        /** The page for a file found by the scan. zh-CN: 打开扫描到的文件的页面. */
        @JvmStatic
        fun intent(context: Context, file: File): Intent = Intent(context, CompanionPackApplyActivity::class.java).putExtra(EXTRA_FILE, file.path)

        /** The sentence of the failure page for [kind]. zh-CN: 失败页对 [kind] 的说明. */
        @JvmStatic
        @StringRes
        fun reasonRes(kind: CompanionPackFailure.Kind): Int = when (kind) {
            CompanionPackFailure.Kind.NOT_A_PACK -> R.string.companion_pack_failure_not_a_pack
            CompanionPackFailure.Kind.INCOMPLETE -> R.string.companion_pack_failure_incomplete
            CompanionPackFailure.Kind.DAMAGED -> R.string.companion_pack_failure_damaged
            CompanionPackFailure.Kind.INVALID_MANIFEST -> R.string.companion_pack_failure_invalid_manifest
            CompanionPackFailure.Kind.TOO_LARGE -> R.string.companion_pack_failure_too_large
            CompanionPackFailure.Kind.INVALID_SETTINGS -> R.string.companion_pack_failure_invalid_settings
            CompanionPackFailure.Kind.CHANGED -> R.string.companion_pack_failure_changed
            CompanionPackFailure.Kind.UNREADABLE -> R.string.companion_pack_failure_unreadable
        }

        private fun sourceOf(intent: Intent): CompanionPackSource? =
            intent.getStringExtra(EXTRA_FILE)?.let { CompanionPackSource.of(File(it)) } ?: intent.data?.let(CompanionPackSource::of)
    }
}
