package org.autojs.autojs.core.pref.keys

import org.autojs.autojs.core.pref.CacheKey
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.RegisteredName
import org.autojs.autojs.core.pref.SettingCategory.Companion.RUNNING
import org.autojs.autojs.core.pref.SettingDefault
import org.autojs.autojs.core.pref.SettingKey
import org.autojs.autojs.core.pref.SettingResources
import org.autojs.autojs.core.pref.SettingsDomain
import org.autojs.autojs.util.RootUtils
import org.autojs.autojs6.R

/**
 * Settings > Running scripts (docs/settings/ROADMAP.md P2.4, appendix A.1 `running`): stopping scripts with the volume
 * key, guard mode, root mode, the screen capture scope, request delay and session sharing, the automatic restart when
 * not responding, and the custom root manager apps (picked in the root manager apps dialog). The list of root manager
 * apps found on the device is a cache (appendix A.2).
 *
 * zh-CN: 设置 > 脚本运行 (ROADMAP P2.4, 附录 A.1 `running`): 音量键停止脚本, 守护模式, Root 模式, 屏幕捕获范围, 请求延迟与会话共享, 无响应时自动重启,
 * 自定义 Root 管理器应用 (在 Root 管理器应用对话框中选择). 本机找到的 Root 管理器应用列表是缓存 (附录 A.2).
 */
object RunningKeys : SettingsDomain {

    private val ROOT_MODE_VALUES = intArrayOf(
        R.string.key_root_mode_auto_detect,
        R.string.key_root_mode_force_root,
        R.string.key_root_mode_force_non_root,
    )

    private val SCREEN_CAPTURE_SCOPE_VALUES = intArrayOf(
        R.string.key_screen_capture_scope_entire_screen,
        R.string.key_screen_capture_scope_user_choice,
    )

    private val HANG_AUTO_RESTART_VALUES = intArrayOf(
        R.string.key_hang_auto_restart_off,
        R.string.key_hang_auto_restart_30s,
        R.string.key_hang_auto_restart_60s,
        R.string.key_hang_auto_restart_120s,
    )

    @JvmField
    val USE_VOLUME_CONTROL_RUNNING = SettingKey.Bool(
        R.string.key_use_volume_control_running, RUNNING,
        boolResource(R.bool.pref_use_volume_control_running, "pref_use_volume_control_running"),
    )

    @JvmField
    val GUARD_MODE = SettingKey.Bool(R.string.key_guard_mode, RUNNING, boolResource(R.bool.pref_guard_mode, "pref_guard_mode"))

    /** Read through `RootUtils.RootMode.getRootMode` (the former `Pref.rootMode`). */
    @JvmField
    val ROOT_MODE = SettingKey.Enum(
        R.string.key_root_mode, RUNNING, keyChoices(*ROOT_MODE_VALUES),
        keyResource(R.string.default_key_root_mode, "default_key_root_mode"),
    )

    /** Milliseconds, kept within the minimum and maximum resources when read ([screenCaptureRequestDelay]). */
    @JvmField
    val SCREEN_CAPTURE_REQUEST_DELAY = SettingKey.Int(
        R.string.key_screen_capture_request_delay, RUNNING,
        intResource(R.integer.screen_capture_request_delay_default_value, "screen_capture_request_delay_default_value"),
    )

    /** Capture scope offered by the next permission request on Android 14+. */
    @JvmField
    val SCREEN_CAPTURE_SCOPE = SettingKey.Enum(
        R.string.key_screen_capture_scope, RUNNING, keyChoices(*SCREEN_CAPTURE_SCOPE_VALUES),
        keyResource(R.string.default_key_screen_capture_scope, "default_key_screen_capture_scope"),
    )

    /**
     * Whether the scripts and engines of the process share one screen capture session (docs/screen-capture/ROADMAP.md D1 / T9), on
     * by default; read for each request ([isScreenCaptureSharingEnabled]), so a change applies to the next request and existing
     * sessions stay as they are. Off, every requester creates its own session, as before.
     * zh-CN: 进程内的脚本与引擎是否共用一个屏幕捕获会话 (docs/screen-capture/ROADMAP.md D1 / T9), 默认开启; 每次申请时读取
     * ([isScreenCaptureSharingEnabled]), 因此更改对下一次申请生效, 已有会话保持不变. 关闭时每个申请者各建会话, 与以前相同.
     */
    @JvmField
    val SCREEN_CAPTURE_SHARING = SettingKey.Bool(R.string.key_screen_capture_sharing, RUNNING, SettingDefault.of(true))

    /**
     * Restart of the process after its main thread has not responded for the chosen time (docs/feedback-680/ROADMAP.md
     * P14.3), 60 s by default; read by the main thread watchdog ([hangAutoRestartMillis]).
     * zh-CN: 主线程无响应达到所选时长后重启进程 (docs/feedback-680/ROADMAP.md P14.3), 默认 60 秒; 由主线程看门狗读取
     * ([hangAutoRestartMillis]).
     */
    @JvmField
    val HANG_AUTO_RESTART = SettingKey.Enum(
        R.string.key_hang_auto_restart, RUNNING, keyChoices(*HANG_AUTO_RESTART_VALUES),
        keyResource(R.string.default_key_hang_auto_restart, "default_key_hang_auto_restart"),
    )

    /** Package names added in the root manager apps dialog. */
    @JvmField
    val ROOT_MANAGER_APPS_CUSTOM = SettingKey.StrSet(R.string.key_root_manager_apps_custom, RUNNING, SettingDefault.of(emptySet()))

    /** JSON of the root manager apps found on the device; rebuilt by the dialog, never exported (appendix A.2). */
    @JvmField
    val ROOT_MANAGER_APPS_CACHE = CacheKey.str(R.string.key_root_manager_apps_cache, SettingDefault.None)

    override val keys: List<PrefKey<*>> = listOf(
        USE_VOLUME_CONTROL_RUNNING, GUARD_MODE, ROOT_MODE, SCREEN_CAPTURE_REQUEST_DELAY, SCREEN_CAPTURE_SCOPE,
        SCREEN_CAPTURE_SHARING, HANG_AUTO_RESTART, ROOT_MANAGER_APPS_CUSTOM, ROOT_MANAGER_APPS_CACHE,
    )

    override val names: List<RegisteredName> = valueConstants(*ROOT_MODE_VALUES, *SCREEN_CAPTURE_SCOPE_VALUES, *HANG_AUTO_RESTART_VALUES)

    /** Missing or unrecognized values keep the full-screen default. Read anew for each permission request. */
    @JvmStatic
    fun isScreenCaptureUserChoiceEnabled(): Boolean = SCREEN_CAPTURE_SCOPE.get() == keyOf(R.string.key_screen_capture_scope_user_choice)

    /**
     * See [SCREEN_CAPTURE_SHARING]; read anew for each screen capture request.
     * zh-CN: 见 [SCREEN_CAPTURE_SHARING]; 每次屏幕捕获申请时重新读取.
     */
    @JvmStatic
    fun isScreenCaptureSharingEnabled(): Boolean = SCREEN_CAPTURE_SHARING.get()

    /**
     * Restart threshold of the main thread watchdog in milliseconds, 0 when automatic restart is off. Missing or
     * unrecognized values keep the 60 s default.
     * zh-CN: 主线程看门狗的重启阈值 (毫秒), 关闭自动重启时为 0. 缺失或无法识别的值按默认的 60 秒处理.
     */
    @JvmStatic
    fun hangAutoRestartMillis(): Long = when (HANG_AUTO_RESTART.get()) {
        keyOf(R.string.key_hang_auto_restart_off) -> 0L
        keyOf(R.string.key_hang_auto_restart_30s) -> 30_000L
        keyOf(R.string.key_hang_auto_restart_120s) -> 120_000L
        else -> 60_000L
    }

    /**
     * The root mode of the settings (the former `Pref.rootMode`; `RootUtils` may override it for the current run). The stored
     * key goes to `RootMode.getRootMode` as it is, as before (R2).
     * zh-CN: 设置中的 Root 模式 (原 `Pref.rootMode`; `RootUtils` 可在本次运行中覆盖). 存储的键原样交给 `RootMode.getRootMode` (R2).
     */
    @JvmStatic
    var rootMode: RootUtils.RootMode
        get() = RootUtils.RootMode.getRootMode(ROOT_MODE.storedKeyOrDefault())
        set(mode) = ROOT_MODE.set(mode.key)

    /**
     * The delay before a screen capture request, coerced into the minimum and maximum resources
     * (the former `Pref.screenCaptureRequestDelay`); 350 ms covers the fade-out of the permission dialog on most ROMs.
     * zh-CN: 截图请求前的延迟, 限制在最小值与最大值资源之间; 默认 350 ms 通常可覆盖多数 ROM 授权弹窗的渐隐动画.
     */
    @JvmStatic
    val screenCaptureRequestDelay: Int
        get() = SCREEN_CAPTURE_REQUEST_DELAY.get().coerceIn(
            SettingResources.int(R.integer.screen_capture_request_delay_min_value),
            SettingResources.int(R.integer.screen_capture_request_delay_max_value),
        )
}
