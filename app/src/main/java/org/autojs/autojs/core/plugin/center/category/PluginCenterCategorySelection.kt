package org.autojs.autojs.core.plugin.center.category

import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory

/**
 * The chosen category for one stay on a Plugin Center page (plugin-center roadmap D14). It lives in the hosting Activity,
 * so it survives a rotation that recreates the page (Plugin Center replaces its list Fragment then) and a return from the
 * installer or a settings page; it is never written to preferences, so every new visit starts from "All".
 *
 * zh-CN: 一次停留在插件中心页面期间所选的分类 (plugin-center roadmap D14). 它存放在宿主 Activity 中,
 * 因此在重建页面的旋转 (插件中心此时会替换列表 Fragment) 与从安装器或设置页返回后保持; 它从不写入偏好设置, 每次新进入都从 "全部" 开始.
 */
class PluginCenterCategorySelection(private val handle: SavedStateHandle) : ViewModel() {

    var selected: PluginInstallWizardCategory?
        get() = handle.get<String>(KEY_SELECTED)?.let { name -> PluginInstallWizardCategory.entries.firstOrNull { it.name == name } }
        set(value) {
            handle[KEY_SELECTED] = value?.name
        }

    companion object {

        private const val KEY_SELECTED = "selected"

        /**
         * The selection of the page [pageKey] in [activity]. zh-CN: [activity] 中页面 [pageKey] 的选择.
         */
        fun of(activity: FragmentActivity, pageKey: String): PluginCenterCategorySelection =
            ViewModelProvider(activity)["${PluginCenterCategorySelection::class.java.name}:$pageKey", PluginCenterCategorySelection::class.java]

    }

}
