package org.autojs.autojs.core.plugin.typescript

import org.autojs.plugin.typescript.api.TypeScriptCompilerContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * The first line of the console for an unavailable TypeScript compiler (3-Probe Q173 A): the reason a plugin gives is
 * shown, the host sentence stays for errors AutoJs6 made up.
 * zh-CN: TypeScript 编译器不可用时控制台首行的文字 (3-Probe Q173 A): 显示插件给出的原因, AutoJs6 生成的错误仍用宿主原句.
 */
class TypeScriptCompilerUnavailableMessageTest {

    private fun message(error: TypeScriptCompilerException): String =
        TypeScriptExecutionCompiler.compilerUnavailableMessage(error) { HOST_SENTENCE }

    @Test
    fun theReasonOfAnInstalledPluginIsShown() {
        // TypeScript Engine 0.7.1 refuses an old WebView before it loads the compiler page (Q150 A), in the language of the device.
        // zh-CN: TypeScript Engine 0.7.1 在加载编译页之前拒绝旧 WebView (Q150 A), 消息为设备语言.
        val error = TypeScriptCompilerException(
            TypeScriptCompilerContract.ERROR_COMPILER_UNAVAILABLE,
            WEBVIEW_REASON,
            pluginMessage = WEBVIEW_REASON,
        )
        assertEquals(WEBVIEW_REASON, message(error))
    }

    @Test
    fun errorsAutoJs6MadeUpKeepTheHostSentence() {
        val unbound = TypeScriptCompilerException(
            TypeScriptCompilerContract.ERROR_COMPILER_UNAVAILABLE,
            "The TypeScript compiler is unavailable.",
            cause = IllegalStateException("no plugin service"),
        )
        assertEquals(HOST_SENTENCE, message(unbound))
        val silent = TypeScriptCompilerException(
            TypeScriptCompilerContract.ERROR_COMPILER_UNAVAILABLE,
            "The TypeScript compiler rejected the request.",
            pluginMessage = null,
        )
        assertEquals(HOST_SENTENCE, message(silent))
    }

    @Test
    fun aBlankReasonKeepsTheHostSentence() {
        val error = TypeScriptCompilerException(
            TypeScriptCompilerContract.ERROR_COMPILER_UNAVAILABLE,
            "  ",
            pluginMessage = "  ",
        )
        assertEquals(HOST_SENTENCE, message(error))
    }

    @Test
    fun theErrorCodeStaysInTheCause() {
        val error = TypeScriptCompilerException(
            TypeScriptCompilerContract.ERROR_COMPILER_UNAVAILABLE,
            WEBVIEW_REASON,
            pluginMessage = WEBVIEW_REASON,
        )
        val shown = TypeScriptExecutionException(message(error), error)
        assertEquals(WEBVIEW_REASON, shown.message)
        assertEquals("${TypeScriptCompilerContract.ERROR_COMPILER_UNAVAILABLE}: $WEBVIEW_REASON", shown.cause?.message)
        assertFalse(shown.message.orEmpty().startsWith(TypeScriptCompilerContract.ERROR_COMPILER_UNAVAILABLE))
    }

    private companion object {
        const val HOST_SENTENCE = "TypeScript Compiler plugin is unavailable. Install or enable it in Plugin Center, then try again."
        const val WEBVIEW_REASON = "TypeScript compilation needs Android System WebView 119 or later; the current one is " +
            "69.0.3497.100 (com.android.chrome). Update Android System WebView or Chrome, then try again."
    }
}
