package org.autojs.autojs.ui.explorer

import org.autojs.autojs.model.explorer.ExplorerFavoriteList

/**
 * The highlight of an entry after "Go to file location" (docs/explorer/ROADMAP.md D17 / T21): once the parent directory
 * shows, the row of [target] is scrolled to and drawn over with the highlight, which holds for [holdMillis] and then
 * fades out until [durationMillis] (1.5 s). The target is matched by its normalized path, so that a row bound again
 * while the list scrolls keeps the highlight and other rows never take it.
 *
 * zh-CN: "跳转到文件位置" 之后条目的高亮 (ROADMAP D17 / T21): 父目录显示后滚动到 [target] 所在行并在其上绘制高亮, 先保持
 * [holdMillis], 再渐隐至 [durationMillis] (1.5 秒) 结束. 目标按规范化路径匹配, 列表滚动时重新绑定的行仍保持高亮, 其他行不会误亮.
 */
internal class ExplorerItemHighlighter(
    val durationMillis: Long = DURATION_MILLIS,
    val holdMillis: Long = HOLD_MILLIS,
) {

    /** The normalized path highlighted, or null. zh-CN: 被高亮的规范化路径, 没有时为 null. */
    var target: String? = null
        private set

    private var startedAt = 0L

    /**
     * Highlights [path] from [now] (milliseconds); false for an invalid path.
     * zh-CN: 从 [now] (毫秒) 起高亮 [path]; 路径无效时返回 false.
     */
    fun start(path: String, now: Long): Boolean {
        target = ExplorerFavoriteList.normalizePath(path) ?: return false
        startedAt = now
        return true
    }

    fun stop() {
        target = null
    }

    /** Whether the row of [path] is highlighted. zh-CN: [path] 所在行是否高亮. */
    fun matches(path: String?): Boolean = target != null && ExplorerFavoriteList.normalizePath(path) == target

    /**
     * The opacity of the highlight at [now], from 1 to 0; 0 once it is over (and the target is cleared then).
     * zh-CN: [now] 时高亮的不透明度, 从 1 到 0; 结束后为 0 (此时清除目标).
     */
    fun alphaAt(now: Long): Float {
        if (target == null) return 0f
        val elapsed = now - startedAt
        return when {
            elapsed < 0 -> 1f
            elapsed <= holdMillis -> 1f
            elapsed >= durationMillis -> 0f.also { target = null }
            else -> 1f - (elapsed - holdMillis).toFloat() / (durationMillis - holdMillis)
        }
    }

    companion object {

        /** The whole highlight (D17 / T21: 1.5 s). zh-CN: 整个高亮时长 (D17 / T21: 1.5 秒). */
        const val DURATION_MILLIS = 1500L

        /** The part at full opacity before the fade. zh-CN: 渐隐前完全不透明的时长. */
        const val HOLD_MILLIS = 300L

        /**
         * The index of [target] among [paths] (rows without a path are null), or -1.
         * zh-CN: [target] 在 [paths] 中的下标 (没有路径的行为 null), 没有时为 -1.
         */
        fun indexOf(paths: List<String?>, target: String): Int {
            val normalized = ExplorerFavoriteList.normalizePath(target) ?: return -1
            return paths.indexOfFirst { ExplorerFavoriteList.normalizePath(it) == normalized }
        }
    }
}
