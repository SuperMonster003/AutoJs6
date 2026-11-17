package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.pref.keys.DialogStateKeys
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.ui.common.NotAskAgainDialog
import org.autojs.autojs.ui.settings.DisplayReleaseHistoryActivity
import org.autojs.autojs.ui.settings.PluginReleaseHistorySources
import org.autojs.autojs.util.ClipboardUtils
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.ViewUtils.excludePaddingClippableViewFromBottomNavigationBar
import org.autojs.autojs.util.ViewUtils.setNavigationIconColorByThemeColorLuminance
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityPluginAboutBinding
import org.autojs.autojs6.databinding.ItemPluginAboutDeveloperBinding
import org.autojs.autojs6.databinding.ItemPluginAboutFunctionButtonBinding

/**
 * "About plugin and developer" (plugin-center P16.5, D34): a short about page after the about page of AutoJs6. The plugin's
 * icon, name, version and package name on top; the developer and the collaborators below; the function buttons "GitHub
 * project page" and "Report an issue" (only with a known GitHub repository, T56), "Release history" (greyed out without
 * release history data, T55) and "Details" (the details dialog of the Plugin Center, read only). No key-value list.
 * Opened with only the package name, the title and the index source ([launch]); the rest is read from the installed
 * package and the index cache.
 *
 * zh-CN: "关于插件与开发者" (plugin-center P16.5, D34): 参照 AutoJs6 "关于应用与开发者" 页的简版关于页. 顶部为插件图标, 名称, 版本与包名; 其下为开发者与合作者;
 * 功能按钮 "GitHub 项目页" 与 "反馈问题" (仅在已知 GitHub 仓库时出现, T56), "发行历史" (没有发行历史数据时置灰, T55), "详细信息" (插件中心的详情对话框, 只读).
 * 不重复键值清单. 只凭包名, 标题与索引来源打开 ([launch]), 其余信息读取自已安装的包与索引缓存.
 */
class PluginAboutActivity : BaseActivity() {

    private lateinit var binding: ActivityPluginAboutBinding

    private lateinit var packageNameExtra: String
    private lateinit var titleExtra: String
    private var sourceExtra: PluginIndexSource? = null

    private var info: PluginAboutInfo? = null
    private var detailsLoading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPluginAboutBinding.inflate(layoutInflater).also { setContentView(it.root) }

        packageNameExtra = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        sourceExtra = intent.getStringExtra(EXTRA_SOURCE)?.let { name -> PluginIndexSource.entries.firstOrNull { it.name == name } }
        titleExtra = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: packageNameExtra

        setToolbarAsBack(getString(R.string.text_about_plugin_and_developer))
        binding.toolbar.setNavigationIconColorByThemeColorLuminance(this)
        binding.scroll.excludePaddingClippableViewFromBottomNavigationBar()

        binding.title.text = titleExtra
        binding.packageName.text = packageNameExtra
        binding.packageName.setOnLongClickListener {
            ClipboardUtils.setClip(this, packageNameExtra)
            ViewUtils.showToast(this, R.string.text_already_copied_to_clip)
            true
        }
        binding.version.isVisible = false

        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) { load(applicationContext) }
            if (isFinishing || isDestroyed) return@launch
            info = loaded
            bind(loaded)
        }
    }

    private suspend fun load(context: Context): PluginAboutInfo {
        val packageInfo = runCatching { context.packageManager.getPackageInfo(packageNameExtra, PackageManager.GET_META_DATA) }.getOrNull()
        val entry = runCatching { PluginIndexRepository().getCachedEntry(context, packageNameExtra, sourceExtra) }.getOrNull()
        val installedAuthor = runCatching { InstalledPluginMetadataStore.readAll(context)[packageNameExtra]?.author }.getOrNull()
        // The icon Plugin Center shows: none from the package when the index entry asks to ignore it, and a legacy SDK
        // plugin's default Android icon gives way to the index icon.
        // zh-CN: 与插件中心显示的图标一致: 索引条目要求忽略本地图标时不取安装包的图标, 旧版 SDK 插件的安卓默认图标让位于索引的图标.
        val icon = packageInfo?.applicationInfo?.takeUnless { entry?.forceIgnoreLocalIcon == true }?.let { appInfo ->
            runCatching {
                when {
                    LegacyInstalledPluginRepository.isLegacyPlugin(appInfo) -> LegacyInstalledPluginRepository().localIcon(context, appInfo)
                    else -> PluginInstalledIconResolver.load(context, appInfo)
                }
            }.getOrNull()
        }
        val latestRelease = entry?.releases?.maxByOrNull { it.versionCode }
        return PluginAboutInfo(
            packageName = packageNameExtra,
            title = titleExtra,
            installed = packageInfo != null,
            versionName = packageInfo?.versionName ?: latestRelease?.versionName,
            versionCode = packageInfo?.let { PackageInfoCompat.getLongVersionCode(it) } ?: latestRelease?.versionCode,
            icon = icon,
            remoteIconUrl = entry?.let { PluginIconUrlResolver.resolveForCurrentMode(context, it.iconUrl?.toString(), it.nightIconUrl?.toString()) ?: it.iconUrl?.toString() },
            iconBackground = PluginIconBackgroundPolicy.resolve(
                packageNameExtra, ViewUtils.isNightModeEnabled, entry?.iconBackgroundColor, entry?.nightIconBackgroundColor,
                icon?.let(PluginInstalledIconResolver::backgroundForCurrentMode),
            ),
            developers = PluginAboutDevelopers.of(entry?.author ?: installedAuthor, entry?.collaborators.orEmpty(), PluginGitHubRepository.resolve(entry)),
            repository = PluginGitHubRepository.resolve(entry),
            hasReleaseHistory = runCatching { PluginReleaseHistorySources.isAvailable(context, packageNameExtra, sourceExtra) }.getOrDefault(false),
        )
    }

    private fun bind(info: PluginAboutInfo) {
        bindIcon(info)
        binding.version.text = info.versionText(this)
        binding.version.isVisible = info.versionName != null
        bindDevelopers(info)
        bindFunctionButtons(info)
    }

    private fun bindIcon(info: PluginAboutInfo) {
        binding.icon.circleBackgroundColor = info.iconBackground
        when {
            info.icon != null -> binding.icon.setImageDrawable(PluginInstalledIconResolver.forCurrentMode(info.icon))
            !info.remoteIconUrl.isNullOrBlank() -> Glide.with(binding.icon).load(info.remoteIconUrl)
                .placeholder(R.drawable.ic_plugin_center_default)
                .error(R.drawable.ic_plugin_center_default)
                .into(binding.icon)
            else -> binding.icon.setImageResource(R.drawable.ic_plugin_center_default)
        }
        binding.icon.contentDescription = info.title
    }

    private fun bindDevelopers(info: PluginAboutInfo) {
        binding.developers.removeAllViews()
        val inflater = LayoutInflater.from(this)
        for (developer in info.developers) {
            val row = ItemPluginAboutDeveloperBinding.inflate(inflater, binding.developers, true)
            row.name.text = developer.name ?: getString(R.string.text_unknown)
            row.role.setText(if (developer.isAuthor) R.string.plugin_item_info_author else R.string.text_plugin_about_collaborator)
            if (developer.name != null && developer.name.equals(getString(R.string.developer_nickname), ignoreCase = true)) {
                row.avatarImage.setImageResource(R.drawable.avatar_developer)
                row.avatarImage.isVisible = true
                row.avatarLetter.isVisible = false
            } else {
                row.avatarLetter.text = developer.initial
                row.avatarLetter.backgroundTintList = ColorStateList.valueOf(avatarColorOf(developer.name))
            }
            val profileUrl = developer.profileUrl
            row.openProfile.isVisible = profileUrl != null
            if (profileUrl != null) {
                row.root.setOnClickListener { openUrl(profileUrl) }
            } else {
                row.root.isClickable = false
                row.root.background = null
            }
        }
    }

    private fun bindFunctionButtons(info: PluginAboutInfo) {
        binding.functionButtons.removeAllViews()
        val repository = info.repository
        if (repository != null) {
            addFunctionButton(R.drawable.ic_plugin_about_github, R.string.text_plugin_about_github_project_page) { openUrl(repository.url) }
            addFunctionButton(R.drawable.ic_about_feedback, R.string.text_plugin_about_report_issue) { startFeedback(repository) }
        }
        addFunctionButton(R.drawable.ic_about_release_history, R.string.text_release_history, enabled = info.hasReleaseHistory) {
            if (info.hasReleaseHistory) {
                DisplayReleaseHistoryActivity.launchPluginPackage(this, info.packageName, info.title, sourceExtra)
            } else {
                ViewUtils.showToast(this, R.string.text_plugin_release_history_unavailable)
            }
        }
        addFunctionButton(R.drawable.ic_plugin_about_details, R.string.text_plugin_about_details) { showDetails() }
    }

    private fun addFunctionButton(iconRes: Int, textRes: Int, enabled: Boolean = true, onClick: () -> Unit) {
        val button = ItemPluginAboutFunctionButtonBinding.inflate(LayoutInflater.from(this), binding.functionButtons, true)
        button.functionIcon.setImageResource(iconRes)
        button.functionText.setText(textRes)
        button.root.contentDescription = getString(textRes)
        // Greyed out but still answering a click with the reason. zh-CN: 置灰, 但点击时仍说明原因.
        button.root.alpha = if (enabled) 1f else DISABLED_ALPHA
        button.root.setOnClickListener { onClick() }
    }

    private fun showDetails() {
        if (detailsLoading) return
        detailsLoading = true
        lifecycleScope.launch {
            val item = runCatching {
                withContext(Dispatchers.IO) {
                    PluginCenterViewModel().snapshotItems(applicationContext, includeHidden = true, includeLegacy = true)
                        .firstOrNull { it.packageName == packageNameExtra }
                }
            }.getOrNull()
            detailsLoading = false
            if (isFinishing || isDestroyed) return@launch
            if (item == null) {
                ViewUtils.showToast(this@PluginAboutActivity, R.string.text_unavailable)
                return@launch
            }
            PluginInfoDialogManager.showPluginInfoDialog(this@PluginAboutActivity, item, readOnly = true)
        }
    }

    private fun startFeedback(repository: PluginGitHubRepository) {
        NotAskAgainDialog.Builder(this, DialogStateKeys.ABOUT_START_FEEDBACK_ACTIVITY)
            .title(R.string.text_prompt)
            .content(R.string.content_github_feedback)
            .widgetThemeColor()
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { d, _ -> d.dismiss() }
            .positiveText(R.string.dialog_button_continue)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { _, _ -> openUrl(repository.issuesUrl) }
            .show() ?: openUrl(repository.issuesUrl)
    }

    private fun openUrl(url: String) {
        Intent(Intent.ACTION_VIEW).setData(url.toUri()).startSafely(this)
    }

    private fun avatarColorOf(name: String?): Int {
        if (name.isNullOrBlank()) return AVATAR_COLORS.first()
        return AVATAR_COLORS[Math.floorMod(name.lowercase().hashCode(), AVATAR_COLORS.size)]
    }

    internal data class PluginAboutInfo(
        val packageName: String,
        val title: String,
        val installed: Boolean,
        val versionName: String?,
        val versionCode: Long?,
        val icon: Drawable?,
        val remoteIconUrl: String?,
        val iconBackground: Int,
        val developers: List<PluginAboutDevelopers.Developer>,
        val repository: PluginGitHubRepository?,
        val hasReleaseHistory: Boolean,
    ) {
        fun versionText(context: Context): String {
            val version = listOfNotNull(versionName, versionCode?.takeIf { it > 0 }?.let { "($it)" }).joinToString(" ")
            return if (installed) version else "$version - ${context.getString(R.string.text_not_installed)}"
        }
    }

    companion object {

        private const val EXTRA_PACKAGE_NAME = "extra_package_name"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_SOURCE = "extra_source"

        private const val DISABLED_ALPHA = 0.38f

        // Muted plates for the initials, readable with white letters in both themes.
        // zh-CN: 首字母头像的底色, 在两种主题下都与白色字母对比清晰.
        private val AVATAR_COLORS = intArrayOf(
            Color.parseColor("#5E6A75"), Color.parseColor("#01375B"), Color.parseColor("#00363A"),
            Color.parseColor("#502800"), Color.parseColor("#005005"), Color.parseColor("#3D1F66"),
        )

        /**
         * Opens the about page of the plugin [packageName] (plugin-center P16.5, the "About plugin and developer" entry of
         * the plugin settings page): [title] is the plugin name shown until the package is read, [source] picks the index
         * entry when the package is in both indexes.
         * zh-CN: 打开插件 [packageName] 的关于页 (plugin-center P16.5, 插件设置页的 "关于插件与开发者" 入口): [title] 为读取到包信息之前显示的插件名,
         * 该包同时在两个索引中时由 [source] 选择索引条目.
         */
        @JvmStatic
        fun launch(context: Context, packageName: String, title: String, source: PluginIndexSource?) {
            Intent(context, PluginAboutActivity::class.java)
                .putExtra(EXTRA_PACKAGE_NAME, packageName)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_SOURCE, source?.name)
                .startSafely(context)
        }
    }
}

/**
 * The developer rows of the about page (plugin-center P16.5): the author first (shown as unknown when the index and the
 * plugin do not say), then the collaborators without repeats. A name links to its GitHub profile only when the plugin
 * has a known GitHub repository and the name is a valid GitHub login, since a third-party index may give any name.
 *
 * zh-CN: 关于页的开发者行 (plugin-center P16.5): 先是开发者 (索引与插件都未提供时显示为未知), 再是不重复的合作者. 只有插件有已知的 GitHub 仓库且名字是合法的
 * GitHub 登录名时才链接到其 GitHub 主页, 因为第三方索引可能给出任意名字.
 */
object PluginAboutDevelopers {

    data class Developer(val name: String?, val isAuthor: Boolean, val profileUrl: String?) {
        val initial: String get() = name?.trim()?.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"
    }

    private val LOGIN = Regex("""[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})""")

    fun of(author: String?, collaborators: List<String>, repository: PluginGitHubRepository?): List<Developer> {
        val authorName = author?.trim()?.takeIf { it.isNotEmpty() }
        val seen = mutableSetOf<String>()
        authorName?.let { seen += it.lowercase() }
        val others = collaborators.map(String::trim).filter { it.isNotEmpty() && seen.add(it.lowercase()) }
        fun profileOf(name: String?) = name?.takeIf { repository != null && LOGIN.matches(it) }?.let { "https://github.com/$it" }
        return listOf(Developer(authorName, isAuthor = true, profileUrl = profileOf(authorName))) +
            others.map { Developer(it, isAuthor = false, profileUrl = profileOf(it)) }
    }
}
