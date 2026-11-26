package org.autojs.autojs.network.update

import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * Debug only (plugin-center P11.6, red line 13): an update source written by the device tool
 * (`tools/plugin-center/p11_app_update_check.py point`) to `files/app_update_source_override.json` through `run-as`, so that the
 * update check, the release answer and the package come from a local HTTP server. The release build has its own
 * [AppUpdateSourceOverride] in `src/release` that always returns null; `AppUpdateSourceOverrideReleaseTest` and
 * `AppUpdateSourceOverrideSourceTest` keep it that way.
 *
 * zh-CN: 仅 debug (plugin-center P11.6, 红线 13): 设备工具经 `run-as` 写入 `files/app_update_source_override.json` 的更新源, 使更新检查, 发布信息与安装包都来自
 * 本机 HTTP 服务. release 构建在 `src/release` 中有自己的 [AppUpdateSourceOverride], 始终返回 null; 由 `AppUpdateSourceOverrideReleaseTest` 与
 * `AppUpdateSourceOverrideSourceTest` 保证.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
internal object AppUpdateSourceOverride {

    private const val TAG = "AppUpdate"

    const val FILE_NAME = "app_update_source_override.json"

    /** The override in [filesDir], or null when there is none or it is malformed. zh-CN: [filesDir] 中的覆盖来源; 没有或格式不对时为 null. */
    @JvmStatic
    fun read(filesDir: File): AppUpdateSource? {
        val file = File(filesDir, FILE_NAME)
        if (!file.isFile) return null
        return runCatching {
            val json = JSONObject(file.readText())
            AppUpdateSource(
                versionPropertiesUrl = json.getString("versionPropertiesUrl"),
                apiBaseUrl = json.getString("apiBaseUrl"),
                owner = json.getString("owner"),
                repo = json.getString("repo"),
            )
        }.onSuccess { runCatching { Log.w(TAG, "Debug update source override in use: $it") } }.getOrNull()
    }
}
