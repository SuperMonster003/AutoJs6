package org.autojs.autojs.runtime.api.modules.shell

import org.autojs.autojs.runtime.api.modules.RuntimeModulesFixture
import org.autojs.autojs.runtime.api.modules.differential.DifferentialRhino
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * The argument rules of `plugins.tools` on the new script module layer (roadmap P3.4), split from `ShellModulesTest` when
 * `PluginsToolsModule` moved to the app flavor (inrt-slim P6.25, D63): a packaged app mounts the placeholder of
 * `plugins.tools` instead (`ScriptModulePlaceholdersTest`). The cases also run on the device
 * (`build/script-modules-device/PluginsToolsArgumentsTest.json`).
 *
 * zh-CN: 新脚本模块层上 plugins.tools 的参数规则 (路线图 P3.4), 在 PluginsToolsModule 搬到 app 风味时 (inrt-slim P6.25, D63) 从 ShellModulesTest
 * 拆出: 打包应用改为挂载 plugins.tools 的占位对象 (ScriptModulePlaceholdersTest). 这些用例也在真机运行
 * (build/script-modules-device/PluginsToolsArgumentsTest.json).
 *
 * Created by Claude (Opus 5.5) on Nov 27, 2026.
 */
class PluginsToolsArgumentsTest {

    private lateinit var rhino: DifferentialRhino

    @Before
    fun setUp() {
        rhino = DifferentialRhino().also { side ->
            RuntimeModulesFixture.prepareHost(side.ktRuntime)
            RuntimeModulesFixture.mount(side, listOf("plugins"))
        }
    }

    @After
    fun tearDown() {
        rhino.close()
    }

    @Test
    fun pluginsToolsArguments() {
        val cases = listOf(
            "plugins.tools.list(1)" to "throws TypeError",
            "plugins.tools.call()" to "throws TypeError",
            "plugins.tools.call(1)" to "throws TypeError",
            "plugins.tools.call('  ')" to "throws RangeError",
            "plugins.tools.call('a', 1)" to "throws TypeError",
            "plugins.tools.call('a', {}, 1)" to "throws TypeError",
            "plugins.tools.call('a', {}, {}, 1)" to "throws TypeError",
        )
        RuntimeModulesFixture.check(rhino, cases)
        RuntimeModulesFixture.exportForDevice("PluginsToolsArgumentsTest", cases)
    }

}
