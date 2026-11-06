package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.core.plugin.camera.CameraPluginException
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Undefined

/**
 * 3-Prism Camera roadmap appendix D Q53 A: the discovery calls of `camera` (list, capabilities, isAvailable,
 * requestPermission) take no argument or one callback; `undefined` / null mean no callback and anything else fails.
 *
 * zh-CN: 3-Prism Camera 路线图附录 D Q53 A: `camera` 的发现类调用 (list, capabilities, isAvailable, requestPermission) 不带参数或带一个回调;
 * `undefined` / null 表示没有回调, 其他参数均失败.
 */
class CameraDiscoveryArgsTest {

    private val callback = BaseFunction()

    @Test
    fun noArgumentMeansNoCallback() {
        assertNull(CameraScriptCalls.callbackArg("camera.list", emptyArray()))
    }

    @Test
    fun undefinedAndNullMeanNoCallback() {
        assertNull(CameraScriptCalls.callbackArg("camera.list", arrayOf(Undefined.instance)))
        assertNull(CameraScriptCalls.callbackArg("camera.list", arrayOf<Any?>(null)))
        assertNull(CameraScriptCalls.callbackArg("camera.list", arrayOf("undefined")))
    }

    @Test
    fun oneFunctionIsTheCallback() {
        assertSame(callback, CameraScriptCalls.callbackArg("camera.isAvailable", arrayOf(callback)))
    }

    @Test
    fun anythingElseIsRefused() {
        refused(arrayOf(5.0))
        refused(arrayOf("back"))
        refused(arrayOf(NativeObject()))
        refused(arrayOf(callback, callback))
        refused(arrayOf(Undefined.instance, callback))
    }

    private fun refused(args: Array<Any?>) {
        try {
            CameraScriptCalls.callbackArg("camera.capabilities", args)
            fail("accepted ${args.toList()}")
        } catch (e: CameraPluginException) {
            assertEquals(CameraErrorCodes.INVALID_ARGUMENT, e.code)
            assertTrue(e.error.message, e.error.message.startsWith("camera.capabilities: "))
        }
    }
}
