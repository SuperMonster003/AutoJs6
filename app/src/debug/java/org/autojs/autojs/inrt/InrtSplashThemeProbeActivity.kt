package org.autojs.autojs.inrt

import android.os.Bundle
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity

/**
 * A target-process activity with the theme of the packaged app's splash page (AppTheme.Splash, derived from a platform
 * theme) for InrtStorageDialogDeviceTest (docs/inrt-slim/ROADMAP.md D32); absent from Release.
 * zh-CN: 与打包应用启动页同一主题 (AppTheme.Splash, 继承平台主题) 的目标进程 Activity, 供 InrtStorageDialogDeviceTest 使用
 * zh-CN: (docs/inrt-slim/ROADMAP.md D32); Release 中没有.
 */
class InrtSplashThemeProbeActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this))
    }
}
