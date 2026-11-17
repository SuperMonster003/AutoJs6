package org.autojs.autojs.core.plugin.center

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.ContextThemeWrapper
import android.view.Menu
import android.view.MenuItem
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.ViewUtils.setMenuIconsColorByThemeColorLuminance
import org.autojs.autojs.util.ViewUtils.setNavigationIconColorByThemeColorLuminance
import org.autojs.autojs.util.WebViewUtils
import org.json.JSONTokener
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityPluginInstructionBinding

/**
 * Created by JetBrains AI Assistant (GPT-5.3-Codex (xhigh)) on Mar 22, 2026.
 */
class PluginInstructionActivity : BaseActivity() {

    private lateinit var binding: ActivityPluginInstructionBinding
    private var markdownContent: String = ""
    private var codeBlocks: List<PluginInstructionCodeBlocks.CodeBlock> = emptyList()
    private var contentLoaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPluginInstructionBinding.inflate(layoutInflater).also {
            setContentView(it.root)
        }

        val packageName = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val instructionHardCoded = intent.getStringExtra(EXTRA_INSTRUCTION_HARD_CODED).orEmpty()
        val instructionMarkdownUrl = intent.getStringExtra(EXTRA_INSTRUCTION_MARKDOWN_URL).orEmpty()
        val source = intent.getStringExtra(EXTRA_SOURCE)
            ?.runCatching { PluginIndexSource.valueOf(this) }
            ?.getOrNull()
            ?: PluginIndexSource.OFFICIAL
        val extraTitle = intent.getStringExtra(EXTRA_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: packageName

        binding.toolbar.subtitle = extraTitle

        setToolbarAsBack(getString(R.string.text_plugin_instruction))

        binding.webView.settings.apply {
            setSupportMultipleWindows(true)
            @SuppressLint("SetJavaScriptEnabled")
            javaScriptEnabled = true
        }
        if (ViewUtils.isNightModeYes(this)) {
            WebViewUtils.adaptDarkMode(binding.webView)
        }
        WebViewUtils.excludeWebViewFromStatusBarAndNavigationBar(binding.webViewParent, binding.webView)

        lifecycleScope.launch {
            markdownContent = PluginInstructionProvider.load(
                context = this@PluginInstructionActivity,
                request = PluginInstructionProvider.Request(
                    packageName = packageName,
                    source = source,
                    instructionHardCoded = instructionHardCoded,
                    instructionMarkdownUrl = instructionMarkdownUrl,
                ),
            )
            codeBlocks = PluginInstructionCodeBlocks.extract(markdownContent)
            contentLoaded = true
            binding.webView.loadMarkdown(markdownContent)
            invalidateOptionsMenu()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_plugin_instruction, menu)
        setUpToolbarColors()
        return true
    }

    private fun setUpToolbarColors() {
        binding.toolbar.setMenuIconsColorByThemeColorLuminance(this)
        binding.toolbar.setNavigationIconColorByThemeColorLuminance(this)
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val loaded = contentLoaded && markdownContent.isNotBlank()
        menu.findItem(R.id.action_copy_content)?.setEnabledAndGreyed(loaded)
        menu.findItem(R.id.action_copy_markdown)?.setEnabledAndGreyed(loaded)
        // Greyed when there is no fenced code block (D35). zh-CN: 没有围栏代码块时置灰 (D35).
        menu.findItem(R.id.action_copy_code)?.setEnabledAndGreyed(loaded && codeBlocks.isNotEmpty())
        return super.onPrepareOptionsMenu(menu)
    }

    /**
     * Enables the item, or disables it and greys its title. The popup theme of the toolbar gives the overflow menu a
     * text color without a disabled state, so a disabled item would otherwise look the same as an enabled one.
     * zh-CN: 启用菜单项, 或禁用并把标题置灰. 工具栏的弹出主题给溢出菜单的文字颜色没有禁用状态, 不置灰时禁用项与可用项看起来一样.
     */
    private fun MenuItem.setEnabledAndGreyed(enabled: Boolean) {
        isEnabled = enabled
        val plain = title?.toString() ?: return
        title = when {
            enabled -> plain
            else -> SpannableString(plain).apply {
                setSpan(ForegroundColorSpan(disabledMenuTextColor), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private val disabledMenuTextColor: Int by lazy {
        val popup = ContextThemeWrapper(this, R.style.AppTheme_PopupOverlay)
        val attrs = popup.obtainStyledAttributes(intArrayOf(android.R.attr.textColorPrimary))
        val color = try {
            attrs.getColor(0, Color.GRAY)
        } finally {
            attrs.recycle()
        }
        ColorUtils.setAlphaComponent(color, DISABLED_TEXT_ALPHA)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_copy_content -> true.also { copyContent() }
            R.id.action_copy_markdown -> true.also { copyText(markdownContent) }
            R.id.action_copy_code -> true.also { PluginInstructionCopyCodeDialog.show(this, codeBlocks) }
            else -> super.onOptionsItemSelected(item)
        }
    }

    /**
     * "Copy content": the text the page shows, without the Markdown syntax and formatting (T57), read from the
     * rendered page as `document.body.innerText`.
     * zh-CN: "复制内容": 页面显示的文本, 不含 Markdown 语法与格式 (T57), 从渲染后的页面读取 `document.body.innerText`.
     */
    private fun copyContent() {
        binding.webView.evaluateJavascript("(function(){return document.body ? document.body.innerText : '';})()") { result ->
            val text = runCatching { JSONTokener(result).nextValue() as? String }.getOrNull()
            copyText(text?.trim().orEmpty())
        }
    }

    private fun copyText(text: String) {
        if (text.isBlank()) {
            ViewUtils.showToast(this, R.string.text_unavailable, true)
            return
        }
        ClipboardUtils.setClip(this, text)
        ViewUtils.showToast(this, R.string.text_already_copied_to_clip)
    }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "extra_package_name"
        private const val EXTRA_INSTRUCTION_HARD_CODED = "extra_instruction_hard_coded"
        private const val EXTRA_INSTRUCTION_MARKDOWN_URL = "extra_instruction_markdown_url"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_SOURCE = "extra_source"

        // The alpha of disabled text in Material (38 %). zh-CN: Material 禁用文字的透明度 (38 %).
        private const val DISABLED_TEXT_ALPHA = 0x61

        fun launch(
            context: Context,
            packageName: String,
            title: String,
            source: PluginIndexSource,
            instructionHardCoded: String?,
            instructionMarkdownUrl: String?,
        ) {
            Intent(context, PluginInstructionActivity::class.java)
                .putExtra(EXTRA_PACKAGE_NAME, packageName)
                .putExtra(EXTRA_INSTRUCTION_HARD_CODED, instructionHardCoded)
                .putExtra(EXTRA_INSTRUCTION_MARKDOWN_URL, instructionMarkdownUrl)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_SOURCE, source.name)
                .startSafely(context)
        }
    }
}
