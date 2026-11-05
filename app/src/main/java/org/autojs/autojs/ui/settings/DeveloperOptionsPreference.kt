package org.autojs.autojs.ui.settings

import android.content.Context
import android.content.Intent
import android.util.AttributeSet
import org.autojs.autojs.theme.preference.MaterialPreference
import org.autojs.autojs.util.IntentUtils.startSafely

/**
 * The entry of the developer options in the "Developer" category of the settings page. The long press on the app icon
 * of the about page keeps opening the same page (tools/memory/ui_leak_walk.py goes that way).
 *
 * zh-CN: 设置页 "开发者" 分类中的开发者选项入口. 关于页长按应用图标仍打开同一页面 (tools/memory/ui_leak_walk.py 走这条路径).
 *
 * Created by Claude (Opus 5.5) on Nov 5, 2026.
 */
class DeveloperOptionsPreference : MaterialPreference {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    override fun onClick() {
        Intent(prefContext, DeveloperOptionsActivity::class.java).startSafely(prefContext)
    }
}
