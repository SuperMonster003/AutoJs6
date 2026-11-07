package org.autojs.autojs.ui.settings

import android.content.Context
import android.util.AttributeSet
import org.autojs.autojs.theme.preference.MaterialPreference

/**
 * Settings > File manager > Customize menu items (docs/explorer/ROADMAP.md D20, P7.4): opens the sub-page; the layout
 * itself is the setting `ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION`.
 * zh-CN: 设置 > 文件管理器 > 自定义菜单项 (docs/explorer/ROADMAP.md D20, P7.4): 打开设置子页; 布局本身存于设置 `ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION`.
 */
class ExplorerMenuCustomizationPreference : MaterialPreference {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    override fun onClick() {
        ExplorerMenuCustomizationActivity.launch(prefContext)
    }
}
