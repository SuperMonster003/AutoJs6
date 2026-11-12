package org.autojs.autojs.runtime.api

/**
 * Which of the apps carrying a label `app.launchApp` starts (feedback-680 P16.6, Q102). Several apps may share a label
 * (MIUI has two apps named "Settings", one of them without a launcher entry), so the first one that has a launcher
 * entry wins; when none has one, the first match stays the choice, as before, and the launch fails with the reason
 * NO_LAUNCH_ENTRY. `app.getPackageName` keeps returning the first match.
 *
 * zh-CN: app.launchApp 在同名的多个应用中启动哪一个 (feedback-680 P16.6, Q102). 多个应用可能同名 (MIUI 有两个 "Settings", 其中一个没有启动入口),
 * 因此取第一个有启动入口的; 都没有时仍取第一个匹配的 (与以前相同), 启动以 NO_LAUNCH_ENTRY 失败. app.getPackageName 仍返回第一个匹配的包.
 */
object AppLaunchTarget {

    /**
     * The package to launch among [candidates] (the packages carrying the label, in the order of the installed apps).
     * [hasLaunchEntry] is asked lazily, in order, and not at all past the first package that has an entry.
     * zh-CN: 在 [candidates] (同名应用的包, 按已安装应用的顺序) 中选出要启动的包. [hasLaunchEntry] 按顺序惰性询问, 找到第一个有入口的包后不再询问.
     */
    @JvmStatic
    fun pick(candidates: Sequence<String>, hasLaunchEntry: (String) -> Boolean): String? {
        var first: String? = null
        for (packageName in candidates) {
            if (first == null) first = packageName
            if (hasLaunchEntry(packageName)) return packageName
        }
        return first
    }

}
