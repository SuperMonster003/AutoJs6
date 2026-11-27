package org.autojs.autojs.engine

import org.junit.Assert.assertSame
import org.junit.Test

/**
 * The bridges of the app flavor use the method tables that stay in main (docs/inrt-slim/ROADMAP.md D56, P6.24, P6.25), so the
 * transport checks the same methods with or without the implementations; the tables themselves are checked for both flavors
 * by NodeBridgePluginModulesTest.
 *
 * zh-CN: app 风味的各桥使用留在 main 的方法表 (docs/inrt-slim/ROADMAP.md D56, P6.24, P6.25), 因此无论实现在不在, 传输层核对的方法都相同;
 * 方法表本身由 NodeBridgePluginModulesTest 在两个风味中核对.
 */
class NodeBridgePluginMethodTablesTest {

    @Test
    fun theBridgesUseTheTablesOfMain() {
        assertSame(NodeBridgePluginModules.CAMERA_METHODS, RuntimeCameraBridge.methods)
        assertSame(NodeBridgePluginModules.CAMERA_OPERATIONS, RuntimeCameraBridge.OPERATIONS)
        assertSame(NodeBridgePluginModules.TERMINAL_ARITY, RuntimeTerminalBridge.ARITY)
    }

}
