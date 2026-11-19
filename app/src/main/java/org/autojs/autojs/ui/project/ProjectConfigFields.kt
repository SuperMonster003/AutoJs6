package org.autojs.autojs.ui.project

import android.app.Activity
import android.graphics.drawable.Drawable
import android.graphics.drawable.RotateDrawable
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.apkbuilder.ApkBuildLibrary
import org.autojs.autojs.core.pref.Language
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.project.RuntimeRequiredPermissions
import org.autojs.autojs.project.ScriptConfig
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityProjectConfigBinding
import java.io.File

/**
 * The fields of the project edit page beyond name, package, versions, main script and icon (maintainer, 2026-11-19):
 * the project type, the continuation feature, the launch options and the folded packaging options. They edit the same
 * project.json keys as the build page. A value the page does not know (a project type, an ABI, a library, a permission,
 * a signature scheme or a feature written by hand) is kept, and offered as a checked item where the page lists options.
 *
 * zh-CN: 项目编辑页中名称, 包名, 版本, 主脚本与图标以外的字段 (维护者, 2026-11-19): 项目类型, continuation 特性, 启动选项, 以及默认折叠的
 * 打包选项. 它们与打包页的同名选项写同一组 project.json 键. 页面不认识的值 (手写的项目类型, ABI, 依赖库, 权限, 签名方案或特性) 保持不变,
 * 在列出选项的地方作为已勾选的项出现.
 */
internal class ProjectConfigFields(private val activity: Activity, private val binding: ActivityProjectConfigBinding) {

    private var directory: File? = null
    private var projectType: String? = null
    private var features: List<String> = emptyList()
    private var abis: List<String> = emptyList()
    private var libs: List<String> = emptyList()
    private var permissions: List<String> = emptyList()
    private var signatureScheme: String = ProjectConfigOptions.SIGNATURE_SCHEMES.first().first
    private var locales: List<String> = emptyList()
    private var excludeDirs: List<String> = emptyList()

    init {
        // The values take the theme color, as "APK contents" of the build page does; the arrows follow the text color.
        // zh-CN: 取值取主题色, 与打包页 "打包内容" 一致; 箭头随文字颜色.
        val valueColor = ColorUtils.adjustColorForContrast(activity.getColor(R.color.window_background), ThemeColorManager.colorPrimary, 2.3)
        listOf(
            binding.projectTypeValue, binding.abisValue, binding.libsValue, binding.permissionsValue,
            binding.signatureSchemeValue, binding.localesValue, binding.excludeDirsValue, binding.servicesValue,
        ).forEach { view ->
            view.setTextColor(valueColor)
            setTrailingArrow(view, false)
        }
        setTrailingArrow(binding.packagingOptionsHeader, false)
        binding.packagingOptionsHeader.setOnClickListener { toggle(binding.packagingOptions, binding.packagingOptionsHeader) }
        binding.servicesValue.setOnClickListener { toggle(binding.servicesGroup, binding.servicesValue) }
        binding.projectTypeValue.setOnClickListener { chooseProjectType() }
        binding.abisValue.setOnClickListener { chooseAbis() }
        binding.libsValue.setOnClickListener { chooseLibs() }
        binding.permissionsValue.setOnClickListener { choosePermissions() }
        binding.signatureSchemeValue.setOnClickListener { chooseSignatureScheme() }
        binding.localesValue.setOnClickListener { chooseLocales() }
        binding.excludeDirsValue.setOnClickListener { chooseExcludeDirs() }
        binding.checkboxAccessibilityService.setOnCheckedChangeListener { _, _ -> refreshServices() }
        binding.checkboxNotificationListenerService.setOnCheckedChangeListener { _, _ -> refreshServices() }
    }

    fun bind(config: ProjectConfig, directory: File?) {
        this.directory = directory
        projectType = config.projectType?.trim()?.takeIf { it.isNotEmpty() }
        features = config.features.toList()
        binding.checkboxUseFeatureContinuation.isChecked = features.any(::isContinuation)
        config.launchConfig.let { launch ->
            binding.checkboxLaunchRequiresSharedStorage.isChecked = launch.requiresSharedStorage
            binding.checkboxLaunchRunOnBoot.isChecked = launch.isRunOnBoot
            binding.checkboxLaunchLogsVisible.isChecked = launch.isLogsVisible
            binding.checkboxLaunchSplashVisible.isChecked = launch.isSplashVisible
            binding.checkboxLaunchLauncherVisible.isChecked = launch.isLauncherVisible
            binding.checkboxLaunchLogShortcutVisible.isChecked = launch.isLogShortcutVisible
            binding.checkboxLaunchSettingsShortcutVisible.isChecked = launch.isSettingsShortcutVisible
            binding.launchSlug.setText(launch.slug)
        }
        abis = config.abis.toList()
        libs = config.libs.toList()
        permissions = config.permissions.toList()
        signatureScheme = config.signatureScheme
        locales = config.locales.toList()
        excludeDirs = config.excludedDirNames.toList()
        binding.checkboxAccessibilityService.isChecked = config.isAccessibilityServiceDeclared
        binding.checkboxNotificationListenerService.isChecked = config.isNotificationListenerServiceDeclared
        refreshProjectType()
        refreshAbis()
        refreshLibs()
        refreshPermissions()
        refreshSignatureScheme()
        refreshLocales()
        refreshExcludeDirs()
        refreshServices()
    }

    fun applyTo(config: ProjectConfig) {
        config.setProjectType(projectType)
        val continuation = features.firstOrNull(::isContinuation) ?: ScriptConfig.FEATURE_CONTINUATION
        config.setFeatures(features.filterNot(::isContinuation) + listOfNotNull(continuation.takeIf { binding.checkboxUseFeatureContinuation.isChecked }))
        config.launchConfig.apply {
            requiresSharedStorage = binding.checkboxLaunchRequiresSharedStorage.isChecked
            isRunOnBoot = binding.checkboxLaunchRunOnBoot.isChecked
            isLogsVisible = binding.checkboxLaunchLogsVisible.isChecked
            isSplashVisible = binding.checkboxLaunchSplashVisible.isChecked
            isLauncherVisible = binding.checkboxLaunchLauncherVisible.isChecked
            isLogShortcutVisible = binding.checkboxLaunchLogShortcutVisible.isChecked
            isSettingsShortcutVisible = binding.checkboxLaunchSettingsShortcutVisible.isChecked
            slug = binding.launchSlug.text?.toString().orEmpty()
        }
        config.setAbis(abis)
        config.setLibs(libs)
        config.setPermissions(permissions)
        config.setSignatureScheme(signatureScheme)
        config.setLocales(locales)
        config.setExcludedDirs(excludeDirs)
        config.setAccessibilityServiceDeclared(binding.checkboxAccessibilityService.isChecked)
        config.setNotificationListenerServiceDeclared(binding.checkboxNotificationListenerService.isChecked)
    }

    // Project type. zh-CN: 项目类型.

    private fun projectTypeItems(): List<Pair<String?, String>> {
        val items = PROJECT_TYPES.toMutableList()
        val current = projectType
        if (current != null && items.none { it.first.equals(current, ignoreCase = true) }) {
            items.add(current to current)
        }
        return items
    }

    private fun refreshProjectType() {
        val current = projectType
        binding.projectTypeValue.text = projectTypeItems().firstOrNull { it.first.equals(current, ignoreCase = true) }?.second ?: current
    }

    private fun chooseProjectType() {
        val items = projectTypeItems()
        val selected = items.indexOfFirst { it.first.equals(projectType, ignoreCase = true) }.coerceAtLeast(0)
        singleChoice(R.string.text_project_type, items.map { it.second }, selected) { which ->
            // A known type takes its usual spelling; a value written by hand stays as it was.
            // zh-CN: 已知类型取常用写法; 手写的值保持原样.
            projectType = items[which].first?.let { value -> projectType?.takeIf { it.equals(value, ignoreCase = true) } ?: value }
            refreshProjectType()
        }
    }

    private fun isContinuation(feature: String) = feature.trim().equals(ScriptConfig.FEATURE_CONTINUATION, ignoreCase = true)

    // ABIs. zh-CN: ABI.

    private fun refreshAbis() {
        binding.abisValue.text = abis.joinToString(", ").ifEmpty { activity.getString(R.string.text_default) }
    }

    private fun chooseAbis() {
        val known = ProjectConfigOptions.SUPPORTED_ABIS
        val other = abis.filter { ProjectConfigOptions.standardAbi(it) == null }
        val checked = abis.mapNotNull(ProjectConfigOptions::standardAbi).toSet()
        val selected = known.indices.filter { known[it] in checked } + other.indices.map { known.size + it }
        multiChoice(R.string.text_supported_abis_short, null, known + other, selected) { which ->
            // Aliases become the standard names. zh-CN: 别名改为标准名称.
            abis = which.map { if (it < known.size) known[it] else other[it - known.size] }
            refreshAbis()
        }
    }

    // Libraries. zh-CN: 依赖库.

    private fun libraryName(library: ApkBuildLibrary) = when (library) {
        ApkBuildLibrary.RUNTIME_DEX_COMPILATION -> activity.getString(R.string.text_runtime_dex_compilation)
        else -> library.label
    }

    private fun refreshLibs() {
        binding.libsValue.text = libs.joinToString(", ") { stored ->
            ProjectConfigOptions.library(stored)?.let(::libraryName) ?: stored
        }.ifEmpty { activity.getString(R.string.text_none) }
    }

    private fun chooseLibs() {
        val known = LIBRARY_OPTIONS
        val other = libs.filter { stored -> known.none { it.matches(stored) } }
        val selected = known.indices.filter { index -> libs.any { known[index].matches(it) } } + other.indices.map { known.size + it }
        multiChoice(R.string.text_supported_libraries_short, null, known.map(::libraryName) + other, selected) { which ->
            libs = which.map { if (it < known.size) known[it].label else other[it - known.size] }
            refreshLibs()
        }
    }

    // Permissions. zh-CN: 权限.

    private fun permissionName(permission: String) = permission.removePrefix(ANDROID_PERMISSION_PREFIX)

    private fun refreshPermissions() {
        binding.permissionsValue.text = permissions.joinToString(", ") { permissionName(it.trim()) }.ifEmpty { activity.getString(R.string.text_none) }
    }

    private fun choosePermissions() {
        val known = ProjectConfigOptions.SUPPORTED_PERMISSIONS.keys.toList()
        val other = permissions.filter { stored -> known.none { ProjectConfigOptions.names(stored, it) } }
        // The permissions every packaged app needs stay checked (issue #594). zh-CN: 每个打包应用都需要的权限保持勾选 (issue #594).
        val required = known.indices.filter { RuntimeRequiredPermissions.isRequired(known[it]) }
        val selected = (known.indices.filter { index -> permissions.any { ProjectConfigOptions.names(it, known[index]) } } + required).distinct().sorted() +
                other.indices.map { known.size + it }
        val items = known.map { permission ->
            "${permissionName(permission)}\n${activity.getString(ProjectConfigOptions.SUPPORTED_PERMISSIONS.getValue(permission))}"
        } + other
        multiChoice(R.string.text_supported_permissions_short, null, items, selected, disabled = required) { which ->
            permissions = (which + required).distinct().sorted().map { if (it < known.size) known[it] else other[it - known.size] }
            refreshPermissions()
        }
    }

    // Signature scheme. zh-CN: 签名方案.

    private fun refreshSignatureScheme() {
        binding.signatureSchemeValue.text = signatureScheme
    }

    private fun chooseSignatureScheme() {
        val known = ProjectConfigOptions.SIGNATURE_SCHEMES
        val current = runCatching { ProjectConfig.normalizeSignatureScheme(signatureScheme) }.getOrDefault(signatureScheme)
        val other = current.takeIf { value -> known.none { it.first.equals(value, ignoreCase = true) } }
        val items = known.map { scheme -> scheme.second?.let { "${scheme.first} ($it)" } ?: scheme.first } + listOfNotNull(other)
        val selected = known.indexOfFirst { it.first.equals(current, ignoreCase = true) }.takeIf { it >= 0 } ?: items.lastIndex
        singleChoice(R.string.text_signature_scheme, items, selected) { which ->
            signatureScheme = if (which < known.size) known[which].first else current
            refreshSignatureScheme()
        }
    }

    // Languages to keep. zh-CN: 保留语言.

    private fun refreshLocales() {
        val checked = ApkContentOptions.checkedLocales(locales, LOCALE_TAGS)
        binding.localesValue.text = when (checked.size) {
            LOCALE_TAGS.size -> activity.getString(R.string.text_apk_locales_all)
            else -> LOCALE_LANGUAGES.filter { it.languageTag in checked }.joinToString(", ") { it.getEntryName(activity) }
        }
    }

    private fun chooseLocales() {
        val checked = ApkContentOptions.checkedLocales(locales, LOCALE_TAGS)
        val selected = LOCALE_TAGS.indices.filter { LOCALE_TAGS[it] in checked }
        val fixed = LOCALE_TAGS.indexOf(ApkContentOptions.FIXED_LOCALE)
        multiChoice(
            R.string.text_apk_locales,
            activity.getString(R.string.text_apk_locales_dialog_content),
            LOCALE_LANGUAGES.map { it.getEntryName(activity) },
            selected,
            disabled = listOf(fixed),
            neutral = R.string.text_apk_locales_all to {
                locales = emptyList()
                refreshLocales()
            },
        ) { which ->
            locales = ApkContentOptions.localesToWrite(which.map { LOCALE_TAGS[it] }, LOCALE_TAGS)
            refreshLocales()
        }
    }

    // Excluded directories. zh-CN: 排除目录.

    private fun refreshExcludeDirs() {
        binding.excludeDirsValue.text = excludeDirs.joinToString(", ").ifEmpty { activity.getString(R.string.text_none) }
    }

    private fun chooseExcludeDirs() {
        // The listed directories first, then the other directories of the project root. zh-CN: 先列已排除的目录, 再列项目根目录下的其他目录.
        val listed = excludeDirs.map(::directoryName).toSet()
        val others = directory?.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") && it.name !in listed }
            ?.map { it.name }
            ?.sortedWith(String.CASE_INSENSITIVE_ORDER)
            .orEmpty()
        val items = excludeDirs + others
        multiChoice(
            R.string.text_exclude_dirs,
            activity.getString(R.string.text_exclude_dirs_dialog_content),
            items,
            excludeDirs.indices.toList(),
            neutral = R.string.text_exclude_dirs_add to ::addExcludeDir,
        ) { which ->
            excludeDirs = which.map { items[it] }
            refreshExcludeDirs()
        }
    }

    private fun addExcludeDir() {
        MaterialDialog.Builder(activity)
            .title(R.string.text_exclude_dirs_add)
            .input(activity.getString(R.string.text_exclude_dirs_add_hint), "", false) { _, input ->
                val path = directoryName(input.toString())
                if (path.isNotEmpty() && excludeDirs.none { directoryName(it) == path }) {
                    excludeDirs = excludeDirs + path
                    refreshExcludeDirs()
                }
                // Back to the list, with the new directory checked. zh-CN: 回到列表, 新目录已勾选.
                chooseExcludeDirs()
            }
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_attraction)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onNegative { _, _ -> chooseExcludeDirs() }
            .widgetThemeColor()
            .show()
    }

    private fun directoryName(path: String) = path.trim().trimEnd('/')

    // System services. zh-CN: 系统服务.

    private fun refreshServices() {
        val accessibility = binding.checkboxAccessibilityService.isChecked
        val notificationListener = binding.checkboxNotificationListenerService.isChecked
        binding.servicesValue.text = when {
            accessibility && notificationListener -> activity.getString(R.string.text_apk_services_all_declared)
            !accessibility && !notificationListener -> activity.getString(R.string.text_apk_services_none_declared)
            else -> activity.getString(
                R.string.text_apk_services_not_declared,
                activity.getString(if (accessibility) R.string.text_apk_notification_listener_service else R.string.text_apk_accessibility_service),
            )
        }
    }

    // Dialogs and folding. zh-CN: 对话框与折叠.

    private fun multiChoice(
        title: Int,
        content: CharSequence?,
        items: List<CharSequence>,
        selected: List<Int>,
        disabled: List<Int> = emptyList(),
        neutral: Pair<Int, () -> Unit>? = null,
        onChosen: (List<Int>) -> Unit,
    ) {
        val builder = MaterialDialog.Builder(activity)
            .title(title)
            .items(items)
            .itemsCallbackMultiChoice(selected.toTypedArray()) { _, which, _ ->
                onChosen(which.sorted())
                true
            }
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_attraction)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
        content?.let { builder.content(it) }
        if (disabled.isNotEmpty()) builder.itemsDisabledIndices(*disabled.toTypedArray())
        neutral?.let { (text, action) ->
            builder.neutralText(text)
                .neutralColorRes(R.color.dialog_button_hint)
                .onNeutral { _, _ -> action() }
        }
        builder.widgetThemeColor().show()
    }

    private fun singleChoice(title: Int, items: List<CharSequence>, selected: Int, onChosen: (Int) -> Unit) {
        MaterialDialog.Builder(activity)
            .title(title)
            .items(items)
            .itemsCallbackSingleChoice(selected) { _, _, which, _ ->
                if (which >= 0) onChosen(which)
                true
            }
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_attraction)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .widgetThemeColor()
            .show()
    }

    private fun toggle(group: View, header: TextView) {
        val expand = group.visibility != View.VISIBLE
        group.visibility = if (expand) View.VISIBLE else View.GONE
        setTrailingArrow(header, expand)
    }

    private fun setTrailingArrow(view: TextView, expanded: Boolean) {
        val icon = ContextCompat.getDrawable(activity, R.drawable.ic_arrow_drop_down_black_36dp)?.mutate() ?: return
        val tinted = DrawableCompat.wrap(icon).also { DrawableCompat.setTint(it, view.currentTextColor) }
        // Point the arrow up while the group is open. zh-CN: 分组展开时箭头朝上.
        val arrow: Drawable = if (expanded) RotateDrawable().apply {
            drawable = tinted
            fromDegrees = 180f
            toDegrees = 180f
            setLevel(10000)
        } else tinted
        val size = Math.round(view.textSize * 1.6f)
        arrow.setBounds(0, 0, size, size)
        view.setCompoundDrawablesRelative(null, null, arrow, null)
    }

    private companion object {

        const val ANDROID_PERMISSION_PREFIX = "android.permission."

        /** The project types of project.json; null is a usual (Rhino) project and writes no key. zh-CN: project.json 的项目类型; null 为普通 (Rhino) 项目, 不写入该键. */
        val PROJECT_TYPES: List<Pair<String?, String>> = listOf(
            null to "JavaScript (Rhino)",
            "node" to "Node.js",
            "bun" to "Bun",
            "python" to "Python",
        )

        val LIBRARY_OPTIONS: List<ApkBuildLibrary> = ApkBuildLibrary.entries.filter { it.enumerable } + ApkBuildLibrary.RUNTIME_DEX_COMPILATION

        val LOCALE_LANGUAGES: List<Language> = Language.entries.filterNot { it.isAuto() }

        val LOCALE_TAGS: List<String> = LOCALE_LANGUAGES.map { it.languageTag }

    }

}
