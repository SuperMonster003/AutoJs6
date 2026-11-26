package org.autojs.autojs.network.update

/**
 * Where an update check looks instead of GitHub: the `version.properties` URL, the base URL of the release API and the
 * repository. Only the debug build can set one (`src/debug/.../AppUpdateSourceOverride.kt`, red line 13); the release build
 * has an override that always answers null, so it always checks GitHub.
 *
 * zh-CN: 更新检查替代 GitHub 的来源: `version.properties` 的 URL, 发布 API 的基础 URL 与仓库. 只有 debug 构建能设置 (`src/debug/.../AppUpdateSourceOverride.kt`,
 * 红线 13); release 构建的覆盖入口始终返回 null, 因此始终检查 GitHub.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
data class AppUpdateSource(
    val versionPropertiesUrl: String,
    val apiBaseUrl: String,
    val owner: String,
    val repo: String,
)
