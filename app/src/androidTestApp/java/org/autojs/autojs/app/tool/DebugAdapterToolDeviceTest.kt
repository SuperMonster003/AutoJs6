package org.autojs.autojs.app.tool

import android.app.Activity
import android.app.AppOpsManager
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.afollestad.materialdialogs.DialogAction
import org.autojs.autojs.core.plugin.center.PluginCenterActivity
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginStateChangeRegistry
import org.autojs.autojs.core.plugin.center.PluginWakeManager
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.ui.main.drawer.DrawerMenuAdapter
import org.autojs.autojs.ui.main.drawer.DrawerMenuDisposableItem
import org.autojs.autojs6.R
import org.autojs.plugin.debug.adapter.api.DebugAdapterIds
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * The drawer switch of the debug service on a device (3-Probe P2.3 acceptance), driven through the drawer item itself:
 * without 3-Probe Debugger the switch shows the guide whose button opens the install wizard; with the plugin installed
 * the switch opens and closes the listener, and a killed `:debug_adapter` process is bound again. Run the first test
 * before installing the plugin and the others after installing a debuggable build (the kill uses `run-as`). Where SELinux
 * keeps the instrumentation from running `run-as` (AVD_API_24), pass `-e externalKill true`: the test logs the process id
 * and waits for a kill from adb, which `tools/debug/debug_adapter_switch_check.py` does. The tests restore the switch,
 * the enable choice and the listener state they found. The warning and the force-stop guide of 3-Probe Q148 A have tests of
 * their own, which `tools/debug/debug_adapter_guide_check.py` runs.
 * zh-CN: 设备上的调试服务抽屉开关 (3-Probe P2.3 验收), 经抽屉项本身驱动: 未安装 3-Probe Debugger 时开关显示引导, 其按钮打开安装向导;
 * 安装插件后开关可打开与关闭监听, 被杀的 `:debug_adapter` 进程会被重新绑定. 第一个测试在安装插件前运行, 其余在安装可调试构建后运行
 * (杀进程用 `run-as`). SELinux 不允许仪器测试执行 `run-as` 的系统上 (AVD_API_24) 传 `-e externalKill true`: 测试记下进程号并等待
 * 从 adb 杀进程, 由 `tools/debug/debug_adapter_switch_check.py` 完成. 测试结束时恢复开关, 启用选择与监听原有的状态. 3-Probe Q148 A 的警告与强行停止引导另有测试, 由 `tools/debug/debug_adapter_guide_check.py` 运行.
 */
class DebugAdapterToolDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val packageName = DebugAdapterIds.DEFAULT_PACKAGE_NAME
    private val owner = DebugAdapterOwner.get(context)
    private val enablePreferences = context.getSharedPreferences("plugin_center_enable_state", Context.MODE_PRIVATE)
    private val enableKey = "key_\$_enabled_plugin_\$_$packageName"
    private var savedEnabled: Boolean? = null
    private var savedNormallyClosed = true
    private var wasRunning = false
    private val externalKill = InstrumentationRegistry.getArguments().getString("externalKill") == "true"

    @Before
    fun saveState() {
        savedEnabled = if (enablePreferences.contains(enableKey)) enablePreferences.getBoolean(enableKey, false) else null
        savedNormallyClosed = owner.isNormallyClosed
        wasRunning = owner.state.value.state == DebugAdapterUiState.RUNNING
    }

    @After
    fun restoreState() {
        val running = owner.state.value.state == DebugAdapterUiState.RUNNING
        if (running && !wasRunning) onMain { owner.disconnect() }
        if (!running && wasRunning) onMain { owner.connect(false) }
        val editor = enablePreferences.edit()
        savedEnabled?.let { editor.putBoolean(enableKey, it) } ?: editor.remove(enableKey)
        assertTrue(editor.commit())
        PluginStateChangeRegistry.notifyChanged(packageName)
        owner.isNormallyClosed = savedNormallyClosed
    }

    @Test
    fun withoutThePluginTheSwitchLeadsToTheInstallWizard() {
        assumeTrue("Uninstall 3-Probe Debugger first", !isInstalled())
        withMainActivity { activity ->
            val item = debugItem(activity)
            val tool = item.getHelper() as DebugAdapterTool
            val monitor = instrumentation.addMonitor(PluginCenterActivity::class.java.name, null, false)
            var wizard: Activity? = null
            try {
                onMain { item.toggle(true) }
                val dialog = await(10_000L, "the guide dialog") { onMain { tool.guideDialog?.takeIf { it.isShowing } } }
                val button = onMain { dialog.getActionButton(DialogAction.POSITIVE) }
                assertEquals(context.getString(R.string.text_plugin_install_wizard), onMain { button.text.toString() })
                assertFalse("the switch stays off without the plugin", onMain { tool.isConnected })
                onMain { button.performClick() }
                wizard = instrumentation.waitForMonitorWithTimeout(monitor, 10_000L)
                assertNotNull("the install wizard opens", wizard)
                val expected = PluginCenterActivity.installWizardIntent(context, listOf(packageName))
                val keys = requireNotNull(expected.extras).keySet()
                assertTrue(keys.isNotEmpty())
                for (key in keys) {
                    assertArrayEquals(key, expected.getStringArrayExtra(key), requireNotNull(wizard).intent.getStringArrayExtra(key))
                }
            } finally {
                instrumentation.removeMonitor(monitor)
                wizard?.let { opened -> onMain { opened.finish() } }
                onMain { tool.guideDialog?.dismiss() }
            }
        }
    }

    @Test
    fun theSwitchOpensClosesAndRebindsAKilledPlugin() {
        assumeTrue("Install 3-Probe Debugger first", isInstalled())
        @Suppress("DEPRECATION")
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        assumeTrue("Install a debuggable build of 3-Probe Debugger (the kill uses run-as)", info.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
        activatePlugin()
        PluginEnableStore.setEnabled(context, packageName, true)
        val inspected = DebugAdapterInspector.inspect(context).state
        assertEquals("3-Probe Debugger must be available", DebugAdapterUiState.AVAILABLE, inspected)
        if (owner.state.value.state == DebugAdapterUiState.RUNNING) onMain { owner.disconnect() }
        await(15_000L, "a stopped listener before the test") { owner.state.value.takeIf { it.state == DebugAdapterUiState.STOPPED } }

        withMainActivity { activity ->
            val item = debugItem(activity)
            onMain { item.toggle(true) }
            val first = awaitRunning("the switch opens the listener")
            assertTrue("dapPort ${first.dapPort}", first.dapPort > 0)
            assertFalse("an open switch is not normally closed", owner.isNormallyClosed)
            assertTrue("the drawer switch shows on", onMain { item.isChecked })

            val pid = await(10_000L, "the :debug_adapter process") { adapterPid() }
            val seen = mutableListOf<DebugAdapterUiState>()
            if (externalKill) Log.i(TAG, "kill request $pid") else shell("run-as $packageName kill -9 $pid")
            await(if (externalKill) 90_000L else 10_000L, "the listener to leave running after the kill") {
                owner.state.value.state.also { seen += it }.takeIf { it != DebugAdapterUiState.RUNNING }
            }
            val again = awaitRunning("a rebind after the plugin process died", 30_000L) { seen += it.state }
            val newPid = await(10_000L, "a new :debug_adapter process") { adapterPid() }
            assertNotEquals("the plugin runs in a new process", pid, newPid)
            assertTrue("dapPort ${again.dapPort}", again.dapPort > 0)
            assertFalse("a rebind keeps the switch on", owner.isNormallyClosed)
            Log.i(TAG, "ports ${first.dapPort}/${first.relayPort}, after the kill ${seen.distinct()}, pid $pid -> $newPid")

            onMain { item.toggle(false) }
            await(15_000L, "the switch closes the listener") { owner.state.value.takeIf { it.state == DebugAdapterUiState.STOPPED } }
            assertTrue("a closed switch is remembered", owner.isNormallyClosed)
            assertFalse("the drawer switch shows off", await(5_000L, "the drawer switch to follow") { onMain { item.isChecked }.takeIf { !it } })
        }
    }

    /**
     * Q148 A, warning: the background restriction warning of the plugin shows on the drawer item and in its description
     * dialog, whose "Go to Settings" opens the app info of the plugin; the warning gets one toast, a restart with the same
     * warning none, and a stopped listener has no warning. On a system that restricts a newly installed plugin (HyperOS) the
     * warning is the plugin's own; elsewhere pass `-e warning inject` to feed the same text of the plugin to the owner.
     * Screenshots go to /data/local/tmp/probe-host-guide-*.png (`tools/debug/debug_adapter_guide_check.py` pulls them).
     * zh-CN: Q148 A 的警告部分: 插件的后台受限警告显示在抽屉项与其说明对话框中, 对话框的 "去设置" 打开插件的应用信息; 警告提示一次,
     * 带着同一警告重新启动时不再提示, 停止的监听没有警告. 在限制新装插件的系统 (HyperOS) 上警告来自插件本身; 其他系统传
     * `-e warning inject`, 把插件的同一文本交给所有者. 截图写到 /data/local/tmp/probe-host-guide-*.png.
     */
    @Test
    fun aWarningOfThePluginShowsOnTheDrawerItem() {
        assumeTrue("Install 3-Probe Debugger first", isInstalled())
        val inject = InstrumentationRegistry.getArguments().getString("warning") == "inject"
        preparePluginStopped()
        val line = context.getString(R.string.debug_adapter_warning_background_restricted)

        withMainActivity { activity ->
            val item = debugItem(activity)
            val tool = item.getHelper() as DebugAdapterTool
            val toastsBefore = owner.warningToastCount
            if (!inject) Log.i(TAG, "restricted after ${awaitBackgroundRestriction()} s in the background")
            onMain { item.toggle(true) }
            awaitRunning("the switch opens the listener")
            if (inject) onMain { owner.onAdapterEvent(warningEvent(BACKGROUND_RESTRICTED_TEXT)) }
            await(if (inject) 5_000L else 20_000L, "the background restriction warning of 3-Probe Debugger") {
                owner.state.value.takeIf { state -> state.warnings.any { it.kind == DebugAdapterWarning.Kind.BACKGROUND_RESTRICTED } }
            }
            val subtitle = await(5_000L, "the subtitle to show the warning") { onMain { item.subtitle }?.takeIf { line in it } }
            assertEquals("one toast for the warning", toastsBefore + 1, owner.warningToastCount)
            Log.i(TAG, "warning ${if (inject) "injected" else "from the plugin"}, subtitle ${subtitle.lines().size} lines, toasts ${owner.warningToastCount}")
            Thread.sleep(800L)
            screenshot("warning-drawer")

            onMain { item.onTitleContainerClick() }
            val dialog = await(5_000L, "the description dialog") { onMain { tool.descriptionDialog?.takeIf { it.isShowing } } }
            val content = onMain { dialog.contentView?.text?.toString().orEmpty() }
            assertTrue("the dialog lists the warning", line in content)
            assertTrue("the dialog explains how to keep it running", context.getString(R.string.prompt_debug_adapter_keep_running) in content)
            val button = onMain { dialog.getActionButton(DialogAction.POSITIVE) }
            assertEquals(context.getString(R.string.text_go_to_settings), onMain { button.text.toString() })
            screenshot("warning-dialog")
            val opened = captureStart(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS) { onMain { button.performClick() } }
            assertEquals("\"Go to Settings\" opens the app info of the plugin", "package:$packageName", opened.dataString)
            Thread.sleep(2_500L)
            screenshot("warning-settings")
            bringBack(activity)

            // A restart reports the warning again without a new toast; a stopped listener has none.
            // zh-CN: 重新启动后再次报告警告, 但不再提示; 停止的监听没有警告.
            onMain { item.toggle(false) }
            await(15_000L, "the switch closes the listener") { owner.state.value.takeIf { it.state == DebugAdapterUiState.STOPPED } }
            assertTrue("a stopped listener shows no warning", owner.state.value.warnings.isEmpty())
            onMain { item.toggle(true) }
            awaitRunning("the switch opens the listener again")
            if (inject) onMain { owner.onAdapterEvent(warningEvent(BACKGROUND_RESTRICTED_TEXT)) }
            await(if (inject) 5_000L else 20_000L, "the warning after the restart") { owner.state.value.warnings.takeIf { it.isNotEmpty() } }
            Thread.sleep(500L)
            assertEquals("no second toast for the same warning", toastsBefore + 1, owner.warningToastCount)
            onMain { item.toggle(false) }
            await(15_000L, "the switch closes the listener") { owner.state.value.takeIf { it.state == DebugAdapterUiState.STOPPED } }
        }
    }

    /**
     * Q148 A, warning gone: the maintainer lifts the background restriction of the plugin in its app info (battery "No
     * restrictions") while the switch is on, and once AutoJs6 is back in front the warning leaves the drawer item. Needs a
     * system that restricts the plugin (HyperOS) and someone at the device; the test waits up to 3 minutes.
     * zh-CN: Q148 A 警告消失: 开关为开时维护者在插件的应用信息中解除其后台限制 (电池 "无限制"), AutoJs6 回到前台后警告从抽屉项中消失.
     * 需要会限制插件的系统 (HyperOS) 与设备旁的人; 测试最多等待 3 分钟.
     */
    @Test
    fun aLiftedRestrictionClearsTheWarning() {
        assumeTrue("Install 3-Probe Debugger first", isInstalled())
        assumeTrue("Run by debug_adapter_guide_check.py --case lift", InstrumentationRegistry.getArguments().getString("lift") == "wait")
        preparePluginStopped()
        val line = context.getString(R.string.debug_adapter_warning_background_restricted)

        withMainActivity { activity ->
            val item = debugItem(activity)
            val tool = item.getHelper() as DebugAdapterTool
            Log.i(TAG, "restricted after ${awaitBackgroundRestriction()} s in the background")
            onMain { item.toggle(true) }
            awaitRunning("the switch opens the listener")
            await(20_000L, "the background restriction warning of 3-Probe Debugger") { owner.state.value.warnings.takeIf { it.isNotEmpty() } }
            val toasts = owner.warningToastCount
            onMain { item.onTitleContainerClick() }
            val dialog = await(5_000L, "the description dialog") { onMain { tool.descriptionDialog?.takeIf { it.isShowing } } }
            onMain { dialog.getActionButton(DialogAction.POSITIVE).performClick() }
            // The maintainer sets the battery use of the plugin to "No restrictions" and goes back to AutoJs6.
            // zh-CN: 维护者把插件的电池用量设为 "无限制", 然后返回 AutoJs6.
            Log.i(TAG, "waiting for the restriction to be lifted in the app info of the plugin")
            val start = SystemClock.elapsedRealtime()
            await(180_000L, "the warning to leave once the restriction is lifted and AutoJs6 is in front") {
                true.takeIf { owner.state.value.warnings.isEmpty() && !isBackgroundRestricted() }
            }
            val subtitle = await(5_000L, "the subtitle without the warning") { onMain { item.subtitle }?.takeIf { line !in it } }
            assertEquals("still running", DebugAdapterUiState.RUNNING, owner.state.value.state)
            assertEquals("no toast for a lifted restriction", toasts, owner.warningToastCount)
            Log.i(TAG, "lifted after ${(SystemClock.elapsedRealtime() - start) / 1000} s, subtitle ${subtitle.lines().size} lines")
            Thread.sleep(800L)
            screenshot("lifted-drawer")
            onMain { item.toggle(false) }
            await(15_000L, "the switch closes the listener") { owner.state.value.takeIf { it.state == DebugAdapterUiState.STOPPED } }
        }
    }

    /**
     * Q148 A, guide: as MCP Server (D20), a plugin force-stopped while the switch is on is woken and reconnected once; a
     * second stop within the backoff is explained as stopped by the system with the switch intent kept, and the guide of
     * the switch offers "Go to Settings" for the app info of the plugin.
     * zh-CN: Q148 A 的引导部分: 与 MCP Server (D20) 相同, 开关为开时被强行停止的插件会被唤醒并重新连接一次; 退避期内的第二次停止显示为
     * 被系统停止并保留开关意图, 开关的引导提供 "去设置" 打开插件的应用信息.
     */
    @Test
    fun aPluginForceStoppedWhileOnIsRecoveredThenExplained() {
        assumeTrue("Install 3-Probe Debugger first", isInstalled())
        preparePluginStopped()

        withMainActivity { activity ->
            val item = debugItem(activity)
            val tool = item.getHelper() as DebugAdapterTool
            onMain { item.toggle(true) }
            val first = awaitRunning("the switch opens the listener")
            shell("am force-stop $packageName")
            await(15_000L, "the listener to leave running after the first force-stop") {
                owner.state.value.state.takeIf { it != DebugAdapterUiState.RUNNING }
            }
            val again = awaitRunning("the plugin woken and reconnected after the first force-stop", 45_000L)
            assertFalse("a recovered switch stays on", owner.isNormallyClosed)
            Log.i(TAG, "recovered after a force-stop: ports ${first.dapPort} -> ${again.dapPort}")

            shell("am force-stop $packageName")
            await(30_000L, "the second force-stop explained as stopped by the system") {
                owner.state.value.takeIf { it.state == DebugAdapterUiState.ACTIVATION_REQUIRED && it.stoppedBySystem }
            }
            assertFalse("the switch intent is kept", owner.isNormallyClosed)
            assertEquals(context.getString(R.string.debug_adapter_state_stopped_by_system),
                await(5_000L, "the subtitle to follow") { onMain { item.subtitle }?.takeIf { it.isNotEmpty() } })
            assertFalse("the drawer switch shows off", await(5_000L, "the drawer switch to follow") { onMain { item.isChecked }.takeIf { !it } })
            Thread.sleep(800L)
            screenshot("stopped-drawer")

            onMain { item.toggle(true) }
            val dialog = await(10_000L, "the guide dialog") { onMain { tool.guideDialog?.takeIf { it.isShowing } } }
            assertEquals(context.getString(R.string.prompt_debug_adapter_stopped_by_system), onMain { dialog.contentView?.text?.toString() })
            assertEquals(context.getString(R.string.dialog_button_activate), onMain { dialog.getActionButton(DialogAction.POSITIVE).text.toString() })
            val settings = onMain { dialog.getActionButton(DialogAction.NEUTRAL) }
            assertEquals(context.getString(R.string.text_go_to_settings), onMain { settings.text.toString() })
            screenshot("stopped-guide")
            val opened = captureStart(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS) { onMain { settings.performClick() } }
            assertEquals("\"Go to Settings\" opens the app info of the plugin", "package:$packageName", opened.dataString)
            Thread.sleep(2_500L)
            screenshot("stopped-settings")
            bringBack(activity)
            onMain { tool.guideDialog?.dismiss() }
        }
    }

    /**
     * Activates and enables the plugin and leaves its listener stopped. zh-CN: 激活并启用插件, 并使其监听处于停止状态.
     */
    private fun preparePluginStopped() {
        // A run that failed with the switch on leaves its intent behind: MainActivity would restore it on resume, and a
        // toggle made while that check runs is ignored. zh-CN: 开关为开时失败的运行会留下开关意图: MainActivity 恢复时会尝试恢复它,
        // 检查进行期间的切换会被忽略.
        owner.isNormallyClosed = true
        activatePlugin()
        PluginEnableStore.setEnabled(context, packageName, true)
        assertEquals("3-Probe Debugger must be available", DebugAdapterUiState.AVAILABLE, DebugAdapterInspector.inspect(context).state)
        if (owner.state.value.state == DebugAdapterUiState.RUNNING) onMain { owner.disconnect() }
        await(15_000L, "a stopped listener before the test") {
            owner.state.value.takeIf { it.state !in setOf(DebugAdapterUiState.RUNNING, DebugAdapterUiState.STOPPING, DebugAdapterUiState.CHECKING) }
        }
    }

    /**
     * Waits until Android restricts the background activity of the plugin again and returns the seconds waited. HyperOS
     * lifts the restriction of a new app while it is on screen ([activatePlugin] brings it up) and restores it about a
     * minute after it left; the plugin reads the restriction when its listener starts.
     * zh-CN: 等到 Android 再次限制插件的后台活动, 返回等待的秒数. HyperOS 在新应用显示于屏幕时解除限制 ([activatePlugin] 会显示它), 离开约一分钟后
     * 恢复; 插件在监听启动时读取该限制.
     */
    private fun awaitBackgroundRestriction(): Long {
        assumeTrue("A background restriction needs Android 9", Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        val start = SystemClock.elapsedRealtime()
        await(150_000L, "Android to restrict the background activity of 3-Probe Debugger") { true.takeIf { isBackgroundRestricted() } }
        return (SystemClock.elapsedRealtime() - start) / 1000
    }

    private fun isBackgroundRestricted(): Boolean {
        val uid = context.packageManager.getApplicationInfo(packageName, 0).uid
        val appOps = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow("android:run_any_in_background", uid, packageName)
        } else {
            appOps.checkOpNoThrow("android:run_any_in_background", uid, packageName)
        }
        return mode != AppOpsManager.MODE_ALLOWED
    }

    private fun warningEvent(text: String) = Bundle().apply {
        putString(C.KEY_EVENT_TYPE, C.EVENT_WARNING)
        putString(C.KEY_EVENT_TEXT, text)
        putLong(C.KEY_EVENT_TIMESTAMP, System.currentTimeMillis())
    }

    /**
     * Runs [action] and returns the intent of the activity start it makes, which still happens.
     * zh-CN: 执行 [action] 并返回它发起的 Activity 启动的 Intent, 启动照常进行.
     */
    private fun captureStart(action: String, block: () -> Unit): Intent {
        var seen: Intent? = null
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action == action) seen = Intent(intent)
                return null
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            block()
            return await(5_000L, "an activity start with $action") { seen }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    /** Brings MainActivity back in front of the app info page. zh-CN: 让 MainActivity 回到应用信息页之前. */
    private fun bringBack(activity: MainActivity) {
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        await(15_000L, "MainActivity to resume again") {
            onMain { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull { it === activity } }
        }
    }

    /** A screenshot for the evidence, taken by the shell. zh-CN: 证据截图, 由 shell 截取. */
    private fun screenshot(name: String) {
        shell("screencap -p /data/local/tmp/probe-host-guide-$name.png")
        Log.i(TAG, "screenshot $name")
    }

    private fun isInstalled(): Boolean = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(packageName, 0)
    }.isSuccess

    private fun activatePlugin() {
        val wake = PluginWakeManager.buildWakeIntent(context, packageName) ?: return
        context.startActivity(wake.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        await(10_000L, "the plugin to leave the stopped state") {
            @Suppress("DEPRECATION")
            val flags = context.packageManager.getApplicationInfo(packageName, 0).flags
            true.takeIf { flags and ApplicationInfo.FLAG_STOPPED == 0 }
        }
    }

    /**
     * Starts MainActivity by an intent and waits for it to resume. ActivityScenario is not used: on API 24 the main thread of
     * MainActivity does not go idle while the home page shows its indeterminate progress bar, and the launch times out.
     * zh-CN: 用 Intent 启动 MainActivity 并等它进入 RESUMED. 不用 ActivityScenario: API 24 上主页的不定进度条在转时主线程不会空闲, 启动会超时.
     */
    private fun <T> withMainActivity(block: (MainActivity) -> T): T {
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val activity = await(45_000L, "MainActivity to resume") {
            onMain { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().firstOrNull() }
        }
        try {
            return block(activity)
        } finally {
            onMain { activity.finish() }
        }
    }

    private fun debugItem(activity: MainActivity): DrawerMenuDisposableItem {
        val item = onMain {
            activity.findViewById<DrawerLayout>(R.id.drawer_layout).openDrawer(Gravity.START, false)
            val adapter = activity.findViewById<RecyclerView>(R.id.drawer_menu).adapter as DrawerMenuAdapter
            adapter.drawerMenuItems.filterIsInstance<DrawerMenuDisposableItem>().singleOrNull { it.title == R.string.text_debug_adapter }
        }
        val found = checkNotNull(item) { "the drawer has no debug service item" }
        assertFalse("the debug service item is visible", found.isHidden)
        assertTrue(found.getHelper() is DebugAdapterTool)
        return found
    }

    private fun awaitRunning(what: String, timeoutMillis: Long = 20_000L, onPoll: (DebugAdapterToolState) -> Unit = {}): DebugAdapterToolState =
        await(timeoutMillis, what) {
            owner.state.value.also(onPoll).takeIf { it.state == DebugAdapterUiState.RUNNING && it.dapPort > 0 }
        }

    private fun adapterPid(): Int? {
        val name = "$packageName:debug_adapter"
        shell("pidof $name").trim().split(" ").firstOrNull()?.toIntOrNull()?.let { return it }
        for (command in listOf("ps -A", "ps")) {
            shell(command).lineSequence()
                .map { line -> line.trim().split(" ").filter { it.isNotEmpty() } }
                .firstOrNull { it.size > 2 && it.last() == name }
                ?.get(1)?.toIntOrNull()?.let { return it }
        }
        return null
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return requireNotNull(result).getOrThrow()
    }

    private fun <T : Any> await(timeoutMillis: Long, what: String, probe: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (true) {
            probe()?.let { return it }
            if (SystemClock.uptimeMillis() > deadline) fail("timed out after $timeoutMillis ms waiting for $what (state ${owner.state.value})")
            Thread.sleep(100L)
        }
    }

    private companion object {
        const val TAG = "DebugAdapterToolDeviceTest"

        // The text of ServiceForegroundHost.BACKGROUND_RESTRICTED_WARNING in 3-Probe Debugger 1.0.0.
        // zh-CN: 3-Probe Debugger 1.0.0 中 ServiceForegroundHost.BACKGROUND_RESTRICTED_WARNING 的文本.
        const val BACKGROUND_RESTRICTED_TEXT = "Android restricts the background activity of 3-Probe Debugger, so the foreground service may be " +
            "ignored and the listener may stop in the background; allow background activity for the plugin in the system settings"
    }
}
