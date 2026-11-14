package org.autojs.autojs.core.debug

import org.autojs.autojs.engine.NodePluginJavaScriptEngine
import org.autojs.autojs.engine.RhinoJavaScriptEngine
import org.autojs.autojs.engine.ScriptEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which engines the core registers as debugging targets (3-Probe P2.6, Q79): the Rhino engine, but not the Node.js plugin
 * engine, its subclass, whose scripts are debugged over the Node inspector.
 * zh-CN: 核心把哪些引擎登记为调试目标 (3-Probe P2.6, Q79): Rhino 引擎登记, 其子类 Node.js 插件引擎不登记 (其脚本经 Node Inspector 调试).
 */
class DebugEngineFilterTest {

    @Test
    fun theRhinoEngineIsDebugged() {
        assertTrue(DebugCore.isDebuggableEngine(RhinoJavaScriptEngine::class.java))
    }

    @Test
    fun theNodePluginEngineIsLeftOutThoughItExtendsTheRhinoEngine() {
        assertTrue(RhinoJavaScriptEngine::class.java.isAssignableFrom(NodePluginJavaScriptEngine::class.java))
        assertFalse(DebugCore.isDebuggableEngine(NodePluginJavaScriptEngine::class.java))
    }

    @Test
    fun anEngineOutsideRhinoIsLeftOut() {
        assertFalse(DebugCore.isDebuggableEngine(ScriptEngine::class.java))
        assertFalse(DebugCore.isDebuggableEngine(Any::class.java))
    }

}
