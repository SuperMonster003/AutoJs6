package org.autojs.autojs.theme.preference

import android.content.Context
import android.util.AttributeSet

abstract class ThemeColorServiceSwitchPreference : ThemeColorSwitchPreference, Syncable {

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context) : super(context)

    override fun sync() {
        isChecked = isRunning()
    }

    abstract fun isRunning(): Boolean

    abstract fun start(): Boolean

    abstract fun stop(): Boolean

    // The switch turns on only when start() succeeded, so a refused start (e.g. missing permissions, issue #594) leaves it off.
    // zh-CN: 只有 start() 成功时开关才打开, 因此被拒绝的启动 (例如缺少权限, issue #594) 让开关保持关闭.
    override fun onClick() {
        if (isChecked) {
            stop()
            super.onClick()
        } else if (start()) {
            super.onClick()
        }
    }

}