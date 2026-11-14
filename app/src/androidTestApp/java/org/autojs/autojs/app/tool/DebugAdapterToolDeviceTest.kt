package org.autojs.autojs.app.tool

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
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
 * the enable choice and the listener state they found.
 * zh-CN: 设备上的调试服务抽屉开关 (3-Probe P2.3 验收), 经抽屉项本身驱动: 未安装 3-Probe Debugger 时开关显示引导, 其按钮打开安装向导;
 * 安装插件后开关可打开与关闭监听, 被杀的 `:debug_adapter` 进程会被重新绑定. 第一个测试在安装插件前运行, 其余在安装可调试构建后运行
 * (杀进程用 `run-as`). SELinux 不允许仪器测试执行 `run-as` 的系统上 (AVD_API_24) 传 `-e externalKill true`: 测试记下进程号并等待
 * 从 adb 杀进程, 由 `tools/debug/debug_adapter_switch_check.py` 完成. 测试结束时恢复开关, 启用选择与监听原有的状态.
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
    }
}
