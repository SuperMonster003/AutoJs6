package org.autojs.autojs.core.activity

import android.accessibilityservice.AccessibilityService
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build.VERSION.SDK_INT
import android.os.Build.VERSION_CODES.P
import android.os.Build.VERSION_CODES.TIRAMISU
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import org.autojs.autojs.app.AppOps.isUsageStatsPermissionGranted
import org.autojs.autojs.core.accessibility.event.AccessibilityDelegate
import org.autojs.autojs.core.accessibility.node.NodeLifecycle
import org.autojs.autojs.core.accessibility.node.default
import org.autojs.autojs.core.accessibility.node.release
import org.autojs.autojs.runtime.api.Shell
import java.util.regex.Pattern

/**
 * Created by Stardust on Mar 9, 2017.
 */
class ActivityInfoProvider(private val context: Context) : AccessibilityDelegate {

    private val mPackageManager: PackageManager = context.packageManager

    @Volatile
    internal var accessibilityIdentity = ActivityWindowIdentity()
        private set

    @Volatile
    private var mLatestPackage: String = ""

    @Volatile
    private var mLatestActivity: String = ""

    @Volatile
    private var mLatestExternalPackage: String = ""

    @Volatile
    private var mLatestExternalActivity: String = ""

    private var mLatestComponentFromShell: ComponentName? = null

    /**
     * The component each window reported with its last accepted window-state event, by window ID, so
     * that a focus change back to a window seen before (returning to the launcher, or to an app from
     * the recents) restores it at once instead of waiting for that window to send another event
     * (SuperMonster003/AutoJs6#585). Bounded, most recently used first.
     * zh-CN: 各窗口最近一次被接纳的窗口状态事件所报告的组件, 以窗口 ID 为键. 焦点切回此前见过的窗口 (回到桌面,
     * 或从最近任务回到应用) 时随即恢复其记录, 不等该窗口再发事件 (SuperMonster003/AutoJs6#585). 有上限, 最近使用的优先保留.
     */
    private val mKnownWindows = KnownWindows()

    private var mShell: Shell? = null
    private var mUseShell = false

    val latestPackage: String
        get() {
            val compFromShell = mLatestComponentFromShell
            if (useShell && compFromShell != null) {
                return compFromShell.packageName
            }
            if (useUsageStats) {
                mLatestPackage = getLatestPackageByUsageStats()
            }
            return mLatestPackage
        }

    val latestActivity: String
        get() {
            val compFromShell = mLatestComponentFromShell
            if (useShell && compFromShell != null) {
                return compFromShell.className
            }
            return mLatestActivity
        }

    val latestExternalComponent: ComponentName?
        get() {
            val compFromShell = mLatestComponentFromShell
            if (useShell && compFromShell != null && isExternalPackage(compFromShell.packageName)) {
                return compFromShell
            }
            return mLatestExternalPackage.takeIf { it.isNotEmpty() }?.let {
                ComponentName(it, mLatestExternalActivity)
            }
        }

    var useUsageStats: Boolean = false

    var useShell: Boolean
        get() = mUseShell
        set(value) {
            if (value) {
                mShell.let {
                    if (it == null) {
                        mShell = createShell(200)
                    }
                }
            } else {
                mShell?.exit()
                mShell = null
            }
            mUseShell = value
        }

    override val eventTypes: Set<Int>?
        get() = AccessibilityDelegate.ALL_EVENT_TYPES

    override fun onAccessibilityEvent(service: AccessibilityService, event: AccessibilityEvent): Boolean {
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> onWindowStateChanged(service, event)
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> onWindowsChanged(service, event)
        }
        return false
    }

    private fun onWindowStateChanged(service: AccessibilityService, event: AccessibilityEvent) {
        val window = service.getWindow(event.windowId)
        if (window?.isFocused == false) return
        // A late event of a window that has already disappeared must not replace the cached foreground
        // component, unless the active root confirms that window (SuperMonster003/AutoJs6#570).
        // zh-CN: 已消失窗口的迟到事件不得覆盖缓存的前台组件, 除非活动根节点确认了该窗口.
        val activeRoot = if (window == null) runCatching { service.rootInActiveWindow }.getOrNull() else null
        val cacheAccepted = shouldAcceptWindowStateChange(
            eventWindowId = event.windowId,
            eventPackage = event.packageName,
            eventWindowFocused = window?.isFocused,
            activeRootWindowId = activeRoot?.windowId,
            activeRootPackage = activeRoot?.packageName,
        )
        setLatestComponent(event.packageName, event.className, window != null, cacheAccepted, event.windowId)
    }

    /**
     * The window list is the system's own account of which window holds input focus, so it is not
     * subject to the late events a launcher keeps sending after an app has taken over. When a window
     * joins the list (a launcher uncovered by the closing app is added, not re-focused) or focus moves,
     * the focused window's recorded component is restored; a window never recorded (its event was
     * missed or rejected) contributes its root package and leaves the Activity unknown, and no focused
     * window means no change.
     * zh-CN: 窗口列表是系统对输入焦点归属的记录, 不受桌面在应用接管后仍在补发的迟到事件影响. 有窗口加入列表 (被关闭的
     * 应用让出的桌面是 "加入" 而非 "重新聚焦") 或焦点移动时恢复焦点窗口记录的组件; 从未记录的窗口 (事件被漏掉或被拒绝)
     * 只贡献其根节点的包名, Activity 未知; 没有焦点窗口时不改动.
     */
    private fun onWindowsChanged(service: AccessibilityService, event: AccessibilityEvent) {
        // The system also reports a window as removed when another one covers it, and the launcher must
        // stay recorded while an app is in front, so records are only bounded, never dropped on removal.
        // zh-CN: 窗口被其他窗口遮住时系统同样报告为移除, 而桌面在应用位于前台期间必须保持记录, 因此记录只设上限, 不随移除删除.
        if (SDK_INT >= P && event.windowChanges and (AccessibilityEvent.WINDOWS_CHANGE_ADDED or AccessibilityEvent.WINDOWS_CHANGE_FOCUSED) == 0) return
        val focused = service.windows().firstOrNull { it.isFocused } ?: return
        val known = mKnownWindows[focused.id]
        val resolved = resolveFocusedWindowComponent(
            knownPackage = known?.packageName,
            knownActivity = known?.activityName,
            latestPackage = mLatestPackage,
            latestActivity = mLatestActivity,
            rootPackage = {
                val root = runCatching { focused.root }.getOrNull()
                try {
                    root?.packageName?.toString()
                } finally {
                    NodeLifecycle.default.release(root)
                }
            },
        ) ?: return
        val (packageName, activityName) = resolved
        if (!isPackageExists(packageName)) return
        mLatestPackage = packageName
        mLatestActivity = activityName
        setLatestExternalComponent(packageName, activityName)
        accessibilityIdentity = known?.identity ?: accessibilityIdentity.observe(packageName, activityName, ::isDeclaredActivity)
        if (known == null) {
            // Its own window-state event, if it still comes, replaces this record with the Activity.
            // zh-CN: 该窗口自己的窗口状态事件若仍会到达, 会以带 Activity 的记录替换这一条.
            mKnownWindows.remember(focused.id, KnownWindow(packageName, activityName, accessibilityIdentity))
        }
        Log.d(LOG_TAG, "onWindowsChanged: focused window ${focused.id} -> $packageName/$activityName (known: ${known != null})")
    }

    fun getLatestPackageByUsageStatsIfGranted(): String {
        if (isUsageStatsPermissionGranted(context)) {
            return getLatestPackageByUsageStats()
        }
        return mLatestPackage
    }

    fun getLatestExternalPackageByUsageStatsIfGranted(): String {
        if (isUsageStatsPermissionGranted(context)) {
            return getLatestExternalPackageByUsageStats()
        }
        return mLatestExternalPackage
    }

    private fun setLatestComponentFromShellOutput(output: String) {
        val matcher = WINDOW_PATTERN.matcher(output)
        if (!matcher.find() || matcher.groupCount() < 1) {
            Log.w(LOG_TAG, "invalid format: $output")
            return
        }
        val latestPackage = matcher.group(1)
        if (latestPackage != null && latestPackage.contains(":")) {
            return
        }
        val latestActivity = if (matcher.groupCount() >= 2) {
            matcher.group(2).orEmpty()
        } else {
            ""
        }
        Log.d(LOG_TAG, "setLatestComponent: output = $output, comp = $latestPackage/$latestActivity")
        if (latestPackage != null) {
            mLatestComponentFromShell = ComponentName(latestPackage, latestActivity)
            setLatestExternalComponent(latestPackage, latestActivity)
        }
    }

    private fun createShell(@Suppress("SameParameterValue") dumpInterval: Int): Shell {
        val shell = Shell(true)
        shell.setCallback(object : Shell.Callback {
            override fun onOutput(str: String) {
                /* Empty body. */
            }

            override fun onNewLine(line: String) {
                setLatestComponentFromShellOutput(line)
            }

            override fun onInitialized() {
                /* Empty body. */
            }

            override fun onInterrupted(e: InterruptedException) {
                /* Empty body. */
            }
        })
        shell.exec(DUMP_WINDOW_COMMAND.format(dumpInterval))
        return shell
    }

    private fun getLatestPackageByUsageStats(): String {
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val current = System.currentTimeMillis()
        val beginTime = current - 60 * 60 * 1000
        val usageStats = usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_BEST, beginTime, current).orEmpty()
        return usageStats
            .filter { it.packageName?.let(::isPackageExists) == true }
            .maxByOrNull { it.lastTimeUsed }
            ?.packageName
            ?.also { mLatestPackage = it }
            ?: mLatestPackage
    }

    private fun getLatestExternalPackageByUsageStats(): String {
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val current = System.currentTimeMillis()
        val beginTime = current - 60 * 60 * 1000
        val usageStats = usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_BEST, beginTime, current).orEmpty()
        return usageStats
            .filter { it.packageName?.let { packageName -> isExternalPackage(packageName) && isPackageExists(packageName) } == true }
            .maxByOrNull { it.lastTimeUsed }
            ?.packageName
            ?: mLatestExternalPackage
    }

    private fun setLatestComponent(latestPackage: CharSequence?, latestClass: CharSequence?, windowKnown: Boolean, cacheAccepted: Boolean, windowId: Int) {
        if (latestPackage == null)
            return
        val latestPackageStr = latestPackage.toString()
        val latestClassStr = (latestClass ?: "").toString()
        if (isPackageExists(latestPackageStr)) {
            if (cacheAccepted) {
                mLatestPackage = latestPackageStr
                mLatestActivity = latestClassStr
                setLatestExternalComponent(latestPackageStr, latestClassStr)
            }
            accessibilityIdentity = accessibilityIdentity.observe(latestPackageStr, latestClassStr, ::isDeclaredActivity, windowKnown)
            if (cacheAccepted) {
                mKnownWindows.remember(windowId, KnownWindow(latestPackageStr, latestClassStr, accessibilityIdentity))
            }
        }
        Log.d(LOG_TAG, "setLatestComponent: $latestPackage/$latestClassStr $mLatestPackage/$mLatestActivity")
    }

    private fun isDeclaredActivity(packageName: String, className: String): Boolean = try {
        val component = ComponentName(packageName, className)
        if (SDK_INT >= TIRAMISU) mPackageManager.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0))
        else @Suppress("DEPRECATION") mPackageManager.getActivityInfo(component, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun setLatestExternalComponent(packageName: String, className: String) {
        if (isExternalPackage(packageName) && isPackageExists(packageName)) {
            mLatestExternalPackage = packageName
            mLatestExternalActivity = className
        }
    }

    private fun isExternalPackage(packageName: String): Boolean {
        return packageName.isNotEmpty() && packageName != context.packageName && !packageName.contains(":")
    }

    private fun isPackageExists(packageName: String) = try {
        if (SDK_INT >= TIRAMISU) {
            mPackageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            mPackageManager.getPackageInfo(packageName, 0)
        }
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        @Suppress("RegExpRedundantEscape")
        private val WINDOW_PATTERN = Pattern.compile("""Window\{\S+\s\S+\s([^/]+)/?([^}]+)?\}""")
        private val DUMP_WINDOW_COMMAND = """
            oldActivity=""
            currentActivity=`dumpsys window windows | grep -E 'mCurrentFocus'`
            while true
            do
                if [[ ${'$'}oldActivity != ${'$'}currentActivity && ${'$'}currentActivity != *"=null"* ]]; then
                    echo ${'$'}currentActivity
                    oldActivity=${'$'}currentActivity
                fi
                currentActivity=`dumpsys window windows | grep -E 'mCurrentFocus'`
            done
        """.trimIndent()

        private const val LOG_TAG = "ActivityInfoProvider"
    }
}

/**
 * Whether a window-state event may update the cached foreground component: a focused event window is accepted and
 * an unfocused one rejected; a missing window (closed before the event arrived) only when the active root window
 * has the same window ID and package.
 *
 * zh-CN: 窗口状态事件能否更新缓存的前台组件: 事件窗口存在且聚焦时接纳, 存在但未聚焦时拒绝; 窗口已不存在 (事件到达前已关闭)
 * 时, 仅当活动根窗口的窗口 ID 与包名都一致才接纳.
 */
internal fun shouldAcceptWindowStateChange(
    eventWindowId: Int,
    eventPackage: CharSequence?,
    eventWindowFocused: Boolean?,
    activeRootWindowId: Int?,
    activeRootPackage: CharSequence?,
): Boolean = when (eventWindowFocused) {
    true -> true
    false -> false
    null -> eventPackage != null &&
        eventWindowId == activeRootWindowId &&
        eventPackage.toString() == activeRootPackage?.toString()
}

/**
 * What a change of the focused window does to the cached foreground component, or null to keep the cache.
 * A window recorded from an earlier accepted window-state event restores its [knownPackage] / [knownActivity];
 * an unrecorded window contributes the package of its root node with an unknown (empty) Activity, and only
 * when that package differs from the cached one, so the Activity of the cached package is never blanked by
 * a focus change inside it. [rootPackage] is consulted only for unrecorded windows (it costs an IPC).
 *
 * zh-CN: 焦点窗口变化对缓存的前台组件的影响, 返回 null 表示保持缓存. 此前由被接纳的窗口状态事件记录过的窗口恢复其
 * [knownPackage] / [knownActivity]; 未记录的窗口只贡献其根节点的包名, Activity 未知 (空), 且仅当该包名与缓存不同时才
 * 改动, 使同一包内的焦点变化不会清空已缓存的 Activity. [rootPackage] 只对未记录的窗口求值 (有一次 IPC 开销).
 */
internal fun resolveFocusedWindowComponent(
    knownPackage: String?,
    knownActivity: String?,
    latestPackage: String,
    latestActivity: String,
    rootPackage: () -> String?,
): Pair<String, String>? {
    if (knownPackage != null) {
        val activity = knownActivity.orEmpty()
        return if (knownPackage == latestPackage && activity == latestActivity) null else knownPackage to activity
    }
    val packageName = rootPackage()?.takeIf { it.isNotEmpty() } ?: return null
    return if (packageName == latestPackage) null else packageName to ""
}

/** A window's component as recorded from its last accepted window-state event. zh-CN: 窗口最近一次被接纳的窗口状态事件所记录的组件. */
internal data class KnownWindow(val packageName: String, val activityName: String, val identity: ActivityWindowIdentity)

/**
 * Bounded, most-recently-used records of [KnownWindow] by window ID. Window IDs are assigned by the
 * system and are not reused while it runs, so a record of a window that is gone is never hit, and one
 * of a window that is merely covered is hit exactly when that window is focused again.
 * zh-CN: 以窗口 ID 为键, 有上限且按最近使用淘汰的 [KnownWindow] 记录. 窗口 ID 由系统分配, 运行期间不复用,
 * 已消失窗口的记录不会再被命中, 只是被遮住的窗口的记录则正好在它再次获得焦点时命中.
 */
internal class KnownWindows(private val capacity: Int = 64) {

    private val records = object : LinkedHashMap<Int, KnownWindow>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, KnownWindow>?): Boolean = size > capacity
    }

    val size: Int get() = synchronized(records) { records.size }

    operator fun get(windowId: Int): KnownWindow? = synchronized(records) { records[windowId] }

    fun remember(windowId: Int, window: KnownWindow) {
        if (windowId == UNDEFINED_WINDOW_ID) return
        synchronized(records) { records[windowId] = window }
    }

    companion object {
        /** `AccessibilityWindowInfo.UNDEFINED_WINDOW_ID`, which is hidden API. zh-CN: 隐藏 API `AccessibilityWindowInfo.UNDEFINED_WINDOW_ID`. */
        private const val UNDEFINED_WINDOW_ID = -1
    }

}

private fun AccessibilityService.windows(): List<AccessibilityWindowInfo> = runCatching {
    this.windows
}.onFailure {
    Log.w("ActivityInfoProvider", "Unable to get accessibility windows", it)
}.getOrDefault(emptyList())

private fun AccessibilityService.getWindow(windowId: Int): AccessibilityWindowInfo? = windows().firstOrNull { it.id == windowId }
