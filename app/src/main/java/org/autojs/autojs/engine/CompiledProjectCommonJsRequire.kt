package org.autojs.autojs.engine

import org.mozilla.javascript.Context
import org.mozilla.javascript.TopLevel
import org.mozilla.javascript.VarScope
import org.mozilla.javascript.commonjs.module.ModuleScope
import org.mozilla.javascript.commonjs.module.ModuleScriptProvider
import org.mozilla.javascript.commonjs.module.Require
import java.io.File
import java.net.URI

/**
 * Rewrites only the package requests that [resolve] maps to a file of the compiled project the engine runs (a TypeScript
 * project materialized by the host); other requests keep the default Rhino resolution. It stays in the main source set
 * with the Rhino engine, while the TypeScript compiler client moves to the app flavor (docs/inrt-slim/ROADMAP.md P6.13).
 * zh-CN: 只改写 [resolve] 能映射到引擎所运行的已编译项目 (宿主物化的 TypeScript 项目) 内文件的包请求; 其他请求沿用 Rhino 默认解析.
 * 它随 Rhino 引擎留在 main 源集, TypeScript 编译器客户端则移到 app 风味 (docs/inrt-slim/ROADMAP.md P6.13).
 */
internal class CompiledProjectCommonJsRequire(
    context: Context,
    nativeScope: TopLevel,
    moduleScriptProvider: ModuleScriptProvider,
    private val resolve: (specifier: String, moduleUri: URI?) -> File?,
) : Require(context, nativeScope, moduleScriptProvider, null, null, true) {

    override fun call(
        cx: Context,
        nt: Any?,
        scope: VarScope,
        thisObj: Any?,
        args: Array<out Any?>,
    ): Any? {
        val specifier = args.firstOrNull() as? String
        val moduleScope = ModuleScope.findModuleScope(scope)
        val resolved = specifier?.let { request -> resolve(request, moduleScope?.uri) }
        if (resolved == null) return super.call(cx, nt, scope, thisObj, args)
        val rewritten = Array<Any?>(args.size) { index ->
            if (index == 0) resolved.toURI().toString() else args[index]
        }
        return super.call(cx, nt, scope, thisObj, rewritten)
    }
}
