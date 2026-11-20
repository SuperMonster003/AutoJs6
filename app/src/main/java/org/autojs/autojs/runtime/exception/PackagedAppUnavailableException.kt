package org.autojs.autojs.runtime.exception

import org.mozilla.javascript.Context
import org.mozilla.javascript.EvaluatorException

/**
 * Thrown where a packaged app reaches a script feature that only AutoJs6 has (docs/inrt-slim/ROADMAP.md D49, P6.10), so the
 * script fails with a message that says so instead of failing silently or with an unrelated error. The message is
 * [PackagedAppUnavailable.message] of [feature]; Rhino passes the exception to the script as it is (an `InternalError` in
 * `catch`, `e.message` without the Java class name) and the error position names the script line, as for
 * [WrappedRuntimeException]. Never thrown in AutoJs6 itself; use [PackagedAppUnavailable.check].
 *
 * zh-CN: 打包应用走到只有 AutoJs6 才有的脚本功能时抛出 (docs/inrt-slim/ROADMAP.md D49, P6.10), 使脚本以说明原因的消息失败, 而不是静默
 * 失败或给出无关的错误. 消息为 [feature] 的 [PackagedAppUnavailable.message]; Rhino 把该异常原样交给脚本 (`catch` 中为 `InternalError`,
 * `e.message` 不含 Java 类名), 错误位置与 [WrappedRuntimeException] 一样指向脚本行. 在 AutoJs6 中从不抛出; 用法见
 * [PackagedAppUnavailable.check].
 */
class PackagedAppUnavailableException(val feature: PackagedAppFeature) : EvaluatorException(PackagedAppUnavailable.message(feature)) {

    init {
        val linep = intArrayOf(0)
        Context.getSourcePositionFromStack(linep)?.let { initSourceName(it) }
        if (linep[0] != 0) {
            initLineNumber(linep[0])
        }
    }

}
