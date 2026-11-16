package org.autojs.autojs.network.update

import java.io.File

/**
 * Release: no update source override (red line 13); update checks always use GitHub.
 * zh-CN: release: 没有更新源覆盖入口 (红线 13); 更新检查始终使用 GitHub.
 */
internal object AppUpdateSourceOverride {
    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun read(filesDir: File): AppUpdateSource? = null
}
