package org.autojs.autojs.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.Fragment
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.runtime.api.Permissions
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivityPreferencesBinding

/**
 * Created by Stardust on Feb 2, 2017.
 * Modified by SuperMonster003 as of Dec 1, 2021.
 */
open class PreferencesActivity : BaseActivity() {

    private lateinit var binding: ActivityPreferencesBinding
    protected open val titleRes: Int = R.string.text_settings
    protected open fun createPreferencesFragment(): Fragment = PreferencesFragment()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Permissions.registerRequestMultiplePermissionsLauncher(this)
        binding = ActivityPreferencesBinding.inflate(layoutInflater).also {
            setContentView(it.root)
            it.toolbar.apply {
                setTitle(titleRes)
                setSupportActionBar(this)
                setNavigationOnClickListener { finish() }
            }
        }
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.fragment_preferences, createPreferencesFragment())
            .disallowAddToBackStack()
            .commit()
    }

    override fun onStart() {
        super.onStart()
        binding.toolbar.navigationIcon?.setTint(ThemeColorManager.getDayOrNightColorByLuminance(this))
    }

    /**
     * A category of the settings page to scroll to and highlight briefly when the page opens (docs/explorer/ROADMAP.md
     * appendix B Q1 (a)), found as the category that holds the preference [anchorKey].
     * zh-CN: 打开设置页时滚动到并短暂高亮的分类 (ROADMAP 附录 B Q1 (a)), 以包含偏好项 [anchorKey] 的分类来定位.
     */
    enum class Category(internal val anchorKey: Int) {
        /** "File manager" (the path menu row "File manager settings"). zh-CN: "文件管理器" (路径菜单的 "文件管理器设置" 行). */
        FILE_MANAGER(R.string.key_change_working_dir),
    }

    companion object {

        internal const val EXTRA_FOCUS_CATEGORY = "org.autojs.autojs.ui.settings.PreferencesActivity.FOCUS_CATEGORY"

        @JvmStatic
        @JvmOverloads
        fun launch(context: Context = GlobalAppContext.get(), category: Category? = null) {
            Intent(context, PreferencesActivity::class.java)
                .apply { category?.let { putExtra(EXTRA_FOCUS_CATEGORY, it.name) } }
                .startSafely(context)
        }

    }

}
