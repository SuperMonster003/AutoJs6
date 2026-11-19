package org.autojs.autojs.ui.project

import androidx.core.util.Pair
import org.autojs.autojs.apkbuilder.ApkBuildLibrary
import org.autojs.autojs.util.AndroidUtils.Abi
import org.autojs.autojs6.R
import java.util.Locale
import java.util.TreeMap

/**
 * The packaging options of project.json that the build page and the project edit page both offer: ABIs, libraries,
 * permissions and signature schemes, with the aliases project.json may use for them (moved out of BuildActivity,
 * maintainer, 2026-11-19).
 *
 * zh-CN: 打包页与项目编辑页共用的 project.json 打包选项: ABI, 依赖库, 权限与签名方案, 以及 project.json 中可用的别名
 * (由 BuildActivity 移出, 维护者, 2026-11-19).
 */
object ProjectConfigOptions {

    private val NON_WORD = Regex("""\W""")

    @JvmField
    val SUPPORTED_ABIS: List<String> = listOf(
        Abi.ARM64_V8A,
        Abi.X86_64,
        Abi.ARMEABI_V7A,
        Abi.X86,
        Abi.ARMEABI,
    )

    @JvmField
    val ABI_ALIASES: Map<String, List<String>> = mapOf(
        // "arm64" alone names arm64-v8a too (maintainer, 2026-11-19). zh-CN: 单写 "arm64" 也指 arm64-v8a (维护者, 2026-11-19).
        Abi.ARM64_V8A to listOf("arm64", "arm64_v8a","arm64_v8", "arm64_8", "arm_v8a", "v8a", "arm_v8", "v8", "arm_8", "8", "arm64-v8a", "arm64-v8", "arm64-8", "arm-v8a", "arm-v8", "arm-8", "arm64v8a", "64v8a", "arm64v8", "64v8", "arm648", "armv8a", "armv8", "arm8", "a64_v8a", "a64_v8", "a64_8", "a_v8a", "a_v8", "a_8", "a64-v8a", "a64-v8", "a64-8", "a-v8a", "a-v8", "a-8", "a64v8a", "a64v8", "a648", "av8a", "av8", "a8"),
        Abi.X86_64 to listOf("x86_64", "x8664", "86_64", "8664"),
        Abi.ARMEABI_V7A to listOf("armeabi_v7a", "armeabi_v7", "armeabi_7", "arme_v7a", "arme_v7", "arme_7", "arm_v7a", "v7a", "arm_v7", "v7", "arm_7", "7", "armeabi-v7a", "armeabi-v7", "armeabi-7", "arme-v7a", "arme-v7", "arme-7", "arm-v7a", "arm-v7", "arm-7", "armeabiv7a", "armeabiv7", "armeabi7", "armev7a", "armev7", "arme7", "armv7a", "armv7", "arm7", "a_v7a", "a_v7", "a_7", "a-v7a", "a-v7", "a-7", "av7a", "av7", "a7"),
        Abi.X86 to listOf("x86", "86"),
        Abi.ARMEABI to listOf("armeabi", "arme", "armv5te", "arm5te", "armv5", "v5", "arm5", "5"),
    )

    /** The libraries the build page lists, by label (the enumerable entries of [ApkBuildLibrary]). zh-CN: 打包页列出的依赖库 (按标签). */
    @JvmField
    val SUPPORTED_LIBS: List<String> = ApkBuildLibrary.entries.filter { it.enumerable }.map { it.label }

    @JvmField
    val LIB_ALIASES: Map<String, List<String>> = ApkBuildLibrary.entries.filter { it.enumerable }.associate { it.label to it.aliases }

    /** The signature schemes, each with the Android version it needs (null: every version). zh-CN: 签名方案及所需的 Android 版本 (null 为不限). */
    @JvmField
    val SIGNATURE_SCHEMES: List<Pair<String, String?>> = listOf(
        Pair("V1 + V2", null),
        Pair("V1 + V3", null),
        Pair("V1 + V2 + V3", null),
        Pair("V1", null),
        Pair("V2 + V3", "Android 7.0+"),
        Pair("V2", "Android 7.0+"),
        Pair("V3", "Android 9.0+"),
    )

    @JvmField
    val PERMISSION_ALIAS: Map<String, String> = mapOf(
        "shizuku" to "moe.shizuku.manager.permission.API_V23",
        "termux" to "com.termux.permission.RUN_COMMAND",
    )

    /** The permissions the build page lists, with their descriptions, in name order. zh-CN: 打包页列出的权限及其说明, 按名称排序. */
    @JvmField
    val SUPPORTED_PERMISSIONS: Map<String, Int> = TreeMap<String, Int>().apply {
        put("android.permission.ACCESS_COARSE_LOCATION", R.string.text_permission_desc_access_coarse_location)
        put("android.permission.ACCESS_FINE_LOCATION", R.string.text_permission_desc_access_fine_location)
        put("android.permission.ACCESS_LOCATION_EXTRA_COMMANDS", R.string.text_permission_desc_access_location_extra_commands)
        put("android.permission.ACCESS_NETWORK_STATE", R.string.text_permission_desc_access_network_state)
        put("android.permission.ACCESS_WIFI_STATE", R.string.text_permission_desc_access_wifi_state)
        put("android.permission.BLUETOOTH", R.string.text_permission_desc_bluetooth)
        put("android.permission.BLUETOOTH_ADMIN", R.string.text_permission_desc_bluetooth_admin)
        put("android.permission.BLUETOOTH_CONNECT", R.string.text_permission_desc_bluetooth_connect)
        put("android.permission.BLUETOOTH_SCAN", R.string.text_permission_desc_bluetooth_scan)
        put("android.permission.BLUETOOTH_ADVERTISE", R.string.text_permission_desc_bluetooth_advertise)
        put("android.permission.BROADCAST_CLOSE_SYSTEM_DIALOGS", R.string.text_permission_desc_broadcast_close_system_dialogs)
        put("android.permission.CALL_PHONE", R.string.text_permission_desc_call_phone)
        put("android.permission.CAMERA", R.string.text_permission_desc_camera)
        put("android.permission.CAPTURE_VIDEO_OUTPUT", R.string.text_permission_desc_capture_video_output)
        put("android.permission.CHANGE_NETWORK_STATE", R.string.text_permission_desc_change_network_state)
        put("android.permission.CHANGE_WIFI_MULTICAST_STATE", R.string.text_permission_desc_change_wifi_multicast_state)
        put("android.permission.CHANGE_WIFI_STATE", R.string.text_permission_desc_change_wifi_state)
        put("android.permission.DISABLE_KEYGUARD", R.string.text_permission_desc_disable_keyguard)
        put("android.permission.DUMP", R.string.text_permission_desc_dump)
        put("android.permission.EXPAND_STATUS_BAR", R.string.text_permission_desc_expand_status_bar)
        put("android.permission.FLASHLIGHT", R.string.text_permission_desc_flashlight)
        put("android.permission.FOREGROUND_SERVICE", R.string.text_permission_desc_foreground_service)
        put("android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK", R.string.text_permission_desc_foreground_service_media_playback)
        put("android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION", R.string.text_permission_desc_foreground_service_media_projection)
        put("android.permission.FOREGROUND_SERVICE_SPECIAL_USE", R.string.text_permission_desc_foreground_service_special_use)
        put("android.permission.GET_ACCOUNTS", R.string.text_permission_desc_get_accounts)
        put("android.permission.INTERNET", R.string.text_permission_desc_internet)
        put("android.permission.INTERACT_ACROSS_USERS_FULL", R.string.text_permission_desc_interact_across_users_full)
        put("android.permission.KILL_BACKGROUND_PROCESSES", R.string.text_permission_desc_kill_background_processes)
        put("android.permission.MANAGE_EXTERNAL_STORAGE", R.string.text_permission_desc_manage_external_storage)
        put("android.permission.MANAGE_USERS", R.string.text_permission_desc_manage_users)
        put("android.permission.MODIFY_AUDIO_SETTINGS", R.string.text_permission_desc_modify_audio_settings)
        put("android.permission.MOUNT_FORMAT_FILESYSTEMS", R.string.text_permission_desc_mount_format_filesystems)
        put("android.permission.MOUNT_UNMOUNT_FILESYSTEMS", R.string.text_permission_desc_mount_unmount_filesystems)
        put("android.permission.NFC", R.string.text_permission_desc_nfc)
        put("android.permission.POST_NOTIFICATIONS", R.string.text_permission_desc_post_notifications)
        put("android.permission.QUERY_ALL_PACKAGES", R.string.text_permission_desc_query_all_packages)
        put("android.permission.READ_CALENDAR", R.string.text_permission_desc_read_calendar)
        put("android.permission.READ_CONTACTS", R.string.text_permission_desc_read_contacts)
        put("android.permission.READ_EXTERNAL_STORAGE", R.string.text_permission_desc_read_external_storage)
        put("android.permission.READ_MEDIA_AUDIO", R.string.text_permission_desc_read_media_audio)
        put("android.permission.READ_MEDIA_IMAGES", R.string.text_permission_desc_read_media_images)
        put("android.permission.READ_MEDIA_VIDEO", R.string.text_permission_desc_read_media_video)
        put("android.permission.READ_PHONE_STATE", R.string.text_permission_desc_read_phone_state)
        put("android.permission.READ_PRIVILEGED_PHONE_STATE", R.string.text_permission_desc_read_privileged_phone_state)
        put("android.permission.READ_SMS", R.string.text_permission_desc_read_sms)
        put("android.permission.RECEIVE_BOOT_COMPLETED", R.string.text_permission_desc_receive_boot_completed)
        put("android.permission.RECEIVE_SMS", R.string.text_permission_desc_receive_sms)
        put("android.permission.RECORD_AUDIO", R.string.text_permission_desc_record_audio)
        put("android.permission.REORDER_TASKS", R.string.text_permission_desc_reorder_tasks)
        put("android.permission.REQUEST_DELETE_PACKAGES", R.string.text_permission_desc_request_delete_packages)
        put("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", R.string.text_permission_desc_request_ignore_battery_optimizations)
        put("android.permission.REQUEST_INSTALL_PACKAGES", R.string.text_permission_desc_request_install_packages)
        put("android.permission.SCHEDULE_EXACT_ALARM", R.string.text_permission_desc_schedule_exact_alarm)
        put("android.permission.SEND_SMS", R.string.text_permission_desc_send_sms)
        put("android.permission.SET_WALLPAPER", R.string.text_permission_desc_set_wallpaper)
        put("android.permission.SET_WALLPAPER_HINTS", R.string.text_permission_desc_set_wallpaper_hints)
        put("android.permission.SYSTEM_ALERT_WINDOW", R.string.text_permission_desc_system_alert_window)
        put("android.permission.UNLIMITED_TOASTS", R.string.text_permission_desc_unlimited_toasts)
        put("android.permission.USE_EXACT_ALARM", R.string.text_permission_desc_use_exact_alarm)
        put("android.permission.VIBRATE", R.string.text_permission_desc_vibrate)
        put("android.permission.WAKE_LOCK", R.string.text_permission_desc_wake_lock)
        put("android.permission.WRITE_CALENDAR", R.string.text_permission_desc_write_calendar)
        put("android.permission.WRITE_CONTACTS", R.string.text_permission_desc_write_contacts)
        put("android.permission.WRITE_EXTERNAL_STORAGE", R.string.text_permission_desc_write_external_storage)
        put("android.permission.WRITE_SECURE_SETTINGS", R.string.text_permission_desc_write_secure_settings)
        put("android.permission.WRITE_SETTINGS", R.string.text_permission_desc_write_settings)
        put("com.android.launcher.permission.INSTALL_SHORTCUT", R.string.text_permission_desc_install_shortcut)
        put("com.android.launcher.permission.UNINSTALL_SHORTCUT", R.string.text_permission_desc_uninstall_shortcut)
        put("com.android.vending.BILLING", R.string.text_permission_desc_billing)
        put(PERMISSION_ALIAS.getValue("termux"), R.string.text_permission_desc_termux_run_command)
        put(PERMISSION_ALIAS.getValue("shizuku"), R.string.text_permission_desc_shizuku)
    }

    /**
     * Whether one of [stored] (the `permissions` of project.json) names [permission]: the same name ignoring case, the last
     * segment of an Android permission (for example `internet` for `android.permission.INTERNET`), or an alias.
     *
     * zh-CN: [stored] (project.json 的 `permissions`) 中是否有一项指 [permission]: 忽略大小写的同名, Android 权限的最后一段
     * (例如 `internet` 对应 `android.permission.INTERNET`), 或别名.
     */
    @JvmStatic
    fun names(stored: String, permission: String): Boolean {
        if (stored.equals(permission, ignoreCase = true)) return true
        if (permission.contains("android")) {
            val upper = stored.uppercase(Locale.ROOT)
            val refined = upper.substring(upper.lastIndexOf('.') + 1).replace(NON_WORD, "_")
            return refined == permission.substring(permission.lastIndexOf('.') + 1)
        }
        return PERMISSION_ALIAS[stored.lowercase(Locale.ROOT)] == permission
    }

    /**
     * The standard ABI that [stored] (an `abis` item of project.json) names, by its name or an alias ignoring case, or null.
     *
     * zh-CN: [stored] (project.json 的 `abis` 中的一项) 所指的标准 ABI (按名称或别名, 忽略大小写), 不认识时为 null.
     */
    @JvmStatic
    fun standardAbi(stored: String): String? {
        val text = stored.trim()
        return SUPPORTED_ABIS.firstOrNull { abi ->
            abi.equals(text, ignoreCase = true) || ABI_ALIASES[abi].orEmpty().any { it.equals(text, ignoreCase = true) }
        }
    }

    /**
     * The library that [stored] (a `libs` item of project.json) names, by its label or an alias, or null.
     *
     * zh-CN: [stored] (project.json 的 `libs` 中的一项) 所指的依赖库 (按标签或别名), 不认识时为 null.
     */
    @JvmStatic
    fun library(stored: String): ApkBuildLibrary? = ApkBuildLibrary.entries.firstOrNull { it.matches(stored) }

}
