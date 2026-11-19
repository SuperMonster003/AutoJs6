package org.autojs.autojs.ui.settings

import android.content.Context
import android.content.Intent
import androidx.fragment.app.Fragment
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.util.IntentUtils.startSafely
import org.autojs.autojs6.R

/**
 * Settings sub-page "Customize menu items" of the file manager (docs/explorer/ROADMAP.md D20, P7.4), opened from
 * Settings > File manager and from the file menu "More > Customize menu items".
 * zh-CN: 文件管理器的设置子页 "自定义菜单项" (docs/explorer/ROADMAP.md D20, P7.4), 入口为 设置 > 文件管理器 与文件菜单 "更多 > 自定义菜单项".
 */
class ExplorerMenuCustomizationActivity : PreferencesActivity() {

    override val titleRes: Int = R.string.text_explorer_customize_menu

    override fun createPreferencesFragment(): Fragment = ExplorerMenuCustomizationFragment()

    companion object {

        @JvmStatic
        @JvmOverloads
        fun launch(context: Context = GlobalAppContext.get()) {
            Intent(context, ExplorerMenuCustomizationActivity::class.java).startSafely(context)
        }
    }
}
