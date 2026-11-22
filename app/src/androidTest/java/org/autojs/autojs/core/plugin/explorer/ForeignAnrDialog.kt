package org.autojs.autojs.core.plugin.explorer

import android.app.UiAutomation
import android.view.accessibility.AccessibilityNodeInfo

/**
 * A cold-booted emulator often shows "System UI isn't responding" in its first minutes, and again after it was dismissed.
 * The dialog takes the active window and covers the Explorer, so the accessibility searches of the file manager device
 * tests find neither the rows nor the popup menus under it. [dismiss] presses "Wait" on such a dialog of another app; a
 * dialog about the host itself is left alone, so an ANR of the host still fails the test.
 *
 * zh-CN: 冷启动的模拟器在开机后的几分钟内常弹出 "System UI isn't responding", 关掉后还会再弹. 这个对话框占着活动窗口并盖住 Explorer,
 * 文件管理器设备测试按无障碍查找时就找不到它下面的行与弹出菜单. [dismiss] 在其他应用的这类对话框上点 "等待"; 关于宿主自己的对话框不动,
 * 宿主自己无响应时测试照样失败.
 *
 * Created by Claude (Opus 5.5) on Nov 22, 2026.
 */
internal object ForeignAnrDialog {

    private const val SYSTEM_PACKAGE = "android"
    private const val WAIT_BUTTON_ID = "android:id/aerr_wait"

    /**
     * Presses "Wait" on a "not responding" dialog of another app if one is shown, and returns whether it did. Looks at the
     * active window and, when the test retrieves them, at the other interactive windows.
     *
     * zh-CN: 有其他应用的 "无响应" 对话框时点 "等待", 返回是否点过. 查看活动窗口, 测试开启了获取交互窗口时也查看其他交互窗口.
     */
    fun dismiss(automation: UiAutomation, hostLabel: CharSequence): Boolean {
        val roots = listOfNotNull(automation.rootInActiveWindow) + runCatching { automation.windows.mapNotNull { it.root } }.getOrDefault(emptyList())
        val dialog = roots.firstOrNull { root ->
            root.packageName?.toString() == SYSTEM_PACKAGE && root.findAccessibilityNodeInfosByViewId(WAIT_BUTTON_ID).isNotEmpty()
        } ?: return false
        if (texts(dialog).any { text -> text.contains(hostLabel) }) return false
        return dialog.findAccessibilityNodeInfosByViewId(WAIT_BUTTON_ID).firstOrNull()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun texts(node: AccessibilityNodeInfo): List<CharSequence> {
        val own = listOfNotNull(node.text)
        return own + (0 until node.childCount).flatMap { index -> node.getChild(index)?.let(::texts).orEmpty() }
    }
}
