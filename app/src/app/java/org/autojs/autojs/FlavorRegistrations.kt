package org.autojs.autojs

import android.app.Application
import org.autojs.autojs.core.pref.data.SettingsDataCapture
import org.autojs.autojs.external.shortcut.ShortcutBackupRepository
import org.autojs.autojs.runtime.api.ActivityShortForms
import org.autojs.autojs.runtime.api.HostActivityShortForms

/**
 * Start-up registrations of the app flavor (docs/inrt-slim/ROADMAP.md S2): the shared source set defines the registration
 * points and keeps the packaged application's behavior as their default, the app flavor puts the host implementations in.
 * [App] calls [install] in every process before anything else, so scripts never see the defaults in the host. The inrt
 * copy of this object does nothing; the signatures of the two copies match.
 * zh-CN: app 风味的启动注册 (docs/inrt-slim/ROADMAP.md S2): 共用源集定义注册点并以打包应用的行为为默认值, app 风味放入宿主实现.
 * [App] 在每个进程中最先调用 [install], 因此宿主中的脚本不会看到默认值. 本对象的 inrt 副本什么也不做; 两个副本的签名一致.
 */
object FlavorRegistrations {

    @JvmStatic
    fun install(@Suppress("UNUSED_PARAMETER") application: Application) {
        HostUi.register(AppHostUi)
        ActivityShortForms.register(HostActivityShortForms)
        SettingsDataCapture.registerShortcutReader { context ->
            val repository = ShortcutBackupRepository.get(context)
            // The page reconciles with the pinned shortcuts first, which needs the device unlocked.
            // zh-CN: 页面先与已固定的快捷方式核对, 这需要设备已解锁.
            runCatching { repository.reconcile() }.getOrElse { repository.read() }
        }
    }

}
