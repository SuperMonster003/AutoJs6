package org.autojs.autojs.ui.project

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.TextUtils
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.appcompat.widget.Toolbar
import androidx.core.graphics.drawable.toBitmapOrNull
import com.afollestad.materialdialogs.MaterialDialog
import com.bumptech.glide.Glide
import com.google.android.material.textfield.TextInputLayout
import com.google.gson.JsonElement
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerFileItem
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.model.project.ProjectTemplate
import org.autojs.autojs.pio.PFiles
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.ui.error.ErrorDialogActivity
import org.autojs.autojs.ui.shortcut.AppsIconSelectActivity
import org.autojs.autojs.ui.widget.SimpleTextWatcher
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.ViewUtils.excludeFloatingActionButtonFromBottomNavigationBar
import org.autojs.autojs.util.ViewUtils.setMenuIconsColorByThemeColorLuminance
import org.autojs.autojs.util.ViewUtils.excludePaddingClippableViewFromBottomNavigationBar
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityProjectConfigBinding
import java.io.File
import java.io.FileOutputStream
import java.util.regex.Pattern

/**
 * Modified by SuperMonster003 as of Mar 20, 2022.
 * Transformed by SuperMonster003 on May 13, 2023.
 */
class ProjectConfigActivity : BaseActivity() {

    private lateinit var mProjectLocation: EditText
    private lateinit var mProjectLocationWrapper: LinearLayout
    private lateinit var mAppName: EditText
    private lateinit var mPackageName: EditText
    private lateinit var mVersionName: EditText
    private lateinit var mVersionCode: EditText
    private lateinit var mMainFileName: EditText
    private lateinit var mIcon: ImageView
    private lateinit var mToolbar: Toolbar

    private var mDirectory: File? = null
    private var mParentDirectory: File? = null
    private var mProjectConfig: ProjectConfig? = null
    private var mNewProject = false
    private var mIconBitmap: Bitmap? = null
    private var mCanUseCanonicalKeys = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val binding = ActivityProjectConfigBinding.inflate(layoutInflater)
        setContentView(binding.root)

        mProjectLocation = binding.projectLocation
        mProjectLocationWrapper = binding.projectLocationWrapper
        mAppName = binding.appName

        mPackageName = binding.packageName
        mPackageName.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_ENTER) {
                if (event.action == KeyEvent.ACTION_UP) {
                    mVersionName.requestFocus()
                }
                return@setOnKeyListener true
            }
            false
        }

        mVersionName = binding.versionName
        mVersionCode = binding.versionCode
        mMainFileName = binding.mainFileName
        mToolbar = binding.toolbar

        mIcon = binding.appIcon.apply {
            setOnClickListener { selectIcon() }
        }

        binding.fab.apply {
            setOnClickListener { commit() }
            excludeFloatingActionButtonFromBottomNavigationBar()
        }

        binding.scrollView.excludePaddingClippableViewFromBottomNavigationBar()

        mNewProject = intent.getBooleanExtra(EXTRA_NEW_PROJECT, false)

        val parentDirectory = intent.getStringExtra(EXTRA_PARENT_DIRECTORY)
        if (mNewProject) {
            if (parentDirectory == null) {
                finish()
                return
            }
            mParentDirectory = File(parentDirectory).also {
                mProjectLocation.setText(it.path)
            }
            mProjectConfig = ProjectConfig()
        } else {
            val dir = intent.getStringExtra(EXTRA_DIRECTORY)
            if (dir == null) {
                finish()
                return
            }
            mDirectory = File(dir)
            mProjectConfig = ProjectConfig.fromProjectDir(dir) ?: ProjectConfig.fromProjectDirForExecution(dir)
            if (mProjectConfig == null) {
                MaterialDialog.Builder(this)
                    .title(R.string.text_invalid_project)
                    .positiveText(R.string.dialog_button_dismiss)
                    .positiveColorRes(R.color.dialog_button_failure)
                    .dismissListener { finish() }
                    .show()
            }
        }
        mProjectConfig?.let { config ->
            if (mNewProject) {
                mAppName.addTextChangedListener(SimpleTextWatcher { s -> mProjectLocation.setText(File(mParentDirectory, s.toString()).path) })
                setToolbarAsBack(R.string.text_new_project)
            } else {
                mAppName.setText(config.name)
                setToolbarAsBack(config.name)
                mVersionCode.setText(config.versionCode.coerceAtLeast(0).toString())
                mPackageName.setText(config.packageName)
                mVersionName.setText(config.versionName)
                mMainFileName.setText(config.mainScriptFileName)
                mProjectLocationWrapper.visibility = View.GONE
                config.iconPath?.let { icon ->
                    File(mDirectory, icon).takeIf { it.exists() }?.let { iconFile ->
                        Glide.with(this)
                            .load(iconFile)
                            .into(mIcon)
                    }
                }
                mCanUseCanonicalKeys = readConfigForCanonicalKeys()?.aliasKeys?.isNotEmpty() == true
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_project_config, menu)
        mToolbar.setMenuIconsColorByThemeColorLuminance(this)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.findItem(R.id.action_use_canonical_keys)?.isVisible = mCanUseCanonicalKeys
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.action_use_canonical_keys -> {
            confirmCanonicalKeys()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    /**
     * Whether the overflow menu offers "Use canonical keys": project.json of an existing project, read without the regex fallback,
     * has keys written as aliases or with other spellings (D16, T40).
     * zh-CN: 溢出菜单是否提供 "改用规范键名": 已有项目的 project.json 在不经正则兜底读取时含有用别名或其他写法写的键 (D16, T40).
     */
    @VisibleForTesting
    fun canUseCanonicalKeys() = mCanUseCanonicalKeys

    /**
     * Reads project.json again and shows the keys "Use canonical keys" renames; on confirmation rewrites the file with canonical keys only (D16).
     * Returns the dialog, or null when the file cannot be read without the regex fallback or has no alias keys (a toast says which).
     * zh-CN: 重新读取 project.json 并列出 "改用规范键名" 要改的键; 确认后把文件改写为只含规范键名 (D16).
     * 返回对话框; 文件不经正则兜底读不出, 或没有别名键时返回 null (以 toast 说明).
     */
    @VisibleForTesting
    fun confirmCanonicalKeys(): MaterialDialog? {
        val config = readConfigForCanonicalKeys()
        if (config == null) {
            ViewUtils.showToast(this, R.string.text_use_canonical_keys_unreadable, true)
            return null
        }
        val aliases = config.aliasKeys
        if (aliases.isEmpty()) {
            setCanUseCanonicalKeys(false)
            ViewUtils.showToast(this, R.string.text_use_canonical_keys_unchanged)
            return null
        }
        return MaterialDialog.Builder(this)
            .title(R.string.text_use_canonical_keys)
            .customView(canonicalKeysView(aliases), true)
            .positiveText(R.string.dialog_button_confirm)
            .positiveColorRes(R.color.dialog_button_attraction)
            .negativeText(R.string.dialog_button_cancel)
            .negativeColorRes(R.color.dialog_button_default)
            .onPositive { _, _ -> useCanonicalKeys(config) }
            .showAdaptive()
    }

    private fun readConfigForCanonicalKeys(): ProjectConfig? {
        val directory = mDirectory ?: return null
        return runCatching {
            ProjectConfig.fromJsonForCanonicalKeys(PFiles.read(ProjectConfig.configFileOfDir(directory.path)))
        }.getOrNull()
    }

    @SuppressLint("CheckResult")
    private fun useCanonicalKeys(config: ProjectConfig) {
        val path = ProjectConfig.configFileOfDir(mDirectory!!.path)
        config.useCanonicalKeys()
        Observable.fromCallable {
            PFiles.write(path, config.toJson(true))
            Void.TYPE
        }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({
                // Later saves of this page write canonical keys as well.
                // zh-CN: 本页之后的保存同样写规范键名.
                mProjectConfig?.useCanonicalKeys()
                setCanUseCanonicalKeys(false)
                ViewUtils.showToast(this, R.string.text_use_canonical_keys_done)
            }) { e: Throwable ->
                e.printStackTrace()
                ErrorDialogActivity.showErrorDialog(this, R.string.error_failed_to_save_project_config, e.message)
            }
    }

    private fun setCanUseCanonicalKeys(value: Boolean) {
        if (mCanUseCanonicalKeys != value) {
            mCanUseCanonicalKeys = value
            invalidateOptionsMenu()
        }
    }

    /**
     * The renamed keys as an aligned block, grouped by where they are (project.json for top-level keys, then the section),
     * a value shown only where it changes with the key (a reversed alias), and the compatibility note below (T40).
     * The block is a table of three columns (original key, arrow, canonical key) when it fits the width of the dialog,
     * otherwise two lines per key (the original key, then the arrow and the canonical key), so that no key is broken inside a word.
     * zh-CN: 要改名的键排成对齐的信息块, 按位置分组 (顶层键归在 project.json 下, 其余按段), 只在值随键名改变时 (反向别名) 写出值,
     * 下方附兼容性说明 (T40). 对话框宽度放得下时为三列表格 (原键名, 箭头, 规范键名), 放不下时每个键占两行
     * (先是原键名, 再是箭头与规范键名), 不在单词中间折断键名.
     */
    private fun canonicalKeysView(aliases: List<ProjectConfig.KeyAlias>): View {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density + 0.5f).toInt()
        val secondary = themeColor(android.R.attr.textColorSecondary)
        fun text(value: CharSequence, sizeSp: Float, monospace: Boolean = false, color: Int? = null) = TextView(this).apply {
            text = value
            textSize = sizeSp
            color?.let { setTextColor(it) }
            if (monospace) typeface = Typeface.MONOSPACE
            setLineSpacing(0f, 1.15f)
        }
        fun keyText(key: String, value: JsonElement?, alias: ProjectConfig.KeyAlias) =
            if (alias.isValueChanged) "$key: $value" else key
        fun sectionTitle(section: String?) = text(section ?: ProjectConfig.CONFIG_FILE_NAME, 13f, color = secondary).apply {
            setTypeface(typeface, Typeface.BOLD)
        }
        val groups = aliases.groupBy { it.section }.entries

        val table = TableLayout(this)
        groups.forEachIndexed { index, (section, group) ->
            table.addView(TableRow(this).apply {
                addView(sectionTitle(section), TableRow.LayoutParams().apply {
                    span = 3
                    topMargin = if (index == 0) 0 else dp(10)
                    bottomMargin = dp(2)
                })
            })
            group.forEach { alias ->
                table.addView(TableRow(this).apply {
                    addView(text(keyText(alias.originalKey, alias.originalValue, alias), 13f, monospace = true), TableRow.LayoutParams().apply {
                        marginStart = dp(12)
                        topMargin = dp(2)
                    })
                    addView(text("->", 13f, monospace = true, color = secondary), TableRow.LayoutParams().apply {
                        marginStart = dp(8)
                        marginEnd = dp(8)
                        topMargin = dp(2)
                    })
                    addView(text(keyText(alias.canonicalKey, alias.canonicalValue, alias), 13f, monospace = true), TableRow.LayoutParams().apply {
                        topMargin = dp(2)
                    })
                })
            }
        }

        val stacked = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            groups.forEachIndexed { index, (section, group) ->
                addView(sectionTitle(section), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = if (index == 0) 0 else dp(10)
                    bottomMargin = dp(2)
                })
                group.forEach { alias ->
                    addView(text(keyText(alias.originalKey, alias.originalValue, alias), 13f, monospace = true), LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        marginStart = dp(12)
                        topMargin = dp(4)
                    })
                    addView(text("-> " + keyText(alias.canonicalKey, alias.canonicalValue, alias), 13f, monospace = true), LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        marginStart = dp(24)
                    })
                }
            }
        }

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(getString(R.string.text_use_canonical_keys_content), 15f))
            addView(TableOrStacked(this@ProjectConfigActivity, table, stacked), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(16)
            })
            addView(text(getString(R.string.text_use_canonical_keys_note), 13f, color = secondary), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(16)
            })
        }
    }

    private fun themeColor(attribute: Int): Int {
        val values = obtainStyledAttributes(intArrayOf(attribute))
        return try {
            values.getColor(0, getColor(R.color.text_color_primary_alpha_70))
        } finally {
            values.recycle()
        }
    }

    @SuppressLint("CheckResult")
    fun commit() {
        if (!checkInputs()) {
            return
        }
        try {
            syncProjectConfig()
        } catch (e: Throwable) {
            e.printStackTrace()
            ViewUtils.showToast(this, e.message, true)
            return
        }
        if (mIconBitmap != null) {
            saveIcon(mIconBitmap!!)
                .subscribe({ saveProjectConfig() }) { e: Throwable ->
                    e.printStackTrace()
                    ViewUtils.showToast(this, e.message, true)
                }
        } else {
            saveProjectConfig()
        }
    }

    @SuppressLint("CheckResult")
    private fun saveProjectConfig() {
        if (mNewProject) {
            ProjectTemplate(mProjectConfig, mDirectory)
                .newProject()
                .subscribe({
                    Explorers.workspace().notifyChildrenChanged(ExplorerDirPage(mParentDirectory, null))
                    finish()
                }) { e: Throwable ->
                    e.printStackTrace()
                    ErrorDialogActivity.showErrorDialog(this, R.string.error_failed_to_save_project_config, e.message)
                }
        } else {
            Observable.fromCallable {
                PFiles.write(
                    ProjectConfig.configFileOfDir(mDirectory!!.path),
                    mProjectConfig!!.toJson(true)
                )
                Void.TYPE
            }
                .observeOn(Schedulers.io())
                .subscribeOn(AndroidSchedulers.mainThread())
                .subscribe({
                    val item = ExplorerFileItem(mDirectory, null)
                    Explorers.workspace().notifyItemChanged(item, item)
                    finish()
                }) { e: Throwable ->
                    e.printStackTrace()
                    ErrorDialogActivity.showErrorDialog(this, R.string.error_failed_to_save_project_config, e.message)
                }
        }
    }

    private fun selectIcon() {
        AppsIconSelectActivity.launchForResult(this, REQUEST_CODE)
    }

    private fun syncProjectConfig() {
        mProjectConfig!!.let {
            it.name = mAppName.text.toString()
            it.versionCode = mVersionCode.text.toString().toDouble().let { vc ->
                require (vc in Int.MIN_VALUE.toDouble() .. Int.MAX_VALUE.toDouble()) {
                    "\"${getString(R.string.text_version_code)}\" $vc is out of range of Int type"
                }
                require (vc % 1 == 0.0) {
                    "\"${getString(R.string.text_version_code)}\" should be an integer instead of $vc"
                }
                vc.toInt()
            }
            it.versionName = mVersionName.text.toString()
            it.mainScriptFileName = mMainFileName.text.toString()
            it.packageName = mPackageName.text.toString()
        }
        if (mNewProject) {
            val location = mProjectLocation.text.toString()
            mDirectory = File(location)
        }
        // mProjectConfig.getLaunchConfig().setHideLogs(true);
    }

    private fun checkInputs(): Boolean {
        return (checkNotEmpty(mAppName)
                and checkNotEmpty(mVersionCode)
                and checkNotEmpty(mVersionName)
                and checkPackageNameValid(mPackageName))
    }

    private fun checkPackageNameValid(editText: EditText?): Boolean {
        val text = editText!!.text
        val hint = (editText.parent.parent as TextInputLayout).hint.toString()
        if (TextUtils.isEmpty(text)) {
            editText.error = hint + getString(R.string.text_should_not_be_empty)
            return false
        }
        if (!REGEX_PACKAGE_NAME.matcher(text).matches()) {
            editText.error = getString(R.string.text_invalid_package_name)
            return false
        }
        return true
    }

    private fun checkNotEmpty(editText: EditText?): Boolean {
        if (!TextUtils.isEmpty(editText!!.text)) return true
        // TODO by Stardust on Dec 8, 2017.
        //  ! More beautiful ways?
        //  ! zh-CN (translated by SuperMonster003 on Jul 29, 2024):
        //  ! 更优雅的方式?
        val hint = (editText.parent.parent as TextInputLayout).hint.toString()
        editText.error = hint + getString(R.string.text_should_not_be_empty)
        return false
    }

    @Deprecated("Deprecated in Java")
    @SuppressLint("CheckResult", "MissingSuperCall")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != RESULT_OK) {
            return
        }
        AppsIconSelectActivity.getDrawableFromIntent(applicationContext, data)
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ drawable: Drawable? ->
                drawable ?: return@subscribe
                mIcon.setImageDrawable(drawable)
                mIconBitmap = drawable.toBitmapOrNull()
            }) { obj: Throwable -> obj.printStackTrace() }
    }

    @SuppressLint("CheckResult")
    private fun saveIcon(b: Bitmap): Observable<String> {
        return Observable.just(b)
            .map { bitmap: Bitmap ->
                var iconPath = mProjectConfig!!.iconPath
                if (iconPath == null) {
                    iconPath = "res/logo.png"
                }
                val iconFile = File(mDirectory, iconPath)
                PFiles.ensureDir(iconFile.path)
                val fos = FileOutputStream(iconFile)
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.close()
                iconPath
            }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .doOnNext { iconPath: String? -> mProjectConfig!!.iconPath = iconPath }
    }

    override fun onDestroy() {
        super.onDestroy()

        mDirectory = null
        mParentDirectory = null
        mProjectConfig = null

        mIconBitmap?.recycle()
        mIconBitmap = null
    }

    companion object {
        const val EXTRA_PARENT_DIRECTORY = "parent_directory"
        const val EXTRA_NEW_PROJECT = "new_project"
        const val EXTRA_DIRECTORY = "directory"
        private const val REQUEST_CODE = 12477
        private val REGEX_PACKAGE_NAME = Pattern.compile("^([A-Za-z][A-Za-z\\d_]*\\.)+([A-Za-z][A-Za-z\\d_]*)$")
    }
}

/**
 * Shows [table] when its natural width fits the width given to this view, otherwise [stacked] (the key list of "Use canonical keys").
 * Only the chosen child is measured to that width and laid out; the other is laid out empty and hidden from accessibility.
 * zh-CN: 宽度放得下 [table] 的自然宽度时显示它, 否则显示 [stacked] ("改用规范键名" 的键列表). 只有选中的子视图按该宽度测量与布局,
 * 另一个布局为空并对无障碍隐藏.
 */
private class TableOrStacked(context: Context, private val table: View, private val stacked: View) : ViewGroup(context) {

    private var showsTable = true

    init {
        addView(table)
        addView(stacked)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val width = MeasureSpec.getSize(widthMeasureSpec)
        table.measure(unspecified, unspecified)
        showsTable = widthMode == MeasureSpec.UNSPECIFIED || table.measuredWidth <= width
        val chosen = if (showsTable) table else stacked
        if (!showsTable) {
            stacked.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST), unspecified)
        }
        table.importantForAccessibility = if (showsTable) IMPORTANT_FOR_ACCESSIBILITY_AUTO else IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        stacked.importantForAccessibility = if (showsTable) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_AUTO
        setMeasuredDimension(resolveSize(chosen.measuredWidth, widthMeasureSpec), chosen.measuredHeight)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val chosen = if (showsTable) table else stacked
        val other = if (showsTable) stacked else table
        chosen.layout(0, 0, chosen.measuredWidth, chosen.measuredHeight)
        other.layout(0, 0, 0, 0)
    }
}
